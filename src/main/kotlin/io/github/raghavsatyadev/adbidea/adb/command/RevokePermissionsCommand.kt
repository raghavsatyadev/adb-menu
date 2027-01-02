package io.github.raghavsatyadev.adbidea.adb.command

import com.android.ddmlib.IDevice
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import java.util.concurrent.TimeUnit

class RevokePermissionsCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        if (deviceHasMarshmallow(device)) {
          if (AdbUtil.isAppInstalled(device, packageName)) {
            val quotedPackage = AdbUtil.shellQuote(packageName)
            val shellOutputReceiver = GenericReceiver()
            shellOutputReceiver.setTrimLine(false)
            device.executeShellCommand(
              "dumpsys package $quotedPackage",
              shellOutputReceiver,
              15L,
              TimeUnit.SECONDS,
            )
            val permissions = getGrantedRuntimePermissions(shellOutputReceiver.adbOutputLines)
            var revokedCount = 0
            val failures = mutableListOf<String>()
            for (permission in permissions) {
              try {
                val receiver = GenericReceiver()
                device.executeShellCommand(
                  "pm revoke $quotedPackage ${AdbUtil.shellQuote(permission)}",
                  receiver,
                  15L,
                  TimeUnit.SECONDS,
                )
                val nonEmptyLines = receiver.adbOutputLines.map { it.trim() }.filter { it.isNotEmpty() }
                val notChangeable =
                  nonEmptyLines.any { it.contains("not a changeable permission type", ignoreCase = true) }
                if (nonEmptyLines.isEmpty()) {
                  revokedCount++
                } else if (!notChangeable) {
                  val failure = receiver.failureLine() ?: nonEmptyLines.first()
                  failures.add("$permission ($failure)")
                }
              } catch (e: ProcessCanceledException) {
                throw e
              } catch (e: Exception) {
                if (e is ControlFlowException) throw e
                failures.add("$permission (${AdbUtil.describeError(e)})")
              }
            }
            if (failures.isEmpty()) {
              NotificationHelper.info(
                "<b>${escape(packageName)}</b> on ${escape(device.name)}: $revokedCount revoked",
                project,
              )
              return true
            } else {
              error(
                "<b>${escape(packageName)}</b> on ${escape(device.name)}: $revokedCount revoked, ${failures.size} failed: ${escape(failures.joinToString("; "))}",
                project,
              )
              return false
            }
          } else {
            error("<b>${escape(packageName)}</b> is not installed on ${escape(device.name)}", project)
          }
        } else {
          error("${escape(device.name)} must be at least api level 23", project)
        }
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e1: Exception) {
        if (e1 is ControlFlowException) throw e1
        error("Revoking permissions fail... ${escape(AdbUtil.describeError(e1))}", project)
      }
      return false
    }

  private fun deviceHasMarshmallow(device: IDevice) = device.version.apiLevel >= 23

  private fun getGrantedRuntimePermissions(lines: List<String>): List<String> {
    var inSection = false
    var sectionIndent = -1
    val permissions = LinkedHashSet<String>()
    for (line in lines) {
      val trimmed = line.trim()
      if (trimmed.isEmpty()) continue
      val indent = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
      if (trimmed == "runtime permissions:") {
        inSection = true
        sectionIndent = indent
        continue
      }
      if (inSection) {
        if (indent <= sectionIndent || trimmed.endsWith(":")) {
          inSection = false
          continue
        }
        if (trimmed.contains("granted=true")) {
          val permissionName = trimmed.substringBefore(':').trim()
          if (permissionName.isNotEmpty()) {
            permissions.add(permissionName)
          }
        }
      }
    }
    return permissions.toList()
  }
}

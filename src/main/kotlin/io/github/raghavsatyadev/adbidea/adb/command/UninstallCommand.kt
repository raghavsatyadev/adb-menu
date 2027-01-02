package io.github.raghavsatyadev.adbidea.adb.command

import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.util.concurrent.TimeUnit

class UninstallCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        // Newer Studio builds dropped IDevice.uninstallPackage, so call pm directly.
        val receiver = GenericReceiver()
        device.executeShellCommand(
          "pm uninstall ${AdbUtil.shellQuote(packageName)}",
          receiver,
          60L,
          TimeUnit.SECONDS,
        )
        if (receiver.adbOutputLines.any { it.trim().startsWith("Success") }) {
          info("<b>${escape(packageName)}</b> uninstalled on ${escape(device.name)}", project)
          return true
        } else if (!AdbUtil.isAppInstalled(device, packageName)) {
          error("<b>${escape(packageName)}</b> is not installed on ${escape(device.name)}", project)
        } else {
          val failure =
            receiver.failureLine()
              ?: receiver.adbOutputLines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .ifEmpty { "Unknown error" }
          error(
            "<b>${escape(packageName)}</b> could not be uninstalled on ${escape(device.name)}.<br/><b>ADB Output:</b> ${escape(failure)}",
            project,
          )
        }
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e1: Exception) {
        if (e1 is ControlFlowException) throw e1
        error("Uninstall fail... ${escape(AdbUtil.describeError(e1))}", project)
      }
      return false
    }
}

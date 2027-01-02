package io.github.raghavsatyadev.adbidea.adb.command

import com.android.ddmlib.IDevice
import com.android.ddmlib.MultiLineReceiver
import com.google.common.base.Joiner
import com.google.common.base.Strings
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.ShellCommandsFactory.startComponent
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.debugger.Debugger
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.util.concurrent.TimeUnit

class StartDefaultActivityCommand(private val withDebugger: Boolean) : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        val component = device.resolveLauncherComponent(packageName)
        if (component.isNullOrEmpty()) {
          error("Start fail... Activity not found", project)
          return false
        }
        val receiver = StartActivityReceiver()
        val shellCommand = startComponent(DeepLinkCommand.shellQuote(component), withDebugger)
        device.executeShellCommand(shellCommand, receiver, 15L, TimeUnit.SECONDS)
        if (!receiver.isSuccess) {
          error(
            "<b>${escape(packageName)}</b> could not be started on ${escape(device.name)}.<br/><br/><b>ADB Output:</b><br/>${escape(receiver.message)}",
            project,
          )
          return false
        }
        if (withDebugger) {
          if (!Debugger(project, device, packageName, coroutineScope).attach()) {
            error(
              "Debugger could not attach to <b>${escape(packageName)}</b> on ${escape(device.name)}. Is this a debuggable build?",
              project,
            )
            return false
          }
        }
        info("<b>${escape(packageName)}</b> started on ${escape(device.name)}", project)
        return true
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e: Exception) {
        if (e is ControlFlowException) throw e
        error("Start fail... ${escape(AdbUtil.describeError(e))}", project)
      }
      return false
    }

  fun IDevice.resolveLauncherComponent(pkg: String): String? {
    val categories =
      listOf(
        "android.intent.category.LAUNCHER",
        "android.intent.category.LEANBACK_LAUNCHER",
      )
    val prefix = "$pkg/"
    for (category in categories) {
      val resolved = runPackageQuery("resolve-activity", category, pkg)
        .firstOrNull { it.startsWith(prefix) }
      if (resolved != null) return resolved

      val queried = runPackageQuery("query-activities", category, pkg)
        .filter { it.startsWith(prefix) }
        .firstOrNull { !it.substringAfter('/').contains("leakcanary.", ignoreCase = true) }
      if (queried != null) return queried
    }
    return null
  }

  private fun IDevice.runPackageQuery(subcommand: String, category: String, pkg: String): List<String> {
    val cmd =
      "cmd package $subcommand -a android.intent.action.MAIN -c $category --brief ${AdbUtil.shellQuote(pkg)}"
    val receiver = GenericReceiver()
    executeShellCommand(cmd, receiver, 15L, TimeUnit.SECONDS)
    return receiver.adbOutputLines.map { it.trim() }.filter { it.isNotEmpty() }
  }

  class StartActivityReceiver : MultiLineReceiver() {
    var message = "Nothing Received"
    var currentLines: MutableList<String?> = ArrayList()

    override fun processNewLines(strings: Array<String>) {
      for (s in strings) {
        if (!Strings.isNullOrEmpty(s)) {
          currentLines.add(s)
        }
      }
      computeMessage()
    }

    private fun computeMessage() {
      message = Joiner.on("\n").join(currentLines)
    }

    override fun isCancelled(): Boolean {
      return false
    }

    val isSuccess: Boolean
      get() =
        currentLines.isNotEmpty() &&
          currentLines.none { line ->
            line != null && (line.trimStart().startsWith("Error") || line.contains("Exception"))
          }
  }
}

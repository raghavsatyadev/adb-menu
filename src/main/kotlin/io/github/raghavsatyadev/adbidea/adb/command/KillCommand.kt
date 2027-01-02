package io.github.raghavsatyadev.adbidea.adb.command

import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.util.concurrent.TimeUnit

class KillCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        if (AdbUtil.isAppInstalled(device, packageName)) {
          device.executeShellCommand(
            "am force-stop ${AdbUtil.shellQuote(packageName)}",
            GenericReceiver(),
            15L,
            TimeUnit.SECONDS,
          )
          info("<b>${escape(packageName)}</b> forced-stop on ${escape(device.name)}", project)
          return true
        } else {
          error("<b>${escape(packageName)}</b> is not installed on ${escape(device.name)}", project)
        }
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e1: Exception) {
        if (e1 is ControlFlowException) throw e1
        error("Kill fail... ${escape(AdbUtil.describeError(e1))}", project)
      }
      return false
    }
}

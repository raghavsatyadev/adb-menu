package io.github.raghavsatyadev.adbidea.adb.command

import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import java.util.concurrent.TimeUnit

class ClearDataCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        if (AdbUtil.isAppInstalled(device, packageName)) {
          val receiver = GenericReceiver()
          device.executeShellCommand(
            "pm clear ${AdbUtil.shellQuote(packageName)}",
            receiver,
            15L,
            TimeUnit.SECONDS,
          )
          if (receiver.adbOutputLines.any { it.trim() == "Success" }) {
            NotificationHelper.info(
              "<b>${escape(packageName)}</b> cleared data for app on ${escape(device.name)}",
              project,
            )
            return true
          } else {
            val output =
              receiver.adbOutputLines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .ifEmpty { "Unknown error" }
            NotificationHelper.error(
              "Clearing data for <b>${escape(packageName)}</b> failed on ${escape(device.name)}.<br/><b>ADB Output:</b> ${escape(output)}",
              project,
            )
          }
        } else {
          NotificationHelper.error(
            "<b>${escape(packageName)}</b> is not installed on ${escape(device.name)}",
            project,
          )
        }
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e1: Exception) {
        if (e1 is ControlFlowException) throw e1
        NotificationHelper.error(
          "Clear data failed... ${escape(AdbUtil.describeError(e1))}",
          project,
        )
      }
      return false
    }
}

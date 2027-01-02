package io.github.raghavsatyadev.adbidea.adb.command

import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.escape
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.util.concurrent.TimeUnit

enum class SvcCommand(val parameter: String, val description: String) {
  WIFI("wifi", "Wi-Fi"),
  MOBILE("data", "Mobile data"),
}

class ToggleSvcCommand(private val command: SvcCommand, private val enable: Boolean) : Command {

  private val shellCommand = "svc ${command.parameter} ${enable.toState()}"

  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        val receiver = GenericReceiver()
        device.executeShellCommand(shellCommand, receiver, 30L, TimeUnit.SECONDS)
        val failure = receiver.failureLine()
        if (failure != null) {
          error(
            "Failure while attempting to ${enable.toState()} ${command.description} on ${escape(device.name)}: ${escape(failure)}",
            project,
          )
          return false
        }
        info(
          "<b>${escape(command.description)}</b> ${enable.toState()}d on ${escape(device.name)}",
          project,
        )
        return true
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (e: Exception) {
        if (e is ControlFlowException) throw e
        error(
          "Failure while attempting to ${enable.toState()} ${command.description} on ${escape(device.name)}: ${escape(AdbUtil.describeError(e))}",
          project,
        )
      }
      return false
    }

  private fun Boolean.toState() = if (this) "enable" else "disable"
}

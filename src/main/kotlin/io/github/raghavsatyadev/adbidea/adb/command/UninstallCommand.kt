package io.github.raghavsatyadev.adbidea.adb.command

import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.util.concurrent.TimeUnit

class UninstallCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        // Newer Studio builds dropped IDevice.uninstallPackage, so call pm directly.
        val receiver = GenericReceiver()
        device.executeShellCommand("pm uninstall $packageName", receiver, 60L, TimeUnit.SECONDS)
        if (receiver.adbOutputLines.any { it.trim().startsWith("Success") }) {
          info(String.format("<b>%s</b> uninstalled on %s", packageName, device.name))
          return true
        } else {
          error(String.format("<b>%s</b> is not installed on %s", packageName, device.name))
        }
      } catch (e1: Exception) {
        error("Uninstall fail... " + e1.message)
      }
      return false
    }
}

package io.github.raghavsatyadev.adbidea.adb.command

import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.error
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info

class UninstallCommand : Command {
  override fun run(context: CommandContext): Boolean =
    with(context) {
      try {
        val errorCode = device.uninstallPackage(packageName)
        if (errorCode == null) {
          info(String.format("<b>%s</b> uninstalled on %s", packageName, device.name))
          return true
        } else {
          error(String.format("<b>%s</b> is not installed on %s", packageName, device.name))
        }
      } catch (e1: Exception) {
        // ddmlib's InstallException is gone in newer Studio builds; catch broadly so both compile.
        error("Uninstall fail... " + e1.message)
      }
      return false
    }
}

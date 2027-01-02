package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.IDevice
import com.google.common.util.concurrent.ThreadFactoryBuilder
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.DoNotAskOption
import com.intellij.openapi.ui.MessageDialogBuilder
import io.github.raghavsatyadev.adbidea.ObjectGraph
import io.github.raghavsatyadev.adbidea.adb.DeviceResult.SuccessfulDeviceResult
import io.github.raghavsatyadev.adbidea.adb.command.*
import io.github.raghavsatyadev.adbidea.adb.command.SvcCommand.MOBILE
import io.github.raghavsatyadev.adbidea.adb.command.SvcCommand.WIFI
import io.github.raghavsatyadev.adbidea.ui.DeepLinkDialog
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper
import java.util.concurrent.Executors

object AdbFacade {
  private const val SKIP_UNINSTALL_CONFIRM_KEY =
    "io.github.raghavsatyadev.adbidea.confirm.uninstall.skip"
  private const val SKIP_CLEAR_DATA_CONFIRM_KEY =
    "io.github.raghavsatyadev.adbidea.confirm.clearData.skip"

  private val EXECUTOR =
    Executors.newCachedThreadPool(
      ThreadFactoryBuilder().setNameFormat("AdbIdea-%d").setDaemon(true).build()
    )

  fun uninstall(project: Project) =
    executeOnDevice(
      project,
      UninstallCommand(),
      confirm = { result -> confirmUninstall(project, result) },
    )

  fun kill(project: Project) = executeOnDevice(project, KillCommand())

  fun grantPermissions(project: Project) = executeOnDevice(project, GrantPermissionsCommand())

  fun revokePermissions(project: Project) = executeOnDevice(project, RevokePermissionsCommand())

  fun revokePermissionsAndRestart(project: Project) =
    executeOnDevice(project, RevokePermissionsAndRestartCommand())

  fun startDefaultActivity(project: Project) =
    executeOnDevice(project, StartDefaultActivityCommand(false))

  fun startDefaultActivityWithDebugger(project: Project) =
    executeOnDevice(project, StartDefaultActivityCommand(true))

  fun restartDefaultActivity(project: Project) = executeOnDevice(project, RestartPackageCommand())

  fun restartDefaultActivityWithDebugger(project: Project) =
    executeOnDevice(project, CommandList(KillCommand(), StartDefaultActivityCommand(true)))

  fun clearData(project: Project) =
    executeOnDevice(
      project,
      ClearDataCommand(),
      confirm = { result -> confirmClearData(project, result) },
    )

  fun clearDataAndRestart(project: Project) =
    executeOnDevice(
      project,
      ClearDataAndRestartCommand(),
      confirm = { result -> confirmClearData(project, result) },
    )

  fun clearDataAndRestartWithDebugger(project: Project) =
    executeOnDevice(
      project,
      ClearDataAndRestartWithDebuggerCommand(),
      confirm = { result -> confirmClearData(project, result) },
    )

  /** Asks for the link once (not once per device), then fires it on every chosen device. */
  fun deepLink(project: Project) {
    if (AdbUtil.isGradleSyncInProgress(project)) {
      NotificationHelper.error("Gradle sync is in progress", project)
      return
    }
    val objectGraph = project.getService(ObjectGraph::class.java)
    when (val result = objectGraph.deviceResultFetcher.fetch()) {
      is SuccessfulDeviceResult -> {
        val dialog = DeepLinkDialog(project)
        if (!dialog.showAndGet()) return
        val command = DeepLinkCommand(dialog.getOptions())
        result.devices.forEach { device -> submitCommand(project, objectGraph, result, device, command) }
      }
      is DeviceResult.Cancelled -> Unit
      is DeviceResult.DeviceNotFound,
      null -> NotificationHelper.error("No device found", project)
    }
  }

  fun enableWifi(project: Project) =
    executeOnDevice(project, ToggleSvcCommand(WIFI, true), requiresApp = false)

  fun disableWifi(project: Project) =
    executeOnDevice(
      project,
      ToggleSvcCommand(WIFI, false),
      requiresApp = false,
      confirm = { result -> confirmDisableWifi(project, result.devices) },
    )

  fun enableMobile(project: Project) =
    executeOnDevice(project, ToggleSvcCommand(MOBILE, true), requiresApp = false)

  fun disableMobile(project: Project) =
    executeOnDevice(project, ToggleSvcCommand(MOBILE, false), requiresApp = false)

  private fun executeOnDevice(
    project: Project,
    runnable: Command,
    requiresApp: Boolean = true,
    confirm: ((SuccessfulDeviceResult) -> Boolean)? = null,
  ) {
    if (requiresApp && AdbUtil.isGradleSyncInProgress(project)) {
      NotificationHelper.error("Gradle sync is in progress", project)
      return
    }

    val objectGraph = project.getService(ObjectGraph::class.java)
    when (val result = objectGraph.deviceResultFetcher.fetch(requiresApp = requiresApp)) {
      is SuccessfulDeviceResult -> {
        if (confirm != null && !confirm(result)) return
        result.devices.forEach { device ->
          submitCommand(project, objectGraph, result, device, runnable)
        }
      }

      is DeviceResult.Cancelled -> Unit
      is DeviceResult.DeviceNotFound,
      null -> NotificationHelper.error("No device found", project)
    }
  }

  private fun confirmUninstall(project: Project, result: SuccessfulDeviceResult): Boolean =
    confirmDestructiveAction(
      project = project,
      prefKey = SKIP_UNINSTALL_CONFIRM_KEY,
      title = "Confirm Uninstall",
      message = "Uninstall ${result.packageName} from:\n${formatDeviceList(result.devices)}",
      yesText = "Uninstall",
    )

  private fun confirmClearData(project: Project, result: SuccessfulDeviceResult): Boolean =
    confirmDestructiveAction(
      project = project,
      prefKey = SKIP_CLEAR_DATA_CONFIRM_KEY,
      title = "Confirm Clear Data",
      message = "Clear app data for ${result.packageName} on:\n${formatDeviceList(result.devices)}",
      yesText = "Clear data",
    )

  private fun confirmDestructiveAction(
    project: Project,
    prefKey: String,
    title: String,
    message: String,
    yesText: String,
  ): Boolean {
    val properties = PropertiesComponent.getInstance()
    if (properties.getBoolean(prefKey, false)) return true

    val doNotAsk =
      object : DoNotAskOption.Adapter() {
        override fun rememberChoice(isSelected: Boolean, exitCode: Int) {
          if (isSelected && exitCode == DialogWrapper.OK_EXIT_CODE) {
            properties.setValue(prefKey, true)
          }
        }

        override fun getDoNotShowMessage(): String = "Don't ask again"
      }

    return MessageDialogBuilder.yesNo(title, message)
      .yesText(yesText)
      .noText("Cancel")
      .doNotAsk(doNotAsk)
      .ask(project)
  }

  private fun confirmDisableWifi(project: Project, devices: List<IDevice>): Boolean {
    val wirelessDevices = devices.filter { isWirelessDevice(it) }
    if (wirelessDevices.isEmpty()) return true

    val message =
      if (wirelessDevices.size == 1) {
        val device = wirelessDevices.first()
        "${device.name} (${device.serialNumber}) is connected over Wi-Fi. " +
          "Turning Wi-Fi off disconnects it, and you must turn it on again on the device."
      } else {
        "The following devices are connected over Wi-Fi:\n${formatDeviceList(wirelessDevices)}\n\n" +
          "Turning Wi-Fi off disconnects them, and you must turn it on again on each device."
      }

    return MessageDialogBuilder.yesNo("Disable Wi-Fi", message)
      .yesText("Disable Wi-Fi")
      .noText("Cancel")
      .ask(project)
  }

  private fun isWirelessDevice(device: IDevice): Boolean =
    device.serialNumber.contains(':') || device.serialNumber.contains("._adb-tls-connect")

  private fun formatDeviceList(devices: List<IDevice>): String =
    devices.joinToString("\n") { "- ${it.name} (${it.serialNumber})" }

  private fun submitCommand(
    project: Project,
    objectGraph: ObjectGraph,
    result: SuccessfulDeviceResult,
    device: IDevice,
    runnable: Command,
  ) {
    EXECUTOR.submit {
      try {
        runnable.run(
          CommandContext(
            project = project,
            device = device,
            facet = result.facet,
            packageName = result.packageName,
            coroutineScope = objectGraph.projectScope,
          )
        )
      } catch (e: ProcessCanceledException) {
        throw e
      } catch (t: Throwable) {
        if (t is ControlFlowException) throw t
        NotificationHelper.error(NotificationHelper.escape(AdbUtil.describeError(t)), project)
      }
    }
  }
}

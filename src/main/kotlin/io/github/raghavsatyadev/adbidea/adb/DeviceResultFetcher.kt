package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.android.tools.idea.model.AndroidModel
import com.android.tools.idea.projectsystem.gradle.getHolderModule
import com.android.tools.idea.util.androidFacet
import com.intellij.facet.ProjectFacetManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.impl.ModuleImpl
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import io.github.raghavsatyadev.adbidea.adb.CrossPlatformAppResolver.Resolution
import io.github.raghavsatyadev.adbidea.adb.DeviceResult.DeviceNotFound
import io.github.raghavsatyadev.adbidea.adb.DeviceResult.SuccessfulDeviceResult
import io.github.raghavsatyadev.adbidea.compatibility.BackwardCompatibleGetter
import io.github.raghavsatyadev.adbidea.ui.DeviceChooserDialog
import io.github.raghavsatyadev.adbidea.ui.ModuleChooserDialogHelper
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper
import org.jetbrains.android.facet.AndroidFacet
import org.joor.Reflect

class DeviceResultFetcher(
  private val project: Project,
  private val useSameDevicesHelper: UseSameDevicesHelper,
  private val bridge: Bridge,
) {

  fun fetch(requiresApp: Boolean = true): DeviceResult? {
    val (facet, packageName) =
      if (requiresApp) {
        resolveTarget() ?: return DeviceResult.Cancelled
      } else {
        null to ""
      }

    val adbStep =
      runOffEdt("Connecting to ADB...") {
        if (!bridge.hasBridge()) {
          return@runOffEdt AdbStep.NoBridge
        }
        if (!bridge.isReady() || !bridge.hasInitialDeviceList()) {
          return@runOffEdt AdbStep.NotReady
        }
        val rememberedDevices = useSameDevicesHelper.getRememberedDevices()
        if (rememberedDevices.isNotEmpty() && rememberedDevices.all { it.isOnline }) {
          rememberedDevices.forEach { it.name }
          return@runOffEdt AdbStep.Ready(SuccessfulDeviceResult(rememberedDevices, facet, packageName))
        }
        val allDevices = bridge.connectedDevices()
        val onlineDevices = allDevices.filter { it.isOnline }
        when {
          onlineDevices.size == 1 && rememberedDevices.isEmpty() -> {
            onlineDevices.forEach { it.name }
            AdbStep.Ready(SuccessfulDeviceResult(onlineDevices, facet, packageName))
          }
          onlineDevices.isNotEmpty() -> AdbStep.ChooseDevice(bridge.debugBridge())
          allDevices.isNotEmpty() -> {
            val details =
              allDevices.joinToString("<br/>") { device ->
                val name = NotificationHelper.escape(device.name)
                when (device.state) {
                  IDevice.DeviceState.UNAUTHORIZED ->
                    "$name is unauthorized. Unlock it and accept the USB debugging prompt."
                  IDevice.DeviceState.OFFLINE -> "$name is offline. Reconnect it."
                  else ->
                    "$name is not ready (${NotificationHelper.escape(device.state?.name?.lowercase() ?: "unknown")})."
                }
              }
            AdbStep.UnreadyDevices(details)
          }
          else -> AdbStep.NoDevices
        }
      }

    return when (adbStep) {
      is AdbStep.Ready -> adbStep.result
      is AdbStep.ChooseDevice -> showOnEdt { showDeviceChooserDialog(facet, packageName, adbStep.debugBridge) }
      is AdbStep.NoBridge -> {
        NotificationHelper.error(
          "adb was not found. Set the Android SDK in Settings &gt; Languages &amp; Frameworks &gt; Android SDK.",
          project,
        )
        DeviceResult.Cancelled
      }
      is AdbStep.NotReady -> {
        NotificationHelper.error("adb is still starting. Try again in a moment.", project)
        DeviceResult.Cancelled
      }
      is AdbStep.UnreadyDevices -> {
        NotificationHelper.error(adbStep.details, project)
        DeviceResult.Cancelled
      }
      is AdbStep.NoDevices -> DeviceNotFound
    }
  }

  /**
   * Picks the app to act on: an Android app module when the project has one, otherwise the
   * `android/app` folder of a Flutter or React Native project. Returns null (after telling the user
   * why, unless they cancelled) when there is nothing to act on.
   */
  private fun resolveTarget(): Pair<AndroidFacet?, String>? {
    val step =
      runOffEdt("Resolving Android application...") {
        val appFacets =
          ReadAction.compute<List<AndroidFacet>, RuntimeException> {
            val facets = ProjectFacetManager.getInstance(project).getFacets(AndroidFacet.ID)
            appFacets(facets)
          }
        when {
          appFacets.size == 1 -> {
            val singleFacet = appFacets.first()
            val pkg =
              ReadAction.compute<String?, RuntimeException> {
                AndroidModel.get(singleFacet)?.applicationId
              }
            TargetStep.SingleFacet(singleFacet, pkg)
          }
          appFacets.size > 1 -> TargetStep.MultipleFacets(appFacets)
          else -> TargetStep.CrossPlatform(CrossPlatformAppResolver.resolve(project))
        }
      }

    return when (step) {
      is TargetStep.SingleFacet -> validateFacetPackage(step.facet, step.packageName)
      is TargetStep.MultipleFacets -> {
        val facet = showOnEdt { chooseFacet(step.facets) } ?: return null
        val packageName =
          runOffEdt("Resolving Android application...") {
            ReadAction.compute<String?, RuntimeException> { AndroidModel.get(facet)?.applicationId }
          }
        validateFacetPackage(facet, packageName)
      }
      is TargetStep.CrossPlatform ->
        when (val resolution = step.resolution) {
          is Resolution.Found -> null to resolution.packageName
          is Resolution.UnreadableApplicationId -> {
            NotificationHelper.error("Could not read applicationId from android/app", project)
            null
          }
          is Resolution.NotFound -> {
            NotificationHelper.error(
              "No Android app found. Open an Android app project, or a Flutter / React Native project " +
                "with an <b>android/app</b> folder.",
              project,
            )
            null
          }
        }
    }
  }

  private fun validateFacetPackage(
    facet: AndroidFacet,
    packageName: String?,
  ): Pair<AndroidFacet?, String>? {
    if (packageName == null || packageName == AndroidModel.UNINITIALIZED_APPLICATION_ID) {
      val message =
        if (packageName == AndroidModel.UNINITIALIZED_APPLICATION_ID) {
          "Sync the project with Gradle first."
        } else {
          "No Android package found"
        }
      NotificationHelper.error(message, project)
      return null
    }
    return facet to packageName
  }

  private fun appFacets(facets: List<AndroidFacet>): List<AndroidFacet> =
    facets
      .map { HolderModuleGetter(it).get() }
      .mapNotNull { it.androidFacet }
      .filter { it.configuration.isAppProject }
      .distinct()

  private fun chooseFacet(appFacets: List<AndroidFacet>): AndroidFacet? =
    if (appFacets.size > 1) ModuleChooserDialogHelper.showDialogForFacets(project, appFacets)
    else appFacets.first()

  // Can be removed after 242.23339
  class HolderModuleGetter(private val facet: AndroidFacet) : BackwardCompatibleGetter<Module>() {
    override fun getCurrentImplementation(): Module {
      return facet.module.getHolderModule()
    }

    override fun getPreviousImplementation(): Module {
      return Reflect.onClass("com.android.tools.idea.projectsystem.ModuleSystemUtil")
        .call("getHolderModule", facet.module)
        .get<ModuleImpl>()
    }
  }

  private fun showDeviceChooserDialog(
    facet: AndroidFacet?,
    packageName: String,
    debugBridge: AndroidDebugBridge?,
  ): DeviceResult {
    val chooser = DeviceChooserDialog(project, facet, debugBridge)
    chooser.show()

    if (chooser.exitCode != DialogWrapper.OK_EXIT_CODE) {
      return DeviceResult.Cancelled
    }

    val selectedDevices = chooser.selectedDevices

    if (selectedDevices.isEmpty()) {
      return DeviceResult.Cancelled
    }

    if (chooser.useSameDevices()) {
      useSameDevicesHelper.rememberDevices()
    } else {
      useSameDevicesHelper.forgetDevices()
    }

    return SuccessfulDeviceResult(selectedDevices.asList(), facet, packageName)
  }

  private fun <T> runOffEdt(title: String, task: () -> T): T {
    val app = ApplicationManager.getApplication()
    if (app == null || !app.isDispatchThread) {
      return task()
    }
    return ProgressManager.getInstance()
      .runProcessWithProgressSynchronously<T, RuntimeException>(
        { task() },
        title,
        true,
        project,
      )
  }

  private fun <T> showOnEdt(action: () -> T): T {
    val app = ApplicationManager.getApplication()
    if (app == null || app.isDispatchThread) {
      return action()
    }
    var result: T? = null
    app.invokeAndWait { result = action() }
    @Suppress("UNCHECKED_CAST")
    return result as T
  }

  private sealed interface TargetStep {
    data class SingleFacet(val facet: AndroidFacet, val packageName: String?) : TargetStep

    data class MultipleFacets(val facets: List<AndroidFacet>) : TargetStep

    data class CrossPlatform(val resolution: Resolution) : TargetStep
  }

  private sealed interface AdbStep {
    data class Ready(val result: SuccessfulDeviceResult) : AdbStep

    data class ChooseDevice(val debugBridge: AndroidDebugBridge?) : AdbStep

    data class UnreadyDevices(val details: String) : AdbStep

    data object NoBridge : AdbStep

    data object NotReady : AdbStep

    data object NoDevices : AdbStep
  }
}

sealed class DeviceResult {
  data class SuccessfulDeviceResult(
    val devices: List<IDevice>,
    val facet: AndroidFacet?,
    val packageName: String,
  ) : DeviceResult()

  data object Cancelled : DeviceResult()

  data object DeviceNotFound : DeviceResult()
}

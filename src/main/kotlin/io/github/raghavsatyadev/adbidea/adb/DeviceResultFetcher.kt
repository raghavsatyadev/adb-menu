package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.IDevice
import com.android.tools.idea.model.AndroidModel
import com.android.tools.idea.projectsystem.gradle.getHolderModule
import com.android.tools.idea.util.androidFacet
import com.intellij.facet.ProjectFacetManager
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.impl.ModuleImpl
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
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

    if (!bridge.hasBridge()) {
      NotificationHelper.error(
        "adb was not found. Set the Android SDK in Settings &gt; Languages &amp; Frameworks &gt; Android SDK.",
        project,
      )
      return DeviceResult.Cancelled
    }

    if (!bridge.isReady() || !bridge.hasInitialDeviceList()) {
      NotificationHelper.error("adb is still starting. Try again in a moment.", project)
      return DeviceResult.Cancelled
    }

    val rememberedDevices = useSameDevicesHelper.getRememberedDevices()
    if (rememberedDevices.isNotEmpty() && rememberedDevices.all { it.isOnline }) {
      return SuccessfulDeviceResult(rememberedDevices, facet, packageName)
    }

    val allDevices = bridge.connectedDevices()
    val onlineDevices = allDevices.filter { it.isOnline }
    return when {
      onlineDevices.size == 1 && rememberedDevices.isEmpty() ->
        SuccessfulDeviceResult(onlineDevices, facet, packageName)
      onlineDevices.isNotEmpty() -> showDeviceChooserDialog(facet, packageName)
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
        NotificationHelper.error(details, project)
        DeviceResult.Cancelled
      }
      else -> DeviceNotFound
    }
  }

  /**
   * Picks the app to act on: an Android app module when the project has one, otherwise the
   * `android/app` folder of a Flutter or React Native project. Returns null (after telling the user
   * why, unless they cancelled) when there is nothing to act on.
   */
  private fun resolveTarget(): Pair<AndroidFacet?, String>? {
    val facets = ProjectFacetManager.getInstance(project).getFacets(AndroidFacet.ID)
    val appFacets = appFacets(facets)
    if (appFacets.isNotEmpty()) {
      val facet = chooseFacet(appFacets) ?: return null
      val packageName = AndroidModel.get(facet)?.applicationId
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

    CrossPlatformAppResolver.resolvePackageName(project)?.let {
      return null to it
    }

    if (CrossPlatformAppResolver.hasUnreadableApplicationId(project)) {
      NotificationHelper.error("Could not read applicationId from android/app", project)
      return null
    }

    NotificationHelper.error(
      "No Android app found. Open an Android app project, or a Flutter / React Native project " +
        "with an <b>android/app</b> folder.",
      project,
    )
    return null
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

  private fun showDeviceChooserDialog(facet: AndroidFacet?, packageName: String): DeviceResult {
    val chooser = DeviceChooserDialog(project, facet)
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
    }

    return SuccessfulDeviceResult(selectedDevices.asList(), facet, packageName)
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

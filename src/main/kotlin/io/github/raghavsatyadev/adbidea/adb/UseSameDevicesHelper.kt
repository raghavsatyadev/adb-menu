package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.IDevice
import io.github.raghavsatyadev.adbidea.preference.ProjectPreferences
import java.util.concurrent.CopyOnWriteArrayList

class UseSameDevicesHelper(
    private val projectPreferences: ProjectPreferences,
    private val bridge: Bridge,
) {

    @Volatile
    var previouslyConnectedDevices: List<IDevice>? = null

    private val changeListeners = CopyOnWriteArrayList<() -> Unit>()

    fun addChangeListener(listener: () -> Unit): () -> Unit {
        changeListeners.add(listener)
        return { changeListeners.remove(listener) }
    }

    fun getRememberedDevices(): List<IDevice> {
        val selectedDeviceSerials = projectPreferences.getSelectedDeviceSerials()
        val currentlyConnectedDevices = bridge.connectedDevices()
        val previousSerials = previouslyConnectedDevices?.map { it.serialNumber }?.toSet() ?: return emptyList()
        val currentSerials = currentlyConnectedDevices.map { it.serialNumber }.toSet()

        if (currentSerials == previousSerials) {
            val rememberedDevices =
                currentlyConnectedDevices.filter { selectedDeviceSerials.contains(it.serialNumber) }
            if (rememberedDevices.size == selectedDeviceSerials.size) {
                return rememberedDevices
            }
        }

        return emptyList()
    }

    fun rememberDevices() {
        previouslyConnectedDevices = bridge.connectedDevices()
        notifyListeners()
    }

    fun forgetDevices() {
        previouslyConnectedDevices = null
        notifyListeners()
    }

    private fun notifyListeners() {
        changeListeners.forEach { it() }
    }
}

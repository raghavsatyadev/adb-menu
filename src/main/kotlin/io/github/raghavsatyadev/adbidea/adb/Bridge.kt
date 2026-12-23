package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.intellij.openapi.project.Project
import org.jetbrains.android.sdk.AndroidSdkUtils

interface Bridge {
    fun isReady(): Boolean

    fun connectedDevices(): List<IDevice>

    fun hasBridge(): Boolean = true

    fun hasInitialDeviceList(): Boolean = true
}

class BridgeImpl(private val project: Project) : Bridge {

    private val androidBridge: AndroidDebugBridge?
        get() = AndroidSdkUtils.getDebugBridge(project)

    override fun hasBridge(): Boolean = androidBridge != null

    override fun isReady() = androidBridge?.isConnected ?: false

    override fun hasInitialDeviceList(): Boolean = androidBridge?.hasInitialDeviceList() ?: false

    override fun connectedDevices(): List<IDevice> {
        return androidBridge?.devices?.asList() ?: emptyList()
    }
}

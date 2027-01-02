package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import org.jetbrains.android.sdk.AndroidSdkUtils

interface Bridge {
    fun isReady(): Boolean

    fun connectedDevices(): List<IDevice>

    fun hasBridge(): Boolean = true

    fun hasInitialDeviceList(): Boolean = true

    fun debugBridge(): AndroidDebugBridge? = null
}

class BridgeImpl(private val project: Project) : Bridge {

    @Volatile private var cachedBridge: AndroidDebugBridge? = null

    private fun resolveBridge(): AndroidDebugBridge? {
        cachedBridge?.takeIf { it.isConnected }?.let { return it }
        val app = ApplicationManager.getApplication()
        val resolved =
            if (app != null && app.isDispatchThread) {
                ProgressManager.getInstance()
                    .runProcessWithProgressSynchronously<AndroidDebugBridge?, RuntimeException>(
                        { AndroidSdkUtils.getDebugBridge(project) },
                        "Connecting to ADB...",
                        true,
                        project,
                    )
            } else {
                AndroidSdkUtils.getDebugBridge(project)
            }
        cachedBridge = resolved
        return resolved
    }

    override fun debugBridge(): AndroidDebugBridge? = resolveBridge()

    override fun hasBridge(): Boolean = resolveBridge() != null

    override fun isReady(): Boolean = resolveBridge()?.isConnected ?: false

    override fun hasInitialDeviceList(): Boolean =
        resolveBridge()?.hasInitialDeviceList() ?: false

    override fun connectedDevices(): List<IDevice> =
        resolveBridge()?.devices?.asList() ?: emptyList()
}

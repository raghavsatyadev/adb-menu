package io.github.raghavsatyadev.adbidea.ui

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.util.Disposer
import io.github.raghavsatyadev.adbidea.ObjectGraph
import io.github.raghavsatyadev.adbidea.preference.ProjectPreferences
import org.jetbrains.android.facet.AndroidFacet
import org.jetbrains.android.util.AndroidBundle
import org.joor.Reflect
import com.intellij.ui.components.JBCheckBox
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Programmatic UI for the device chooser dialog. Replaces the previous UI Designer-based
 * approach to avoid initialization order issues across IDE versions.
 */
class DeviceChooserDialog(
    private val myProject: Project,
    facet: AndroidFacet?,
    initialBridge: AndroidDebugBridge? = null,
) : DialogWrapper(myProject, true) {

    private val projectPreferences: ProjectPreferences =
        myProject.getService(ObjectGraph::class.java).projectPreferences

    private val rootPanel = JPanel(BorderLayout())
    private val deviceChooserWrapper = JPanel(BorderLayout())
    private val useSameDeviceCheckBox = JBCheckBox("Use same device(s) for future commands").apply {
        border = JBUI.Borders.emptyTop(8)
    }

    private val myDeviceChooser: MyDeviceChooser

    val selectedDevices: Array<IDevice>
        get() = myDeviceChooser.selectedDevices

    init {
        title = AndroidBundle.message("choose.device.dialog.title")
        okAction.isEnabled = false

        myDeviceChooser = MyDeviceChooser(true, okAction, myProject, facet, null, initialBridge)
        Disposer.register(myDisposable, myDeviceChooser)
        myDeviceChooser.addListener(object : DeviceChooserListener {
            override fun selectedDevicesChanged() {
                updateOkButton()
            }
        })

        // Build static UI
        rootPanel.add(deviceChooserWrapper, BorderLayout.CENTER)
        rootPanel.add(useSameDeviceCheckBox, BorderLayout.SOUTH)

        // Initialize DialogWrapper and dynamic content
        init()
        deviceChooserWrapper.add(myDeviceChooser.panel, BorderLayout.CENTER)
        myDeviceChooser.init(projectPreferences.getSelectedDeviceSerials())
        updateOkButton()
    }

    private fun persistSelectedSerialsToPreferences() {
        projectPreferences.saveSelectedDeviceSerials(
            myDeviceChooser.selectedDevices.map { it.serialNumber }.toList()
        )
    }

    private fun updateOkButton() {
        val devices = selectedDevices
        okAction.isEnabled = devices.isNotEmpty() && devices.all { it.isOnline }
    }

    override fun getPreferredFocusedComponent(): JComponent? {
        return try {
            myDeviceChooser.preferredFocusComponent
        } catch (e: NoSuchMethodError) { // preview versions fallback
            Reflect.on(myDeviceChooser).call("getDeviceTable").get<JComponent>()
        }
    }

    override fun doOKAction() {
        myDeviceChooser.finish()
        persistSelectedSerialsToPreferences()
        super.doOKAction()
    }

    override fun getDimensionServiceKey() = javaClass.canonicalName

    override fun createCenterPanel(): JComponent = rootPanel

    fun useSameDevices() = useSameDeviceCheckBox.isSelected
}
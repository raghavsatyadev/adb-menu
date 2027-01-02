/*
 * Copyright 2000-2010 JetBrains s.r.o.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.raghavsatyadev.adbidea.ui

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.android.ddmlib.IDevice.HardwareFeature
import com.android.sdklib.AndroidVersion
import com.android.sdklib.IAndroidTarget
import com.android.sdklib.devices.Abi
import com.android.tools.idea.model.AndroidModel
import com.android.tools.idea.model.StudioAndroidModuleInfo
import com.android.tools.idea.run.AndroidDevice
import com.android.tools.idea.run.FakeAndroidDevice
import com.android.tools.idea.run.LaunchCompatibility
import com.android.tools.idea.run.LaunchCompatibility.State
import com.google.common.util.concurrent.ListenableFuture
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Condition
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.ColoredTableCellRenderer
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.table.JBTable
import com.intellij.util.Alarm
import com.intellij.util.containers.ContainerUtil
import gnu.trove.TIntArrayList
import io.github.raghavsatyadev.adbidea.compatibility.BackwardCompatibleGetter
import org.jetbrains.android.facet.AndroidFacet
import org.jetbrains.android.sdk.AndroidSdkUtils
import org.jetbrains.android.sdk.getInstance
import org.joor.Reflect
import java.awt.Dimension
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.util.*
import java.util.concurrent.ExecutionException
import java.util.concurrent.atomic.AtomicReference
import javax.swing.Action
import javax.swing.JComponent
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.table.AbstractTableModel

/**
 * @author Eugene.Kudelevsky
 *
 * https://android.googlesource.com/platform/tools/adt/idea/+/refs/heads/mirror-goog-studio-master-dev/android/src/com/android/tools/idea/run/DeviceChooser.java
 */
class MyDeviceChooser(
  multipleSelection: Boolean,
  okAction: Action,
  private val myProject: Project,
  /** Null for projects without an Android facet (Flutter, React Native): compatibility is unknown. */
  private val myFacet: AndroidFacet?,
  private val myFilter: Condition<IDevice>?,
  initialBridge: AndroidDebugBridge? = null,
) : Disposable {
  private val myListeners = ContainerUtil.createLockFreeCopyOnWriteList<DeviceChooserListener>()
  private val myRefreshingAlarm: Alarm
  @Volatile private var myBridge: AndroidDebugBridge? = initialBridge
  private data class FacetRunInfo(
    val minSdkVersion: ListenableFuture<AndroidVersion>?,
    val projectTarget: IAndroidTarget?,
    val supportedAbis: Set<Abi>,
  )

  private val myFacetRunInfo: FacetRunInfo by lazy {
    val facet = myFacet ?: return@lazy FacetRunInfo(null, null, emptySet())
    ReadAction.compute<FacetRunInfo, RuntimeException> {
      if (myProject.isDisposed || facet.isDisposed) {
        FacetRunInfo(null, null, emptySet())
      } else {
        FacetRunInfo(
          minSdkVersion = StudioAndroidModuleInfo.getInstance(facet).runtimeMinSdkVersion,
          projectTarget = getInstance(facet.module)?.target,
          supportedAbis = AndroidModel.get(facet)?.supportedAbis ?: emptySet(),
        )
      }
    }
  }

  @Volatile private var myRowSnapshots: Map<String, DeviceRowSnapshot> = emptyMap()

  @Volatile private var myProcessSelectionFlag = true

  /** The current list of devices that is displayed in the table. */
  @Volatile private var myDisplayedDevices = EMPTY_DEVICE_ARRAY

  /**
   * The current list of devices obtained from the debug bridge. This is updated in a background
   * thread. If it is different than [.myDisplayedDevices], then a [.refreshTable] invocation in the
   * EDT thread will update the displayed list to match the detected list.
   */
  private val myDetectedDevicesRef = AtomicReference(EMPTY_DEVICE_ARRAY)
  private val myPanel: JComponent
  private val myDeviceTable = JBTable()
  private var myFinishedDevices: Array<IDevice>? = null
  private var hasPopulatedOnce = false
  private var hadUserInteraction = false
  private var previouslySelectedSerials: Array<String>? = null

  private fun setColumnWidth(deviceTable: JBTable, columnIndex: Int, sampleText: String) {
    val width = getWidth(deviceTable, sampleText)
    deviceTable.columnModel.getColumn(columnIndex).preferredWidth = width
  }

  private fun getWidth(deviceTable: JBTable, sampleText: String): Int {
    val metrics = deviceTable.getFontMetrics(deviceTable.font)
    return metrics.stringWidth(sampleText)
  }

  fun init(selectedSerials: Array<String>?) {
    previouslySelectedSerials = selectedSerials
    scheduleUpdate(0)
  }

  fun init(selectedSerials: List<String>) {
    init(selectedSerials.toTypedArray())
  }

  private val myUpdateRequest = Runnable {
    updateTable()
    addUpdatingRequest()
  }

  private fun addUpdatingRequest() = scheduleUpdate(REFRESH_INTERVAL_MS)

  private fun scheduleUpdate(delayMs: Int) {
    if (myRefreshingAlarm.isDisposed) {
      return
    }
    myRefreshingAlarm.cancelAllRequests()
    myRefreshingAlarm.addRequest(myUpdateRequest, delayMs)
  }

  private fun resetSelection(selectedSerials: Array<String>) {
    val model = myDeviceTable.model as MyDeviceTableModel
    val selectedSerialsSet = mutableSetOf<String>()
    Collections.addAll(selectedSerialsSet, *selectedSerials)
    val myDevices = model.myDevices
    val selectionModel = myDeviceTable.selectionModel
    var cleared = false
    var i = 0
    val n = myDevices.size
    while (i < n) {
      val serialNumber = myDevices[i].serialNumber
      if (selectedSerialsSet.contains(serialNumber)) {
        if (!cleared) {
          selectionModel.clearSelection()
          cleared = true
        }
        selectionModel.addSelectionInterval(i, i)
      }
      i++
    }
  }

  fun updateTable() {
    if (myProject.isDisposed) return
    val bridge =
      myBridge?.takeIf { it.isConnected }
        ?: AndroidSdkUtils.getDebugBridge(myProject)?.also { myBridge = it }
    val devices = bridge?.let { getFilteredDevices(it) } ?: EMPTY_DEVICE_ARRAY
    if (devices.size > 1) {
      devices.sortByDescending(::safeGetApiLevel)
    }
    myRowSnapshots =
      devices.associate { device ->
        device.serialNumber to
          DeviceRowSnapshot(
            name = generateDeviceName(device),
            state = getDeviceState(device),
            compatibility = computeCompatibility(device),
          )
      }
    if (!myDisplayedDevices.contentEquals(devices)) {
      myDetectedDevicesRef.set(devices)
      ApplicationManager.getApplication()
        .invokeLater(
          {
            if (!myRefreshingAlarm.isDisposed) {
              refreshTable()
            }
          },
          ModalityState.any(),
        )
    } else if (devices.isNotEmpty()) {
      ApplicationManager.getApplication()
        .invokeLater(
          {
            if (!myRefreshingAlarm.isDisposed) {
              myDeviceTable.repaint()
              fireSelectedDevicesChanged()
            }
          },
          ModalityState.any(),
        )
    }
  }

  private fun refreshTable() {
    val devices = myDetectedDevicesRef.get()
    val previouslySelected = selectedDevices.map { it.serialNumber }.toSet()
    myDisplayedDevices = devices
    val selectedRows = TIntArrayList()
    for (i in devices.indices) {
      if (devices[i].serialNumber in previouslySelected) {
        selectedRows.add(i)
      }
    }
    myProcessSelectionFlag = false
    myDeviceTable.model = MyDeviceTableModel(devices)
    if (!hasPopulatedOnce && devices.isNotEmpty()) {
      hasPopulatedOnce = true
      if (!hadUserInteraction && previouslySelectedSerials != null) {
        resetSelection(previouslySelectedSerials!!)
      }
      if (myDeviceTable.selectedRowCount == 0) {
        myDeviceTable.selectionModel.setSelectionInterval(0, 0)
      }
    } else {
      for (selectedRow in selectedRows.toNativeArray()) {
        if (selectedRow < devices.size) {
          myDeviceTable.selectionModel.addSelectionInterval(selectedRow, selectedRow)
        }
      }
    }
    fireSelectedDevicesChanged()
    myProcessSelectionFlag = true
  }

  private fun safeGetApiLevel(device: IDevice): Int =
    try {
      val s = device.getProperty(IDevice.PROP_BUILD_API_LEVEL)
      if (StringUtil.isNotEmpty(s)) s.toInt() else 0
    } catch (e: Exception) {
      if (e is ControlFlowException) throw e
      0
    }

  fun hasDevices(): Boolean = myDetectedDevicesRef.get().isNotEmpty()

  val preferredFocusComponent: JComponent
    get() = myDeviceTable

  val panel: JComponent
    get() = myPanel

  val selectedDevices: Array<IDevice>
    get() {
      myFinishedDevices?.let { return it }
      val model = myDeviceTable.model as? MyDeviceTableModel ?: return EMPTY_DEVICE_ARRAY
      val result = mutableListOf<IDevice>()
      for (row in myDeviceTable.selectedRows) {
        if (row >= 0) {
          val modelRow = myDeviceTable.convertRowIndexToModel(row)
          if (modelRow in model.myDevices.indices) {
            result.add(model.myDevices[modelRow])
          }
        }
      }
      return result.toTypedArray()
    }

  private fun getFilteredDevices(bridge: AndroidDebugBridge): Array<IDevice> {
    val filteredDevices: MutableList<IDevice> = ArrayList()
    for (device in bridge.devices) {
      if (myFilter == null || myFilter.value(device)) {
        filteredDevices.add(device)
      }
    }
    // Do not filter launching cloud devices as they are just unselectable progress markers
    // that are replaced with the actual cloud devices as soon as they are up and the actual cloud
    // devices will be filtered above.
    return filteredDevices.toTypedArray()
  }

  fun finish() {
    myFinishedDevices = selectedDevices
  }

  override fun dispose() {}

  fun setEnabled(enabled: Boolean) {
    myDeviceTable.isEnabled = enabled
  }

  fun fireSelectedDevicesChanged() {
    myListeners.forEach { it.selectedDevicesChanged() }
  }

  fun addListener(listener: DeviceChooserListener) {
    myListeners.add(listener)
  }

  private data class DeviceRowSnapshot(
    val name: String,
    val state: String,
    val compatibility: Any?,
  )

  private fun computeCompatibility(device: IDevice): Any? {
    val info = myFacetRunInfo
    val minSdk = info.minSdkVersion ?: return null
    val target = info.projectTarget ?: return null
    val connectedDevice: AndroidDevice = androidDevice(device).get()
    return try {
      if (minSdk.isDone)
        connectedDevice.canRun(
          minSdk.get(),
          target,
          { EnumSet.noneOf(HardwareFeature::class.java) },
          info.supportedAbis,
        )
      else false
    } catch (_: InterruptedException) {
      false
    } catch (_: ExecutionException) {
      false
    }
  }

  /** Remove after 241.18034 */
  private fun androidDevice(device: IDevice) =
    object : BackwardCompatibleGetter<AndroidDevice>() {
      override fun getCurrentImplementation(): AndroidDevice = FakeAndroidDevice(device)

      override fun getPreviousImplementation(): AndroidDevice =
        Reflect.onClass("com.android.tools.idea.run.ConnectedAndroidDevice").create(device).get()
    }

  private fun generateDeviceName(device: IDevice): String =
    device.name
      .replace(device.serialNumber, "")
      .replace("[-_]".toRegex(), " ")
      .replace("[\\[\\]]".toRegex(), "")

  private inner class MyDeviceTableModel(val myDevices: Array<IDevice>) : AbstractTableModel() {
    override fun getColumnName(column: Int): String = COLUMN_TITLES[column]

    override fun getRowCount(): Int = myDevices.size

    override fun getColumnCount(): Int = COLUMN_TITLES.size

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any? {
      if (rowIndex >= myDevices.size) {
        return null
      }
      val device = myDevices[rowIndex]
      val snapshot = myRowSnapshots[device.serialNumber]
      return when (columnIndex) {
        DEVICE_NAME_COLUMN_INDEX -> snapshot?.name ?: device.serialNumber
        SERIAL_COLUMN_INDEX -> device.serialNumber
        DEVICE_STATE_COLUMN_INDEX -> snapshot?.state ?: getDeviceState(device)
        COMPATIBILITY_COLUMN_INDEX -> snapshot?.compatibility
        else -> null
      }
    }

    override fun getColumnClass(columnIndex: Int): Class<*> {
      return when (columnIndex) {
        COMPATIBILITY_COLUMN_INDEX -> LaunchCompatibility::class.java
        DEVICE_NAME_COLUMN_INDEX -> IDevice::class.java
        else -> String::class.java
      }
    }
  }

  private class LaunchCompatibilityRenderer : ColoredTableCellRenderer() {
    override fun customizeCellRenderer(
      table: JTable,
      value: Any?,
      selected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ) {
      try {
        if (value !is LaunchCompatibility) {
          return
        }
        val compatible = value.state
        if (compatible == State.OK) {
          append("Yes")
        } else {
          if (compatible == State.ERROR) {
            append("No", SimpleTextAttributes.ERROR_ATTRIBUTES)
          } else {
            append("Maybe")
          }
          val reason = value.reason
          if (reason != null) {
            append(", ")
            append(reason)
          }
        }
      } catch (e: Error) {
        // Expected on Intellij 2021.2.
        // Should be removed once the android plugin is upgraded to 7.0
      }
    }
  }

  companion object {
    private val COLUMN_TITLES = arrayOf("Device", "Serial Number", "State", "Compatible")
    private const val DEVICE_NAME_COLUMN_INDEX = 0
    private const val SERIAL_COLUMN_INDEX = 1
    private const val DEVICE_STATE_COLUMN_INDEX = 2
    private const val COMPATIBILITY_COLUMN_INDEX = 3
    private const val REFRESH_INTERVAL_MS = 500
    val EMPTY_DEVICE_ARRAY = arrayOf<IDevice>()

    private fun getDeviceState(device: IDevice): String {
      val state = device.state
      return if (state != null) StringUtil.capitalize(state.name.lowercase(Locale.getDefault()))
      else ""
    }
  }

  init {
    myPanel = ScrollPaneFactory.createScrollPane(myDeviceTable)
    myPanel.preferredSize = Dimension(450, 220)
    myDeviceTable.model = MyDeviceTableModel(EMPTY_DEVICE_ARRAY)
    myDeviceTable.setSelectionMode(
      if (multipleSelection) ListSelectionModel.MULTIPLE_INTERVAL_SELECTION
      else ListSelectionModel.SINGLE_SELECTION
    )
    myDeviceTable.selectionModel.addListSelectionListener {
      if (myProcessSelectionFlag) {
        hadUserInteraction = true
        fireSelectedDevicesChanged()
      }
    }
    object : DoubleClickListener() {
        override fun onDoubleClick(e: MouseEvent): Boolean {
          if (myDeviceTable.isEnabled && okAction.isEnabled) {
            okAction.actionPerformed(null)
            return true
          }
          return false
        }
      }
      .installOn(myDeviceTable)
    myDeviceTable.setDefaultRenderer(LaunchCompatibility::class.java, LaunchCompatibilityRenderer())
    myDeviceTable.addKeyListener(
      object : KeyAdapter() {
        override fun keyPressed(e: KeyEvent) {
          if (e.keyCode == KeyEvent.VK_ENTER && okAction.isEnabled) {
            okAction.actionPerformed(null)
          }
        }
      }
    )
    setColumnWidth(
      myDeviceTable,
      DEVICE_NAME_COLUMN_INDEX,
      "Samsung Galaxy Nexus Android 4.1 (API 17)",
    )
    setColumnWidth(myDeviceTable, SERIAL_COLUMN_INDEX, "0000-0000-00000")
    setColumnWidth(myDeviceTable, DEVICE_STATE_COLUMN_INDEX, "offline")
    setColumnWidth(myDeviceTable, COMPATIBILITY_COLUMN_INDEX, "yes")
    // Do not recreate columns on every model update - this should help maintain the column sizes
    // set above
    myDeviceTable.autoCreateColumnsFromModel = false
    // Allow sorting by columns (in lexicographic order)
    myDeviceTable.autoCreateRowSorter = true
    myRefreshingAlarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)
  }
}

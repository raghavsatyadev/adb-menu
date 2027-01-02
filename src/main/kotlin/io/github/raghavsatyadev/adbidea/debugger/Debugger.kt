package io.github.raghavsatyadev.adbidea.debugger

import com.android.ddmlib.Client
import com.android.ddmlib.IDevice
import com.android.tools.idea.execution.common.debug.AndroidDebugger
import com.android.tools.idea.execution.common.debug.AndroidDebuggerState
import com.android.tools.idea.execution.common.debug.DebugSessionStarter
import com.android.tools.idea.execution.common.processhandler.AndroidProcessHandler
import com.intellij.execution.ExecutionManager
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.project.Project
import com.intellij.util.concurrency.AppExecutorUtil
import io.github.raghavsatyadev.adbidea.adb.AdbUtil
import io.github.raghavsatyadev.adbidea.compatibility.BackwardCompatibleGetter
import io.github.raghavsatyadev.adbidea.on
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper
import io.github.raghavsatyadev.adbidea.waitUntil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.joor.Reflect.on

class Debugger(
  private val project: Project,
  private val device: IDevice,
  private val packageName: String,
  private val coroutineScope: CoroutineScope,
) {

  fun attach(): Boolean {
    var client: Client? = null
    val found = waitUntil {
      client = device.getClient(packageName)
      AndroidDebugger.EP_NAME.extensions.isNotEmpty() && client != null
    }
    val resolvedClient = device.getClient(packageName) ?: client
    if (!found || resolvedClient == null) {
      return false
    }
    for (androidDebugger in AndroidDebugger.EP_NAME.extensions) {
      if (androidDebugger.supportsProject(project)) {
        AppExecutorUtil.getAppExecutorService().execute {
          closeOldSessionAndRun(androidDebugger, device.getClient(packageName) ?: resolvedClient)
        }
        return true
      }
    }
    return false
  }

  private fun closeOldSessionAndRun(
    androidDebugger: AndroidDebugger<AndroidDebuggerState>,
    client: Client,
  ) {
    terminateRunSessions(client)

    coroutineScope.launch {
      try {
        DebugSessionStarter.attachDebuggerToClientAndShowTab(
          project,
          client,
          androidDebugger,
          androidDebugger.createState(),
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        if (e is ControlFlowException) throw e
        NotificationHelper.error(
          "Debugger could not attach to <b>${NotificationHelper.escape(packageName)}</b> on ${NotificationHelper.escape(device.name)}: ${NotificationHelper.escape(AdbUtil.describeError(e))}",
          project,
        )
      }
    }
  }

  // Disconnect any active run sessions to the same client
  private fun terminateRunSessions(selectedClient: Client) {
    TerminateRunSession(selectedClient, project).get()
  }
}

class TerminateRunSession(private val selectedClient: Client, private val project: Project) :
  BackwardCompatibleGetter<Unit>() {
  override fun getCurrentImplementation() {
    val pid = selectedClient.clientData.pid
    // find if there are any active run sessions to the same client, and terminate them if so
    for (handler in ExecutionManager.getInstance(project).getRunningProcesses()) {
      if (handler is AndroidProcessHandler) {
        val client = handler.getClient(selectedClient.device)
        if (client != null && client.clientData.pid == pid) {
          handler.detachProcess()
          handler.notifyTextAvailable(
            "Disconnecting run session: a new debug session will be established.\n",
            ProcessOutputTypes.STDOUT,
          )
          break
        }
      }
    }
  }

  override fun getPreviousImplementation() {
    val pid = pidFrom(selectedClient)
    // find if there are any active run sessions to the same client, and terminate them if so
    for (handler in RunningProcessesGetter(project).get()) {
      if (handler is AndroidProcessHandler) {
        val device = on(selectedClient).call("getDevice").get<IDevice>()
        val client = handler.getClient(device)
        if (client != null && pidFrom(client) == pid) {
          handler.detachProcess()
          handler.notifyTextAvailable(
            "Disconnecting run session: a new debug session will be established.\n",
            ProcessOutputTypes.STDOUT,
          )
          break
        }
      }
    }
  }

  private fun pidFrom(client: Client) = on(client).call("getClientData").call("getPid").get<Int>()!!
}

private class RunningProcessesGetter(val project: Project) :
  BackwardCompatibleGetter<Array<ProcessHandler>>() {
  override fun getCurrentImplementation(): Array<ProcessHandler> {
    return ExecutionManager.getInstance(project).getRunningProcesses()
  }

  override fun getPreviousImplementation(): Array<ProcessHandler> {
    return on<ExecutionManager>().call("getInstance", project).call("getRunningProcesses").get()
  }
}

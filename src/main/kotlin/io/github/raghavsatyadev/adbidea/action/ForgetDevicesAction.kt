package io.github.raghavsatyadev.adbidea.action

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.project.Project
import io.github.raghavsatyadev.adbidea.ObjectGraph
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper

class ForgetDevicesAction : AdbAction() {
  override fun actionPerformed(e: AnActionEvent, project: Project) {
    project.getService(ObjectGraph::class.java).useSameDevicesHelper.forgetDevices()
    NotificationHelper.info("Remembered devices cleared", project)
  }

  override fun update(e: AnActionEvent) {
    val project = e.getData(PlatformDataKeys.PROJECT)
    e.presentation.isEnabled =
      project != null &&
        project.getService(ObjectGraph::class.java).useSameDevicesHelper.previouslyConnectedDevices !=
          null
  }
}

package io.github.raghavsatyadev.adbidea.action

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.project.Project

abstract class AdbAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.getData(PlatformDataKeys.PROJECT) ?: return
        actionPerformed(event, project)
    }

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.getData(PlatformDataKeys.PROJECT) != null
    }

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    abstract fun actionPerformed(e: AnActionEvent, project: Project)
}

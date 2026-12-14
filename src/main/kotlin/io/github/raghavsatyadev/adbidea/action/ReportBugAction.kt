package io.github.raghavsatyadev.adbidea.action

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.Messages
import io.github.raghavsatyadev.adbidea.diagnostics.AdbMenuErrorReportSubmitter

/**
 * Manual "Report Bug / Send Feedback" action. Asks user consent before attaching redacted IDE/OS
 * info and opens a prefilled GitHub issue in the browser.
 */
class ReportBugAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val choice = Messages.showYesNoCancelDialog(
            e.project,
            "Include redacted IDE version and OS info in the prefilled GitHub issue?\nNothing is uploaded until you review and submit it in your browser.",
            "ADB Menu — Report Bug / Feedback",
            "Include Environment Info",
            "Open Blank Issue",
            "Cancel",
            Messages.getQuestionIcon()
        )
        if (choice == Messages.CANCEL) return

        val body = buildString {
            appendLine("## Summary")
            appendLine("_Describe the bug or feedback._")
            if (choice == Messages.YES) {
                appendLine()
                appendLine("## Environment")
                appendLine(AdbMenuErrorReportSubmitter.buildEnvironmentLine())
            }
        }
        AdbMenuErrorReportSubmitter.openGitHubIssue(
            title = "[Bug] ",
            labels = "bug",
            fullBody = body
        )
    }
}

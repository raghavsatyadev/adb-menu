package io.github.raghavsatyadev.adbidea.diagnostics

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.diagnostic.ErrorReportSubmitter
import com.intellij.openapi.diagnostic.IdeaLoggingEvent
import com.intellij.openapi.diagnostic.SubmittedReportInfo
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.ui.Messages
import com.intellij.util.Consumer
import java.awt.Component
import java.awt.datatransfer.StringSelection
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Local-only error reporter for ADB Menu. Nothing is collected or sent until the user clicks
 * "Report to GitHub", reviews/confirms, and submits the prefilled issue in their browser.
 */
class AdbMenuErrorReportSubmitter : ErrorReportSubmitter() {
    override fun getReportActionText(): String = "Report to GitHub (ADB Menu)"

    override fun submit(
        events: Array<out IdeaLoggingEvent>,
        additionalInfo: String?,
        parentComponent: Component,
        consumer: Consumer<in SubmittedReportInfo>
    ): Boolean {
        val event = events.firstOrNull()
        val rawTrace = event?.throwableText.orEmpty()
        val summary = redact(event?.message?.takeIf { it.isNotBlank() } ?: rawTrace.lineSequence().firstOrNull() ?: "Plugin error")
        val env = buildEnvironmentLine()
        val body = buildString {
            appendLine("## Summary")
            appendLine(redact(additionalInfo?.trim().orEmpty().ifBlank { "An error occurred in ADB Menu." }))
            appendLine()
            appendLine("## Environment")
            appendLine(env)
            if (rawTrace.isNotBlank()) {
                appendLine()
                appendLine("<details><summary>Redacted stack trace</summary>")
                appendLine()
                appendLine("```text")
                appendLine(redact(rawTrace))
                appendLine("```")
                appendLine("</details>")
            }
        }

        val confirmed = Messages.showYesNoDialog(
            null as com.intellij.openapi.project.Project?,
            "Open a prefilled GitHub issue for ADB Menu with the redacted stack trace and IDE version?\nNothing is uploaded until you submit the issue in your browser.",
            "Report ADB Menu Issue",
            "Open GitHub Issue",
            "Cancel",
            Messages.getQuestionIcon()
        )
        if (confirmed != Messages.YES) {
            consumer.consume(SubmittedReportInfo(SubmittedReportInfo.SubmissionStatus.FAILED))
            return false
        }

        openGitHubIssue(
            title = "[Crash] ${summary.take(80)}",
            labels = "bug,crash",
            fullBody = body
        )
        consumer.consume(SubmittedReportInfo(SubmittedReportInfo.SubmissionStatus.NEW_ISSUE))
        return true
    }

    companion object {
        private const val REPO = "raghavsatyadev/adb-menu"
        private const val MAX_ENCODED_BODY = 4800

        private val winUser = Regex("""[A-Za-z]:\\Users\\[^\\\s"'<>|]+""")
        private val unixUser = Regex("""/(?:Users|home)/[^/\s"'<>|]+""")
        private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
        private val lanIp = Regex("""\b(?:(?:10|127)\.\d{1,3}|192\.168|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b""")
        private val token = Regex("""(?i)\b(Bearer|Basic)\s+[A-Za-z0-9\-._~+/]+=*""")

        fun redact(text: String): String =
            text
                .replace(winUser, "~")
                .replace(unixUser, "~")
                .replace(token, "$1 <REDACTED>")
                .replace(email, "<REDACTED_EMAIL>")
                .replace(lanIp, "<REDACTED_IP>")

        fun buildEnvironmentLine(): String {
            val info = ApplicationInfo.getInstance()
            val os = "${System.getProperty("os.name", "")} ${System.getProperty("os.version", "")}"
            return "- **IDE:** ${info.fullApplicationName} (${info.build.asString()})\n- **OS:** $os"
        }

        fun openGitHubIssue(title: String, labels: String, fullBody: String) {
            var encodedBody = encode(fullBody)
            if (encodedBody.length > MAX_ENCODED_BODY) {
                CopyPasteManager.getInstance().setContents(StringSelection(fullBody))
                encodedBody = encode(
                    "## Summary\n\n> Full redacted diagnostics were copied to your clipboard (too long for a URL). Paste them here."
                )
            }
            val url =
                "https://github.com/$REPO/issues/new" +
                    "?labels=${encode(labels)}" +
                    "&title=${encode(title)}" +
                    "&body=$encodedBody"
            BrowserUtil.browse(url)
        }

        private fun encode(s: String): String =
            URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20")
    }
}

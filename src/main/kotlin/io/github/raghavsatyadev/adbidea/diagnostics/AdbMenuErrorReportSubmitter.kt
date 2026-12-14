package io.github.raghavsatyadev.adbidea.diagnostics

import com.intellij.ide.BrowserUtil
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.diagnostic.ErrorReportSubmitter
import com.intellij.openapi.diagnostic.IdeaLoggingEvent
import com.intellij.openapi.diagnostic.SubmittedReportInfo
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.ui.Messages
import com.intellij.util.Consumer
import io.github.raghavsatyadev.appkit.diagnostics.CrashReport
import io.github.raghavsatyadev.appkit.diagnostics.DiagnosticsConfig
import io.github.raghavsatyadev.appkit.diagnostics.GitHubIssueBuilder
import io.github.raghavsatyadev.appkit.diagnostics.ReportKind
import java.awt.Component
import java.awt.datatransfer.StringSelection
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Local-only error reporter for ADB Menu. Nothing is collected or sent until the user clicks
 * "Report to GitHub", reviews/confirms, and submits the prefilled issue in their browser.
 *
 * Redaction (`LogRedactor`) and the prefilled issue URL (with its length budget) come from AppKit's
 * `diagnostics-core` so every app shares the same rules.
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
        val summary = event?.message?.takeIf { it.isNotBlank() }
            ?: rawTrace.lineSequence().firstOrNull()
            ?: "Plugin error"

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

        val now = ZonedDateTime.now()
        val crash = CrashReport(
            timestampMs = now.toInstant().toEpochMilli(),
            formattedTime = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            summary = summary,
            stackTrace = rawTrace,
        )
        openIssue(
            kind = ReportKind.CRASH,
            description = additionalInfo?.trim().orEmpty().ifBlank { "An error occurred in ADB Menu." },
            crashReport = crash,
            includeEnvironment = true,
        )
        consumer.consume(SubmittedReportInfo(SubmittedReportInfo.SubmissionStatus.NEW_ISSUE))
        return true
    }

    companion object {
        private const val REPO = "raghavsatyadev/adb-menu"
        private const val PLUGIN_ID = "io.github.raghavsatyadev.adbidea"

        /**
         * Opens a prefilled GitHub issue. If the redacted report is too long for a URL, the full
         * report is copied to the clipboard and the issue body asks the user to paste it.
         */
        fun openIssue(
            kind: ReportKind,
            description: String,
            crashReport: CrashReport? = null,
            includeEnvironment: Boolean,
        ) {
            val payload = GitHubIssueBuilder.build(
                config = diagnosticsConfig(),
                kind = kind,
                title = "",
                userDescription = description,
                crashReport = crashReport,
                recentLogs = emptyList(),
                includeDeviceInfo = includeEnvironment,
                includeCrashTrace = crashReport != null,
                includeLogs = false,
            )
            if (payload.wasTruncated) {
                CopyPasteManager.getInstance().setContents(StringSelection(payload.fullMarkdown))
            }
            BrowserUtil.browse(payload.url)
        }

        private fun diagnosticsConfig(): DiagnosticsConfig {
            val pluginVersion =
                PluginManagerCore.getPlugin(PluginId.getId(PLUGIN_ID))?.version.orEmpty()
            val info = ApplicationInfo.getInstance()
            val os = "${System.getProperty("os.name", "")} ${System.getProperty("os.version", "")}"
            return DiagnosticsConfig(
                appName = "ADB Menu",
                appVersion = pluginVersion,
                githubRepo = REPO,
                platformLabel = "${info.fullApplicationName} (${info.build.asString()}) on $os",
            )
        }
    }
}

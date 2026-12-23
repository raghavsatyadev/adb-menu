package io.github.raghavsatyadev.adbidea.ui

import com.intellij.notification.NotificationGroup
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project

object NotificationHelper {
  fun info(message: String, project: Project? = null) {
    sendNotification(
      message,
      NotificationType.INFORMATION,
      NotificationGroupManager.getInstance().getNotificationGroup("ADB Menu (Logging)"),
      project,
    )
  }

  // Function to send an error notification
  fun error(message: String, project: Project? = null) {
    sendNotification(
      message,
      NotificationType.ERROR,
      NotificationGroupManager.getInstance().getNotificationGroup("ADB Menu (Errors)"),
      project,
    )
  }

  fun escape(value: String?): String =
    (value ?: "")
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\r\n", "<br/>")
      .replace("\n", "<br/>")

  // Helper function to create and display a notification
  private fun sendNotification(
    message: String,
    notificationType: NotificationType,
    notificationGroup: NotificationGroup,
    project: Project?,
  ) {
    val notification = notificationGroup.createNotification("ADB Menu", message, notificationType)
    notification.notify(project)
  }
}

package io.github.raghavsatyadev.adbidea.adb

import com.android.ddmlib.AdbCommandRejectedException
import com.android.ddmlib.IDevice
import com.android.ddmlib.ShellCommandUnresponsiveException
import com.android.ddmlib.TimeoutException
import com.android.tools.idea.gradle.project.sync.GradleSyncState
import com.intellij.openapi.project.Project
import io.github.raghavsatyadev.adbidea.adb.command.receiver.GenericReceiver
import io.github.raghavsatyadev.adbidea.ui.NotificationHelper.info
import java.io.IOException
import java.util.concurrent.TimeUnit

object AdbUtil {
  @Throws(
    TimeoutException::class,
    AdbCommandRejectedException::class,
    ShellCommandUnresponsiveException::class,
    IOException::class,
  )
  fun isAppInstalled(device: IDevice, packageName: String): Boolean {
    val receiver = GenericReceiver()
    // "pm list packages com.my.package" returns one line per matching package ("package:<id>").
    device.executeShellCommand("pm list packages $packageName", receiver, 15L, TimeUnit.SECONDS)
    return receiver.adbOutputLines.any { it.trim() == "package:$packageName" }
  }

  /** Single-quote for the device shell so metacharacters reach the target command untouched. */
  fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

  fun describeError(e: Throwable): String {
    val message = e.message?.trim()
    if (!message.isNullOrEmpty()) return message
    if (e is ShellCommandUnresponsiveException || e is TimeoutException) {
      return "The device did not answer in time"
    }
    return e.javaClass.simpleName
  }

  fun isGradleSyncInProgress(project: Project): Boolean {
    return try {
      GradleSyncState.getInstance(project).isSyncInProgress
    } catch (t: Throwable) {
      info("Couldn't determine if a gradle sync is in progress", project)
      false
    }
  }
}

package io.github.raghavsatyadev.adbidea.adb

import com.intellij.openapi.project.Project
import java.io.File

/**
 * Finds the Android application id of a Flutter or React Native project opened at its root.
 *
 * Those projects keep the Android app in `android/app` and, unless that folder is opened on its
 * own, Android Studio creates no Android facet for it. This reads the id straight from the
 * Gradle build file (or the manifest) so the ADB commands still work.
 */
object CrossPlatformAppResolver {

  fun resolvePackageName(project: Project): String? =
    project.basePath?.let { resolvePackageName(File(it)) }

  fun resolvePackageName(root: File): String? {
    val app = File(root, "android/app")
    if (!app.isDirectory) return null
    for (name in listOf("build.gradle.kts", "build.gradle")) {
      val file = File(app, name)
      if (file.isFile) {
        val text = file.readText()
        parseGradle(text)?.let { return it }
        if (hasUnreadableApplicationIdText(text)) return null
      }
    }
    val manifest = File(app, "src/main/AndroidManifest.xml")
    if (manifest.isFile) MANIFEST_PACKAGE.find(manifest.readText())?.let { return it.groupValues[1] }
    return null
  }

  fun hasUnreadableApplicationId(project: Project): Boolean =
    project.basePath?.let { hasUnreadableApplicationId(File(it)) } ?: false

  fun hasUnreadableApplicationId(root: File): Boolean {
    val app = File(root, "android/app")
    if (!app.isDirectory) return false
    for (name in listOf("build.gradle.kts", "build.gradle")) {
      val file = File(app, name)
      if (file.isFile && hasUnreadableApplicationIdText(file.readText())) {
        return true
      }
    }
    return false
  }

  private fun hasUnreadableApplicationIdText(text: String): Boolean {
    val code = stripLineComments(text)
    return APPLICATION_ID.find(code) == null && APPLICATION_ID_KEY.containsMatchIn(code)
  }

  /** `applicationId` wins over `namespace`, as it does in the Android Gradle plugin. */
  fun parseGradle(text: String): String? {
    val code = stripLineComments(text)
    APPLICATION_ID.find(code)?.groupValues?.get(1)?.let { return it }
    if (APPLICATION_ID_KEY.containsMatchIn(code)) return null
    return NAMESPACE.find(code)?.groupValues?.get(1)
  }

  private fun stripLineComments(text: String): String =
    text.lines().joinToString("\n") { it.substringBefore("//") }

  private val APPLICATION_ID = Regex("""\bapplicationId\s*=?\s*\(?\s*["']([\w.]+)["']""")
  private val APPLICATION_ID_KEY = Regex("""\bapplicationId\b""")
  private val NAMESPACE = Regex("""\bnamespace\s*=?\s*\(?\s*["']([\w.]+)["']""")
  private val MANIFEST_PACKAGE = Regex("""<manifest[^>]*\bpackage\s*=\s*["']([\w.]+)["']""")
}

package io.github.raghavsatyadev.adbidea.adb.command.receiver

import com.android.ddmlib.MultiLineReceiver

class GenericReceiver : MultiLineReceiver() {

    val adbOutputLines: MutableList<String> = ArrayList()

    override fun processNewLines(lines: Array<String>) {
        adbOutputLines.addAll(listOf(*lines))
    }

    fun failureLine(): String? =
        adbOutputLines
            .asSequence()
            .map { it.trim() }
            .firstOrNull { line ->
                line.startsWith("Error") ||
                    line.startsWith("Failure") ||
                    line.startsWith("Failed") ||
                    line.contains("Exception") ||
                    line.contains("Permission Denial")
            }

    override fun isCancelled() = false
}

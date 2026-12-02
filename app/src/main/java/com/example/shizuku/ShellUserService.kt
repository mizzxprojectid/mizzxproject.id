package com.example.shizuku

import android.os.Bundle
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService running in a separate process under ADB shell (UID 2000) or root (UID 0).
 */
class ShellUserService : IShellUserService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun executeShell(scriptOrCommand: String, isScriptFile: Boolean): Bundle {
        val result = Bundle()
        try {
            val process = if (isScriptFile) {
                ProcessBuilder("sh", "-s").start().also { proc ->
                    val normalized = scriptOrCommand.replace("\r\n", "\n").let {
                        if (it.endsWith("\n")) it else "$it\n"
                    }
                    proc.outputStream.use { out ->
                        out.write(normalized.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            } else {
                ProcessBuilder("sh", "-c", scriptOrCommand).start()
            }

            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val stdoutThread = thread(start = true) {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { line -> stdoutBuilder.appendLine(line) }
                }
            }
            val stderrThread = thread(start = true) {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { line -> stderrBuilder.appendLine(line) }
                }
            }

            val exitCode = process.waitFor()
            stdoutThread.join(2000)
            stderrThread.join(2000)

            result.putInt(KEY_EXIT_CODE, exitCode)
            result.putString(KEY_STDOUT, stdoutBuilder.toString())
            result.putString(KEY_STDERR, stderrBuilder.toString())
        } catch (e: Exception) {
            result.putInt(KEY_EXIT_CODE, -1)
            result.putString(KEY_STDOUT, "")
            result.putString(KEY_STDERR, e.message ?: "Gagal mengeksekusi perintah via Shizuku")
        }
        return result
    }

    companion object {
        const val KEY_EXIT_CODE = "exit_code"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
    }
}

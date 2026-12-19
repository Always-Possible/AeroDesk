// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object ProcessRunner {

    private const val MAX_OUTPUT_CHARS = 64 * 1024

    suspend fun run(
        argv: List<String>,
        timeoutMs: Long
    ): CommandResult = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder(argv).start()
        } catch (e: IOException) {
            return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = e.message ?: "Failed to start process"
            )
        } catch (e: SecurityException) {
            return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = e.message ?: "SecurityException starting process"
            )
        }

        try {
            coroutineScope {
                val stdoutJob = async {
                    process.inputStream.bufferedReader().use { reader ->
                        readCapped(reader)
                    }
                }
                val stderrJob = async {
                    process.errorStream.bufferedReader().use { reader ->
                        readCapped(reader)
                    }
                }

                val finished = process.waitFor(timeoutMs.coerceAtLeast(100L), TimeUnit.MILLISECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    process.waitFor(500L, TimeUnit.MILLISECONDS)
                    return@coroutineScope CommandResult(
                        exitCode = -1,
                        stdout = runCatching { stdoutJob.await() }.getOrDefault(""),
                        stderr = "Command timed out after ${timeoutMs}ms",
                        timedOut = true
                    )
                }

                val exitCode = process.exitValue()
                CommandResult(
                    exitCode = exitCode,
                    stdout = stdoutJob.await(),
                    stderr = stderrJob.await(),
                    timedOut = false
                )
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            process.destroyForcibly()
            CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = e.message ?: "Interrupted"
            )
        } catch (t: Throwable) {
            process.destroyForcibly()
            CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = t.message ?: "Unexpected process execution error"
            )
        }
    }

    private fun readCapped(reader: java.io.BufferedReader): String {
        val sb = StringBuilder()
        val buffer = CharArray(1024)
        while (true) {
            val read = reader.read(buffer)
            if (read <= 0) break
            val remaining = MAX_OUTPUT_CHARS - sb.length
            if (remaining > 0) {
                sb.append(buffer, 0, minOf(read, remaining))
            }
        }
        return sb.toString().trimEnd()
    }
}

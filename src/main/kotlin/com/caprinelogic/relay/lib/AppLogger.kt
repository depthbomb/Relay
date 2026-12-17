package com.caprinelogic.relay.lib

import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object AppLogger {
    private const val MAX_LOG_BYTES = 256L * 1024L

    private val lock = Any()
    private val timestampFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)
    private val logPath by lazy { AppPaths.dataDirectory.resolve("relay.log") }

    fun error(message: String, throwable: Throwable? = null) {
        val timestamp = timestampFormatter.format(Instant.now())
        val details = buildString {
            append(timestamp).append(" [ERROR] ").appendLine(message)
            if (throwable != null) {
                appendLine(throwable.stackTraceToString().trimEnd())
            }
        }

        synchronized(lock) {
            try {
                val parent = logPath.parent
                Files.createDirectories(parent)
                if (Files.exists(logPath) && Files.size(logPath) > MAX_LOG_BYTES) {
                    Files.writeString(logPath, "", StandardOpenOption.TRUNCATE_EXISTING)
                }
                Files.writeString(
                    logPath,
                    details,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND,
                )
            } catch (_: Exception) {
                // Ignore logging I/O failures so error reporting never cascades.
            }
        }
    }
}

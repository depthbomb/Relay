package com.caprinelogic.relay.lib

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.*
import kotlin.io.path.exists

@Serializable
data class Settings(
    val xHost: String? = null,
    val instagramHost: String? = null,
    val autoStartListener: Boolean = false,
    val startMinimized: Boolean = false,
)

object SettingsStore {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val filePath: Path by lazy {
        AppPaths.dataDirectory.resolve("settings.rly")
    }

    fun load(): Settings {
        if (!filePath.exists()) {
            return Settings()
        }

        val raw = Files.readString(filePath)
        val loaded = json.decodeFromString<Settings>(raw)
        return loaded.copy(
            xHost = ClipboardUrlRewriter.normalizeHost(loaded.xHost),
            instagramHost = ClipboardUrlRewriter.normalizeHost(loaded.instagramHost),
        )
    }

    fun save(settings: Settings) {
        val parent = filePath.parent
        Files.createDirectories(parent)

        val normalized = settings.copy(
            xHost = ClipboardUrlRewriter.normalizeHost(settings.xHost),
            instagramHost = ClipboardUrlRewriter.normalizeHost(settings.instagramHost),
        )
        val contents = json.encodeToString(normalized)
        val temporaryFile = Files.createTempFile(parent, "settings-", ".tmp")

        try {
            Files.writeString(
                temporaryFile,
                contents,
                StandardOpenOption.WRITE
            )

            try {
                Files.move(
                    temporaryFile,
                    filePath,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporaryFile, filePath, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporaryFile)
        }
    }
}

package com.caprinelogic.relay.lib

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.*
import kotlin.io.path.exists

@Serializable
data class CustomHosts(
    val x: List<String> = emptyList(),
    val instagram: List<String> = emptyList(),
)

object CustomHostsStore {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        allowComments = true
        allowTrailingComma = true
    }

    val filePath: Path by lazy {
        AppPaths.dataDirectory.resolve("custom-hosts.json")
    }

    fun load(): CustomHosts {
        if (!filePath.exists()) {
            writeTemplate()
            return CustomHosts()
        }

        val raw = Files.readString(filePath)
        (val x, val instagram) = json.decodeFromString<CustomHosts>(raw)

        return CustomHosts(
            x = normalizeList(x),
            instagram = normalizeList(instagram),
        )
    }

    fun mergeHosts(defaults: List<String>, custom: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>(defaults.size + custom.size)

        for (entry in defaults + custom) {
            val normalized = ClipboardUrlRewriter.normalizeHost(entry) ?: continue
            if (normalized.equals(ClipboardUrlRewriter.RANDOM_HOST, ignoreCase = true)) {
                continue
            }
            if (seen.add(normalized.lowercase())) {
                result.add(normalized)
            }
        }

        return result
    }

    private fun normalizeList(hosts: List<String>): List<String> {
        return hosts.mapNotNull { entry ->
            ClipboardUrlRewriter.normalizeHost(entry)?.takeUnless {
                it.equals(ClipboardUrlRewriter.RANDOM_HOST, ignoreCase = true)
            }
        }
    }

    private fun writeTemplate() {
        Files.createDirectories(filePath.parent)

        val contents = json.encodeToString(CustomHosts())

        Files.writeString(
            filePath,
            contents,
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE,
        )
    }
}

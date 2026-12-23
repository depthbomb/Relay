package com.caprinelogic.relay.lib

import java.net.URI
import kotlin.random.Random

sealed interface HostTarget {
    data class Fixed(val host: String) : HostTarget
    data class RandomFrom(val hosts: List<String>) : HostTarget
}

object ClipboardUrlRewriter {
    const val RANDOM_HOST = "Random"

    private val urlPattern = Regex("https?://[^\\s\\p{Z}<>\"']+", RegexOption.IGNORE_CASE)
    private val xHosts = setOf("x.com", "mobile.x.com", "twitter.com", "mobile.twitter.com")
    private val xPostPathPattern = Regex("^/(?:[^/]+/status|i/web/status)/\\d+(?:/.*)?$", RegexOption.IGNORE_CASE)
    private val instagramPostPathPattern = Regex("^/(?:[A-Za-z0-9._]+/)?(?:p|reels?|tv)/[A-Za-z0-9_-]+/?$")
    private val schemePrefixPattern = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val trailingPunctuation = setOf('.', ',', '!', '?', ';', ':')

    fun normalizeHost(host: String?): String? {
        val trimmed = host?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.equals("Disabled", ignoreCase = true)) {
            return null
        }
        if (trimmed.equals(RANDOM_HOST, ignoreCase = true)) {
            return RANDOM_HOST
        }

        val withoutScheme = schemePrefixPattern.replace(trimmed, "")
        val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').trim()
        if (authority.isEmpty() || authority.any(Char::isWhitespace)) {
            return null
        }

        val parsed = runCatching { URI("https://$authority") }.getOrNull() ?: return null
        if (parsed.userInfo != null || parsed.host.isNullOrBlank() || parsed.authority != authority) {
            return null
        }

        return authority
    }

    fun resolveTarget(configuredHost: String?, availableHosts: List<String>): HostTarget? {
        val normalized = normalizeHost(configuredHost) ?: return null
        if (normalized == RANDOM_HOST) {
            return availableHosts.takeIf { it.isNotEmpty() }?.let(HostTarget::RandomFrom)
        }

        return HostTarget.Fixed(normalized)
    }

    fun rewrite(text: String?, xTarget: HostTarget?, instagramTarget: HostTarget?, random: Random = Random): String? {
        if (text == null || (xTarget == null && instagramTarget == null)) {
            return text
        }

        return urlPattern.replace(text) { match ->
            val rawUrl = match.value
            val [url, punctuation] = splitTrailingDelimiter(rawUrl)
            val uri = runCatching { URI(url) }.getOrNull() ?: return@replace rawUrl
            if (uri.userInfo != null) {
                return@replace rawUrl
            }

            val scheme = uri.scheme?.lowercase() ?: return@replace rawUrl
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return@replace rawUrl
            val path = uri.path.orEmpty()

            val target = when (host) {
                in xHosts if xPostPathPattern.matches(path) -> xTarget
                "instagram.com" if instagramPostPathPattern.matches(path) -> instagramTarget
                else -> null
            } ?: return@replace rawUrl

            val resolvedHost = when (target) {
                is HostTarget.Fixed -> normalizeHost(target.host)
                is HostTarget.RandomFrom -> target.hosts.takeIf { it.isNotEmpty() }?.random(random)
                    ?.let(::normalizeHost)
            } ?: return@replace rawUrl

            val rawPath = uri.rawPath.orEmpty()
            val rawQuery = uri.rawQuery?.let { "?$it" }.orEmpty()
            val rawFragment = uri.rawFragment?.let { "#$it" }.orEmpty()

            "$scheme://$resolvedHost$rawPath$rawQuery$rawFragment$punctuation"
        }
    }

    private fun splitTrailingDelimiter(rawUrl: String): Pair<String, String> {
        var parenthesisBalance = 0
        var squareBracketBalance = 0
        var curlyBraceBalance = 0

        for (character in rawUrl) {
            when (character) {
                '(' -> parenthesisBalance++
                ')' -> parenthesisBalance--
                '[' -> squareBracketBalance++
                ']' -> squareBracketBalance--
                '{' -> curlyBraceBalance++
                '}' -> curlyBraceBalance--
            }
        }

        var end = rawUrl.length
        while (end > 0) {
            val last = rawUrl[end - 1]
            val shouldStrip = when (last) {
                in trailingPunctuation -> true
                ')' -> parenthesisBalance < 0
                ']' -> squareBracketBalance < 0
                '}' -> curlyBraceBalance < 0
                else -> false
            }
            if (!shouldStrip) {
                break
            }

            when (last) {
                ')' -> parenthesisBalance++
                ']' -> squareBracketBalance++
                '}' -> curlyBraceBalance++
            }
            end--
        }

        return rawUrl.substring(0, end) to rawUrl.substring(end)
    }
}

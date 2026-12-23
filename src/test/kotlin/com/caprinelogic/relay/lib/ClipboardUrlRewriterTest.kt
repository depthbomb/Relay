package com.caprinelogic.relay.lib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClipboardUrlRewriterTest {
    @Test
    fun rewriteStopsAtUnicodeWhitespace() {
        val source = "https://x.com/alice/status/123\u00a0and more"

        val rewritten = ClipboardUrlRewriter.rewrite(
            text = source,
            xTarget = HostTarget.Fixed("fixvx.com"),
            instagramTarget = null,
        )

        assertEquals("https://fixvx.com/alice/status/123\u00a0and more", rewritten)
    }

    @Test
    fun rewriteRejectsLookalikeAndCredentialHosts() {
        val lookalike = "https://x.com.attacker.example/alice/status/123"
        val credentials = "https://x.com@attacker.example/alice/status/123"

        assertEquals(
            lookalike,
            ClipboardUrlRewriter.rewrite(lookalike, HostTarget.Fixed("fixvx.com"), null),
        )
        assertEquals(
            credentials,
            ClipboardUrlRewriter.rewrite(credentials, HostTarget.Fixed("fixvx.com"), null),
        )
    }

    @Test
    fun rewriteHandlesUnbalancedClosingParenthesesWithinOneSecond() {
        val source = "https://x.com/alice/status/123" + ")".repeat(75_000)
        val startedAt = System.nanoTime()

        val rewritten = ClipboardUrlRewriter.rewrite(
            text = source,
            xTarget = HostTarget.Fixed("fixvx.com"),
            instagramTarget = null,
        )

        val elapsedNanos = System.nanoTime() - startedAt

        assertEquals("https://fixvx.com/alice/status/123" + ")".repeat(75_000), rewritten)
        assertTrue(elapsedNanos < 1_000_000_000L, "Rewriting took ${elapsedNanos / 1_000_000} ms")
    }
}
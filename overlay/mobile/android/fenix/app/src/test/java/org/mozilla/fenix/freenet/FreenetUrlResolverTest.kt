/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.freenet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreenetUrlResolverTest {

    private val sampleKey = "9hH3zsMC4VHyaoUkc9D2QhBmuyyHXqUu5311mTjW1wEj"
    private val defaultRelay = FreenetUrlResolver.DEFAULT_RELAY_URL

    @Test
    fun `resolves free opaque scheme with contract key preserving Base58 case`() {
        val resolved = FreenetUrlResolver.resolve("free:$sampleKey")
        assertEquals("$defaultRelay/v1/contract/web/$sampleKey/", resolved)
    }

    @Test
    fun `resolves free double-slash scheme with contract key preserving Base58 case`() {
        val resolved = FreenetUrlResolver.resolve("free://$sampleKey")
        assertEquals("$defaultRelay/v1/contract/web/$sampleKey/", resolved)
    }

    @Test
    fun `resolves free scheme with path, query, and fragment`() {
        val resolved = FreenetUrlResolver.resolve("free://$sampleKey/drop/send?mode=direct#send=fdrop:FnWJaZoBuXanSCzmCgADo4")
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/drop/send?mode=direct#send=fdrop:FnWJaZoBuXanSCzmCgADo4",
            resolved,
        )
    }

    @Test
    fun `resolves free opaque scheme with query and fragment directly after key`() {
        val resolved = FreenetUrlResolver.resolve("free:$sampleKey#send=fdrop:abc123")
        assertEquals("$defaultRelay/v1/contract/web/$sampleKey/#send=fdrop:abc123", resolved)
    }

    @Test
    fun `resolves uppercase FREE and Freenet schemes`() {
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("FREE://$sampleKey"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("freenet://$sampleKey"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("FREENET:$sampleKey"),
        )
    }

    @Test
    fun `resolves free scheme when user replaces https on web freenet org link`() {
        val resolved = FreenetUrlResolver.resolve("free://web.freenet.org/v1/contract/web/$sampleKey/index.html")
        assertEquals("$defaultRelay/v1/contract/web/$sampleKey/index.html", resolved)
    }

    @Test
    fun `resolves free scheme when user replaces http on localhost link`() {
        val resolved = FreenetUrlResolver.resolve("free://127.0.0.1:7509/v1/contract/web/$sampleKey/")
        assertEquals("$defaultRelay/v1/contract/web/$sampleKey/", resolved)
    }

    @Test
    fun `resolves free scheme with explicit v1 or contract path`() {
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("free://v1/contract/web/$sampleKey/"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("free:/v1/contract/web/$sampleKey/"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("free://contract/web/$sampleKey/"),
        )
    }

    @Test
    fun `resolves empty free scheme to relay root`() {
        assertEquals("$defaultRelay/", FreenetUrlResolver.resolve("free://"))
        assertEquals("$defaultRelay/", FreenetUrlResolver.resolve("free:"))
        assertEquals("$defaultRelay/", FreenetUrlResolver.resolve("freenet://"))
    }

    @Test
    fun `resolves custom domain written with free scheme to https`() {
        assertEquals(
            "https://drop.example.com/room?x=1#top",
            FreenetUrlResolver.resolve("free://drop.example.com/room?x=1#top"),
        )
    }

    @Test
    fun `resolves localhost 127_0_0_1 port 7509 Freenet links to relay`() {
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("http://127.0.0.1:7509/v1/contract/web/$sampleKey/"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/sub?a=1#b",
            FreenetUrlResolver.resolve("http://localhost:7509/v1/contract/web/$sampleKey/sub?a=1#b"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("http://[::1]:7509/v1/contract/web/$sampleKey/"),
        )
        assertEquals(
            "$defaultRelay/",
            FreenetUrlResolver.resolve("http://127.0.0.1:7509/"),
        )
    }

    @Test
    fun `resolves bare localhost 7509 links typed without scheme`() {
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("127.0.0.1:7509/v1/contract/web/$sampleKey/"),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("localhost:7509/v1/contract/web/$sampleKey/"),
        )
    }

    @Test
    fun `resolves custom-port localhost Freenet contract web links`() {
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("http://127.0.0.1:50509/v1/contract/web/$sampleKey/"),
        )
    }

    @Test
    fun `does not hijack unrelated localhost dev servers`() {
        assertNull(FreenetUrlResolver.resolve("http://127.0.0.1:8080/"))
        assertNull(FreenetUrlResolver.resolve("http://localhost:3000/dashboard"))
        assertNull(FreenetUrlResolver.resolve("localhost:5173"))
    }

    @Test
    fun `resolves universal freenet org open share links including nested fragments`() {
        val url = "https://freenet.org/open#$sampleKey/#store=Ab3Kx9Qm2Zp7Rt4L"
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/#store=Ab3Kx9Qm2Zp7Rt4L",
            FreenetUrlResolver.resolve(url),
        )
        assertEquals(
            "$defaultRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("https://freenet.org/open#$sampleKey"),
        )
    }

    @Test
    fun `supports custom self-hosted relay and rewrites public web freenet org links to it`() {
        val customRelay = "https://freenet.my-tailnet.ts.net"
        assertEquals(
            "$customRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("free:$sampleKey", customRelay),
        )
        assertEquals(
            "$customRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("http://127.0.0.1:7509/v1/contract/web/$sampleKey/", customRelay),
        )
        assertEquals(
            "$customRelay/v1/contract/web/$sampleKey/",
            FreenetUrlResolver.resolve("https://web.freenet.org/v1/contract/web/$sampleKey/", customRelay),
        )
        // Loop guard: already at custom relay origin -> returns null
        assertNull(
            FreenetUrlResolver.resolve("$customRelay/v1/contract/web/$sampleKey/", customRelay),
        )
    }

    @Test
    fun `prevents redirect loops when configured relay is local node or default gateway`() {
        assertNull(
            FreenetUrlResolver.resolve(
                "http://127.0.0.1:7509/v1/contract/web/$sampleKey/",
                relayBaseUrl = "http://127.0.0.1:7509",
            ),
        )
        assertNull(
            FreenetUrlResolver.resolve(
                "https://web.freenet.org/v1/contract/web/$sampleKey/",
                relayBaseUrl = "https://web.freenet.org",
            ),
        )
    }

    @Test
    fun `normalizes relay URLs cleanly`() {
        assertEquals("https://web.freenet.org", FreenetUrlResolver.normalizeRelayBaseUrl(null))
        assertEquals("https://web.freenet.org", FreenetUrlResolver.normalizeRelayBaseUrl("   "))
        assertEquals("https://relay.example.org", FreenetUrlResolver.normalizeRelayBaseUrl("relay.example.org/"))
        assertEquals("http://127.0.0.1:7509", FreenetUrlResolver.normalizeRelayBaseUrl("127.0.0.1:7509/"))
        assertEquals("http://localhost:7509", FreenetUrlResolver.normalizeRelayBaseUrl("localhost:7509"))
    }

    @Test
    fun `ignores regular web URLs and search queries`() {
        assertNull(FreenetUrlResolver.resolve("https://mozilla.org"))
        assertNull(FreenetUrlResolver.resolve("about:config"))
        assertNull(FreenetUrlResolver.resolve("free pizza near me"))
        assertNull(FreenetUrlResolver.resolve("free: what is freenet"))
        assertFalse(FreenetUrlResolver.isFreenetUrl("free pizza near me"))
        assertTrue(FreenetUrlResolver.isFreenetUrl("free:$sampleKey"))
        assertTrue(FreenetUrlResolver.isFreenetUrl("http://127.0.0.1:7509/v1/contract/web/$sampleKey/"))
    }
}

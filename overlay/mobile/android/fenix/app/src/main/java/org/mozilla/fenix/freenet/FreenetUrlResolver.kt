/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.freenet

/**
 * Pure-Kotlin resolver that translates Freenet URLs (`free:`, `free://`, `freenet:`, `freenet://`,
 * localhost Freenet node links like `http://127.0.0.1:7509/v1/contract/web/<key>/`, and universal
 * `https://freenet.org/open#<key>/...` links) into standard HTTP(S) URLs served through a
 * configurable Freenet relay/gateway (default: `https://web.freenet.org`).
 *
 * Designed with zero Android framework dependencies so it can be unit-tested on any JVM and
 * merged cleanly across upstream Firefox for Android releases.
 */
object FreenetUrlResolver {

    const val DEFAULT_RELAY_URL = "https://web.freenet.org"
    const val DEFAULT_LOCAL_NODE_PORT = 7509
    const val CONTRACT_WEB_PREFIX = "/v1/contract/web/"

    private val FREENET_SCHEMES = listOf("free://", "free:", "freenet://", "freenet:")
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "[::1]", "::1")
    private val KNOWN_GATEWAY_HOSTS = setOf("web.freenet.org")
    private val UNIVERSAL_OPEN_HOSTS = setOf("freenet.org", "www.freenet.org")

    // Base58 alphabet (Bitcoin/Freenet): 1-9, A-H, J-N, P-Z, a-k, m-z (no 0, O, I, l)
    private val BASE58_KEY_REGEX = Regex("^[1-9A-HJ-NP-Za-km-z]{32,64}$")

    // Matches http(s)://host[:port][/path][?query][#fragment] preserving original casing
    private val HTTP_URL_REGEX = Regex(
        pattern = "^(https?)://(\\[[0-9a-fA-F:]+\\]|[^/:?#\\s]+)(?::(\\d+))?([/?#].*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches bare loopback typed in address bar: 127.0.0.1:7509/... or localhost:7509/...
    private val BARE_LOOPBACK_REGEX = Regex(
        pattern = "^(\\[::1\\]|127\\.0\\.0\\.1|localhost)(?::(\\d+))?([/?#].*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * Normalizes a user-configured relay base URL (strips whitespace & trailing slashes,
     * supplies a default scheme when omitted, falls back to [DEFAULT_RELAY_URL] if blank).
     */
    fun normalizeRelayBaseUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return DEFAULT_RELAY_URL
        }

        val withScheme =
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                val hostPart = trimmed.substringBefore('/').substringBefore(':').lowercase()
                val scheme = if (hostPart in LOOPBACK_HOSTS || trimmed.startsWith("[::1]")) {
                    "http://"
                } else {
                    "https://"
                }
                scheme + trimmed
            }

        return withScheme.trimEnd('/')
    }

    /**
     * Returns true if [rawInput] is a Freenet link (even if it already targets [relayBaseUrl]
     * and therefore doesn't need rewriting). Useful to prevent the address bar from sending
     * Freenet URLs to a search engine.
     */
    fun isFreenetUrl(
        rawInput: String,
        relayBaseUrl: String = DEFAULT_RELAY_URL,
    ): Boolean {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || containsWhitespace(trimmed)) {
            return false
        }
        if (resolve(trimmed, relayBaseUrl) != null) {
            return true
        }
        // Check if it already points directly to a Freenet gateway/local node path
        val normalizedRelay = normalizeRelayBaseUrl(relayBaseUrl)
        val httpMatch = HTTP_URL_REGEX.matchEntire(trimmed)
        if (httpMatch != null) {
            val host = httpMatch.groupValues[2].lowercase()
            val port = httpMatch.groupValues[3].toIntOrNull()
            val suffix = httpMatch.groupValues[4]
            if (isSameOrigin(trimmed, normalizedRelay) &&
                (suffix.startsWith(CONTRACT_WEB_PREFIX) || port == DEFAULT_LOCAL_NODE_PORT)
            ) {
                return true
            }
            if (host in LOOPBACK_HOSTS && (port == DEFAULT_LOCAL_NODE_PORT || suffix.startsWith(CONTRACT_WEB_PREFIX))) {
                return true
            }
        }
        return false
    }

    /**
     * Resolves [rawInput] into a relay-backed HTTP(S) URL if it is a Freenet link that requires
     * rewriting, or returns `null` if [rawInput] is a normal web URL / search query / already
     * targeting the active relay origin (to prevent redirect loops).
     */
    fun resolve(
        rawInput: String,
        relayBaseUrl: String = DEFAULT_RELAY_URL,
    ): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || containsWhitespace(trimmed)) {
            return null
        }

        val relay = normalizeRelayBaseUrl(relayBaseUrl)

        // 1. Custom Freenet URI schemes: free:, free://, freenet:, freenet://
        resolveFreenetScheme(trimmed, relay)?.let { resolved ->
            return if (resolved == trimmed) null else resolved
        }

        // 2. HTTP(S) Freenet links: localhost node links, freenet.org/open#..., or default gateway -> custom relay
        val httpMatch = HTTP_URL_REGEX.matchEntire(trimmed)
        if (httpMatch != null) {
            return resolveHttpFreenetUrl(trimmed, httpMatch, relay)
        }

        // 3. Bare loopback address typed without scheme: 127.0.0.1:7509/... or localhost:7509/...
        val bareLoopbackMatch = BARE_LOOPBACK_REGEX.matchEntire(trimmed)
        if (bareLoopbackMatch != null) {
            val port = bareLoopbackMatch.groupValues[2].toIntOrNull()
            val suffix = bareLoopbackMatch.groupValues[3]
            if (port == DEFAULT_LOCAL_NODE_PORT || suffix.startsWith(CONTRACT_WEB_PREFIX)) {
                val normalizedSuffix = ensureLeadingSlash(suffix)
                val resolved = "$relay$normalizedSuffix"
                return if (resolved == trimmed) null else resolved
            }
        }

        return null
    }

    private fun resolveFreenetScheme(input: String, relay: String): String? {
        val lower = input.lowercase()
        val matchedPrefix = FREENET_SCHEMES.firstOrNull { lower.startsWith(it) } ?: return null

        val remainder = input.substring(matchedPrefix.length)
        if (remainder.isEmpty() || remainder == "/") {
            return "$relay/"
        }

        // Strip leading slashes if someone wrote free:///v1/contract/web/...
        val cleaned = remainder.trimStart('/')
        if (cleaned.isEmpty()) {
            return "$relay/"
        }

        // Split authority/first-segment from path/query/fragment while preserving exact case
        val splitIdx = cleaned.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val head = if (splitIdx == -1) cleaned else cleaned.substring(0, splitIdx)
        val tail = if (splitIdx == -1) "" else cleaned.substring(splitIdx)

        // Case A: free://v1/contract/web/<key>/... or free:v1/contract/web/<key>/...
        if (head.equals("v1", ignoreCase = true) && tail.startsWith("/contract/web/", ignoreCase = true)) {
            return "$relay/v1$tail"
        }

        // Case B: free://contract/web/<key>/... or free:contract/web/<key>/...
        if (head.equals("contract", ignoreCase = true) && tail.startsWith("/web/", ignoreCase = true)) {
            return "$relay/v1/contract$tail"
        }

        // Case C: Someone replaced http(s): with free: on a gateway or localhost URL, e.g.:
        //   free://web.freenet.org/v1/contract/web/<key>/...
        //   free://127.0.0.1:7509/v1/contract/web/<key>/...
        //   free://localhost:7509/
        val headHostOnly = extractHostWithoutPort(head).lowercase()
        val relayHostOnly = extractOriginHost(relay)?.lowercase()
        val isGatewayOrLocal =
            headHostOnly in LOOPBACK_HOSTS ||
                headHostOnly in KNOWN_GATEWAY_HOSTS ||
                (relayHostOnly != null && headHostOnly == relayHostOnly)

        if (isGatewayOrLocal) {
            return "$relay${ensureLeadingSlash(tail)}"
        }

        // Case D: free://<any-host>/v1/contract/web/<key>/... -> route through active relay
        if (tail.startsWith(CONTRACT_WEB_PREFIX, ignoreCase = true)) {
            return "$relay$tail"
        }
        if (tail.startsWith("/contract/web/", ignoreCase = true)) {
            return "$relay/v1$tail"
        }

        // Case E: Universal open link using free: scheme (free://freenet.org/open#<key>/...)
        if (headHostOnly in UNIVERSAL_OPEN_HOSTS && tail.startsWith("/open#", ignoreCase = true)) {
            val fragmentTarget = tail.substring("/open#".length)
            return resolveContractFragmentTarget(fragmentTarget, relay)
        }

        // Case F: Base58 Freenet contract key (exact case preserved!) or bare contract identifier
        //   free:9hH3zsMC4VHyaoUkc9D2QhBmuyyHXqUu5311mTjW1wEj
        //   free://9hH3zsMC4VHyaoUkc9D2QhBmuyyHXqUu5311mTjW1wEj/path?q=1#frag
        if (BASE58_KEY_REGEX.matches(head) || (!head.contains('.') && !head.contains(':'))) {
            val normalizedTail = ensureLeadingSlash(tail)
            return "$relay$CONTRACT_WEB_PREFIX$head$normalizedTail"
        }

        // Case G: Custom Freenet domain written with free:// instead of https:// (e.g. free://river.example.com/room)
        return "https://$head$tail"
    }

    private fun resolveHttpFreenetUrl(
        original: String,
        match: MatchResult,
        relay: String,
    ): String? {
        val host = match.groupValues[2].lowercase()
        val port = match.groupValues[3].toIntOrNull()
        val suffix = match.groupValues[4]

        // Never rewrite URLs already pointing to the active relay origin (prevents redirect loops)
        if (isSameOrigin(original, relay)) {
            return null
        }

        // 1. Localhost Freenet links:
        //    - Any request to loopback port 7509 (default Freenet local gateway)
        //    - Any loopback request targeting /v1/contract/web/... (custom local Freenet port)
        if (host in LOOPBACK_HOSTS) {
            if (port == DEFAULT_LOCAL_NODE_PORT || suffix.startsWith(CONTRACT_WEB_PREFIX)) {
                return "$relay${ensureLeadingSlash(suffix)}"
            }
            return null
        }

        // 2. Universal share links: https://freenet.org/open#<contract-key>/<path>?<query>#<app-frag>
        if (host in UNIVERSAL_OPEN_HOSTS && suffix.startsWith("/open#", ignoreCase = true)) {
            val fragmentTarget = suffix.substring("/open#".length)
            return resolveContractFragmentTarget(fragmentTarget, relay)
        }

        // 3. Default public gateway links rewritten to user's custom relay (e.g. self-hosted --hosted-mode gateway)
        if (host in KNOWN_GATEWAY_HOSTS && suffix.startsWith(CONTRACT_WEB_PREFIX)) {
            return "$relay$suffix"
        }

        return null
    }

    private fun resolveContractFragmentTarget(fragmentTarget: String, relay: String): String? {
        val cleaned = fragmentTarget.trimStart('/')
        if (cleaned.isEmpty()) {
            return null
        }
        val splitIdx = cleaned.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val key = if (splitIdx == -1) cleaned else cleaned.substring(0, splitIdx)
        val tail = if (splitIdx == -1) "" else cleaned.substring(splitIdx)
        if (key.isEmpty()) {
            return null
        }
        return "$relay$CONTRACT_WEB_PREFIX$key${ensureLeadingSlash(tail)}"
    }

    private fun ensureLeadingSlash(tail: String): String =
        when {
            tail.isEmpty() -> "/"
            tail.startsWith("/") -> tail
            tail.startsWith("?") || tail.startsWith("#") -> "/$tail"
            else -> "/$tail"
        }

    private fun containsWhitespace(value: String): Boolean = value.any { it.isWhitespace() }

    private fun extractHostWithoutPort(authority: String): String {
        if (authority.startsWith("[")) {
            val closeIdx = authority.indexOf(']')
            return if (closeIdx != -1) authority.substring(0, closeIdx + 1) else authority
        }
        return authority.substringBefore(':')
    }

    private fun extractOriginHost(url: String): String? {
        val match = HTTP_URL_REGEX.matchEntire(url) ?: return null
        return match.groupValues[2]
    }

    private fun isSameOrigin(urlA: String, urlB: String): Boolean {
        val a = HTTP_URL_REGEX.matchEntire(urlA) ?: return false
        val b = HTTP_URL_REGEX.matchEntire(urlB) ?: return false
        val schemeA = a.groupValues[1].lowercase()
        val schemeB = b.groupValues[1].lowercase()
        if (schemeA != schemeB) return false
        val hostA = a.groupValues[2].lowercase()
        val hostB = b.groupValues[2].lowercase()
        if (hostA != hostB) return false
        val portA = a.groupValues[3].toIntOrNull() ?: defaultPortForScheme(schemeA)
        val portB = b.groupValues[3].toIntOrNull() ?: defaultPortForScheme(schemeB)
        return portA == portB
    }

    private fun defaultPortForScheme(scheme: String): Int = if (scheme == "https") 443 else 80
}

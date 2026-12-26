/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.freenet

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import mozilla.components.concept.engine.request.RequestInterceptor

/**
 * Fenix integration bridge for [FreenetUrlResolver]:
 * - Intercepts page navigations and link clicks via [intercept]
 * - Rewrites incoming Android `ACTION_VIEW` / `ACTION_SEND` intents via [rewriteIntentIfNeeded]
 * - Resolves address-bar entries via [resolveUrl]
 */
object FreenetRequestInterceptor {

    /**
     * Resolves [rawInput] against the user's configured Freenet relay, returning the rewritten
     * HTTP(S) URL or `null` if no rewrite is needed.
     */
    fun resolveUrl(context: Context, rawInput: String): String? {
        val relay = FreenetSettings.getRelayUrl(context)
        return FreenetUrlResolver.resolve(rawInput, relay)
    }

    /**
     * Intercepts GeckoView load requests for Freenet links (`free:`, `freenet:`, localhost:7509,
     * `freenet.org/open#...`, etc.) before external app-link handling runs.
     */
    fun intercept(
        context: Context,
        uri: String,
    ): RequestInterceptor.InterceptionResponse? {
        val resolved = resolveUrl(context, uri) ?: return null
        return RequestInterceptor.InterceptionResponse.Url(resolved)
    }

    /**
     * Rewrites incoming Android intents carrying Freenet links so Fenix's standard
     * `TabIntentProcessor` opens them like ordinary web pages.
     *
     * @return `true` if the intent was rewritten.
     */
    fun rewriteIntentIfNeeded(context: Context, intent: Intent): Boolean {
        val dataString = intent.dataString
        if (!dataString.isNullOrBlank()) {
            val resolved = resolveUrl(context, dataString)
            if (resolved != null) {
                intent.setDataAndType(resolved.toUri(), intent.type)
                return true
            }
        }

        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                val resolved = resolveUrl(context, sharedText)
                if (resolved != null) {
                    intent.putExtra(Intent.EXTRA_TEXT, resolved)
                    return true
                }
            }
        }

        return false
    }
}

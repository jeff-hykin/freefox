/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.freenet

import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.mozilla.fenix.R

/**
 * Persists and edits FreeFox's Freenet relay/gateway configuration in Fenix's default
 * SharedPreferences, keeping upstream Settings.kt untouched for conflict-free updates.
 */
object FreenetSettings {

    private const val PREF_KEY_RELAY_URL = "pref_key_freenet_relay"

    fun getRelayUrl(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        val saved = prefs.getString(PREF_KEY_RELAY_URL, null)
        return FreenetUrlResolver.normalizeRelayBaseUrl(saved)
    }

    fun setRelayUrl(context: Context, rawUrl: String) {
        val normalized = FreenetUrlResolver.normalizeRelayBaseUrl(rawUrl)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        prefs.edit().putString(PREF_KEY_RELAY_URL, normalized).apply()
    }

    fun resetRelayUrl(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        prefs.edit().remove(PREF_KEY_RELAY_URL).apply()
        return FreenetUrlResolver.DEFAULT_RELAY_URL
    }

    /**
     * Shows a dialog allowing the user to configure their Freenet relay/gateway URL
     * (e.g. `https://web.freenet.org`, a self-hosted `--hosted-mode` gateway, or a local
     * on-device node at `http://127.0.0.1:7509`).
     */
    fun showRelayDialog(
        context: Context,
        onUpdated: (String) -> Unit,
    ) {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            hint = FreenetUrlResolver.DEFAULT_RELAY_URL
            setText(getRelayUrl(context))
            setSelection(text.length)
        }

        val horizontalPadding = (24 * context.resources.displayMetrics.density).toInt()
        val verticalPadding = (8 * context.resources.displayMetrics.density).toInt()
        val container = FrameLayout(context).apply {
            setPadding(horizontalPadding, verticalPadding, horizontalPadding, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.preferences_freenet_relay)
            .setMessage(R.string.preferences_freenet_relay_dialog_message)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                setRelayUrl(context, input.text.toString())
                val updated = getRelayUrl(context)
                onUpdated(updated)
                Toast.makeText(
                    context,
                    context.getString(R.string.preferences_freenet_relay_saved, updated),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setNeutralButton(R.string.preferences_freenet_relay_reset) { _, _ ->
                val reset = resetRelayUrl(context)
                onUpdated(reset)
                Toast.makeText(
                    context,
                    context.getString(R.string.preferences_freenet_relay_saved, reset),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

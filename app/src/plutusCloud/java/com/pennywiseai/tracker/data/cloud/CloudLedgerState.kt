package com.pennywiseai.tracker.data.cloud

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

internal data class LedgerConsent(val uid: String?, val publisher: String?, val generation: String?) {
    val enabled get() = uid != null && publisher != null && generation != null
}

/** Separate device-local consent; no credentials or financial records in preferences. */
internal class CloudLedgerState(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("plutus_live_ledger_v1", Context.MODE_PRIVATE)

    fun consent() = synchronized(lock) {
        LedgerConsent(prefs.getString("uid", null), prefs.getString("publisher", null), prefs.getString("generation", null))
    }

    fun enable(uid: String) = synchronized(lock) {
        check(prefs.edit().putString("uid", uid)
            .putString("publisher", consent().publisher ?: UUID.randomUUID().toString())
            .putString("generation", UUID.randomUUID().toString()).putString("status", "waiting").remove("saved").commit())
    }

    fun pause() = synchronized(lock) {
        check(prefs.edit().remove("generation").putString("status", "off").commit())
    }

    fun isCurrent(lease: LedgerConsent) = lease.enabled && consent() == lease
    fun status() = prefs.getString("status", "off") ?: "off"
    fun savedAt() = prefs.getLong("saved", 0L)

    fun update(lease: LedgerConsent, status: String, savedAt: Long? = null, pause: Boolean = false) = synchronized(lock) {
        if (isCurrent(lease)) {
            val edit = prefs.edit().putString("status", status)
            if (savedAt != null) edit.putLong("saved", savedAt)
            if (pause) edit.remove("generation")
            check(edit.commit())
        }
    }

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object { private val lock = Any() }
}

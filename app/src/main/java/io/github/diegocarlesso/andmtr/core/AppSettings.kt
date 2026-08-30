package io.github.diegocarlesso.andmtr.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Options and the host history, kept the way WinMTR keeps them between runs. */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("andmtr", Context.MODE_PRIVATE)

    fun load(): MtrConfig = MtrConfig(
        intervalMs = prefs.getInt(KEY_INTERVAL, 1000),
        pingSizeBytes = prefs.getInt(KEY_SIZE, 64),
        maxHops = prefs.getInt(KEY_MAX_HOPS, 30),
        timeoutMs = prefs.getInt(KEY_TIMEOUT, 3000),
        resolveNames = prefs.getBoolean(KEY_RESOLVE, true),
        onlineLookups = prefs.getBoolean(KEY_LOOKUPS, true),
        mode = runCatching { ProbeMode.valueOf(prefs.getString(KEY_MODE, null) ?: "") }
            .getOrDefault(ProbeMode.ICMP),
        ipVersion = runCatching { IpVersion.valueOf(prefs.getString(KEY_IP_VERSION, null) ?: "") }
            .getOrDefault(IpVersion.AUTO),
        maxLru = prefs.getInt(KEY_MAX_LRU, 10),
    ).sanitized()

    fun save(config: MtrConfig) {
        prefs.edit {
            putInt(KEY_INTERVAL, config.intervalMs)
            putInt(KEY_SIZE, config.pingSizeBytes)
            putInt(KEY_MAX_HOPS, config.maxHops)
            putInt(KEY_TIMEOUT, config.timeoutMs)
            putBoolean(KEY_RESOLVE, config.resolveNames)
            putBoolean(KEY_LOOKUPS, config.onlineLookups)
            putString(KEY_MODE, config.mode.name)
            putString(KEY_IP_VERSION, config.ipVersion.name)
            putInt(KEY_MAX_LRU, config.maxLru)
        }
    }

    fun history(): List<String> = prefs.getString(KEY_HISTORY, "")
        .orEmpty()
        .split('\n')
        .filter { it.isNotBlank() }

    fun remember(host: String, limit: Int): List<String> {
        val entry = host.trim()
        if (entry.isEmpty()) return history()
        val updated = (listOf(entry) + history().filterNot { it.equals(entry, ignoreCase = true) })
            .take(limit)
        prefs.edit { putString(KEY_HISTORY, updated.joinToString("\n")) }
        return updated
    }

    fun clearHistory() {
        prefs.edit { remove(KEY_HISTORY) }
    }

    private companion object {
        const val KEY_INTERVAL = "interval_ms"
        const val KEY_SIZE = "ping_size"
        const val KEY_MAX_HOPS = "max_hops"
        const val KEY_TIMEOUT = "timeout_ms"
        const val KEY_RESOLVE = "resolve_names"
        const val KEY_LOOKUPS = "online_lookups"
        const val KEY_MODE = "probe_mode"
        const val KEY_IP_VERSION = "ip_version"
        const val KEY_MAX_LRU = "max_lru"
        const val KEY_HISTORY = "host_history"
    }
}

package com.niku.app.data

import android.content.Context

/**
 * Key-value persistence abstraction so JVM unit tests can test full state round-trips
 * using [InMemoryPersistenceStore] without Android Context.
 */
interface PersistenceStore {
    fun readString(key: String): String?
    fun writeString(key: String, value: String)
    fun remove(key: String)
}

class InMemoryPersistenceStore : PersistenceStore {
    private val map = linkedMapOf<String, String>()

    override fun readString(key: String): String? = map[key]

    override fun writeString(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }

    fun clear() {
        map.clear()
    }
}

class SharedPreferencesPersistenceStore(
    context: Context,
    prefsName: String = "niku_app_state"
) : PersistenceStore {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun readString(key: String): String? = prefs.getString(key, null)

    override fun writeString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

object NikuCacheManager {
    fun computeLocalCacheBytes(context: Context): Long {
        val dir = context.cacheDir ?: return 0L
        return directorySize(dir)
    }

    fun clearLocalCache(context: Context): Boolean {
        val dir = context.cacheDir ?: return true
        return dir.listFiles()?.all { deleteRecursively(it) } ?: true
    }

    private fun directorySize(file: java.io.File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySize(it) } ?: 0L
    }

    private fun deleteRecursively(file: java.io.File): Boolean {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it) }
        }
        return file.delete()
    }

    fun formatByteCount(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(java.util.Locale.US, "%.2f GB", gb)
    }
}

package com.niku.app.widgets

import android.content.Context
import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.SharedPreferencesPersistenceStore
import com.niku.app.util.DateMath

object WidgetPrefsStore {

    private const val CONFIG_PREFS_NAME = "niku_widget_configs"
    private const val KEY_PREFIX = "widget_config_"

    fun readSnapshot(context: Context): WidgetSnapshot? {
        val store = SharedPreferencesPersistenceStore(context.applicationContext)
        val raw = store.readString(WidgetSnapshotCodec.STORAGE_KEY)
        return WidgetSnapshotCodec.decode(raw)
    }

    fun readOrBootstrapSnapshot(context: Context, nowMillis: Long = System.currentTimeMillis()): WidgetSnapshot {
        val existing = readSnapshot(context)
        if (existing != null && !existing.isStale(nowMillis)) {
            return existing
        }
        val appContext = context.applicationContext
        val store = SharedPreferencesPersistenceStore(appContext)
        val persisted = PersistedStateCodec.decode(store.readString(PersistedStateCodec.STORAGE_KEY))
        val academicSnapshot = DemoAcademicRepository().loadSnapshot(nowMillis)
        return WidgetSnapshotBuilder.build(
            snapshot = academicSnapshot,
            persisted = persisted,
            nowMillis = nowMillis,
            timeZone = DateMath.defaultTimeZone()
        ).also { writeSnapshot(appContext, it) }
    }

    fun writeSnapshot(context: Context, snapshot: WidgetSnapshot) {
        val store = SharedPreferencesPersistenceStore(context.applicationContext)
        store.writeString(WidgetSnapshotCodec.STORAGE_KEY, WidgetSnapshotCodec.encode(snapshot))
    }

    fun readConfig(context: Context, appWidgetId: Int, defaultKind: WidgetKind): WidgetConfig {
        val prefs = context.applicationContext.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_PREFIX$appWidgetId", null)
        return WidgetSnapshotCodec.decodeConfig(raw) ?: WidgetConfig(
            widgetId = appWidgetId,
            kind = defaultKind
        )
    }

    fun writeConfig(context: Context, config: WidgetConfig) {
        val prefs = context.applicationContext.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$KEY_PREFIX${config.widgetId}", WidgetSnapshotCodec.encodeConfig(config)).apply()
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        val prefs = context.applicationContext.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_PREFIX$appWidgetId").apply()
    }
}

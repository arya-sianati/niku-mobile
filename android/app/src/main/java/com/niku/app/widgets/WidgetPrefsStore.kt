package com.niku.app.widgets

import android.content.Context
import com.niku.app.data.SharedPreferencesPersistenceStore

object WidgetPrefsStore {

    private const val CONFIG_PREFS_NAME = "niku_widget_configs"
    private const val KEY_PREFIX = "widget_config_"

    fun readSnapshot(context: Context): WidgetSnapshot? {
        val store = SharedPreferencesPersistenceStore(context.applicationContext)
        val raw = store.readString(WidgetSnapshotCodec.STORAGE_KEY)
        return WidgetSnapshotCodec.decode(raw)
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

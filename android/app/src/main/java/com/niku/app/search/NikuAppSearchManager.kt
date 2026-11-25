package com.niku.app.search

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.appsearch.app.AppSearchSchema
import androidx.appsearch.app.AppSearchSession
import androidx.appsearch.app.GenericDocument
import androidx.appsearch.app.PutDocumentsRequest
import androidx.appsearch.app.SetSchemaRequest
import androidx.appsearch.localstorage.LocalStorage
import androidx.appsearch.platformstorage.PlatformStorage
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.niku.app.MainActivity
import com.niku.app.R
import com.niku.app.data.AcademicSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android device search & shortcuts adapter:
 * - Uses AppSearch 1.1.0-alpha03 (compileSdk 34 compatible) for local indexing (+ optional API 31+ platform storage)
 * - Uses ShortcutManagerCompat dynamic shortcuts for API 25+ launcher/system search bars
 * - Strictly honors Settings "Device Search Indexing" opt-out toggle and the conservative non-sensitive allowlist
 */
object NikuAppSearchManager {

    const val ACTION_OPEN_SEARCH_URI = "com.niku.app.action.OPEN_SEARCH_URI"
    const val EXTRA_SEARCH_URI = "com.niku.app.extra.SEARCH_URI"

    private const val DB_NAME = "niku_device_search_v1"
    private const val NAMESPACE = "niku"
    private const val SCHEMA_TYPE = "NikuSearchItem"

    private val itemSchema: AppSearchSchema by lazy {
        AppSearchSchema.Builder(SCHEMA_TYPE)
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("title")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("subtitle")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("keywords")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_REPEATED)
                    .setTokenizerType(AppSearchSchema.StringPropertyConfig.TOKENIZER_TYPE_PLAIN)
                    .setIndexingType(AppSearchSchema.StringPropertyConfig.INDEXING_TYPE_PREFIXES)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("deepLinkUri")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .build()
            )
            .addProperty(
                AppSearchSchema.StringPropertyConfig.Builder("entityKind")
                    .setCardinality(AppSearchSchema.PropertyConfig.CARDINALITY_OPTIONAL)
                    .build()
            )
            .build()
    }

    suspend fun syncDeviceSearch(
        context: Context,
        snapshot: AcademicSnapshot,
        enabled: Boolean
    ) = withContext(Dispatchers.IO) {
        if (!enabled) {
            purgeAll(context)
            return@withContext
        }
        val records = NikuSearchEngine.buildSpotlightAllowlist(snapshot)
        publishDynamicShortcuts(context, records)
        runCatching {
            val session = createLocalSession(context)
            try {
                upsertRecords(session, records)
            } finally {
                session.close()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val platformSession = createPlatformSession(context)
                try {
                    upsertRecords(platformSession, records)
                } finally {
                    platformSession.close()
                }
            }
        }
    }

    suspend fun purgeAll(context: Context) = withContext(Dispatchers.IO) {
        runCatching { ShortcutManagerCompat.removeAllDynamicShortcuts(context) }
        runCatching {
            val session = createLocalSession(context)
            try {
                val clearReq = SetSchemaRequest.Builder()
                    .setForceOverride(true)
                    .build()
                session.setSchemaAsync(clearReq).get()
            } finally {
                session.close()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val platformSession = createPlatformSession(context)
                try {
                    val clearReq = SetSchemaRequest.Builder()
                        .setForceOverride(true)
                        .build()
                    platformSession.setSchemaAsync(clearReq).get()
                } finally {
                    platformSession.close()
                }
            }
        }
    }

    private fun createLocalSession(context: Context): AppSearchSession {
        val searchContext = LocalStorage.SearchContext.Builder(context.applicationContext, DB_NAME).build()
        return LocalStorage.createSearchSessionAsync(searchContext).get()
    }

    private fun createPlatformSession(context: Context): AppSearchSession {
        val searchContext = PlatformStorage.SearchContext.Builder(context.applicationContext, DB_NAME).build()
        return PlatformStorage.createSearchSessionAsync(searchContext).get()
    }

    private fun upsertRecords(
        session: AppSearchSession,
        records: List<SpotlightAllowlistRecord>
    ) {
        val setSchemaRequest = SetSchemaRequest.Builder()
            .addSchemas(itemSchema)
            .setForceOverride(true)
            .build()
        session.setSchemaAsync(setSchemaRequest).get()

        if (records.isEmpty()) return
        val docs = records.map { rec ->
            GenericDocument.Builder<GenericDocument.Builder<*>>(NAMESPACE, rec.uniqueId, SCHEMA_TYPE)
                .setPropertyString("title", rec.title)
                .setPropertyString("subtitle", rec.subtitle)
                .setPropertyString("keywords", *rec.keywords.toTypedArray())
                .setPropertyString("deepLinkUri", rec.deepLinkUri)
                .setPropertyString("entityKind", rec.entityKind.name)
                .build()
        }
        val putReq = PutDocumentsRequest.Builder()
            .addGenericDocuments(docs)
            .build()
        session.putAsync(putReq).get()
    }

    private fun publishDynamicShortcuts(
        context: Context,
        records: List<SpotlightAllowlistRecord>
    ) {
        runCatching {
            val maxAllowed = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context)
                .coerceIn(1, 5)
            // Prioritize courses and primary discussion topics / key syllabus items for launcher shortcuts
            val prioritized = records
                .filter {
                    it.entityKind == SearchEntityKind.COURSE ||
                        it.entityKind == SearchEntityKind.PDF_DOCUMENT ||
                        it.entityKind == SearchEntityKind.ACTIVITY
                }
                .take(maxAllowed)

            val shortcuts = prioritized.map { rec ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = ACTION_OPEN_SEARCH_URI
                    putExtra(EXTRA_SEARCH_URI, rec.deepLinkUri)
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                ShortcutInfoCompat.Builder(context, "niku_sc_${rec.uniqueId}")
                    .setShortLabel(rec.title.take(24))
                    .setLongLabel(rec.title.take(64))
                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(intent)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }
}

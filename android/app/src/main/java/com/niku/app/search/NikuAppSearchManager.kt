package com.niku.app.search

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.appsearch.app.AppSearchSchema
import androidx.appsearch.app.AppSearchSession
import androidx.appsearch.app.GenericDocument
import androidx.appsearch.app.PutDocumentsRequest
import androidx.appsearch.app.RemoveByDocumentIdRequest
import androidx.appsearch.app.SearchSpec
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Android device search & shortcuts adapter:
 * - Uses AppSearch 1.1.0-alpha03 (compileSdk 34 compatible) for local indexing (+ optional API 31+ platform storage)
 * - Uses ShortcutManagerCompat dynamic shortcuts for API 25+ launcher/system search bars
 * - Delegates all sync/purge lifecycle operations to [DeviceSearchSyncCoordinator] for strict
 *   serialization, generation guarding, and stale-document cleanup
 * - Strictly honors Settings "Device Search Indexing" opt-out toggle and the conservative non-sensitive allowlist
 */
object NikuAppSearchManager {

    const val ACTION_OPEN_SEARCH_URI = "com.niku.app.action.OPEN_SEARCH_URI"
    const val EXTRA_SEARCH_URI = "com.niku.app.extra.SEARCH_URI"

    private const val DB_NAME = "niku_device_search_v1"
    private const val NAMESPACE = DeviceSearchSyncCoordinator.DEFAULT_NAMESPACE
    private const val SCHEMA_TYPE = "NikuSearchItem"
    private const val QUERY_PAGE_SIZE = 50

    private val coordinatorLock = Any()

    @Volatile
    private var coordinatorInstance: DeviceSearchSyncCoordinator? = null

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
    ) {
        getOrCreateCoordinator(context).sync(snapshot = snapshot, enabled = enabled)
    }

    suspend fun purgeAll(context: Context) {
        getOrCreateCoordinator(context).purgeAll()
    }

    private fun getOrCreateCoordinator(context: Context): DeviceSearchSyncCoordinator {
        coordinatorInstance?.let { return it }
        return synchronized(coordinatorLock) {
            coordinatorInstance ?: run {
                val appContext = context.applicationContext
                val localBackend = AppSearchSessionBackend { createLocalSession(appContext) }
                val platformBackend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AppSearchSessionBackend { createPlatformSession(appContext) }
                } else {
                    null
                }
                val shortcutBackend = AndroidShortcutBackend(appContext)
                DeviceSearchSyncCoordinator(
                    localBackend = localBackend,
                    platformBackend = platformBackend,
                    shortcutBackend = shortcutBackend,
                    namespace = NAMESPACE
                ).also { coordinatorInstance = it }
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

    /**
     * Runs each discrete AppSearch operation in [Dispatchers.IO] + [NonCancellable] so an already
     * executing future finishes before the coordinator mutex is released, preventing overlapping
     * sessions while allowing [DeviceSearchSyncCoordinator] to abort immediately between steps.
     */
    private class AppSearchSessionBackend(
        private val sessionFactory: () -> AppSearchSession
    ) : DeviceSearchBackend {

        override suspend fun queryExistingIds(namespace: String): Set<String> =
            withContext(Dispatchers.IO + NonCancellable) {
                sessionFactory().use { session ->
                    val namespaces = session.getNamespacesAsync().get()
                    if (namespace !in namespaces) {
                        return@withContext emptySet()
                    }
                    val searchSpec = SearchSpec.Builder()
                        .addFilterNamespaces(namespace)
                        .setResultCountPerPage(QUERY_PAGE_SIZE)
                        .build()
                    val existingIds = LinkedHashSet<String>()
                    val searchResults = session.search("", searchSpec)
                    try {
                        while (true) {
                            val page = searchResults.getNextPageAsync().get()
                            if (page.isEmpty()) break
                            for (result in page) {
                                existingIds.add(result.genericDocument.id)
                            }
                        }
                    } finally {
                        searchResults.close()
                    }
                    existingIds
                }
            }

        override suspend fun removeIds(namespace: String, ids: Set<String>) {
            if (ids.isEmpty()) return
            withContext(Dispatchers.IO + NonCancellable) {
                sessionFactory().use { session ->
                    val removeReq = RemoveByDocumentIdRequest.Builder(namespace)
                        .addIds(ids)
                        .build()
                    session.removeAsync(removeReq).get()
                }
            }
        }

        override suspend fun upsertRecords(
            namespace: String,
            records: List<SpotlightAllowlistRecord>
        ) {
            withContext(Dispatchers.IO + NonCancellable) {
                sessionFactory().use { session ->
                    val setSchemaRequest = SetSchemaRequest.Builder()
                        .addSchemas(itemSchema)
                        .setForceOverride(true)
                        .build()
                    session.setSchemaAsync(setSchemaRequest).get()

                    if (records.isEmpty()) return@withContext
                    val docs = records.map { rec ->
                        GenericDocument.Builder<GenericDocument.Builder<*>>(
                            namespace,
                            rec.uniqueId,
                            SCHEMA_TYPE
                        )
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
            }
        }

        override suspend fun purgeAll(namespace: String) {
            withContext(Dispatchers.IO + NonCancellable) {
                sessionFactory().use { session ->
                    runCatching {
                        val removeAllSpec = SearchSpec.Builder()
                            .addFilterNamespaces(namespace)
                            .build()
                        session.removeAsync("", removeAllSpec).get()
                    }
                    val clearReq = SetSchemaRequest.Builder()
                        .setForceOverride(true)
                        .build()
                    session.setSchemaAsync(clearReq).get()
                }
            }
        }
    }

    private class AndroidShortcutBackend(
        private val appContext: Context
    ) : ShortcutBackend {

        override suspend fun publishShortcuts(records: List<SpotlightAllowlistRecord>) {
            withContext(Dispatchers.IO + NonCancellable) {
                val maxAllowed = ShortcutManagerCompat.getMaxShortcutCountPerActivity(appContext)
                    .coerceIn(1, 5)
                // Pixel Launcher visually displays up to 4 items even when getMaxShortcutCountPerActivity
                // reports 5, so reserve all 4 visible slots for static System Shortcuts while keeping
                // AppSearch document indexing active.
                val dynamicBudget = (maxAllowed - 5).coerceAtLeast(0)
                if (dynamicBudget == 0) {
                    ShortcutManagerCompat.removeAllDynamicShortcuts(appContext)
                    return@withContext
                }
                val prioritized = records
                    .filter {
                        it.entityKind == SearchEntityKind.COURSE ||
                            it.entityKind == SearchEntityKind.PDF_DOCUMENT ||
                            it.entityKind == SearchEntityKind.ACTIVITY
                    }
                    .take(dynamicBudget)

                if (prioritized.isEmpty()) {
                    ShortcutManagerCompat.removeAllDynamicShortcuts(appContext)
                    return@withContext
                }

                val shortcuts = prioritized.map { rec ->
                    val intent = Intent(appContext, MainActivity::class.java).apply {
                        action = ACTION_OPEN_SEARCH_URI
                        putExtra(EXTRA_SEARCH_URI, rec.deepLinkUri)
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    ShortcutInfoCompat.Builder(appContext, "niku_sc_${rec.uniqueId}")
                        .setShortLabel(rec.title.take(24))
                        .setLongLabel(rec.title.take(64))
                        .setIcon(IconCompat.createWithResource(appContext, R.mipmap.ic_launcher))
                        .setIntent(intent)
                        .build()
                }
                ShortcutManagerCompat.setDynamicShortcuts(appContext, shortcuts)
            }
        }

        override suspend fun clearAllShortcuts() {
            withContext(Dispatchers.IO + NonCancellable) {
                ShortcutManagerCompat.removeAllDynamicShortcuts(appContext)
            }
        }
    }
}

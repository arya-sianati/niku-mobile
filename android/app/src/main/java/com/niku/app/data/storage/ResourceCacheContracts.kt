package com.niku.app.data.storage

import com.niku.app.model.ContentType
import com.niku.app.model.DataStorageSettings
import com.niku.app.model.MaxCacheTier
import com.niku.app.model.ResourceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.InputStream
import kotlin.math.max

data class CacheScopeKey(
    val accountId: String = DEFAULT_ACCOUNT_ID,
    val institutionId: String = DEFAULT_INSTITUTION_ID,
    val courseId: String
) {
    fun relativeDirectory(): String =
        "${sanitizeSegment(accountId)}/${sanitizeSegment(institutionId)}/${sanitizeSegment(courseId)}"

    companion object {
        const val DEFAULT_ACCOUNT_ID = "demo_jordan_patel"
        const val DEFAULT_INSTITUTION_ID = "ucm"

        fun sanitizeSegment(raw: String): String {
            var cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
            while (cleaned.contains("..")) {
                cleaned = cleaned.replace("..", "_")
            }
            cleaned = cleaned.trimStart('.')
            return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "default" else cleaned
        }

        fun sanitizeExtension(raw: String): String =
            raw.trim().trimStart('.').replace(Regex("[^a-zA-Z0-9]"), "").ifEmpty { "bin" }
    }
}

data class CachedResourceEntry(
    val resourceId: String,
    val scope: CacheScopeKey,
    val category: ResourceCategory,
    val versionToken: String,
    val expectedBytes: Long?,
    val actualBytes: Long,
    val sha256Hex: String?,
    val relativePath: String,
    val createdAtMillis: Long,
    val lastAccessedAtMillis: Long,
    val isPdf: Boolean,
    val revoked: Boolean = false
)

enum class NetworkKind {
    OFFLINE,
    WIFI,
    CELLULAR
}

data class NetworkState(
    val kind: NetworkKind,
    val isMetered: Boolean = kind != NetworkKind.WIFI
)

interface NetworkMonitor {
    val currentState: NetworkState
    val stateFlow: StateFlow<NetworkState>
}

class MutableFakeNetworkMonitor(
    initial: NetworkState = NetworkState(NetworkKind.WIFI, isMetered = false)
) : NetworkMonitor {
    private val _state = MutableStateFlow(initial)
    override val stateFlow: StateFlow<NetworkState> = _state.asStateFlow()
    override val currentState: NetworkState get() = _state.value

    fun setState(state: NetworkState) {
        _state.value = state
    }
}

interface DiskSpaceProvider {
    fun availableBytes(): Long
}

class FakeDiskSpaceProvider(var bytes: Long = 8L * 1024L * 1024L * 1024L) : DiskSpaceProvider {
    override fun availableBytes(): Long = bytes
}

interface CacheClock {
    fun nowMillis(): Long
}

object SystemCacheClock : CacheClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

class FakeCacheClock(var currentMillis: Long = 1_700_000_000_000L) : CacheClock {
    override fun nowMillis(): Long = currentMillis
    fun advanceBy(deltaMillis: Long) {
        currentMillis += deltaMillis
    }
}

enum class TransferFailureReason {
    TRANSIENT,
    CANCELLED,
    ACCESS_REVOKED,
    SIZE_LIMIT_EXCEEDED,
    INSUFFICIENT_SPACE,
    INTEGRITY_MISMATCH,
    DISABLED_BY_POLICY
}

class ResourceTransferException(
    val reason: TransferFailureReason,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

data class ResourceTransferRequest(
    val resourceId: String,
    val scope: CacheScopeKey,
    val category: ResourceCategory,
    val versionToken: String,
    val fileExtension: String,
    val isPdf: Boolean = category == ResourceCategory.DOCUMENTS && fileExtension.equals("pdf", ignoreCase = true),
    val expectedBytes: Long? = null,
    val expectedSha256Hex: String? = null,
    val isAutoDownload: Boolean = false,
    val isTermArchived: Boolean = false
) {
    fun dedupeKey(): String = "${scope.relativeDirectory()}::${resourceId}::${versionToken}"
}

data class ResourceStreamPayload(
    val inputStream: InputStream,
    val expectedBytes: Long? = null,
    val sha256Hex: String? = null
)

interface ResourceTransport {
    suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload
}

data class ClearCacheResult(
    val deletedBytes: Long,
    val deletedCount: Int,
    val protectedBytes: Long,
    val protectedCount: Int
)

data class StorageBreakdown(
    val totalBytes: Long,
    val byCategoryBytes: Map<ResourceCategory, Long>,
    val byCourseBytes: Map<String, Long>,
    val protectedBytes: Long,
    val protectedCount: Int
)

object ResourceCategoryMapper {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg")
    private val DOCUMENT_EXTENSIONS = setOf("pdf", "doc", "docx", "txt", "md", "rtf", "ppt", "pptx", "xls", "xlsx", "csv")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "mkv", "avi")

    fun fromContentType(type: ContentType, fileExtensionOrUrl: String? = null): ResourceCategory {
        val ext = extractExtension(fileExtensionOrUrl)
        if (ext != null) {
            if (ext in IMAGE_EXTENSIONS) return ResourceCategory.IMAGES
            if (ext in VIDEO_EXTENSIONS) return ResourceCategory.VIDEOS
            if (ext in DOCUMENT_EXTENSIONS) return ResourceCategory.DOCUMENTS
        }
        return when (type) {
            ContentType.PDF, ContentType.DOCUMENT, ContentType.READING -> ResourceCategory.DOCUMENTS
            ContentType.VIDEO -> ResourceCategory.VIDEOS
            ContentType.WEB_LINK, ContentType.QUIZ_LINK -> ResourceCategory.OTHER
        }
    }

    fun fromExtension(fileNameOrUrl: String?): ResourceCategory {
        val ext = extractExtension(fileNameOrUrl) ?: return ResourceCategory.OTHER
        return when (ext) {
            in IMAGE_EXTENSIONS -> ResourceCategory.IMAGES
            in VIDEO_EXTENSIONS -> ResourceCategory.VIDEOS
            in DOCUMENT_EXTENSIONS -> ResourceCategory.DOCUMENTS
            else -> ResourceCategory.OTHER
        }
    }

    private fun extractExtension(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.substringBefore('?').substringBefore('#').trim()
        val dot = clean.lastIndexOf('.')
        if (dot < 0 || dot == clean.lastIndex) return null
        return clean.substring(dot + 1).lowercase()
    }
}

object CachePolicyEvaluator {
    const val DEFAULT_MIN_FREE_HEADROOM_BYTES: Long = 250L * 1024L * 1024L

    fun effectiveMaxCacheBytes(
        tier: MaxCacheTier,
        availableDiskBytes: Long,
        currentCacheBytes: Long,
        minHeadroomBytes: Long = DEFAULT_MIN_FREE_HEADROOM_BYTES
    ): Long {
        val diskCap = max(0L, availableDiskBytes - minHeadroomBytes + currentCacheBytes)
        val tierCap = tier.maxBytes ?: return diskCap
        return minOf(tierCap, diskCap)
    }

    fun activeAutoDownloadLimitBytes(
        settings: DataStorageSettings,
        category: ResourceCategory,
        networkState: NetworkState
    ): Long? {
        return when {
            networkState.kind == NetworkKind.OFFLINE -> null
            networkState.kind == NetworkKind.WIFI && !networkState.isMetered -> {
                if (!settings.wifiAutoDownloadEnabled) null
                else settings.limitBytesFor(category, onWifi = true).takeIf { it > 0L }
            }
            else -> {
                if (!settings.mobileAutoDownloadEnabled) null
                else settings.limitBytesFor(category, onWifi = false).takeIf { it > 0L }
            }
        }
    }

    fun canProceedAutoDownload(
        request: ResourceTransferRequest,
        settings: DataStorageSettings,
        networkState: NetworkState
    ): Boolean {
        if (request.isTermArchived) return false
        val limit = activeAutoDownloadLimitBytes(settings, request.category, networkState) ?: return false
        val expected = request.expectedBytes
        if (expected != null && expected > limit) return false
        return true
    }
}

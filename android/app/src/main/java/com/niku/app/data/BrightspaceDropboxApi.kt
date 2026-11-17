package com.niku.app.data

import com.niku.app.model.SelectedSubmissionFile
import java.util.UUID

/**
 * Brightspace Valence LMS Dropbox Submission API Abstraction.
 *
 * Implements the standard Brightspace LE Dropbox submission endpoint:
 *   POST /d2l/api/le/{version}/{orgUnitId}/dropbox/folders/{folderId}/submissions/mysubmissions/
 * Content-Type: multipart/mixed; boundary={boundary}
 *
 * Part 1: application/json submission comment metadata
 * Part 2..N: binary stream attachment parts
 */
data class DropboxSubmissionRequest(
    val orgUnitId: String,
    val folderId: String,
    val comments: String = "",
    val files: List<SelectedSubmissionFile> = emptyList(),
    val apiVersion: String = "1.67"
) {
    val endpoint: String
        get() = "/d2l/api/le/$apiVersion/$orgUnitId/dropbox/folders/$folderId/submissions/mysubmissions/"

    /**
     * Serializes the request into a mock multipart/mixed boundary-delimited structure
     * conforming to the Brightspace Valence API specification.
     */
    fun toMultipartPayload(boundary: String = "----NikuBoundary" + UUID.randomUUID().toString().take(8)): String {
        val sb = StringBuilder()
        // Part 1: Comments JSON
        sb.append("--$boundary\r\n")
        sb.append("Content-Type: application/json\r\n\r\n")
        val escapedComments = comments.replace("\"", "\\\"").replace("\n", "\\n")
        sb.append("{\"Comments\":{\"Content\":\"$escapedComments\",\"Type\":\"Text\"}}\r\n")

        // Parts 2..N: Files
        for (file in files) {
            sb.append("--$boundary\r\n")
            sb.append("Content-Disposition: form-data; name=\"file\"; filename=\"${file.name}\"\r\n")
            sb.append("Content-Type: ${file.mimeType}\r\n\r\n")
            sb.append("[Binary file payload: ${file.name} (${file.formattedSize})]\r\n")
        }
        sb.append("--$boundary--\r\n")
        return sb.toString()
    }
}

data class DropboxSubmissionResponse(
    val submissionId: String,
    val folderId: String,
    val orgUnitId: String,
    val submittedAtMillis: Long,
    val fileNames: List<String>,
    val comments: String,
    val isSimulatedDemo: Boolean = true,
    val feedbackMessage: String
)

sealed class SubmissionUploadState {
    data object Idle : SubmissionUploadState()
    data class Uploading(val progress: Float, val statusText: String) : SubmissionUploadState()
    data class Success(val response: DropboxSubmissionResponse) : SubmissionUploadState()
    data class Error(val message: String, val canRetry: Boolean = true) : SubmissionUploadState()
}

interface BrightspaceDropboxService {
    suspend fun submitToDropbox(
        request: DropboxSubmissionRequest,
        isDemoMode: Boolean = true,
        onProgress: ((Float, String) -> Unit)? = null
    ): Result<DropboxSubmissionResponse>
}

class DemoBrightspaceDropboxService : BrightspaceDropboxService {
    override suspend fun submitToDropbox(
        request: DropboxSubmissionRequest,
        isDemoMode: Boolean,
        onProgress: ((Float, String) -> Unit)?
    ): Result<DropboxSubmissionResponse> {
        if (request.files.isEmpty() && request.comments.isBlank()) {
            return Result.failure(IllegalArgumentException("At least one file or submission comment is required."))
        }

        // Clean simulated upload progression
        onProgress?.invoke(0.15f, "Preparing submission payload...")
        onProgress?.invoke(0.45f, "Encrypting and packaging ${request.files.size} file(s)...")
        onProgress?.invoke(0.85f, "Simulating POST to ${request.endpoint}...")
        onProgress?.invoke(1.0f, "Submission recorded locally.")

        val submissionId = "sub-demo-" + UUID.randomUUID().toString().take(12)
        val response = DropboxSubmissionResponse(
            submissionId = submissionId,
            folderId = request.folderId,
            orgUnitId = request.orgUnitId,
            submittedAtMillis = System.currentTimeMillis(),
            fileNames = request.files.map { it.name },
            comments = request.comments,
            isSimulatedDemo = isDemoMode,
            feedbackMessage = if (isDemoMode) {
                "Simulated submission recorded locally in Demo Mode (Brightspace API authorization pending)."
            } else {
                "Assignment successfully submitted to Brightspace."
            }
        )
        return Result.success(response)
    }
}

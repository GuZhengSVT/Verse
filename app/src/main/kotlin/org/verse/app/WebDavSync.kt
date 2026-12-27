package org.verse.app

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.verse.library.PersonalAssetSync
import org.verse.library.PersonalSnapshot
import org.verse.library.SyncMergeResult
import org.verse.library.VerseLibrary

data class WebDavConfig(
    val serverUrl: String = "",
    val username: String = "",
    val remotePath: String = "/VerseApp/backups",
    val lastSyncedAt: Long = 0L,
)

class WebDavException(message: String) : IOException(message)

/** Only explicit user actions issue requests. Never forward credentials or snapshots to redirects. */
object WebDavSync {
    private const val SNAPSHOT_FILENAME = "verse-personal-v1.json"
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    private fun baseUrl(raw: String): HttpUrl = directHttpUrl(raw)
        ?: throw WebDavException("Use a direct HTTP or HTTPS WebDAV URL without credentials, query parameters or fragments")

    internal fun buildFolderUrls(serverUrl: String, remotePath: String): List<String> {
        val path = baseUrl(serverUrl).newBuilder()
        return remotePath.trim().split('/').filter { it.isNotBlank() }.map { segment ->
            if (segment == "." || segment == "..") throw WebDavException("Invalid WebDAV folder")
            path.addPathSegment(segment).build().toString().trimEnd('/') + "/"
        }
    }

    internal fun buildFileUrl(serverUrl: String, remotePath: String): String {
        val folder = buildFolderUrls(serverUrl, remotePath).lastOrNull()
            ?: (baseUrl(serverUrl).toString().trimEnd('/') + "/")
        return folder + SNAPSHOT_FILENAME
    }

    private fun WebDavConfig.request(password: String, url: String): Request.Builder {
        if (username.isBlank() || password.isBlank()) throw WebDavException("Incomplete WebDAV settings")
        return Request.Builder().url(url)
            .header("Authorization", Credentials.basic(username.trim(), password, Charsets.UTF_8))
            .header("Cache-Control", "no-store")
    }

    private fun Request.Builder.execute() = client.newCall(build()).execute()

    private fun httpError(code: Int): Nothing = throw WebDavException(when (code) {
        401, 403 -> "Authentication or permission denied (HTTP $code)"
        412 -> "Remote snapshot changed. Sync again to merge the new version."
        else -> "WebDAV request failed (HTTP $code)"
    })

    suspend fun testConnection(config: WebDavConfig, password: String): Boolean = withContext(Dispatchers.IO) {
        val url = baseUrl(config.serverUrl).toString().trimEnd('/') + "/"
        config.request(password, url).method("PROPFIND", null).header("Depth", "0").execute().use {
            if (it.code != 207) httpError(it.code)
            true
        }
    }

    private data class Download(val snapshot: PersonalSnapshot?, val condition: Pair<String, String>)

    private fun download(response: Response): Download {
        if (response.code == 404) return Download(null, "If-None-Match" to "*")
        if (response.code != 200) httpError(response.code)
        val etag = response.header("ETag")
        val modified = response.header("Last-Modified")
        val condition = when {
            etag != null && etag.startsWith('"') && etag.endsWith('"') && '"' !in etag.drop(1).dropLast(1) ->
                "If-Match" to etag
            !modified.isNullOrBlank() -> "If-Unmodified-Since" to modified
            else -> throw WebDavException("Remote snapshot lacks a version validator. Upload stopped.")
        }
        val body = response.body ?: throw WebDavException("Empty remote snapshot")
        return Download(SnapshotIo.read(body.byteStream()), condition)
    }

    suspend fun sync(
        library: VerseLibrary,
        config: WebDavConfig,
        password: String,
    ): SyncMergeResult = withContext(Dispatchers.IO) {
        val url = buildFileUrl(config.serverUrl, config.remotePath)
        for (folder in buildFolderUrls(config.serverUrl, config.remotePath)) {
            ensureActive()
            config.request(password, folder).method("MKCOL", null).execute().use {
                // RFC 4918 section 9.3.1 returns 405 for an existing collection.
                if (!it.isSuccessful && it.code != 405) httpError(it.code)
            }
        }
        ensureActive()
        val remote = config.request(password, url).get().header("Accept", "application/json")
            .execute().use { download(it) }
        val local = library.exportPersonalSnapshot()
        val result = remote.snapshot?.let { PersonalAssetSync.merge(local, it) }
            ?: SyncMergeResult(local, local.favorites.size, local.excerpts.size, local.anthologies.size)
        val payload = SnapshotIo.encode(result.snapshot).toRequestBody("application/json; charset=utf-8".toMediaType())
        ensureActive()
        config.request(password, url).put(payload)
            .header(remote.condition.first, remote.condition.second).execute().use {
                if (!it.isSuccessful) httpError(it.code)
            }
        // A failed conditional write leaves Room untouched. Re-read local edits in the transaction.
        remote.snapshot?.let { library.mergePersonalSnapshot(it) } ?: result
    }
}

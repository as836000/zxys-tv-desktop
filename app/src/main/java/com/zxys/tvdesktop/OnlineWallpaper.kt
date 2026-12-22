package com.zxys.tvdesktop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * v0.1.9 online wallpapers from the existing public repo
 * kitsunebishi/Wallpapers (466 jpgs, mostly 4K; Lin chose the ready-made
 * big repo over a self-hosted one). The list comes from the GitHub git-tree
 * API, is cached on disk for a day, and only images up to 12MB are listed
 * (the repo has single files up to 34MB; jsDelivr refuses files over 20MB
 * and old boxes should not pull those anyway). Thumbnails are resized by
 * the wsrv.nl image proxy so the grid never downloads originals; picking
 * one downloads the original (jsDelivr first, raw.githubusercontent as
 * fallback) into the local cache, and the cached copy is used offline.
 */
data class OnlineWallpaper(val name: String, val path: String, val size: Long, val featured: Boolean = false, val title: String = "")

/** v0.1.10 online dynamic loop from as836000/zxys-wallpapers. */
data class OnlineDynamic(val name: String, val title: String, val poster: String, val size: Long, val name4k: String = "", val size4k: Long = 0)

object OnlineWallpaperStore {
    private const val REPO = "kitsunebishi/Wallpapers"
    // v0.1.10: R2 mirror first so no proxy is needed at home; jsDelivr and
    // gh-proxy are fallbacks only.
    private const val R2 = "https://pub-ef748f44e98d4dc7a41a4af646dfac0f.r2.dev/wallpapers"
    private const val BRANCH = "main"
    private const val MAX_BYTES = 12L * 1024 * 1024
    const val CACHE_LIMIT_BYTES = 200L * 1024 * 1024
    private const val MANIFEST_TTL_MS = 24L * 60 * 60 * 1000

    fun cacheDir(context: Context): File =
        File(context.filesDir, "online_wallpapers").apply { mkdirs() }

    private fun thumbDir(context: Context): File =
        File(context.cacheDir, "online_thumbs").apply { mkdirs() }

    fun cachedFile(context: Context, name: String): File = File(cacheDir(context), name)

    fun isCached(context: Context, name: String): Boolean =
        name.isNotBlank() && cachedFile(context, name).let { it.exists() && it.length() > 0 }

    fun cachedNames(context: Context): Set<String> =
        cacheDir(context).listFiles()?.filter { it.length() > 0 }?.map { it.name }?.toSet()
            ?: emptySet()

    fun cacheBytes(context: Context): Long =
        (cacheDir(context).listFiles()?.sumOf { it.length() } ?: 0L) +
            (thumbDir(context).listFiles()?.sumOf { it.length() } ?: 0L)

    /** Clears downloaded wallpapers and thumbnails, keeping [keepName]. */
    fun clearCache(context: Context, keepName: String?) {
        cacheDir(context).listFiles()?.forEach { if (it.name != keepName) it.delete() }
        thumbDir(context).listFiles()?.forEach { it.delete() }
    }

    private fun manifestFile(context: Context): File =
        File(context.filesDir, "online_manifest.json")

    private fun parseManifest(json: String): List<OnlineWallpaper> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            OnlineWallpaper(o.getString("name"), o.getString("path"), o.optLong("size"), o.optBoolean("featured"), o.optString("title"))
        }
    }

    private fun readCachedManifest(context: Context): List<OnlineWallpaper> =
        runCatching { parseManifest(manifestFile(context).readText()) }.getOrDefault(emptyList())

    /**
     * Wallpaper list: fresh cache first, then GitHub tree API, then stale
     * cache. Throws only when there is no cache and the network fails.
     */
    fun fetchList(context: Context): List<OnlineWallpaper> {
        val mf = manifestFile(context)
        val cached = readCachedManifest(context)
        if (cached.isNotEmpty() && mf.exists() &&
            System.currentTimeMillis() - mf.lastModified() < MANIFEST_TTL_MS
        ) {
            return cached
        }
        // R2 manifest first (no proxy), then jsDelivr/gh-proxy copies of
        // the zxys-wallpapers manifest, then the GitHub tree API.
        for (url in listOf(
            "$R2/manifest.json",
            "https://cdn.jsdelivr.net/gh/as836000/zxys-wallpapers@main/manifest.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/as836000/zxys-wallpapers/main/manifest.json",
        )) {
            runCatching {
                val root = JSONObject(httpGetText(url))
                val arr = root.getJSONArray("static")
                val items = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    OnlineWallpaper(o.getString("name"), o.getString("path"), o.optLong("size"), o.optBoolean("featured"), o.optString("title"))
                }.filter { it.size in 1..MAX_BYTES }
                if (items.isNotEmpty()) {
                    val sorted = items.distinctBy { it.name }
                        .sortedWith(compareByDescending<OnlineWallpaper> { it.featured }.thenBy { it.name })
                    manifestFile(context).writeText(
                        JSONArray().apply {
                            sorted.forEach {
                                put(JSONObject().put("name", it.name).put("path", it.path).put("size", it.size).put("featured", it.featured).put("title", it.title))
                            }
                        }.toString()
                    )
                    return sorted
                }
            }
        }
        return try {
            val body = httpGetText(
                "https://api.github.com/repos/$REPO/git/trees/$BRANCH?recursive=1"
            )
            val tree = JSONObject(body).getJSONArray("tree")
            val items = mutableListOf<OnlineWallpaper>()
            for (i in 0 until tree.length()) {
                val e = tree.getJSONObject(i)
                val path = e.optString("path")
                val size = e.optLong("size")
                if (e.optString("type") == "blob" &&
                    path.startsWith("images/") &&
                    path.lowercase().endsWith(".jpg") &&
                    size in 1..MAX_BYTES
                ) {
                    items.add(OnlineWallpaper(path.substringAfterLast('/'), path, size))
                }
            }
            items.sortBy { it.name }
            if (items.isEmpty()) throw IllegalStateException("在线壁纸列表为空")
            val arr = JSONArray()
            items.forEach {
                arr.put(JSONObject().put("name", it.name).put("path", it.path).put("size", it.size))
            }
            mf.writeText(arr.toString())
            items
        } catch (t: Throwable) {
            if (cached.isNotEmpty()) cached else throw t
        }
    }

    fun thumbUrl(item: OnlineWallpaper, width: Int = 480): String =
        "https://wsrv.nl/?url=cdn.jsdelivr.net/gh/$REPO@$BRANCH/${item.path}" +
            "&w=$width&output=jpg"

    /** Grid thumbnail: disk-cached wsrv resize, never the original. */
    fun loadThumb(context: Context, item: OnlineWallpaper): Bitmap? {
        val f = File(thumbDir(context), item.name)
        if (f.exists() && f.length() > 0) {
            BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        }
        val bytes = runCatching { httpGetBytes("$R2/thumbs/${item.name}") }
            .getOrElse { runCatching { httpGetBytes(thumbUrl(item)) }.getOrNull() } ?: return null
        runCatching { f.writeBytes(bytes) }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    /**
     * Downloads the original into the cache (jsDelivr, then raw). Returns
     * the cached file; an already-cached copy is reused without network.
     */
    fun download(context: Context, item: OnlineWallpaper): File {
        val dest = cachedFile(context, item.name)
        if (dest.exists() && dest.length() > 0 && isDecodableImage(dest)) {
            dest.setLastModified(System.currentTimeMillis())
            return dest
        }
        val urls = listOf(
            "$R2/static/${item.name}",
            "https://cdn.jsdelivr.net/gh/$REPO@$BRANCH/${item.path}",
            "https://gh-proxy.com/https://raw.githubusercontent.com/$REPO/$BRANCH/${item.path}",
            "https://raw.githubusercontent.com/$REPO/$BRANCH/${item.path}",
        )
        var lastError: Throwable? = null
        for (url in urls) {
            try {
                val tmp = File(dest.parentFile, item.name + ".part")
                httpDownloadTo(url, tmp)
                if (!isDecodableImage(tmp)) throw IllegalStateException("下载的图片无法解码")
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                pruneCache(context, keepName = item.name)
                return dest
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("下载失败")
    }

    fun dynamicCacheDir(context: Context): File =
        File(context.filesDir, "online_dynamic").apply { mkdirs() }

    fun dynamicCachedFile(context: Context, name: String): File =
        File(dynamicCacheDir(context), name)

    fun isDynamicCached(context: Context, name: String): Boolean =
        dynamicCachedFile(context, name).let { it.exists() && it.length() > 0 }

    /** Online dynamic poster: disk-cached, R2 first. */
    fun loadDynamicPoster(context: Context, item: OnlineDynamic): Bitmap? {
        if (item.poster.isBlank()) return null
        val f = File(thumbDir(context), item.poster)
        if (f.exists() && f.length() > 0) {
            BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        }
        val bytes = runCatching { httpGetBytes("$R2/dynamic/${item.poster}") }
            .getOrElse {
                runCatching {
                    httpGetBytes("https://cdn.jsdelivr.net/gh/as836000/zxys-wallpapers@main/dynamic/${item.poster}")
                }.getOrNull()
            } ?: return null
        runCatching { f.writeBytes(bytes) }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun dynamicManifestFile(context: Context): File =
        File(context.filesDir, "online_dynamic_manifest.json")

    private fun parseDynamicManifest(json: String): List<OnlineDynamic> {
        val arr = JSONObject(json).getJSONArray("dynamic")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            OnlineDynamic(o.getString("name"), o.optString("title", o.getString("name")),
                o.optString("poster"), o.optLong("size"), o.optString("name4k"), o.optLong("size4k"))
        }
    }

    /** Online dynamic list from the same manifest (R2 first, disk cache fallback). */
    fun fetchDynamicList(context: Context): List<OnlineDynamic> {
        for (url in listOf(
            "$R2/manifest.json",
            "https://cdn.jsdelivr.net/gh/as836000/zxys-wallpapers@main/manifest.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/as836000/zxys-wallpapers/main/manifest.json",
        )) {
            runCatching {
                val body = httpGetText(url)
                val items = parseDynamicManifest(body)
                if (items.isNotEmpty()) {
                    runCatching { dynamicManifestFile(context).writeText(body) }
                    return items
                }
            }
        }
        // Network down: last good list from disk beats an empty page.
        return runCatching {
            parseDynamicManifest(dynamicManifestFile(context).readText())
        }.getOrDefault(emptyList())
    }

    /** Downloads an online dynamic loop into the cache (R2 first). */
    fun downloadDynamic(context: Context, item: OnlineDynamic, use4k: Boolean = false): File {
        val fileName = if (use4k && item.name4k.isNotBlank()) item.name4k else item.name
        val dest = File(dynamicCacheDir(context), fileName)
        if (dest.exists() && dest.length() > 0) return dest
        val urls = listOf(
            "$R2/dynamic/$fileName",
            "https://cdn.jsdelivr.net/gh/as836000/zxys-wallpapers@main/dynamic/$fileName",
            "https://gh-proxy.com/https://raw.githubusercontent.com/as836000/zxys-wallpapers/main/dynamic/$fileName",
        )
        var lastError: Throwable? = null
        for (url in urls) {
            try {
                val tmp = File(dest.parentFile, fileName + ".part")
                httpDownloadTo(url, tmp)
                if (tmp.length() == 0L) throw IllegalStateException("下载的视频为空")
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
                return dest
            } catch (t: Throwable) { lastError = t }
        }
        throw lastError ?: IllegalStateException("下载失败")
    }

    private fun isDecodableImage(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth > 0 && opts.outHeight > 0
    }

    /** Cache cap: oldest downloads go first, the current wallpaper stays. */
    private fun pruneCache(context: Context, keepName: String) {
        val files = cacheDir(context).listFiles()?.toMutableList() ?: return
        var total = files.sumOf { it.length() }
        files.sortBy { it.lastModified() }
        for (f in files) {
            if (total <= CACHE_LIMIT_BYTES) break
            if (f.name == keepName) continue
            total -= f.length()
            f.delete()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", "zxys-tv-desktop")
            instanceFollowRedirects = true
        }

    private fun httpGetText(url: String): String {
        val conn = open(url)
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("请求失败 ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetBytes(url: String): ByteArray {
        val conn = open(url)
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("请求失败 ${conn.responseCode}")
            }
            return conn.inputStream.readBytes()
        } finally {
            conn.disconnect()
        }
    }

    private fun httpDownloadTo(url: String, dest: File) {
        val conn = open(url)
        try {
            if (conn.responseCode != 200) {
                throw IllegalStateException("下载失败 ${conn.responseCode}")
            }
            conn.inputStream.use { input ->
                dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
        } finally {
            conn.disconnect()
        }
    }
}

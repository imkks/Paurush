package com.imkks.menshealth.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.imkks.menshealth.content.BundledMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real bundled cover art (assets/media/covers/, see
 * docs/assets-inventory.md): every podcast/article in the seed ships a
 * resized WebP cover in the APK, resolved from its seed coverPath via
 * [BundledMedia.coverAssetPath]. Guides have no coverPath, and any
 * missing/undecodable asset resolves to null — callers keep their
 * aurora gradient tile as the fallback, so a cover can never blank a row.
 *
 * Decodes run on IO and land in a small process-wide LRU (covers are
 * 512x512 podcast / 800x450 article, ~1-1.4 MB decoded each; 12 MiB
 * holds roughly a screenful plus detail/player reuse). The remembered
 * state starts from the cache, so scrolling back to a row is instant
 * and never re-decodes.
 */
private object BundledCoverCache {
    private const val MAX_KIB = 12 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_KIB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height.toLong() * 4L / 1024L)
                .toInt().coerceAtLeast(1)
    }

    fun get(assetPath: String): ImageBitmap? = cache.get(assetPath)

    fun put(assetPath: String, bitmap: ImageBitmap) {
        cache.put(assetPath, bitmap)
    }
}

/**
 * Bundled cover bitmap for a seed [coverPath] (PodcastItem.coverPath /
 * ArticleItem.coverPath), or null while loading / when there is no
 * bundled cover (guides, unknown paths, decode failure). Callers draw
 * their gradient fallback whenever this is null.
 */
@Composable
fun rememberBundledCover(coverPath: String?): State<ImageBitmap?> {
    val assetPath = coverPath?.let { BundledMedia.coverAssetPath(it) }
    val appContext = LocalContext.current.applicationContext
    return produceState<ImageBitmap?>(
        initialValue = assetPath?.let { BundledCoverCache.get(it) },
        key1 = assetPath,
    ) {
        if (assetPath == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                appContext.assets.open(assetPath).use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()
                }?.also { BundledCoverCache.put(assetPath, it) }
            } catch (e: Exception) {
                // Missing/corrupt asset: gradient fallback, never a crash.
                null
            }
        }
    }
}

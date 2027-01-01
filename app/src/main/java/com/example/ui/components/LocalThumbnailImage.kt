package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ThumbnailMemoryCache {
    private val cache = object : LruCache<String, Bitmap>(24) {}

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }
}

/**
 * Lightweight local-file thumbnail loader that replaces Coil/OkHttp3 since
 * all images in Kenzo Recorder are bundled drawables or local cache files.
 */
@Composable
fun LocalThumbnailImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit = {}
) {
    val cacheKey = "${file.absolutePath}:${file.lastModified()}"
    var bitmap by remember(cacheKey) {
        mutableStateOf(ThumbnailMemoryCache.get(cacheKey))
    }

    LaunchedEffect(cacheKey) {
        if (bitmap == null) {
            val decoded = withContext(Dispatchers.IO) {
                try {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                } catch (_: Exception) {
                    null
                }
            }
            if (decoded != null) {
                ThumbnailMemoryCache.put(cacheKey, decoded)
                bitmap = decoded
            }
        }
    }

    val ready = bitmap
    if (ready != null && !ready.isRecycled) {
        Image(
            bitmap = ready.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        fallback()
    }
}

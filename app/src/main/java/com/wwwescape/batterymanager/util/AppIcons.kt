package com.wwwescape.batterymanager.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/** Icons of installed apps, scaled once and cached: lists ask for the same ones again and again. */
object AppIcons {

    private val icons = ConcurrentHashMap<String, ImageBitmap>()

    /** Null when the app is gone. Slow the first time: call it off the main thread. */
    fun get(context: Context, packageName: String, sizePx: Int = 144): ImageBitmap? {
        icons[packageName]?.let { return it }
        val drawable = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull() ?: return null
        return drawable.toBitmap(sizePx).asImageBitmap().also { icons[packageName] = it }
    }

    private fun Drawable.toBitmap(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, size, size)
        draw(Canvas(bitmap))
        return bitmap
    }
}

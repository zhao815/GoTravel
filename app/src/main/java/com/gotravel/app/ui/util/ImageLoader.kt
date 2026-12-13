package com.gotravel.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.bumptech.glide.Glide
import java.io.File

object ImageLoader {

    fun load(context: Context, imageView: android.widget.ImageView, url: String?) {
        if (url.isNullOrEmpty()) {
            imageView.setImageResource(android.R.color.transparent)
            imageView.setBackgroundResource(com.gotravel.app.R.drawable.bg_cover_placeholder)
        } else {
            Glide.with(context)
                .load(url)
                .into(imageView)
        }
    }

    fun compress(context: Context, src: File, maxDim: Int = 1280): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return src

        val sample = sampleSize(bounds.outWidth, bounds.outHeight, maxDim * 2)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decode = BitmapFactory.decodeFile(src.absolutePath, opts) ?: return src

        val longest = maxOf(decode.width, decode.height)
        val scale = if (longest > maxDim) maxDim.toFloat() / longest else 1f
        val w = (decode.width * scale).toInt().coerceAtLeast(1)
        val h = (decode.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decode, w, h, true)

        val dir = File(context.filesDir, "posts").apply { mkdirs() }
        val out = File(dir, "post-${System.currentTimeMillis()}.jpg")
        out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (scaled !== decode) decode.recycle()
        if (src.parentFile?.absolutePath == context.cacheDir.absolutePath) src.delete()
        return out
    }

    private fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= target && h / 2 >= target) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }
}

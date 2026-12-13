package com.gotravel.app.ui.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory

fun isNight(context: Context): Boolean =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

fun Context.tokenColor(name: String): Int =
    resources.getColor(resources.getIdentifier(name, "color", packageName), theme)

object MarkerBitmaps {

    fun cluster(context: Context, count: Int): BitmapDescriptor {
        val size = 120
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = context.tokenColor("colorSurface")
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6f, paint)
        paint.color = context.tokenColor("colorOutline")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6f, paint)
        paint.style = Paint.Style.FILL
        paint.color = context.tokenColor("colorOnSurface")
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 44f
        canvas.drawText(count.toString(), size / 2f, size / 2f + 16f, paint)
        return BitmapDescriptorFactory.fromBitmap(bmp)
    }

    fun badge(context: Context, label: String, highlight: Boolean = false): BitmapDescriptor {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = context.tokenColor("colorSurface")
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 3f, paint)
        paint.color = if (highlight) context.tokenColor("colorOnPrimary") else context.tokenColor("colorPrimary")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 3f, paint)
        paint.style = Paint.Style.FILL
        paint.color = context.tokenColor("colorOnSurface")
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = if (label.length > 1) 26f else 34f
        canvas.drawText(label, size / 2f, size / 2f + (if (label.length > 1) 10f else 13f), paint)
        return BitmapDescriptorFactory.fromBitmap(bmp)
    }

    fun lodging(context: Context): BitmapDescriptor {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = context.tokenColor("colorSurface")
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 3f, paint)
        paint.color = context.tokenColor("colorOutline")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 3f, paint)
        paint.style = Paint.Style.FILL
        paint.color = context.tokenColor("colorOnSurface")
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 26f
        canvas.drawText("住", size / 2f, size / 2f + 10f, paint)
        return BitmapDescriptorFactory.fromBitmap(bmp)
    }
}

fun Drawable.toMarkerDescriptor(): BitmapDescriptor {
    val intrinsicW = intrinsicWidth.takeIf { it > 0 } ?: 96
    val intrinsicH = intrinsicHeight.takeIf { it > 0 } ?: 96
    val scale = 96f / maxOf(intrinsicW, intrinsicH)
    val w = (intrinsicW * scale).toInt().coerceAtLeast(1)
    val h = (intrinsicH * scale).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, w, h)
    draw(canvas)
    return BitmapDescriptorFactory.fromBitmap(bmp)
}

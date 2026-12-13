package com.gotravel.app.ui.util

import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan

fun tintedPrefix(text: String, prefixLength: Int, color: Int): CharSequence {
    if (prefixLength <= 0 || prefixLength > text.length) return text
    val span = SpannableString(text)
    span.setSpan(
        ForegroundColorSpan(color),
        0,
        prefixLength,
        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    return span
}

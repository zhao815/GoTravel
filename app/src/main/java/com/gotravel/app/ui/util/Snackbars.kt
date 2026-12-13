package com.gotravel.app.ui.util

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import com.google.android.material.snackbar.Snackbar
import com.gotravel.app.R

object Snackbars {

    fun show(view: View, text: String) {
        decorate(Snackbar.make(view, text, Snackbar.LENGTH_LONG)).show()
    }

    fun showWithAction(
        view: View,
        text: String,
        actionText: String,
        duration: Int = Snackbar.LENGTH_LONG,
        onAction: () -> Unit,
    ) {
        decorate(Snackbar.make(view, text, duration).setAction(actionText) { onAction() }).show()
    }

    private fun decorate(snackbar: Snackbar): Snackbar {
        val ctx = snackbar.view.context
        snackbar.view.background = ContextCompat.getDrawable(ctx, R.drawable.bg_snackbar)
        snackbar.setTextColor(ContextCompat.getColor(ctx, R.color.colorSurface))
        snackbar.setActionTextColor(ContextCompat.getColor(ctx, R.color.colorAccent))

        (snackbar.view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            lp.bottomMargin = dp(ctx, 108)
            lp.marginStart = dp(ctx, 20)
            lp.marginEnd = dp(ctx, 20)
            snackbar.view.layoutParams = lp
        }
        return snackbar
    }

    private fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()
}

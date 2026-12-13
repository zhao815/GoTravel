package com.gotravel.app.ui.post

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.gotravel.app.AppContainer
import com.gotravel.app.R
import com.gotravel.app.core.CommentDraft
import com.gotravel.app.data.PoEntity
import com.gotravel.app.ui.util.Haptics
import com.gotravel.app.ui.util.Snackbars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object CommentSheetDialog {

    fun show(activity: Activity, post: com.gotravel.app.data.PostEntity, poi: PoEntity?, onDone: () -> Unit) {
        val view = LayoutInflater.from(activity).inflate(R.layout.sheet_comment, null)
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.cm_subtitle).text =
            activity.getString(R.string.cm_subtitle, poi?.name ?: "该地点")

        val textInput = view.findViewById<EditText>(R.id.cm_text)
        val count = view.findViewById<TextView>(R.id.cm_count)
        val send = view.findViewById<MaterialButton>(R.id.cm_send)
        count.text = activity.getString(R.string.cm_count, 0)

        fun updateSend() {
            send.isEnabled = !textInput.text.isNullOrBlank()
        }

        textInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                count.text = activity.getString(R.string.cm_count, s?.length ?: 0)
                updateSend()
            }
        })

        send.setOnClickListener {
            Haptics.tap(send)
            val text = textInput.text?.toString()?.trim().orEmpty()
            if (text.isBlank()) return@setOnClickListener
            val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(textInput.windowToken, 0)
            send.isEnabled = false
            CoroutineScope(Dispatchers.Main).launch {
                withContext(Dispatchers.IO) {
                    AppContainer.postRepository.addComment(post.id, poi?.id, text, CommentDraft())
                }
                dialog.dismiss()
                onDone()
            }
        }

        view.findViewById<View>(R.id.cm_close).setOnClickListener { dialog.dismiss() }

        dialog.show()
        dialog.window?.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val metrics = activity.resources.displayMetrics
        dialog.behavior.peekHeight = (metrics.heightPixels * 0.6f).toInt()
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED

        textInput.requestFocus()
        textInput.postDelayed({
            val imm = activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(textInput, InputMethodManager.SHOW_IMPLICIT)
        }, 250)
    }
}

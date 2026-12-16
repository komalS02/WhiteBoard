package com.ifp.whiteboard.presentation.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.RadioGroup
import com.ifp.whiteboard.R
import com.ifp.whiteboard.presentation.viewmodels.TextSize

// add / edit text dialog
object TextInputDialog {

    // pass onDelete only when editing, it adds a Delete button
    fun create(
        activity: Activity,
        initialText: String,
        initialSize: TextSize,
        onDone: (String, TextSize) -> Unit,
        onDelete: (() -> Unit)?,
    ): AlertDialog {
        val view = activity.layoutInflater.inflate(R.layout.dialog_text_input, null)
        val input = view.findViewById<EditText>(R.id.text_input)
        val sizeGroup = view.findViewById<RadioGroup>(R.id.text_size_group)
        input.setText(initialText)
        input.setSelection(input.text.length)
        sizeGroup.check(buttonIdFor(initialSize))

        val builder = AlertDialog.Builder(activity)
            .setTitle(if (onDelete == null) R.string.add_text_title else R.string.edit_text_title)
            .setView(view)
            .setPositiveButton(R.string.done) { _, _ ->
                onDone(input.text.toString(), sizeFor(sizeGroup.checkedRadioButtonId))
            }
            .setNegativeButton(R.string.cancel, null)
        if (onDelete != null) builder.setNeutralButton(R.string.delete) { _, _ -> onDelete() }

        val dialog = builder.create()
        // show the dialog right away and bring the keyboard up after, instead of
        // waiting for the keyboard first. ADJUST_PAN stops the dialog jumping around.
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        dialog.setOnShowListener { showKeyboard(input) }
        return dialog
    }

    private fun showKeyboard(input: EditText) {
        input.requestFocus()
        input.post {
            val imm = input.context.getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun buttonIdFor(size: TextSize): Int = when (size) {
        TextSize.SMALL -> R.id.text_size_small
        TextSize.MEDIUM -> R.id.text_size_medium
        TextSize.LARGE -> R.id.text_size_large
    }

    private fun sizeFor(buttonId: Int): TextSize = when (buttonId) {
        R.id.text_size_small -> TextSize.SMALL
        R.id.text_size_large -> TextSize.LARGE
        else -> TextSize.MEDIUM
    }
}

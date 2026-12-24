package dev.ryuya.androidmods

import android.app.Activity
import android.content.DialogInterface
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textview.MaterialTextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

internal object GitHubTokenDialog {
    fun show(activity: Activity, state: ManagerState) {
        val field = TextInputLayout(activity).apply {
            setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE)
            hint = activity.getString(R.string.github_token_hint)
        }
        val input = TextInputEditText(field.context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_DONE
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        field.addView(input)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val inset = Ui.dp(activity, 24)
            setPadding(inset, Ui.dp(activity, 12), inset, 0)
            addView(MaterialTextView(activity).apply {
                setText(R.string.github_token_note)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                setPadding(0, 0, 0, Ui.dp(activity, 16))
            }, LinearLayout.LayoutParams(-1, -2))
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.github_token_title)
            .setView(ScrollView(activity).apply { addView(content) })
            .setPositiveButton(R.string.github_token_save, null)
            .setNegativeButton(android.R.string.cancel, null)
        if (state.hasGitHubToken()) builder.setNeutralButton(R.string.github_token_remove, null)
        val dialog = builder.create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()

        input.doAfterTextChanged { field.error = null }
        val save = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        val remove = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
        fun persist(token: String?) {
            input.text?.clear()
            save.isEnabled = false
            remove?.isEnabled = false
            input.isEnabled = false
            state.saveGitHubToken(token) { saved ->
                if (activity.isFinishing || activity.isDestroyed || !dialog.isShowing) return@saveGitHubToken
                if (saved) {
                    dialog.dismiss()
                } else {
                    save.isEnabled = true
                    remove?.isEnabled = true
                    input.isEnabled = true
                    field.error = activity.getString(R.string.github_token_save_error)
                }
            }
        }

        save.setOnClickListener {
            val token = input.text?.toString()?.trim().orEmpty()
            if (GitHubCredentialStore.valid(token)) persist(token)
            else field.error = activity.getString(R.string.github_token_invalid)
        }
        remove?.setOnClickListener { persist(null) }
    }
}

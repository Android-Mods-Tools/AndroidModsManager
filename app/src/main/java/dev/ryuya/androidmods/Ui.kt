package dev.ryuya.androidmods

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.View.OnClickListener
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type
import com.google.android.material.R as MR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.divider.MaterialDivider
import com.google.android.material.textview.MaterialTextView
import kotlin.jvm.JvmStatic
import kotlin.math.max

/*
 * Shared "ledger" design language for the sister manager apps: flat pages on the surface colour,
 * inset grouped lists with hairline dividers instead of one card per item, primary-coloured
 * section labels, and small tonal status pills that carry meaning through colour and text.
 */
object Ui {
    const val TONE_NEUTRAL = 0
    const val TONE_ACCENT = 1
    const val TONE_WARN = 2
    const val TONE_ERROR = 3

    @JvmStatic
    fun dp(c: Context, value: Int): Int {
        return Math.round(value * c.getResources().getDisplayMetrics().density)
    }

    @JvmStatic
    fun vertical(c: Context?): LinearLayout {
        val v = LinearLayout(c)
        v.setOrientation(LinearLayout.VERTICAL)
        return v
    }

    @JvmStatic
    fun color(c: Context, attr: Int): Int = MaterialColors.getColor(c, attr, "OneUIMods")

    @JvmStatic
    fun rounded(color: Int, radius: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.setCornerRadius(radius)
        return d
    }

    @JvmStatic
    fun ripple(v: View) {
        val tv = TypedValue()
        v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        if (tv.resourceId != 0) v.setBackgroundResource(tv.resourceId)
    }

    @JvmStatic
    fun root(c: AppCompatActivity, title: String?, back: Boolean): LinearLayout {
        WindowCompat.setDecorFitsSystemWindows(c.getWindow(), false)
        val root = Ui.vertical(c)
        c.setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(
            root,
            OnApplyWindowInsetsListener { v: View?, insets: WindowInsetsCompat? ->
                val b = insets!!.getInsets(Type.systemBars() or Type.displayCutout())
                val bottom = max(b.bottom, insets!!.getInsets(Type.ime()).bottom)
                v!!.setPadding(b.left, b.top, b.right, bottom)
                insets!!
            },
        )
        val toolbar = MaterialToolbar(c)
        toolbar.setTitle(title)
        if (back) {
            toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            toolbar.setNavigationContentDescription(R.string.back)
            toolbar.setNavigationOnClickListener(OnClickListener { v: View? -> c.finish() })
        }
        root.addView(toolbar, LayoutParams(-1, -2))
        ViewCompat.requestApplyInsets(root)
        return root
    }

    /* Kept for other screens; harmonised with the grouped-list surfaces. */
    @JvmStatic
    fun card(c: Context, parent: LinearLayout, primary: Boolean): LinearLayout {
        val card = MaterialCardView(c)
        card.setRadius(Ui.dp(c, 20).toFloat())
        card.setStrokeWidth(0)
        card.setCardElevation(0f)
        card.setCardBackgroundColor(
            color(c, if (primary) MR.attr.colorPrimaryContainer else MR.attr.colorSurfaceContainer)
        )
        val body = Ui.vertical(c)
        body.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 14))
        card.addView(body)
        val p = LayoutParams(-1, -2)
        p.bottomMargin = Ui.dp(c, 12)
        parent.addView(card, p)
        return body
    }

    /* One rounded container holding many rows; returns the row container. */
    @JvmStatic
    fun group(c: Context, parent: LinearLayout, top: Int): LinearLayout {
        val card = MaterialCardView(c)
        card.setRadius(Ui.dp(c, 20).toFloat())
        card.setStrokeWidth(0)
        card.setCardElevation(0f)
        card.setCardBackgroundColor(color(c, MR.attr.colorSurfaceContainer))
        card.setClipToOutline(true)
        val body = Ui.vertical(c)
        card.addView(body, FrameLayout.LayoutParams(-1, -2))
        val p = LayoutParams(-1, -2)
        p.topMargin = Ui.dp(c, top)
        parent.addView(card, p)
        return body
    }

    @JvmStatic
    fun divider(c: Context, parent: LinearLayout, insetStart: Int) {
        val d = MaterialDivider(c)
        d.setDividerInsetStart(Ui.dp(c, insetStart))
        d.setDividerColor(color(c, MR.attr.colorOutlineVariant))
        parent.addView(d, LayoutParams(-1, -2))
    }

    /*
     * Tappable settings row inside a group: body-large title, an optional supporting line
     * (returned, initially hidden) and a trailing chevron. At least 56dp tall; the whole row
     * is the touch target and TalkBack reads title and supporting line together.
     */
    @JvmStatic
    fun navRow(
        c: Context,
        parent: LinearLayout,
        title: CharSequence?,
        click: View.OnClickListener,
    ): MaterialTextView {
        val row = LinearLayout(c)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.setMinimumHeight(Ui.dp(c, 56))
        row.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 12), Ui.dp(c, 12))
        ripple(row)
        row.setClickable(true)
        row.setFocusable(true)
        row.setOnClickListener(click)
        val texts = Ui.vertical(c)
        row.addView(texts, LayoutParams(0, -2, 1f))
        val label = MaterialTextView(c)
        label.setText(title)
        label.setTextAppearance(MR.style.TextAppearance_Material3_BodyLarge)
        label.setTextColor(color(c, MR.attr.colorOnSurface))
        texts.addView(label, LayoutParams(-1, -2))
        val supporting = MaterialTextView(c)
        supporting.setTextAppearance(MR.style.TextAppearance_Material3_BodyMedium)
        supporting.setTextColor(color(c, MR.attr.colorOnSurfaceVariant))
        supporting.setVisibility(View.GONE)
        val sp = LayoutParams(-1, -2)
        sp.topMargin = Ui.dp(c, 2)
        texts.addView(supporting, sp)
        val chevron = ImageView(c)
        chevron.setImageResource(androidx.appcompat.R.drawable.abc_ic_arrow_drop_right_black_24dp)
        chevron.setImageTintList(ColorStateList.valueOf(color(c, MR.attr.colorOnSurfaceVariant)))
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        val cp = LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24))
        cp.marginStart = Ui.dp(c, 12)
        row.addView(chevron, cp)
        parent.addView(row, LayoutParams(-1, -2))
        return supporting
    }

    /* Explanatory text that sits under a group, aligned with the group's row text. */
    @JvmStatic
    fun footnote(c: Context, parent: LinearLayout, text: CharSequence?, top: Int): MaterialTextView {
        val v = MaterialTextView(c)
        v.setText(text)
        v.setTextAppearance(MR.style.TextAppearance_Material3_BodyMedium)
        v.setTextColor(color(c, MR.attr.colorOnSurfaceVariant))
        v.setLineSpacing(Ui.dp(c, 2).toFloat(), 1f)
        v.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0)
        val p = LayoutParams(-1, -2)
        p.topMargin = Ui.dp(c, top)
        parent.addView(v, p)
        return v
    }

    /* Small primary-coloured label that introduces a group. */
    @JvmStatic
    fun section(c: Context, parent: LinearLayout, title: CharSequence?, top: Int): MaterialTextView {
        val v = MaterialTextView(c)
        v.setText(title)
        v.setTextAppearance(MR.style.TextAppearance_Material3_LabelLarge)
        v.setTextColor(color(c, androidx.appcompat.R.attr.colorPrimary))
        v.setAccessibilityHeading(true)
        // Aligned with the text column of the rows below, so labels, rows and footnotes share one edge.
        v.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0)
        val p = LayoutParams(-1, -2)
        p.topMargin = Ui.dp(c, top)
        p.bottomMargin = Ui.dp(c, 8)
        parent.addView(v, p)
        return v
    }

    @JvmStatic
    fun containerAttr(tone: Int): Int =
        when (tone) {
            TONE_ACCENT -> MR.attr.colorPrimaryContainer
            TONE_WARN -> MR.attr.colorTertiaryContainer
            TONE_ERROR -> MR.attr.colorErrorContainer
            else -> MR.attr.colorSurfaceContainerHighest
        }

    @JvmStatic
    fun onContainerAttr(tone: Int): Int =
        when (tone) {
            TONE_ACCENT -> MR.attr.colorOnPrimaryContainer
            TONE_WARN -> MR.attr.colorOnTertiaryContainer
            TONE_ERROR -> MR.attr.colorOnErrorContainer
            else -> MR.attr.colorOnSurfaceVariant
        }

    /* Pill-shaped status label. Text always states the meaning; colour only reinforces it. */
    @JvmStatic
    fun badge(c: Context, text: CharSequence?, tone: Int): MaterialTextView {
        val v = MaterialTextView(c)
        v.setText(text)
        v.setTextAppearance(MR.style.TextAppearance_Material3_LabelMedium)
        v.setTextColor(color(c, onContainerAttr(tone)))
        v.setBackground(rounded(color(c, containerAttr(tone)), Ui.dp(c, 100).toFloat()))
        v.setPadding(Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4))
        return v
    }

    /* Rounded tonal block for inline errors and migration guidance. */
    @JvmStatic
    fun notice(c: Context, tone: Int): LinearLayout {
        val v = Ui.vertical(c)
        v.setBackground(rounded(color(c, containerAttr(tone)), Ui.dp(c, 16).toFloat()))
        v.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 16))
        return v
    }

    /* App icon; the monochrome fallback sits on a tinted tile so it reads in light and dark. */
    @JvmStatic
    fun icon(c: Context, picture: Drawable?, fallback: Boolean, size: Int): ImageView {
        val v = ImageView(c)
        v.setImageDrawable(picture)
        v.setScaleType(ImageView.ScaleType.FIT_CENTER)
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        if (fallback) {
            v.setBackground(
                rounded(color(c, MR.attr.colorSurfaceContainerHighest), Ui.dp(c, size) * 0.3f)
            )
            val pad = Ui.dp(c, size) / 4
            v.setPadding(pad, pad, pad, pad)
            v.setImageTintList(ColorStateList.valueOf(color(c, MR.attr.colorOnSurfaceVariant)))
        }
        return v
    }

    @JvmStatic
    fun empty(c: Context, text: CharSequence?): MaterialTextView {
        val v = MaterialTextView(c)
        v.setText(text)
        v.setTextAppearance(MR.style.TextAppearance_Material3_TitleSmall)
        v.setTextColor(color(c, MR.attr.colorOnSurfaceVariant))
        v.setGravity(Gravity.CENTER_HORIZONTAL)
        v.setPadding(Ui.dp(c, 16), Ui.dp(c, 40), Ui.dp(c, 16), Ui.dp(c, 40))
        return v
    }

    @JvmStatic
    fun text(c: Context, text: CharSequence?, title: Boolean): MaterialTextView {
        val v = MaterialTextView(c)
        v.setText(text)
        v.setTextAppearance(
            if (title) MR.style.TextAppearance_Material3_TitleMedium
            else MR.style.TextAppearance_Material3_BodyMedium
        )
        v.setLineSpacing(Ui.dp(c, 3).toFloat(), 1f)
        v.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4))
        return v
    }

    @JvmStatic
    fun button(c: Context, text: Int, primary: Boolean): MaterialButton? {
        val v: MaterialButton? =
            if (primary) MaterialButton(c)
            else MaterialButton(c, null, MR.attr.materialButtonOutlinedStyle)
        v!!.setText(text)
        v!!.setMinHeight(Ui.dp(c, 48))
        return v
    }

    /* Secondary emphasis: filled with the secondary container colour. */
    @JvmStatic
    fun tonal(c: Context, text: Int): MaterialButton {
        val v = MaterialButton(ContextThemeWrapper(c, R.style.ThemeOverlay_Mods_TonalButton))
        v.setText(text)
        v.setMinHeight(Ui.dp(c, 48))
        return v
    }

    @JvmStatic
    fun error(c: Context, code: String?): String {
        val id: Int =
            when (code) {
                "hash" -> R.string.error_hash
                "signature" -> R.string.error_signature
                "package" -> R.string.error_package
                "version" -> R.string.error_version
                "not_newer" -> R.string.error_not_newer
                "android" -> R.string.error_android
                "missing_hash" -> R.string.error_missing_hash
                "debug" -> R.string.error_debug
                "canceled" -> R.string.error_canceled
                else -> R.string.error_network
            }
        return c.getString(id)
    }

    @JvmStatic
    fun browse(c: Context, url: String) {
        if (!url.startsWith("https://github.com/Android-Mods-Tools/")) return
        try {
            c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (missing: ActivityNotFoundException) {
            Toast.makeText(c, R.string.app_missing, Toast.LENGTH_SHORT).show()
        }
    }
}

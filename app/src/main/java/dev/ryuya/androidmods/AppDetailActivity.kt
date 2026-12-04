package dev.ryuya.androidmods

import android.content.Intent
import android.content.pm.PackageManager.NameNotFoundException
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.View.OnClickListener
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import com.google.android.material.R as MR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.textview.MaterialTextView
import java.util.List
import kotlin.math.max

class AppDetailActivity : InstallerActivity() {
    private var app: AppEntry? = null
    private var body: LinearLayout? = null
    private var scroll: NestedScrollView? = null
    private var toolbar: MaterialToolbar? = null
    private var hero: View? = null
    private var savedScroll: Int = 0
    private var renderedKey: String = ""
    private var downloadProgress: MaterialTextView? = null

    public override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        app = state!!.find(getIntent().getStringExtra("repo"))
        if (app == null) {
            finish()
            return
        }
        val root = Ui.root(this, app!!.title, true)
        setTitle(app!!.title)
        toolbar = root.getChildAt(0) as MaterialToolbar?
        // The large in-page title is the heading; the toolbar shows it only once that scrolls away.
        toolbar!!.setTitle(null)
        scroll = NestedScrollView(this)
        scroll!!.setClipToPadding(false)
        body = Ui.vertical(this)
        body!!.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 40))
        scroll!!.addView(body!!)
        root.addView(scroll, LayoutParams(-1, 0, 1f))
        scroll!!.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { v: NestedScrollView, x: Int, y: Int, ox: Int, oy: Int ->
                syncToolbarTitle(y)
            }
        )
        savedScroll = if (saved == null) 0 else saved.getInt("scroll")
        refreshView()
    }

    private fun syncToolbarTitle(y: Int) {
        val limit = if (hero == null) 0 else hero!!.getBottom() - Ui.dp(this, 8)
        toolbar?.setTitle(if (hero != null && y > limit) app!!.title else null)
    }

    /* Presentation helpers shared in shape with the main screen. */
    private fun styled(text: CharSequence?, appearance: Int, muted: Boolean): MaterialTextView {
        val view = Ui.text(this, text, false)
        view.setTextAppearance(appearance)
        view.setPadding(0, 0, 0, 0)
        if (muted) view.setTextColor(MaterialColors.getColor(view, MR.attr.colorOnSurfaceVariant))
        return view
    }

    private fun spaced(top: Int): LayoutParams {
        val params = LayoutParams(-1, -2)
        params.topMargin = Ui.dp(this, top)
        return params
    }

    private fun action(parent: LinearLayout, button: MaterialButton, top: Int) {
        if (button.getMinHeight() < Ui.dp(this, 48)) button.setMinHeight(Ui.dp(this, 48))
        parent.addView(button, spaced(top))
    }

    /* A key line inside the versions group, with an optional trailing pill. */
    private fun fact(parent: LinearLayout, text: String, pill: String?, pillTone: Int) {
        if (parent.getChildCount() > 0) Ui.divider(this, parent, 16)
        val line = LinearLayout(this)
        line.setGravity(Gravity.CENTER_VERTICAL)
        line.setMinimumHeight(Ui.dp(this, 52))
        line.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10))
        line.addView(
            styled(text, MR.style.TextAppearance_Material3_BodyLarge, false),
            LayoutParams(0, -2, 1f),
        )
        if (pill != null) {
            val p = LayoutParams(-2, -2)
            p.marginStart = Ui.dp(this, 12)
            line.addView(Ui.badge(this, pill, pillTone), p)
        }
        parent.addView(line, LayoutParams(-1, -2))
    }

    override fun refreshView() {
        if (body == null) return
        val currentRelease = state!!.release(app!!)
        val shutterNeedsPermission = ShutterMuteSetup.needsPermission(this, app!!)
        val previous = PackageMigration.previous(this, app!!)
        val key: String =
            (AppStatus.label(this, state!!, app!!) +
                InstalledApp.read(this, app!!) +
                (if (currentRelease == null) "" else currentRelease.tag) +
                state!!.downloading +
                state!!.downloadError + shutterNeedsPermission + previous)
        if (key == renderedKey) {
            if (downloadProgress != null)
                downloadProgress!!.setText(
                    getString(R.string.download_progress, app!!.title, state!!.downloadPercent)
                )
            return
        }
        renderedKey = key
        downloadProgress = null
        val y = max(savedScroll, scroll!!.getScrollY())
        savedScroll = 0
        body!!.removeAllViews()
        val installed = InstalledApp.read(this, app!!)
        val release = state!!.release(app!!)
        val ready = ReadyStore.read(this, app!!)
        val status = AppStatus.label(this, state!!, app!!)
        val tone =
            when {
                ready != null || state!!.update(app!!) -> Ui.TONE_ACCENT
                previous != null -> Ui.TONE_WARN
                else -> Ui.TONE_NEUTRAL
            }

        // Identity: icon, name, one-line purpose and the current status pill.
        val header = LinearLayout(this)
        header.setGravity(Gravity.CENTER_VERTICAL)
        var fallback = false
        val picture: Drawable? =
            try {
                getPackageManager().getApplicationIcon(app!!.packageName!!)
            } catch (missing: NameNotFoundException) {
                fallback = true
                getDrawable(R.drawable.ic_manager_mono)
            }
        header.addView(
            Ui.icon(this, picture, fallback, 64),
            LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)),
        )
        val names = Ui.vertical(this)
        names.setPadding(Ui.dp(this, 16), 0, 0, 0)
        header.addView(names, LayoutParams(0, -2, 1f))
        val heading = styled(app!!.title, MR.style.TextAppearance_Material3_HeadlineSmall, false)
        heading.setAccessibilityHeading(true)
        names.addView(heading, LayoutParams(-1, -2))
        names.addView(
            styled(app!!.description, MR.style.TextAppearance_Material3_BodyMedium, true),
            spaced(2),
        )
        if (previous == null) {
            val pill = LayoutParams(-2, -2)
            pill.topMargin = Ui.dp(this, 8)
            names.addView(Ui.badge(this, status, tone), pill)
        }
        body!!.addView(header, LayoutParams(-1, -2))
        hero = header

        // Migration needs an explanation, so it gets a tonal block instead of a pill.
        if (previous != null) {
            val banner = Ui.notice(this, Ui.TONE_WARN)
            val onBanner = Ui.color(this, Ui.onContainerAttr(Ui.TONE_WARN))
            val title = styled(status, MR.style.TextAppearance_Material3_TitleSmall, false)
            title.setTextColor(onBanner)
            banner.addView(title, LayoutParams(-1, -2))
            val was =
                styled(
                    getString(R.string.migration_previous_version, previous.name),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                )
            was.setTextColor(onBanner)
            banner.addView(was, spaced(4))
            val how =
                styled(
                    getString(R.string.migration_instructions),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                )
            how.setTextColor(onBanner)
            banner.addView(how, spaced(8))
            if (installed != null) {
                val uninstall = Ui.button(this, R.string.migration_uninstall_previous, false)!!
                uninstall.setOnClickListener {
                    if (InstalledApp.fresh(this, app!!)?.enabled == true && PackageMigration.trustedReplacement(this, app!!)) {
                        startActivity(
                            Intent(
                                Intent.ACTION_DELETE,
                                Uri.fromParts("package", app!!.migration!!.previousPackage, null),
                            )
                        )
                    }
                }
                uninstall.setTextColor(onBanner)
                action(banner, uninstall, 12)
            }
            body!!.addView(banner, spaced(20))
        }

        // Versions as a compact, aligned fact list.
        if (installed != null || release != null) {
            val facts = Ui.group(this, body!!, 20)
            if (installed != null)
                fact(facts, getString(R.string.installed_version, installed.name), null, 0)
            if (release != null)
                fact(
                    facts,
                    getString(R.string.release_version, release.versionName),
                    getString(if (release.preview) R.string.preview_badge else R.string.stable_badge),
                    if (release.preview) Ui.TONE_WARN else Ui.TONE_NEUTRAL,
                )
        }

        // One primary action, then secondary actions side by side.
        if (ready != null) {
            body!!.addView(
                styled(getString(R.string.verified), MR.style.TextAppearance_Material3_BodySmall, true),
                spaced(16),
            )
            val install = Ui.button(this, R.string.install, true)
            install!!.setOnClickListener(OnClickListener { v: View? -> install(app!!.repo!!) })
            install.setMinHeight(Ui.dp(this, 56))
            action(body!!, install, 8)
        } else if (release != null && (installed == null || state!!.update(app!!))) {
            val download =
                Ui.button(this, if (installed == null) R.string.download else R.string.update, true)
            download!!.setEnabled(!state!!.downloading)
            download!!.setOnClickListener(
                OnClickListener { v: View? -> download(List.of(app!!.repo), true) }
            )
            download.setMinHeight(Ui.dp(this, 56))
            action(body!!, download, 16)
        }
        if (state!!.downloading && state!!.downloadRepo == app!!.repo) {
            downloadProgress =
                styled(
                    getString(R.string.download_progress, app!!.title, state!!.downloadPercent),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    true,
                )
            downloadProgress!!.setGravity(Gravity.CENTER_HORIZONTAL)
            downloadProgress!!.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            body!!.addView(downloadProgress, spaced(8))
        }
        if (!state!!.downloadError.isEmpty()) {
            val box = Ui.notice(this, Ui.TONE_ERROR)
            val error =
                styled(
                    Ui.error(this, state!!.downloadError),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                )
            error.setTextColor(Ui.color(this, Ui.onContainerAttr(Ui.TONE_ERROR)))
            error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            box.addView(error, LayoutParams(-1, -2))
            body!!.addView(box, spaced(12))
        }
        if (installed != null) {
            val pair = LinearLayout(this)
            val open = Ui.tonal(this, R.string.open_app)
            open.setOnClickListener(
                OnClickListener { v: View? ->
                    val i = getPackageManager().getLaunchIntentForPackage(app!!.packageName!!)
                    if (i != null) startActivity(i)
                    else Toast.makeText(this, R.string.app_missing, Toast.LENGTH_SHORT).show()
                }
            )
            pair.addView(open, LayoutParams(0, -2, 1f))
            val info = Ui.button(this, R.string.app_info, false)
            info!!.setOnClickListener(
                OnClickListener { v: View? ->
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + app!!.packageName),
                        )
                    )
                }
            )
            val infoParams = LayoutParams(0, -2, 1f)
            infoParams.marginStart = Ui.dp(this, 8)
            pair.addView(info, infoParams)
            body!!.addView(pair, spaced(if (body!!.getChildCount() > 1) 12 else 16))
        }
        if (shutterNeedsPermission) {
            val grant = Ui.tonal(this, R.string.shutter_grant_button)
            grant.setOnClickListener { showShutterSetup(app!!, install = false) }
            action(body!!, grant, 8)
        }

        // Release notes read as a document section, not another card.
        val notesHeading = Ui.section(this, body!!, getString(R.string.whats_new), 32)
        notesHeading.setAccessibilityHeading(true)
        // Document text runs at the page edge; keep its label on the same edge.
        notesHeading.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0)
        val text = styled("", MR.style.TextAppearance_Material3_BodyLarge, false)
        text.setLineSpacing(Ui.dp(this, 4).toFloat(), 1f)
        text.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0)
        text.setText(
            renderNotes(
                if (release == null) getString(R.string.no_notes) else release.notes,
                Math.round(text.getPaint().measureText("• ")),
            )
        )
        text.setTextIsSelectable(true)
        body!!.addView(text, LayoutParams(-1, -2))
        val reload =
            styled(getString(R.string.reload_note), MR.style.TextAppearance_Material3_BodyMedium, true)
        reload.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0)
        body!!.addView(reload, spaced(16))
        val github = Ui.button(this, R.string.release_page, false)
        github!!.setOnClickListener(
            OnClickListener { v: View? ->
                Ui.browse(
                    this,
                    (if (release == null) app!!.repositoryUrl() + "/releases"
                    else release.pageUrl)!!,
                )
            }
        )
        action(body!!, github, 12)
        scroll!!.post(
            Runnable {
                scroll!!.scrollTo(0, y)
                syncToolbarTitle(scroll!!.getScrollY())
            }
        )
    }

    /*
     * Small, non-executable Markdown subset for headings, bullets and emphasis. Full notes stay
     * linked. Wrapped bullet lines hang under their text rather than under the bullet.
     */
    private fun renderNotes(input: String?, bulletIndent: Int): CharSequence? {
        if (input == null || TextCompatibility.isBlank(input)) return getString(R.string.no_notes)
        val out = SpannableStringBuilder()
        // A heading should sit closer to its own paragraph than to the previous section, so
        // blank lines directly after a heading (and repeated blank lines) are dropped.
        var skipBlank = true
        for (line in TextCompatibility.split(input, "\\R")) {
            val blank = TextCompatibility.isBlank(line)
            if (blank && skipBlank) continue
            val heading = line.startsWith("#")
            skipBlank = blank || heading
            val clean =
                line
                    .replaceFirst("^#{1,6}\\s+".toRegex(), "")
                    .replaceFirst("^[-*] ".toRegex(), "• ")
                    .replace("**", "")
                    .replace("`", "")
            val start = out.length
            out.append(clean).append("\n")
            if (heading) {
                out.setSpan(
                    StyleSpan(Typeface.BOLD),
                    start,
                    out.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                out.setSpan(
                    RelativeSizeSpan(1.1f),
                    start,
                    out.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            } else if (clean.startsWith("• ")) {
                out.setSpan(
                    LeadingMarginSpan.Standard(0, bulletIndent),
                    start,
                    out.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        }
        while (out.length > 0 && out[out.length - 1] == '\n') out.delete(out.length - 1, out.length)
        return out
    }

    override fun onSaveInstanceState(out: Bundle) {
        if (scroll != null) out.putInt("scroll", scroll!!.getScrollY())
        super.onSaveInstanceState(out)
    }
}

package dev.ryuya.androidmods

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.view.View
import android.view.View.OnClickListener
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.Toast
import androidx.core.widget.NestedScrollView
import com.google.android.material.R as MR
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.textview.MaterialTextView
import java.util.List
import kotlin.math.max

class AppDetailActivity : InstallerActivity() {
    private var app: AppEntry? = null
    private var body: LinearLayout? = null
    private var scroll: NestedScrollView? = null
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
        scroll = NestedScrollView(this)
        scroll!!.setClipToPadding(false)
        body = Ui.vertical(this)
        body!!.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 32))
        scroll!!.addView(body!!)
        root.addView(scroll, LayoutParams(-1, 0, 1f))
        savedScroll = if (saved == null) 0 else saved.getInt("scroll")
        refreshView()
    }

    /* Presentation helpers shared in shape with the main screen. */
    private fun styled(text: CharSequence?, appearance: Int, muted: Boolean): MaterialTextView {
        val view = Ui.text(this, text, false)
        view.setTextAppearance(appearance)
        if (muted) view.setTextColor(MaterialColors.getColor(view, MR.attr.colorOnSurfaceVariant))
        return view
    }

    private fun spaced(top: Int): LayoutParams {
        val params = LayoutParams(-1, -2)
        params.topMargin = Ui.dp(this, top)
        return params
    }

    private fun action(parent: LinearLayout, button: MaterialButton, top: Int) {
        button.setMinHeight(Ui.dp(this, 48))
        parent.addView(button, spaced(top))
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
        val intro = Ui.card(this, body!!, true)
        val heading = styled(app!!.title, MR.style.TextAppearance_Material3_HeadlineSmall, false)
        heading.setAccessibilityHeading(true)
        intro.addView(heading, LayoutParams(-1, -2))
        intro.addView(
            styled(app!!.description, MR.style.TextAppearance_Material3_BodyMedium, true),
            spaced(4),
        )
        intro.addView(
            styled(
                AppStatus.label(this, state!!, app!!),
                MR.style.TextAppearance_Material3_TitleSmall,
                false,
            ),
            spaced(16),
        )
        val installed = InstalledApp.read(this, app!!)
        val release = state!!.release(app!!)
        val ready = ReadyStore.read(this, app!!)
        if (previous != null) {
            intro.addView(
                styled(
                    getString(R.string.migration_previous_version, previous.name),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                ),
                spaced(8),
            )
            intro.addView(
                styled(
                    getString(R.string.migration_instructions),
                    MR.style.TextAppearance_Material3_BodySmall,
                    true,
                ),
                spaced(4),
            )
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
                action(intro, uninstall, 8)
            }
        }
        if (installed != null)
            intro.addView(
                styled(
                    getString(R.string.installed_version, installed.name),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                ),
                spaced(8),
            )
        if (release != null) {
            intro.addView(
                styled(
                    getString(R.string.release_version, release.versionName),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                ),
                spaced(if (installed != null) 2 else 8),
            )
            intro.addView(
                styled(
                    getString(
                        if (release.preview) R.string.preview_badge else R.string.stable_badge
                    ),
                    MR.style.TextAppearance_Material3_LabelMedium,
                    true,
                ),
                spaced(2),
            )
        }
        if (ready != null) {
            intro.addView(
                styled(getString(R.string.verified), MR.style.TextAppearance_Material3_BodySmall, true),
                spaced(8),
            )
            val install = Ui.button(this, R.string.install, true)
            install!!.setOnClickListener(OnClickListener { v: View? -> install(app!!.repo!!) })
            action(intro, install, 16)
        } else if (release != null && (installed == null || state!!.update(app!!))) {
            val download =
                Ui.button(this, if (installed == null) R.string.download else R.string.update, true)
            download!!.setEnabled(!state!!.downloading)
            download!!.setOnClickListener(
                OnClickListener { v: View? -> download(List.of(app!!.repo), true) }
            )
            action(intro, download, 16)
        }
        if (state!!.downloading && state!!.downloadRepo == app!!.repo) {
            downloadProgress =
                styled(
                    getString(R.string.download_progress, app!!.title, state!!.downloadPercent),
                    MR.style.TextAppearance_Material3_BodySmall,
                    true,
                )
            downloadProgress!!.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            intro.addView(downloadProgress, spaced(8))
        }
        if (!state!!.downloadError.isEmpty()) {
            val error =
                styled(
                    Ui.error(this, state!!.downloadError),
                    MR.style.TextAppearance_Material3_BodyMedium,
                    false,
                )
            error.setTextColor(MaterialColors.getColor(error, androidx.appcompat.R.attr.colorError))
            error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            intro.addView(error, spaced(8))
        }
        if (installed != null) {
            val open = Ui.button(this, R.string.open_app, false)
            open!!.setOnClickListener(
                OnClickListener { v: View? ->
                    val i = getPackageManager().getLaunchIntentForPackage(app!!.packageName!!)
                    if (i != null) startActivity(i)
                    else Toast.makeText(this, R.string.app_missing, Toast.LENGTH_SHORT).show()
                }
            )
            action(intro, open, 8)
        }
        if (shutterNeedsPermission) {
            val grant = Ui.button(this, R.string.shutter_grant_button, false)!!
            grant.setOnClickListener { showShutterSetup(app!!, install = false) }
            action(intro, grant, 8)
        }
        val notes = Ui.card(this, body!!, false)
        val notesHeading =
            styled(getString(R.string.whats_new), MR.style.TextAppearance_Material3_TitleMedium, false)
        notesHeading.setAccessibilityHeading(true)
        notes.addView(notesHeading, LayoutParams(-1, -2))
        val text =
            styled(
                renderNotes(if (release == null) getString(R.string.no_notes) else release.notes),
                MR.style.TextAppearance_Material3_BodyMedium,
                false,
            )
        text.setTextIsSelectable(true)
        notes.addView(text, spaced(8))
        notes.addView(
            styled(getString(R.string.reload_note), MR.style.TextAppearance_Material3_BodySmall, true),
            spaced(8),
        )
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
        action(notes, github, 12)
        if (installed != null) {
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
            action(body!!, info, 8)
        }
        scroll!!.post(Runnable { scroll!!.scrollTo(0, y) })
    }

    /*
     * Small, non-executable Markdown subset for headings, bullets and emphasis. Full notes stay
     * linked.
     */
    private fun renderNotes(input: String?): CharSequence? {
        if (input == null || TextCompatibility.isBlank(input)) return getString(R.string.no_notes)
        val out = SpannableStringBuilder()
        for (line in TextCompatibility.split(input, "\\R")) {
            val heading = line.startsWith("#")
            val clean =
                line
                    .replaceFirst("^#{1,6}\\s+".toRegex(), "")
                    .replaceFirst("^[-*] ".toRegex(), "• ")
                    .replace("**", "")
                    .replace("`", "")
            val start = out.length
            out.append(clean).append("\n")
            if (heading)
                out.setSpan(
                    StyleSpan(Typeface.BOLD),
                    start,
                    out.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
        }
        return out
    }

    override fun onSaveInstanceState(out: Bundle) {
        if (scroll != null) out.putInt("scroll", scroll!!.getScrollY())
        super.onSaveInstanceState(out)
    }
}

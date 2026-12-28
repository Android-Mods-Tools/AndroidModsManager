package dev.ryuya.androidmods

import android.app.LocaleManager
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager.NameNotFoundException
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.LocaleList
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MenuItem
import android.view.MenuItem.OnMenuItemClickListener
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.CompoundButton
import android.widget.CompoundButton.OnCheckedChangeListener
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.R as MR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import java.text.DateFormat
import java.util.Date

/** アプリ一覧、更新キュー、設定を表示する。 */
class MainActivity : InstallerActivity() {
    private var tabs: SettingsTabs? = null
    private var appList: LinearLayout? = null
    private var updateList: LinearLayout? = null
    private var updatesPanel: LinearLayout? = null
    private var updatesEmpty: MaterialTextView? = null
    private var summary: MaterialTextView? = null
    private var lastCheck: MaterialTextView? = null
    private var githubTokenStatus: MaterialTextView? = null
    private var installerStatus: MaterialTextView? = null
    private var batchNoteView: MaterialTextView? = null
    private var activityMessage: MaterialTextView? = null
    private var empty: MaterialTextView? = null
    private var progress: LinearProgressIndicator? = null
    private var check: MaterialButton? = null
    private var batch: MaterialButton? = null
    private var installAll: MaterialButton? = null
    private var search: String = ""
    private var filter: Int = 0
    private var built: Boolean = false
    private data class AppRow(val status: AppStatus, val view: View, val divider: View?, val searchText: String)
    private data class CachedIcon(val packageName: String?, val code: Long?, val picture: Drawable?, val fallback: Boolean)
    private val icons = mutableMapOf<String?, CachedIcon>()
    private var rows = emptyList<AppRow>()
    private var displayedUpdates = emptyList<AppStatus>()

    public override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        if (saved != null) {
            search = saved.getString("search", "")
            filter = saved.getInt("filter")
        }
        val root = Ui.root(this, getString(R.string.app_name), false)
        val toolbar: MaterialToolbar? = root.getChildAt(0) as MaterialToolbar?
        toolbar!!
            .getMenu()
            .add(R.string.language)
            .setOnMenuItemClickListener(
                OnMenuItemClickListener { item: MenuItem? ->
                    language()
                    true
                },
            )
        tabs = SettingsTabs(this, root, saved)
        buildApps(tabs!!.page(R.string.apps_tab))
        buildUpdates(tabs!!.page(R.string.updates_tab))
        buildSettings(tabs!!.page(R.string.settings_tab))
        built = true
        tabs!!.restore()
        refreshView()
        if (state!!.preferences.getBoolean("auto_check", true)) state!!.refresh(false)
    }

    private fun style(view: MaterialTextView, appearance: Int, muted: Boolean): MaterialTextView {
        view.setTextAppearance(appearance)
        view.setPadding(0, 0, 0, 0)
        if (muted) view.setTextColor(MaterialColors.getColor(view, MR.attr.colorOnSurfaceVariant))
        return view
    }

    private fun spaced(top: Int, height: Int = -2): LayoutParams {
        val params = LayoutParams(-1, height)
        params.topMargin = Ui.dp(this, top)
        return params
    }

    private fun buildApps(page: LinearLayout) {
        summary = style(Ui.text(this, "", true), MR.style.TextAppearance_Material3_TitleLarge, false)
        summary!!.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0)
        page.addView(summary, LayoutParams(-1, -2))
        val window = resources.configuration
        val stackHeader = window.screenWidthDp < 600 && window.fontScale >= 1.5f
        val header = LinearLayout(this).apply {
            orientation = if (stackHeader) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (stackHeader) Gravity.START else Gravity.CENTER_VERTICAL
        }
        lastCheck = style(Ui.text(this, "", false), MR.style.TextAppearance_Material3_BodyMedium, true)
        lastCheck!!.setPadding(Ui.dp(this, 4), 0, 0, 0)
        val timestampParams =
            if (stackHeader) LayoutParams(-1, -2) else LayoutParams(0, -2, 1f)
        header.addView(lastCheck, timestampParams)
        check = Ui.tonal(this, R.string.check_updates)
        check!!.setOnClickListener(
            android.view.View.OnClickListener { v: View? -> state!!.refresh(true) },
        )
        val checkParams = LayoutParams(-2, -2)
        if (stackHeader) checkParams.topMargin = Ui.dp(this, 8)
        else checkParams.marginStart = Ui.dp(this, 12)
        header.addView(check, checkParams)
        page.addView(header, spaced(2))
        progress = LinearProgressIndicator(this)
        progress!!.setIndeterminate(true)
        progress!!.setTrackCornerRadius(Ui.dp(this, 2))
        page.addView(progress, spaced(10))
        activityMessage =
            style(Ui.text(this, "", false), MR.style.TextAppearance_Material3_BodySmall, true)
        activityMessage!!.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        activityMessage!!.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0)
        page.addView(activityMessage, spaced(6))

        val field = TextInputLayout(this)
        field.setHintEnabled(false)
        field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_FILLED)
        val radius = Ui.dp(this, 28).toFloat()
        field.setBoxCornerRadii(radius, radius, radius, radius)
        field.setBoxStrokeWidth(0)
        field.setBoxStrokeWidthFocused(0)
        field.setBoxBackgroundColor(Ui.color(this, MR.attr.colorSurfaceContainerHigh))
        field.setStartIconDrawable(androidx.appcompat.R.drawable.abc_ic_search_api_material)
        field.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT)
        val input = TextInputEditText(field.getContext())
        input.setHint(R.string.search_apps)
        input.setSingleLine(true)
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH)
        input.setText(search)
        field.addView(input, LayoutParams(-1, -2))
        page.addView(field, spaced(16))
        input.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                    search = s.toString()
                    filterRows()
                }

                override fun afterTextChanged(s: Editable?) {}
            },
        )
        val chips = ChipGroup(this)
        chips.setSingleSelection(true)
        chips.setSelectionRequired(true)
        chips.setChipSpacingHorizontal(Ui.dp(this, 8))
        chips.setChipSpacingVertical(Ui.dp(this, 4))
        val chipContext = ContextThemeWrapper(this, R.style.ThemeOverlay_Mods_FilterChip)
        val names =
            intArrayOf(R.string.all_apps, R.string.installed_filter, R.string.available_filter)
        for (i in names.indices) {
            val which: Int = i
            val chip = Chip(chipContext)
            chip.setId(View.generateViewId())
            chip.setText(names[i])
            chip.setCheckable(true)
            chips.addView(chip)
            chip.setChecked(filter == i)
            chip.setOnCheckedChangeListener(
                OnCheckedChangeListener { b: CompoundButton?, on: Boolean ->
                    if (on) {
                        filter = which
                        filterRows()
                    }
                },
            )
        }
        page.addView(chips, spaced(4))
        appList = Ui.group(this, page, 8)
        empty = Ui.empty(this, getString(R.string.no_results))
        page.addView(empty, LayoutParams(-1, -2))
    }

    private fun buildUpdates(page: LinearLayout) {
        updatesPanel = Ui.vertical(this)
        batch = Ui.button(this, R.string.download_all, true)
        batch!!.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                val pending = displayedUpdates.filter { it.pendingDownload }.map { it.app.repo }
                download(pending, false)
            },
        )
        batch!!.setMinHeight(Ui.dp(this, 56))
        updatesPanel!!.addView(batch, LayoutParams(-1, -2))
        installAll = Ui.tonal(this, R.string.install_all)
        installAll!!.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                installPrepared(displayedUpdates.filter { it.ready != null }.map { it.app.repo })
            },
        )
        installAll!!.setMinHeight(Ui.dp(this, 56))
        updatesPanel!!.addView(installAll, spaced(4))
        batchNoteView =
            style(
                Ui.text(this, getString(R.string.batch_note), false),
                MR.style.TextAppearance_Material3_BodyMedium,
                true,
            )
        batchNoteView!!.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0)
        updatesPanel!!.addView(batchNoteView, spaced(8))
        page.addView(updatesPanel, LayoutParams(-1, -2))
        updateList = Ui.group(this, page, 16)
        updatesEmpty = Ui.empty(this, getString(R.string.no_updates))
        page.addView(updatesEmpty, LayoutParams(-1, -2))
    }

    private fun buildSettings(page: LinearLayout?) {
        Ui.section(this, page!!, getString(R.string.updates_tab), 0)
        val channels = Ui.group(this, page, 0)
        toggle(channels, R.string.previews, R.string.previews_note, "previews", true)
        Ui.divider(this, channels, 16)
        toggle(channels, R.string.auto_check, R.string.auto_check_note, "auto_check", true)
        Ui.section(this, page, getString(R.string.installer_section_title), 28)
        val installGroup = Ui.group(this, page, 0)
        installerStatus =
            Ui.navRow(
                this,
                installGroup,
                getString(R.string.installer_title),
                android.view.View.OnClickListener { v: View? -> InstallerDialog.show(this, state!!) },
            )
        Ui.footnote(this, page, getString(R.string.installer_note), 10)
        Ui.section(this, page, getString(R.string.network_title), 28)
        val sources = Ui.group(this, page, 0)
        githubTokenStatus =
            Ui.navRow(
                this,
                sources,
                getString(R.string.github_token_title),
                android.view.View.OnClickListener { v: View? -> GitHubTokenDialog.show(this, state!!) },
            )
        Ui.footnote(this, page, getString(R.string.network_note), 10)
        Ui.footnote(this, page, getString(R.string.permissions_note), 8)

        Ui.section(this, page, getString(R.string.about), 28)
        val about = Ui.group(this, page, 0)
        note(about, getString(R.string.version_label, BuildConfig.VERSION_NAME), true)
        Ui.divider(this, about, 16)
        Ui.navRow(
            this,
            about,
            getString(R.string.legal_title),
            android.view.View.OnClickListener { v: View? ->
                startActivity(Intent(this, LicensesActivity::class.java))
            },
        )
        Ui.divider(this, about, 16)
        Ui.navRow(
            this,
            about,
            getString(R.string.source),
            android.view.View.OnClickListener { v: View? ->
                Ui.browse(this, "https://github.com/Android-Mods-Tools/AndroidModsManager")
            },
        )
        Ui.footnote(this, page, getString(R.string.privacy), 10)
    }

    private fun showTokenStatus(status: Int) {
        val v = githubTokenStatus ?: return
        v.setText(status)
        v.setVisibility(View.VISIBLE)
        val problem =
            status == R.string.github_token_rejected || status == R.string.github_token_unavailable
        v.setTextColor(
            Ui.color(
                this,
                if (problem) androidx.appcompat.R.attr.colorError else MR.attr.colorOnSurfaceVariant,
            )
        )
    }

    private fun note(parent: LinearLayout, text: String, primary: Boolean) {
        val v =
            style(
                Ui.text(this, text, false),
                if (primary) MR.style.TextAppearance_Material3_BodyLarge
                else MR.style.TextAppearance_Material3_BodyMedium,
                !primary,
            )
        v.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14))
        parent.addView(v, LayoutParams(-1, -2))
    }

    private fun toggle(
        parent: LinearLayout,
        title: Int,
        note: Int,
        key: String?,
        fallback: Boolean,
    ) {
        val cell = Ui.vertical(this)
        cell.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 14))
        val toggle = MaterialSwitch(this)
        toggle.setText(title)
        toggle.setTextAppearance(MR.style.TextAppearance_Material3_BodyLarge)
        toggle.setMinHeight(Ui.dp(this, 48))
        toggle.setChecked(state!!.preferences.getBoolean(key, fallback))
        cell.addView(toggle, LayoutParams(-1, -2))
        val caption =
            style(Ui.text(this, getString(note), false), MR.style.TextAppearance_Material3_BodyMedium, true)
        caption.setPadding(0, 0, Ui.dp(this, 64), 0)
        cell.addView(caption, LayoutParams(-1, -2))
        parent.addView(cell, LayoutParams(-1, -2))
        toggle.setOnCheckedChangeListener(
            OnCheckedChangeListener { b: CompoundButton?, on: Boolean ->
                state!!.preferences.edit().putBoolean(key, on).apply()
                state!!.notifyChanged()
            },
        )
    }

    override fun refreshView() {
        if (!built) return
        val tokenStatus = state!!.gitHubTokenStatus()
        showTokenStatus(tokenStatus)
        val installerConfig = InstallerPreference.read(state!!.preferences)
        installerStatus?.let { v ->
            v.setText(InstallerPreference.summary(this, installerConfig))
            v.setVisibility(View.VISIBLE)
        }
        batchNoteView?.setText(
            if (installerConfig.mode.isPrivileged()) R.string.batch_note_privileged
            else R.string.batch_note,
        )
        val statuses = state!!.apps.orEmpty().filterNotNull().map { AppStatus.read(this, state!!, it) }
        val installed = statuses.count { it.installed != null }
        val updates = statuses.count { it.hasUpdate }
        val ready = statuses.count { it.ready != null }
        val pendingDownloads = statuses.count { it.pendingDownload }
        summary!!.setText(getString(R.string.overview, installed, updates))
        val checked = state!!.preferences.getLong("last_check", 0)
        lastCheck!!.setText(
            if (checked == 0L) getString(R.string.not_checked)
            else
                getString(
                    R.string.last_check,
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(checked)),
                ),
        )
        check!!.setEnabled(!state!!.checking)
        batch!!.isEnabled = !state!!.downloading && pendingDownloads > 0
        batch!!.visibility = if (pendingDownloads > 0) View.VISIBLE else View.GONE
        installAll!!.visibility = if (ready > 0) View.VISIBLE else View.GONE
        updatesPanel!!.visibility = if (pendingDownloads > 0 || ready > 0) View.VISIBLE else View.GONE
        renderLists(statuses)
        renderProgress(tokenStatus)
    }

    override fun refreshProgress() {
        if (built) renderProgress(0)
    }

    private fun renderProgress(tokenStatus: Int) {
        progress!!.setVisibility(
            if (state!!.checking || state!!.downloading) View.VISIBLE else View.GONE,
        )
        var message: String = ""
        if (state!!.checking)
            message = getString(R.string.checking, state!!.completed, state!!.apps!!.size)
        else if (state!!.downloading) {
            val app = state!!.find(state!!.downloadRepo)
            message =
                getString(
                    R.string.download_progress,
                    if (app == null) getString(R.string.preparing) else app.title,
                    state!!.downloadPercent,
                )
        } else if (state!!.retryAt > System.currentTimeMillis())
            message =
                getString(
                    R.string.limits,
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(state!!.retryAt)),
                )
        else if (!state!!.downloadError.isEmpty()) message = Ui.error(this, state!!.downloadError)
        else if (tokenStatus == R.string.github_token_rejected || tokenStatus == R.string.github_token_unavailable)
            message = getString(tokenStatus)
        else if (!state!!.errors.isEmpty()) message = getString(R.string.cached)
        activityMessage!!.setText(message)
        activityMessage!!.setVisibility(if (message.isEmpty()) View.GONE else View.VISIBLE)
    }

    private fun renderLists(statuses: List<AppStatus>) {
        val parent = appList ?: return
        val updates = updateList ?: return
        if (rows.map { it.status } != statuses) {
            val previousRows = rows.associateBy { it.status.app.repo }
            val sameOrder = rows.map { it.status.app.repo } == statuses.map { it.app.repo }
            if (!sameOrder) parent.removeAllViews()
            rows = statuses.mapIndexed { index, status ->
                val app = status.app
                val old = previousRows[app.repo]
                if (sameOrder && old != null && old.status == status) return@mapIndexed old
                val view = row(status)
                val divider = if (sameOrder && old != null) {
                    val position = parent.indexOfChild(old.view)
                    parent.removeViewAt(position)
                    parent.addView(view, position, LayoutParams(-1, -2))
                    old.divider
                } else {
                    if (index > 0) Ui.divider(this, parent, 76)
                    val before = if (index > 0) parent.getChildAt(parent.childCount - 1) else null
                    parent.addView(view, LayoutParams(-1, -2))
                    before
                }
                AppRow(status, view, divider, (app.title + " " + app.description + " " + app.packageName).lowercase())
            }
            icons.keys.retainAll(statuses.map { it.app.repo }.toSet())
            filterRows()
        }
        val current = statuses.filter { it.inUpdates }
        if (displayedUpdates != current) {
            displayedUpdates = current
            updates.removeAllViews()
            for (status in current) {
                if (updates.childCount > 0) Ui.divider(this, updates, 76)
                updates.addView(row(status), LayoutParams(-1, -2))
            }
        }
        val updating = current.size
        updatesEmpty!!.setVisibility(if (updating == 0) View.VISIBLE else View.GONE)
        (updateList!!.getParent() as View)
            .setVisibility(if (updating == 0) View.GONE else View.VISIBLE)
        val updatesLabel =
            if (updating > 0) getString(R.string.updates_tab_count, updating)
            else getString(R.string.updates_tab)
        tabs?.tabs?.getTabAt(1)?.let { tab ->
            if (tab.text != updatesLabel) tab.text = updatesLabel
        }
    }

    /** 検索中は既存行と、その直前の区切り線の表示だけを切り替える。 */
    private fun filterRows() {
        if (!built) return
        val needle = TextCompatibility.strip(search).lowercase()
        var shown = 0
        for (row in rows) {
            val installed = row.status.installed != null || row.status.previous != null
            val visible = (filter == 0 || filter == 1 && installed || filter == 2 && !installed) &&
                row.searchText.contains(needle)
            row.view.visibility = if (visible) View.VISIBLE else View.GONE
            row.divider?.visibility = if (visible && shown > 0) View.VISIBLE else View.GONE
            if (visible) shown++
        }
        empty!!.visibility = if (shown == 0) View.VISIBLE else View.GONE
        (appList!!.parent as View).visibility = if (shown == 0) View.GONE else View.VISIBLE
    }

    private fun row(item: AppStatus): View {
        val app = item.app
        val row = LinearLayout(this)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.setMinimumHeight(Ui.dp(this, 72))
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12))
        Ui.ripple(row)
        val installed = item.installed
        val cached = icons[app.repo]?.takeIf {
            it.packageName == app.packageName && it.code == installed?.code
        } ?: try {
            CachedIcon(app.packageName, installed?.code, packageManager.getApplicationIcon(app.packageName!!), false)
        } catch (_: NameNotFoundException) {
            CachedIcon(app.packageName, installed?.code, getDrawable(R.drawable.ic_manager_mono), true)
        }
        icons[app.repo] = cached
        val icon = Ui.icon(this, cached.picture?.constantState?.newDrawable(resources) ?: cached.picture, cached.fallback, 44)
        row.addView(icon, LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)))
        val text = Ui.vertical(this)
        text.setPadding(Ui.dp(this, 16), 0, 0, 0)
        row.addView(text, LayoutParams(0, -2, 1f))
        text.addView(
            style(Ui.text(this, app.title, true), MR.style.TextAppearance_Material3_TitleMedium, false),
            LayoutParams(-1, -2),
        )
        val previous = item.previous
        val subtitle = when {
            installed != null -> getString(R.string.installed_version, installed.name)
            previous != null -> getString(R.string.migration_previous_version, previous.name)
            else -> getString(R.string.not_installed)
        }
        val status = item.label
        val tone = when {
            status == getString(R.string.migration_needed) ||
                status == getString(R.string.migration_remove_previous) -> Ui.TONE_WARN
            item.ready != null || item.hasUpdate -> Ui.TONE_ACCENT
            previous != null -> Ui.TONE_WARN
            else -> Ui.TONE_NEUTRAL
        }
        val meta =
            if (tone == Ui.TONE_NEUTRAL && status != subtitle) "$subtitle · $status" else subtitle
        text.addView(
            style(Ui.text(this, meta, false), MR.style.TextAppearance_Material3_BodyMedium, true),
            spaced(2),
        )
        if (tone != Ui.TONE_NEUTRAL) {
            val pill = LayoutParams(-2, -2)
            pill.topMargin = Ui.dp(this, 8)
            text.addView(Ui.badge(this, status, tone), pill)
        }
        row.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                startActivity(
                    Intent(this, AppDetailActivity::class.java).putExtra("repo", app.repo),
                )
            },
        )
        row.setFocusable(true)
        row.setContentDescription(app.title + ", " + subtitle + ", " + status)
        return row
    }

    private fun language() {
        val localeManager = getSystemService(LocaleManager::class.java)
        val currentLocales = localeManager?.applicationLocales
        val currentTag =
            if (currentLocales != null && !currentLocales.isEmpty) {
                currentLocales[0]?.toLanguageTag()
            } else {
                null
            }
        val checked = AppLanguageOptions.selectedIndex(currentTag)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.language)
            .setSingleChoiceItems(
                AppLanguageOptions.labels(getString(R.string.system_language)),
                checked,
                DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                    localeManager?.setApplicationLocales(
                        LocaleList.forLanguageTags(AppLanguageOptions.tagAt(which)),
                    )
                    dialog?.dismiss()
                },
            )
            .show()
    }

    override fun onDestroy() {
        tabs?.dispose()
        super.onDestroy()
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("search", search)
        out.putInt("filter", filter)
        tabs!!.save(out)
        super.onSaveInstanceState(out)
    }
}

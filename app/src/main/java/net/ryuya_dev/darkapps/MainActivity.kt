package net.ryuya_dev.darkapps

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.MenuItem
import android.view.MenuItem.OnMenuItemClickListener
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.textview.MaterialTextView
import java.util.EnumMap
import kotlin.jvm.JvmField
import kotlin.math.round

/* Material 3 の設定画面に操作を受け付けない配色見本を表示する。 */
class MainActivity : AppCompatActivity() {
    private class PageState {
        @JvmField var status: MaterialTextView? = null
        @JvmField var preview: MaterialCardView? = null
        @JvmField var previewBody: LinearLayout? = null
    }

    private val pages: MutableMap<SupportedApp, MainActivity.PageState?> =
        EnumMap<SupportedApp, MainActivity.PageState?>(SupportedApp::class.java)
    private var tabs: SettingsTabs? = null

    public override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false)
        val root = vertical()
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(
            root,
            OnApplyWindowInsetsListener { v: View?, insets: WindowInsetsCompat? ->
                val bars = insets!!.getInsets(Type.systemBars() or Type.displayCutout())
                v!!.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets!!
            },
        )
        val toolbar = MaterialToolbar(this)
        toolbar.setTitle(R.string.app_name)
        toolbar
            .getMenu()
            .add(R.string.language)
            .setOnMenuItemClickListener(
                OnMenuItemClickListener { item: MenuItem? ->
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
                    true
                },
            )
        root.addView(toolbar)
        tabs = SettingsTabs(this, root, saved)
        for (app in SupportedApp.entries) appearance(tabs!!.page(app.title), app)
        about(tabs!!.page(R.string.about_tab))
        tabs!!.restore()
        ViewCompat.requestApplyInsets(root)
    }

    @SuppressLint("ApplySharedPref") // 手動リセットは直後のホスト再起動で読み取るため commit() を使用する。
    private fun appearance(page: LinearLayout, app: SupportedApp) {
        val section = MainActivity.PageState()
        pages.put(app, section)
        val prefs = app.settings(this)
        val master = card(page, true)
        val enabled = MaterialSwitch(this)
        enabled.setId(View.generateViewId())
        enabled.setText(getString(R.string.enabled, getString(app.title)))
        enabled.setMinHeight(dp(56))
        enabled.setTextAppearance(
            com.google.android.material.R.style.TextAppearance_Material3_TitleMedium,
        )
        enabled.setTextColor(
            MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOnPrimaryContainer,
                "DarkAppTools",
            ),
        )
        enabled.setChecked(prefs!!.getBoolean("enabled", true))
        master.addView(enabled, android.widget.LinearLayout.LayoutParams(-1, -2))
        master.addView(text(R.string.enabled_note, false, onPrimary = true))
        enabled.setOnCheckedChangeListener(
            android.widget.CompoundButton.OnCheckedChangeListener {
                button: CompoundButton?,
                value: Boolean ->
                prefs!!.edit().putBoolean("enabled", value).apply()
                changed(app)
            },
        )
        val theme = group(page)
        theme.addView(sectionHeading(R.string.appearance))
        val choices = RadioGroup(this)
        val mode = ThemeChoice.valid(prefs!!.getString("mode", ThemeChoice.SYSTEM))
        val values = arrayOf<String?>(ThemeChoice.SYSTEM, ThemeChoice.DARK, ThemeChoice.LIGHT)
        val labels = intArrayOf(R.string.mode_system, R.string.mode_dark, R.string.mode_light)
        for (i in values.indices) {
            val choice = MaterialRadioButton(this)
            choice.setId(View.generateViewId())
            choice.setTag(values[i])
            choice.setText(labels[i])
            choice.setMinHeight(dp(52))
            choices.addView(choice, android.widget.RadioGroup.LayoutParams(-1, -2))
            if (values[i] == mode) choice.setChecked(true)
        }
        theme.addView(choices)
        choices.setOnCheckedChangeListener(
            android.widget.RadioGroup.OnCheckedChangeListener { group: RadioGroup?, id: Int ->
                val choice = group!!.findViewById<View?>(id)
                if (choice == null) return@OnCheckedChangeListener
                prefs!!.edit().putString("mode", choice.getTag() as String?).apply()
                changed(app)
            },
        )
        val restart = text(R.string.restart_note, false)
        restart.setPadding(0, dp(8), 0, dp(2))
        theme.addView(restart)
        val sample = group(page)
        sample.addView(sectionHeading(R.string.preview_title))
        section.preview = MaterialCardView(this)
        section.preview!!.setRadius(dp(20).toFloat())
        section.preview!!.setCardElevation(0f)
        section.preview!!.setStrokeWidth(0)
        section.previewBody = vertical()
        section.previewBody!!.setPadding(dp(20), dp(22), dp(20), dp(22))
        section.preview!!.addView(section.previewBody)
        val size = android.widget.LinearLayout.LayoutParams(-1, -2)
        size.topMargin = dp(16)
        size.bottomMargin = dp(12)
        sample.addView(section.preview, size)
        sample.addView(text(R.string.preview_note, false))
        updatePreview(app)
        val state = group(page)
        state.addView(sectionHeading(R.string.status_title))
        section.status = text(R.string.status_waiting, false)
        section.status!!.setTextAppearance(
            com.google.android.material.R.style.TextAppearance_Material3_BodyLarge,
        )
        section.status!!.setTextColor(
            MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOnSurface,
                "DarkAppTools",
            ),
        )
        section.status!!.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        section.status!!.setPadding(0, dp(4), 0, dp(8))
        state.addView(section.status)
        val open = button(R.string.open_target)
        open.setText(getString(R.string.open_target, getString(app.title)))
        open.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                launchExternal { packageManager.getLaunchIntentForPackage(app.packageName) }
            },
        )
        state.addView(open, buttonSize())
        val info = button(R.string.app_info)
        info.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                launchExternal {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + app.packageName),
                    )
                }
            },
        )
        state.addView(info, buttonSize())
        val reset = button(R.string.guard_reset)
        reset.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                // 手動リセット時刻は直後の再起動で参照されるため同期保存する。
                val saved = app.settings(this)!!.edit().putLong("reset", System.currentTimeMillis()).commit()
                val accepted = saved && runCatching {
                    contentResolver.call(ConfigurationAccess.dexkitUri, "reset", app.packageName, null)
                        ?.getBoolean("reset") == true
                }.getOrDefault(false)
                if (accepted) changed(app)
                else Toast.makeText(this, R.string.reset_failed, Toast.LENGTH_SHORT).show()
            },
        )
        state.addView(reset, buttonSize())
    }

    private fun launchExternal(intent: () -> Intent?) {
        val message = try {
            val target = intent()
            if (target != null) {
                startActivity(target)
                return
            }
            R.string.not_installed
        } catch (_: ActivityNotFoundException) {
            R.string.launch_failed
        } catch (_: SecurityException) {
            R.string.launch_failed
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun changed(app: SupportedApp) {
        app.settings(this)!!.edit().putString("state", "waiting").apply()
        ConfigProvider.changed(this, app)
        updatePreview(app)
        refreshStatus(app)
    }

    private fun updatePreview(app: SupportedApp) {
        val section = pages.get(app)
        if (section!!.preview == null) return
        val prefs = app.settings(this)
        val night: Boolean =
            ((getResources().getConfiguration().uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES)
        val dark =
            ThemeChoice.dark(
                prefs!!.getBoolean("enabled", true),
                prefs!!.getString("mode", ThemeChoice.SYSTEM),
                night,
            )
        // 端末と異なる明暗を選んだ場合は、プレビューだけ選択したテーマで解決する。
        val previewContext =
            if (dark == night) this
            else {
                val config = Configuration(resources.configuration).apply {
                    val mode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                }
                val preview = ContextThemeWrapper(createConfigurationContext(config), R.style.AppTheme)
                if (isMaterialYouEnabled(this)) DynamicColors.wrapContextIfAvailable(preview) else preview
            }
        fun previewColor(attribute: Int) =
            MaterialColors.getColor(previewContext, attribute, "DarkAppTools")

        section.preview!!.setCardBackgroundColor(previewColor(com.google.android.material.R.attr.colorSurface))
        section!!.previewBody!!.removeAllViews()
        val title =
            text(
                when (app) {
                    SupportedApp.SESAME -> R.string.preview_name
                    SupportedApp.POVO -> R.string.povo_preview_name
                    SupportedApp.UGREEN -> R.string.ugreen_preview_name
                },
                true,
            )
        title.setAccessibilityHeading(false)
        title.setTextColor(previewColor(com.google.android.material.R.attr.colorOnSurface))
        section!!.previewBody!!.addView(title)
        val subtitle =
            text(
                when (app) {
                    SupportedApp.SESAME -> R.string.preview_detail
                    SupportedApp.POVO -> R.string.povo_preview_detail
                    SupportedApp.UGREEN -> R.string.ugreen_preview_detail
                },
                false,
            )
        subtitle.setTextColor(previewColor(com.google.android.material.R.attr.colorOnSurfaceVariant))
        subtitle.setPadding(0, dp(8), 0, dp(16))
        section!!.previewBody!!.addView(subtitle)
        // 対象アプリの状態表示が元の色を保つことを示す見本。
        val line = View(this)
        line.setBackgroundColor(
            when (app) {
                SupportedApp.SESAME -> -0xd7514f
                SupportedApp.POVO -> -0x1a00
                SupportedApp.UGREEN -> 0xff49c98d.toInt()
            },
        )
        section!!
            .previewBody!!
            .addView(line, android.widget.LinearLayout.LayoutParams(dp(36), dp(4)))
    }

    private fun about(page: LinearLayout) {
        addMaterialYouCard(page)
        val startup = card(page, false)
        startup.addView(
            MaterialSwitch(this).apply {
                setText(R.string.start_on_boot)
                minHeight = (56 * resources.displayMetrics.density).toInt()
                isChecked = BootSettings.enabled(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    BootSettings.setEnabled(this@MainActivity, checked)
                }
            },
        )
        startup.addView(text(R.string.start_on_boot_detail, false))
        val setup = card(page, false)
        setup.addView(text(R.string.setup_title, true))
        setup.addView(text(R.string.setup_body, false))
        val compatibility = card(page, false)
        compatibility.addView(text(R.string.compatibility, true))
        compatibility.addView(text(R.string.compatibility_body, false))
        val guard = card(page, false)
        guard.addView(text(R.string.guard_title, true))
        guard.addView(text(R.string.guard_body, false))
        val app = card(page, false)
        val version = text(R.string.app_name, true)
        app.addView(version)
        val number = MaterialTextView(this)
        number.setText(BuildConfig.VERSION_NAME)
        number.setTextAppearance(
            com.google.android.material.R.style.TextAppearance_Material3_LabelLarge,
        )
        number.setTextColor(
            MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                "DarkAppTools",
            ),
        )
        app.addView(number)
        app.addView(text(R.string.privacy_body, false))
        val source = button(R.string.github)
        source.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                launchExternal {
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/OneUI-Mods/DarkAppTools"),
                    )
                }
            },
        )
        app.addView(source, buttonSize())
        val licenses = button(R.string.legal_title)
        licenses.setOnClickListener(
            android.view.View.OnClickListener { v: View? ->
                startActivity(Intent(this, LicensesActivity::class.java))
            },
        )
        app.addView(licenses, buttonSize())
    }

    private fun refreshStatus(app: SupportedApp) {
        val section = pages.get(app)
        if (section == null || section.status == null) return
        val state = app.settings(this)!!.getString("state", "waiting")
        val label: Int =
            when (state) {
                "dark" -> R.string.status_dark
                "light" -> R.string.status_light
                "disabled" -> R.string.status_disabled
                "blocked" -> R.string.status_blocked
                "unsupported" -> R.string.status_unsupported
                "error" -> R.string.status_error
                else -> R.string.status_waiting
            }
        section!!.status!!.setText(label)
    }

    override fun onResume() {
        super.onResume()
        // 設定画面が背面にある間に対象アプリが再インストールされる場合がある。
        ConfigurationAccess.grant(this)
        for (app in SupportedApp.entries) refreshStatus(app)
    }

    override fun onSaveInstanceState(out: Bundle) {
        tabs!!.save(out!!)
        super.onSaveInstanceState(out!!)
    }

    private fun vertical(): LinearLayout {
        val layout = LinearLayout(this)
        layout.setOrientation(LinearLayout.VERTICAL)
        return layout
    }

    private fun group(parent: LinearLayout): LinearLayout = vertical().apply {
        setPadding(dp(4), dp(4), dp(4), dp(12))
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun sectionHeading(label: Int): MaterialTextView = text(label, true).apply {
        setTextColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary))
    }

    private fun card(parent: LinearLayout, primary: Boolean): LinearLayout {
        val card = MaterialCardView(this)
        card.setRadius(dp(24).toFloat())
        card.setCardElevation(0f)
        card.setStrokeWidth(0)
        card.setCardBackgroundColor(
            MaterialColors.getColor(
                this,
                if (primary) com.google.android.material.R.attr.colorPrimaryContainer
                else com.google.android.material.R.attr.colorSurfaceContainerLow,
                "DarkAppTools",
            ),
        )
        val body = vertical()
        body.setPadding(dp(20), dp(16), dp(20), dp(16))
        card.addView(body)
        val size = android.widget.LinearLayout.LayoutParams(-1, -2)
        size.bottomMargin = dp(16)
        parent.addView(card, size)
        return body
    }

    private fun text(label: Int, title: Boolean, onPrimary: Boolean = false): MaterialTextView {
        val view = MaterialTextView(this)
        view.setText(label)
        view.setTextAppearance(
            if (title) com.google.android.material.R.style.TextAppearance_Material3_TitleMedium
            else com.google.android.material.R.style.TextAppearance_Material3_BodyMedium,
        )
        view.setTextColor(
            MaterialColors.getColor(
                this,
                when {
                    onPrimary -> com.google.android.material.R.attr.colorOnPrimaryContainer
                    title -> com.google.android.material.R.attr.colorOnSurface
                    else -> com.google.android.material.R.attr.colorOnSurfaceVariant
                },
                "DarkAppTools",
            ),
        )
        if (title) view.setAccessibilityHeading(true)
        view.setLineSpacing(dp(2).toFloat(), 1f)
        view.setPadding(0, if (title) dp(4) else dp(2), 0, if (title) dp(4) else dp(6))
        return view
    }

    private fun button(label: Int): MaterialButton {
        val view =
            MaterialButton(
                this,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle,
            )
        view.setText(label)
        view.setMinHeight(dp(48))
        view.setMinimumHeight(dp(48))
        return view
    }

    private fun buttonSize(): LinearLayout.LayoutParams {
        val size = LinearLayout.LayoutParams(-1, -2)
        size.topMargin = dp(8)
        return size
    }

    private fun dp(value: Int): Int {
        return Math.round(value * getResources().getDisplayMetrics().density)
    }
}

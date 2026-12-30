package dev.romaddit.mod

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Pure Android framework settings dialog with presets, grouped sections, multi-option
 * selectors, cache clearing, reset, live diagnostics, and automatic EN/RU localization.
 * Uses explicit Java-style listeners so R8 emits zero host-missing kotlin-stdlib refs.
 */
object SettingsDialog {
    private class SwitchBinding(
        @JvmField val spec: RomadditPrefs.ToggleSpec,
        @JvmField val sw: Switch
    )

    private class SelectorBinding(
        @JvmField val key: String,
        @JvmField val labels: Array<String>,
        @JvmField val chip: TextView
    )

    private class RefreshGuard {
        @JvmField var updating: Boolean = false
    }

    @JvmStatic
    fun show(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        val lang = Locale.getDefault().language as java.lang.String
        val isRu = lang.equalsIgnoreCase("ru")

        val night = (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val titleColor = if (night) Color.rgb(245, 245, 247) else Color.rgb(24, 24, 27)
        val mutedColor = if (night) Color.rgb(172, 174, 182) else Color.rgb(98, 100, 108)
        val surfaceColor = if (night) Color.rgb(42, 44, 50) else Color.rgb(243, 244, 247)
        val dividerColor = if (night) Color.rgb(58, 60, 68) else Color.rgb(228, 230, 235)
        val chipBgColor = if (night) Color.argb(46, 255, 69, 0) else Color.argb(26, 255, 69, 0)
        val accentColor = Color.rgb(255, 69, 0)

        val pad = dp(activity, 16)
        val guard = RefreshGuard()
        val switchBindings = ArrayList<SwitchBinding>(RomadditPrefs.toggles.size)
        val selectorBindings = ArrayList<SelectorBinding>(4)

        val initialBools = HashMap<String, Boolean>(RomadditPrefs.toggles.size)
        var iInit = 0
        while (iInit < RomadditPrefs.toggles.size) {
            val sp = RomadditPrefs.toggles[iInit]
            initialBools[sp.key] = RomadditPrefs.isEnabled(sp.key, sp.defaultValue)
            iInit++
        }
        val initialRgQuality = RomadditPrefs.cachedRedgifsQuality
        val initialDlQuality = RomadditPrefs.cachedRedgifsDownloadQuality
        val initialPrefetch = RomadditPrefs.cachedRedgifsPrefetch
        val initialRefreshMode = RomadditPrefs.cachedRefreshRateMode

        fun hasChanges(): Boolean {
            var k = 0
            while (k < RomadditPrefs.toggles.size) {
                val sp = RomadditPrefs.toggles[k]
                val prev = initialBools[sp.key] ?: sp.defaultValue
                if (RomadditPrefs.isEnabled(sp.key, sp.defaultValue) != prev) return true
                k++
            }
            return RomadditPrefs.cachedRedgifsQuality != initialRgQuality ||
                RomadditPrefs.cachedRedgifsDownloadQuality != initialDlQuality ||
                RomadditPrefs.cachedRedgifsPrefetch != initialPrefetch ||
                RomadditPrefs.cachedRefreshRateMode != initialRefreshMode
        }

        val diagView = TextView(activity)
        diagView.setTextColor(titleColor)
        diagView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        diagView.setLineSpacing(dp(activity, 2).toFloat(), 1.1f)
        diagView.text = RomadditRuntime.diagnosticsSummary(isRu)

        fun refreshAllControls() {
            guard.updating = true
            try {
                var idx = 0
                while (idx < switchBindings.size) {
                    val b = switchBindings[idx]
                    val target = RomadditPrefs.isEnabled(b.spec.key, b.spec.defaultValue)
                    if (b.sw.isChecked != target) {
                        b.sw.isChecked = target
                    }
                    idx++
                }
                var sIdx = 0
                while (sIdx < selectorBindings.size) {
                    val sb = selectorBindings[sIdx]
                    val v = RomadditPrefs.getInt(sb.key, 0)
                    val safeIdx = if (v in 0 until sb.labels.size) v else 0
                    sb.chip.text = sb.labels[safeIdx]
                    sIdx++
                }
                diagView.text = RomadditRuntime.diagnosticsSummary(isRu)
            } finally {
                guard.updating = false
            }
        }

        val container = LinearLayout(activity)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(pad, dp(activity, 4), pad, dp(activity, 8))

        // Presets row
        val presetLabel = TextView(activity)
        presetLabel.text = if (isRu) "БЫСТРЫЕ ПРЕСЕТЫ" else "QUICK PRESETS"
        presetLabel.setTextColor(accentColor)
        presetLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        presetLabel.setTypeface(presetLabel.typeface, Typeface.BOLD)
        presetLabel.setPadding(0, dp(activity, 4), 0, dp(activity, 6))
        container.addView(presetLabel)

        val presetsRow = LinearLayout(activity)
        presetsRow.orientation = LinearLayout.HORIZONTAL
        val presetTitles = if (isRu) {
            arrayOf("Баланс", "Экономия", "Максимум")
        } else {
            arrayOf("Default", "Data Saver", "Max Quality")
        }
        val presetIds = intArrayOf(
            RomadditPrefs.PRESET_DEFAULT,
            RomadditPrefs.PRESET_DATA_SAVER,
            RomadditPrefs.PRESET_MAX_QUALITY
        )
        var pIdx = 0
        while (pIdx < presetTitles.size) {
            val pid = presetIds[pIdx]
            val pTitle = presetTitles[pIdx]
            val btn = buildPillButton(activity, pTitle, surfaceColor, dividerColor, titleColor)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (pIdx > 0) lp.marginStart = dp(activity, 6)
            btn.layoutParams = lp
            btn.setOnClickListener(object : View.OnClickListener {
                override fun onClick(v: View?) {
                    RomadditPrefs.applyPreset(pid)
                    refreshAllControls()
                    val msg = if (isRu) "Пресет применён: " + pTitle else "Preset applied: " + pTitle
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
            })
            presetsRow.addView(btn)
            pIdx++
        }
        container.addView(presetsRow)

        fun addSectionHeader(enTitle: String, ruTitle: String) {
            val divider = View(activity)
            divider.setBackgroundColor(dividerColor)
            val dlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1))
            dlp.topMargin = dp(activity, 12)
            dlp.bottomMargin = dp(activity, 8)
            divider.layoutParams = dlp
            container.addView(divider)

            val tv = TextView(activity)
            tv.text = if (isRu) ruTitle else enTitle
            tv.setTextColor(accentColor)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            tv.setTypeface(tv.typeface, Typeface.BOLD)
            tv.setPadding(0, 0, 0, dp(activity, 2))
            container.addView(tv)
        }

        fun addToggleRowsForSection(sectionId: Int) {
            var i = 0
            val sz = RomadditPrefs.toggles.size
            while (i < sz) {
                val spec = RomadditPrefs.toggles[i]
                if (spec.section == sectionId) {
                    val row = LinearLayout(activity)
                    row.orientation = LinearLayout.HORIZONTAL
                    row.gravity = Gravity.CENTER_VERTICAL
                    row.setPadding(0, dp(activity, 7), 0, dp(activity, 7))

                    val labels = LinearLayout(activity)
                    labels.orientation = LinearLayout.VERTICAL
                    labels.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    labels.setPadding(0, 0, dp(activity, 8), 0)

                    val tvTitle = TextView(activity)
                    tvTitle.text = if (isRu) spec.titleRu else spec.title
                    tvTitle.setTextColor(titleColor)
                    tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    tvTitle.setTypeface(tvTitle.typeface, Typeface.BOLD)
                    labels.addView(tvTitle)

                    val tvSum = TextView(activity)
                    tvSum.text = if (isRu) spec.summaryRu else spec.summary
                    tvSum.setTextColor(mutedColor)
                    tvSum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    labels.addView(tvSum)

                    val sw = Switch(activity)
                    sw.isChecked = RomadditPrefs.isEnabled(spec.key, spec.defaultValue)
                    sw.setOnCheckedChangeListener(object : CompoundButton.OnCheckedChangeListener {
                        override fun onCheckedChanged(buttonView: CompoundButton?, isChecked: Boolean) {
                            if (guard.updating) return
                            if (RomadditPrefs.isEnabled(spec.key, spec.defaultValue) != isChecked) {
                                RomadditPrefs.setEnabled(spec.key, isChecked)
                            }
                        }
                    })
                    switchBindings.add(SwitchBinding(spec, sw))

                    row.addView(labels)
                    row.addView(sw)
                    row.setOnClickListener(object : View.OnClickListener {
                        override fun onClick(v: View?) {
                            sw.toggle()
                        }
                    })
                    container.addView(row)
                }
                i++
            }
        }

        fun addSelectorRow(
            key: String,
            enTitle: String,
            ruTitle: String,
            enSummary: String,
            ruSummary: String,
            enOptions: Array<String>,
            ruOptions: Array<String>
        ) {
            val labelsArr = if (isRu) ruOptions else enOptions
            val pickerTitle = if (isRu) ruTitle else enTitle

            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(activity, 7), 0, dp(activity, 7))

            val labels = LinearLayout(activity)
            labels.orientation = LinearLayout.VERTICAL
            labels.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            labels.setPadding(0, 0, dp(activity, 8), 0)

            val tvTitle = TextView(activity)
            tvTitle.text = pickerTitle
            tvTitle.setTextColor(titleColor)
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            tvTitle.setTypeface(tvTitle.typeface, Typeface.BOLD)
            labels.addView(tvTitle)

            val tvSum = TextView(activity)
            tvSum.text = if (isRu) ruSummary else enSummary
            tvSum.setTextColor(mutedColor)
            tvSum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            labels.addView(tvSum)

            val chip = TextView(activity)
            val curVal = RomadditPrefs.getInt(key, 0)
            val safeIdx = if (curVal in 0 until labelsArr.size) curVal else 0
            chip.text = labelsArr[safeIdx]
            chip.setTextColor(accentColor)
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            chip.setTypeface(chip.typeface, Typeface.BOLD)
            chip.setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5))
            val chipBg = GradientDrawable()
            chipBg.shape = GradientDrawable.RECTANGLE
            chipBg.cornerRadius = dp(activity, 12).toFloat()
            chipBg.setColor(chipBgColor)
            chip.background = chipBg

            selectorBindings.add(SelectorBinding(key, labelsArr, chip))

            row.addView(labels)
            row.addView(chip)
            row.setOnClickListener(object : View.OnClickListener {
                override fun onClick(v: View?) {
                    val selected = RomadditPrefs.getInt(key, 0)
                    AlertDialog.Builder(activity)
                        .setTitle(pickerTitle)
                        .setSingleChoiceItems(
                            labelsArr,
                            if (selected in 0 until labelsArr.size) selected else 0,
                            object : DialogInterface.OnClickListener {
                                override fun onClick(dlg: DialogInterface?, which: Int) {
                                    RomadditPrefs.setInt(key, which)
                                    refreshAllControls()
                                    dlg?.dismiss()
                                }
                            }
                        )
                        .setNegativeButton(if (isRu) "Отмена" else "Cancel", null)
                        .show()
                }
            })
            container.addView(row)
        }

        // Section 1: Feed & Ads
        addSectionHeader("FEED AND ADS", "ЛЕНТА И РЕКЛАМА")
        addToggleRowsForSection(RomadditPrefs.SECTION_FEED)

        // Section 2: Side Drawer
        addSectionHeader("SIDE DRAWER", "БОКОВАЯ ПАНЕЛЬ")
        addToggleRowsForSection(RomadditPrefs.SECTION_DRAWER)

        // Section 3: Media & Redgifs
        addSectionHeader("MEDIA AND REDGIFS", "МЕДИА И REDGIFS")
        addToggleRowsForSection(RomadditPrefs.SECTION_MEDIA)
        addSelectorRow(
            key = RomadditPrefs.KEY_REDGIFS_QUALITY,
            enTitle = "Redgifs Quality",
            ruTitle = "Качество Redgifs",
            enSummary = "Auto picks HD on Wi-Fi and SD on cellular (4x-10x smaller)",
            ruSummary = "Авто: HD на Wi-Fi и SD на мобильной сети (в 4-10x легче)",
            enOptions = arrayOf("Auto", "SD", "HD"),
            ruOptions = arrayOf("Авто", "SD", "HD")
        )
        addSelectorRow(
            key = RomadditPrefs.KEY_REDGIFS_DOWNLOAD_QUALITY,
            enTitle = "Redgifs Downloads",
            ruTitle = "Скачивание Redgifs",
            enSummary = "Download HD always or match current playback quality",
            ruSummary = "Всегда скачивать HD или как при просмотре",
            enOptions = arrayOf("HD", "Match"),
            ruOptions = arrayOf("HD", "Как видео")
        )
        addSelectorRow(
            key = RomadditPrefs.KEY_REDGIFS_PREFETCH,
            enTitle = "Redgifs Prefetch",
            ruTitle = "Предзагрузка Redgifs",
            enSummary = "Smart rewrites host prefetch to real MP4; Off saves data",
            ruSummary = "Умная: реальный MP4; Выкл: минимум трафика",
            enOptions = arrayOf("Smart", "Meta only", "Off"),
            ruOptions = arrayOf("Умная", "Только URL", "Выкл")
        )

        // Section 4: Privacy & Sharing
        addSectionHeader("PRIVACY AND SHARING", "ПРИВАТНОСТЬ И ССЫЛКИ")
        addToggleRowsForSection(RomadditPrefs.SECTION_PRIVACY)

        // Section 5: Performance
        addSectionHeader("PERFORMANCE", "ПРОИЗВОДИТЕЛЬНОСТЬ")
        addSelectorRow(
            key = RomadditPrefs.KEY_REFRESH_RATE_MODE,
            enTitle = "Refresh Rate",
            ruTitle = "Частота экрана",
            enSummary = "Request Max Hz, balanced 90 Hz, or follow system",
            ruSummary = "Максимум Гц, сбалансированные 90 Гц или системно",
            enOptions = arrayOf("Max", "90 Hz", "System"),
            ruOptions = arrayOf("Макс", "90 Гц", "Система")
        )
        addToggleRowsForSection(RomadditPrefs.SECTION_PERFORMANCE)

        // Section 6: Login & Auth
        addSectionHeader("LOGIN AND AUTH", "ВХОД И АВТОРИЗАЦИЯ")
        addToggleRowsForSection(RomadditPrefs.SECTION_AUTH)

        // Maintenance actions
        addSectionHeader("TOOLS AND DIAGNOSTICS", "ИНСТРУМЕНТЫ И ДИАГНОСТИКА")
        val actionsRow = LinearLayout(activity)
        actionsRow.orientation = LinearLayout.HORIZONTAL
        actionsRow.setPadding(0, dp(activity, 2), 0, dp(activity, 8))

        val clearCacheBtn = buildPillButton(
            activity,
            if (isRu) "Очистить кэш Redgifs" else "Clear Redgifs Cache",
            surfaceColor,
            dividerColor,
            titleColor
        )
        val clearLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        clearCacheBtn.layoutParams = clearLp
        clearCacheBtn.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View?) {
                RedgifsResolver.clearCaches()
                refreshAllControls()
                Toast.makeText(
                    activity,
                    if (isRu) "Кэш Redgifs очищен" else "Redgifs cache cleared",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        val resetBtn = buildPillButton(
            activity,
            if (isRu) "Сбросить настройки" else "Reset to Defaults",
            surfaceColor,
            dividerColor,
            accentColor
        )
        val resetLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        resetLp.marginStart = dp(activity, 6)
        resetBtn.layoutParams = resetLp
        resetBtn.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View?) {
                RomadditPrefs.resetToDefaults()
                refreshAllControls()
                Toast.makeText(
                    activity,
                    if (isRu) "Настройки сброшены" else "Defaults restored",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
        actionsRow.addView(clearCacheBtn)
        actionsRow.addView(resetBtn)
        container.addView(actionsRow)

        val diagCard = LinearLayout(activity)
        diagCard.orientation = LinearLayout.VERTICAL
        diagCard.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10))
        val diagBg = GradientDrawable()
        diagBg.shape = GradientDrawable.RECTANGLE
        diagBg.cornerRadius = dp(activity, 10).toFloat()
        diagBg.setColor(surfaceColor)
        diagBg.setStroke(dp(activity, 1), dividerColor)
        diagCard.background = diagBg
        diagCard.addView(diagView)
        container.addView(diagCard)

        val noteTv = TextView(activity)
        noteTv.text = if (isRu) {
            "Изменения ленты и сети применяются после обновления или перезапуска."
        } else {
            "Feed and network changes apply on next refresh or restart."
        }
        noteTv.setTextColor(mutedColor)
        noteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        noteTv.setPadding(0, dp(activity, 8), 0, dp(activity, 2))
        container.addView(noteTv)

        val discTv = TextView(activity)
        discTv.text = if (isRu) {
            "Неофициальный мод, не связан с Reddit Inc. Самоподписанный APK, используй на свой риск."
        } else {
            "Community mod, not affiliated with Reddit Inc. Self-signed build; use at your own risk."
        }
        discTv.setTextColor(mutedColor)
        discTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        discTv.setPadding(0, dp(activity, 2), 0, dp(activity, 2))
        container.addView(discTv)

        val header = LinearLayout(activity)
        header.orientation = LinearLayout.VERTICAL
        header.gravity = Gravity.CENTER_HORIZONTAL
        header.setPadding(pad, dp(activity, 14), pad, dp(activity, 4))

        val hTitle = TextView(activity)
        hTitle.text = "Romaddit"
        hTitle.gravity = Gravity.CENTER
        hTitle.setTextColor(accentColor)
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        hTitle.setTypeface(hTitle.typeface, Typeface.BOLD)
        header.addView(hTitle)

        val hVer = TextView(activity)
        hVer.text = "v" + BuildConfig.VERSION_NAME
        hVer.gravity = Gravity.CENTER
        hVer.setTextColor(mutedColor)
        hVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        header.addView(hVer)

        val scroll = ScrollView(activity)
        scroll.addView(container)

        AlertDialog.Builder(activity)
            .setCustomTitle(header)
            .setView(scroll)
            .setPositiveButton(
                if (isRu) "Применить и перезапустить" else "Apply & Restart",
                object : DialogInterface.OnClickListener {
                    override fun onClick(dialog: DialogInterface?, which: Int) {
                        dialog?.dismiss()
                        if (hasChanges()) {
                            restartApp(activity)
                        }
                    }
                }
            )
            .setNegativeButton(if (isRu) "Закрыть" else "Close", null)
            .show()
    }

    private fun buildPillButton(
        activity: Activity,
        label: String,
        bgColor: Int,
        strokeColor: Int,
        textColor: Int
    ): TextView {
        val tv = TextView(activity)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.setTextColor(textColor)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        tv.setTypeface(tv.typeface, Typeface.BOLD)
        tv.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8))
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.RECTANGLE
        bg.cornerRadius = dp(activity, 10).toFloat()
        bg.setColor(bgColor)
        bg.setStroke(dp(activity, 1), strokeColor)
        tv.background = bg
        return tv
    }

    private fun restartApp(activity: Activity) {
        try {
            val launch = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            activity.startActivity(launch)
        } catch (_: Throwable) {
            // Leave task running if relaunch intent is unavailable.
        }
    }

    private fun dp(activity: Activity, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            activity.resources.displayMetrics
        ).toInt()
}

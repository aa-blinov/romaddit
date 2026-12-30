package dev.romaddit.mod

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

object SettingsDialog {
    @JvmStatic
    fun show(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        val night = (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val titleColor = if (night) Color.rgb(245, 245, 245) else Color.rgb(28, 28, 30)
        val mutedColor = if (night) Color.rgb(185, 185, 190) else Color.rgb(98, 98, 106)
        val accentColor = Color.rgb(255, 69, 0)

        val pad = dp(activity, 16)
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(activity, 8), pad, dp(activity, 8))
        }

        val initialStates = HashMap<String, Boolean>(RomadditPrefs.toggles.size)
        for (spec in RomadditPrefs.toggles) {
            initialStates[spec.key] = RomadditPrefs.isEnabled(spec.key, spec.defaultValue)
        }
        fun hasChanges(): Boolean {
            for (spec in RomadditPrefs.toggles) {
                val initVal = initialStates[spec.key] ?: spec.defaultValue
                if (RomadditPrefs.isEnabled(spec.key, spec.defaultValue) != initVal) {
                    return true
                }
            }
            return false
        }

        for (spec in RomadditPrefs.toggles) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(activity, 9), 0, dp(activity, 9))
            }
            val labels = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            labels.addView(TextView(activity).apply {
                text = spec.title
                setTextColor(titleColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
            })
            labels.addView(TextView(activity).apply {
                text = spec.summary
                setTextColor(mutedColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            val sw = Switch(activity).apply {
                isChecked = RomadditPrefs.isEnabled(spec.key, spec.defaultValue)
                setOnCheckedChangeListener { _, checked ->
                    if (RomadditPrefs.isEnabled(spec.key, spec.defaultValue) != checked) {
                        RomadditPrefs.setEnabled(spec.key, checked)
                    }
                }
            }
            row.addView(labels)
            row.addView(sw)
            row.setOnClickListener { sw.toggle() }
            container.addView(row)
        }

        var oauthIdField: EditText? = null
        var oauthSecretField: EditText? = null
        if (RomadditPrefs.hasEmbeddedScriptAuth()) {
            container.addView(TextView(activity).apply {
                text = "OAuth login built in - no setup required"
                setTextColor(accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(activity, 10), 0, dp(activity, 2))
            })
        } else {
            val oauthId = EditText(activity).apply {
                hint = "Script app client ID"
                setText(RomadditPrefs.scriptClientId)
                setTextColor(titleColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6))
            }
            val oauthSecret = EditText(activity).apply {
                hint = "Script app client secret"
                setText(RomadditPrefs.scriptClientSecret)
                setTextColor(titleColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6))
            }
            oauthIdField = oauthId
            oauthSecretField = oauthSecret
            oauthId.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) saveOAuthFields(oauthIdField, oauthSecretField)
            }
            oauthSecret.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) saveOAuthFields(oauthIdField, oauthSecretField)
            }

            container.addView(TextView(activity).apply {
                text = "OAuth login (one-time setup)"
                setTextColor(accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(activity, 10), 0, dp(activity, 2))
            })
            container.addView(TextView(activity).apply {
                text = "Create a 'script' app at reddit.com/prefs/apps (redirect http://localhost:8080) and paste its ID and secret here. Email/password login then uses Reddit OAuth without Play Integrity."
                setTextColor(mutedColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, dp(activity, 2), 0, dp(activity, 6))
            })
            container.addView(oauthId)
            container.addView(oauthSecret)
        }

        container.addView(TextView(activity).apply {
            text = RomadditRuntime.statsSummary()
            setTextColor(titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(activity, 10), 0, dp(activity, 4))
        })

        container.addView(TextView(activity).apply {
            text = "Feed and network changes apply on next refresh or restart."
            setTextColor(mutedColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(activity, 2), 0, dp(activity, 4))
        })

        container.addView(TextView(activity).apply {
            text = "Community mod, not affiliated with Reddit Inc. Self-signed build; use at your own risk."
            setTextColor(mutedColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(activity, 2), 0, dp(activity, 2))
        })

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, dp(activity, 14), pad, dp(activity, 4))
            addView(TextView(activity).apply {
                text = "Romaddit"
                gravity = Gravity.CENTER
                setTextColor(accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(activity).apply {
                text = "v" + BuildConfig.VERSION_NAME
                gravity = Gravity.CENTER
                setTextColor(mutedColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        }

        val scroll = ScrollView(activity).apply { addView(container) }
        AlertDialog.Builder(activity)
            .setCustomTitle(header)
            .setView(scroll)
            .setPositiveButton("Apply & Restart") { dialog, _ ->
                saveOAuthFields(oauthIdField, oauthSecretField)
                dialog.dismiss()
                if (hasChanges()) {
                    restartApp(activity)
                }
            }
            .setNegativeButton("Close") { _, _ -> saveOAuthFields(oauthIdField, oauthSecretField) }
            .show()
    }

    private fun saveOAuthFields(idField: EditText?, secretField: EditText?) {
        if (idField == null || secretField == null) return
        RomadditPrefs.setScriptAuth(idField.text.toString(), secretField.text.toString())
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

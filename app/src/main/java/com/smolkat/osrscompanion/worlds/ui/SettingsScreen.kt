package com.smolkat.osrscompanion.worlds.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import com.smolkat.osrscompanion.worlds.data.AccentPalette
import com.smolkat.osrscompanion.worlds.data.PingPortMode
import com.smolkat.osrscompanion.worlds.data.RowDensity
import com.smolkat.osrscompanion.worlds.data.ThemeMode
import com.smolkat.osrscompanion.worlds.data.WorldRepository

class SettingsScreen(
    private val context: Context,
    private val repo: WorldRepository,
    private val onThemeChanged: () -> Unit
) {
    val rootView: ScrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    private val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiTheme.dp(context, 14f), UiTheme.dp(context, 12f), UiTheme.dp(context, 14f), UiTheme.dp(context, 28f))
    }
    private var lastSignature = ""

    init {
        rootView.addView(container)
    }

    fun update(force: Boolean = false) {
        val s = repo.settings
        val sig = "$s"
        if (!force && sig == lastSignature) return
        lastSignature = sig

        val palette = UiTheme.resolve(context, s.themeMode, s.accentPalette)
        rootView.setBackgroundColor(palette.bg)
        container.removeAllViews()

        container.addView(UiTheme.label(context, "Settings", 22f, palette.textPrimary, bold = true))
        container.addView(UiTheme.label(context, "Appearance, ping engine & player preferences", 12f, palette.textMuted).apply {
            setPadding(0, 0, 0, UiTheme.dp(context, 14f))
        })

        // Appearance
        sectionHeader("APPEARANCE", palette)
        val appCard = UiTheme.card(context, palette, padDp = 14f)
        appCard.addView(UiTheme.label(context, "Theme", 13f, palette.textPrimary, bold = true))
        val themeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 12f))
        }
        ThemeMode.entries.forEachIndexed { idx, mode ->
            val chip = UiTheme.chip(context, mode.label, s.themeMode == mode, palette, sizeSp = 12f, padH = 6f, padV = 7f) {
                repo.updateSettings { it.copy(themeMode = mode) }
                onThemeChanged()
            }
            themeRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 6f)
            })
        }
        appCard.addView(themeRow)

        appCard.addView(UiTheme.label(context, "Accent Color", 13f, palette.textPrimary, bold = true))
        val accRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 6f))
        }
        val accRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, UiTheme.dp(context, 12f))
        }
        AccentPalette.entries.forEachIndexed { idx, acc ->
            val chip = UiTheme.chip(context, acc.label, s.accentPalette == acc, palette, sizeSp = 12f, padH = 6f, padV = 6f) {
                repo.updateSettings { it.copy(accentPalette = acc) }
                onThemeChanged()
            }
            val target = if (idx < 3) accRow1 else accRow2
            target.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx % 3 != 0) marginStart = UiTheme.dp(context, 6f)
            })
        }
        appCard.addView(accRow1)
        appCard.addView(accRow2)

        appCard.addView(UiTheme.label(context, "List Density", 13f, palette.textPrimary, bold = true))
        val denRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, 0)
        }
        RowDensity.entries.forEachIndexed { idx, d ->
            val chip = UiTheme.chip(context, d.label, s.rowDensity == d, palette, sizeSp = 12f, padH = 10f, padV = 7f) {
                repo.updateSettings { it.copy(rowDensity = d) }
            }
            denRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 8f)
            })
        }
        appCard.addView(denRow)
        addCard(appCard)

        // Ping Engine
        sectionHeader("PING & NETWORK", palette)
        val pingCard = UiTheme.card(context, palette, padDp = 14f)
        pingCard.addView(UiTheme.label(context, "TCP Ping Port", 13f, palette.textPrimary, bold = true))
        val portRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 12f))
        }
        PingPortMode.entries.forEachIndexed { idx, pm ->
            val chip = UiTheme.chip(context, pm.label, s.pingPortMode == pm, palette, sizeSp = 12f, padH = 8f, padV = 7f) {
                repo.updateSettings { it.copy(pingPortMode = pm) }
            }
            portRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 6f)
            })
        }
        pingCard.addView(portRow)

        pingCard.addView(UiTheme.label(context, "Ping Timeout", 13f, palette.textPrimary, bold = true))
        val toRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 12f))
        }
        listOf(600, 1200, 1800, 2500).forEachIndexed { idx, ms ->
            val chip = UiTheme.chip(context, "${ms}ms", s.pingTimeoutMs == ms, palette, sizeSp = 11.5f, padH = 4f, padV = 6f) {
                repo.updateSettings { it.copy(pingTimeoutMs = ms) }
            }
            toRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 6f)
            })
        }
        pingCard.addView(toRow)

        pingCard.addView(UiTheme.label(context, "Parallel Ping Threads", 13f, palette.textPrimary, bold = true))
        val conRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 12f))
        }
        listOf(6, 12, 18).forEachIndexed { idx, n ->
            val chip = UiTheme.chip(context, "$n threads", s.pingConcurrency == n, palette, sizeSp = 12f, padH = 8f, padV = 6f) {
                repo.updateSettings { it.copy(pingConcurrency = n) }
            }
            conRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 6f)
            })
        }
        pingCard.addView(conRow)

        pingCard.addView(UiTheme.label(context, "Auto-Refresh World List", 13f, palette.textPrimary, bold = true))
        val arRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 12f))
        }
        listOf(0 to "Off", 30 to "30s", 60 to "60s", 120 to "2m", 300 to "5m").forEachIndexed { idx, (sec, lbl) ->
            val chip = UiTheme.chip(context, lbl, s.autoRefreshSeconds == sec, palette, sizeSp = 11.5f, padH = 4f, padV = 6f) {
                repo.updateSettings { it.copy(autoRefreshSeconds = sec) }
            }
            arRow.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiTheme.dp(context, 5f)
            })
        }
        pingCard.addView(arRow)

        pingCard.addView(toggleRow("Auto-ping after refresh", "Immediately measure visible worlds after reload", s.autoPingOnRefresh, palette) { checked ->
            repo.updateSettings { it.copy(autoPingOnRefresh = checked) }
        })
        addCard(pingCard)

        // List behavior & Account helper
        sectionHeader("WORLD LIST & CHARACTER", palette)
        val listCard = UiTheme.card(context, palette, padDp = 14f)
        listCard.addView(toggleRow("Pin Favorites to Top", "Keep starred worlds above normal sorting", s.pinFavoritesTop, palette) { checked ->
            repo.updateSettings { it.copy(pinFavoritesTop = checked) }
        })
        listCard.addView(UiTheme.divider(context, palette))
        listCard.addView(toggleRow("Show Notes Inline", "Display personal notes beneath world names", s.showNotesInline, palette) { checked ->
            repo.updateSettings { it.copy(showNotesInline = checked) }
        })
        listCard.addView(UiTheme.divider(context, palette))

        val totalRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(context, 10f), 0, UiTheme.dp(context, 4f))
        }
        totalRow.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(UiTheme.label(context, "My Total Level", 13.5f, palette.textPrimary, bold = true))
                addView(UiTheme.label(context, "Dims skill-total worlds above your level", 11f, palette.textMuted))
            }
        )
        totalRow.addView(
            UiTheme.pillButton(
                context,
                if (s.userTotalLevel > 0) "${s.userTotalLevel}" else "Not Set",
                palette,
                primary = false,
                sizeSp = 12.5f,
                padH = 12f,
                padV = 7f
            ) {
                promptTotalLevel(palette)
            }
        )
        listCard.addView(totalRow)
        addCard(listCard)

        // Data
        sectionHeader("DATA & ABOUT", palette)
        val dataCard = UiTheme.card(context, palette, padDp = 14f)
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, UiTheme.dp(context, 12f))
        }
        btnRow.addView(UiTheme.pillButton(context, "Clear Cache", palette, primary = false, sizeSp = 12f) {
            repo.clearCacheAndPings()
            repo.refreshWorlds()
            Toast.makeText(context, "Cache cleared & refreshing", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        btnRow.addView(UiTheme.pillButton(context, "Reset All Data", palette, primary = false, sizeSp = 12f) {
            AlertDialog.Builder(context)
                .setTitle("Reset all data?")
                .setMessage("Clears favorites, notes, presets, cache, and settings.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset") { _, _ ->
                    repo.resetAllData()
                    onThemeChanged()
                    repo.refreshWorlds()
                }
                .show()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dataCard.addView(btnRow)
        dataCard.addView(UiTheme.divider(context, palette))
        dataCard.addView(
            UiTheme.label(
                context,
                "OSRS Worlds v1.0.0 · Pure Kotlin, zero third-party deps.\nLive data from Jagex official slr.ws binary feed with direct TCP RTT ping.",
                11.5f,
                palette.textMuted
            ).apply {
                setPadding(0, UiTheme.dp(context, 10f), 0, 0)
            }
        )
        addCard(dataCard)
    }

    private fun promptTotalLevel(palette: Palette) {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "e.g. 1750 (0 to disable)"
            val cur = repo.settings.userTotalLevel
            if (cur > 0) setText(cur.toString())
            setPadding(UiTheme.dp(context, 18f), UiTheme.dp(context, 12f), UiTheme.dp(context, 18f), UiTheme.dp(context, 12f))
        }
        AlertDialog.Builder(context)
            .setTitle("Set My Total Level")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Clear") { _, _ ->
                repo.updateSettings { it.copy(userTotalLevel = 0) }
            }
            .setPositiveButton("Save") { _, _ ->
                val v = input.text.toString().trim().toIntOrNull()?.coerceIn(0, 2376) ?: 0
                repo.updateSettings { it.copy(userTotalLevel = v) }
                Toast.makeText(context, if (v > 0) "Total level set to $v" else "Total level cleared", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun sectionHeader(text: String, palette: Palette) {
        container.addView(
            UiTheme.label(context, text, 11f, palette.textMuted, bold = true).apply {
                setPadding(UiTheme.dp(context, 2f), UiTheme.dp(context, 4f), 0, UiTheme.dp(context, 7f))
            }
        )
    }

    private fun addCard(card: View) {
        container.addView(
            card,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 14f)
            }
        )
    }

    private fun toggleRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        palette: Palette,
        onToggle: (Boolean) -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 8f))
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = UiTheme.dp(context, 10f)
                }
                addView(UiTheme.label(context, title, 13.5f, palette.textPrimary, bold = true))
                addView(UiTheme.label(context, subtitle, 11f, palette.textMuted))
            }
        )
        addView(
            Switch(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            }
        )
    }
}

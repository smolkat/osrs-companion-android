package com.smolkat.osrscompanion.worlds.ui

import com.smolkat.osrscompanion.R

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.smolkat.osrscompanion.worlds.R
import com.smolkat.osrscompanion.worlds.core.WorldFilter
import com.smolkat.osrscompanion.worlds.core.WorldFormat
import com.smolkat.osrscompanion.worlds.core.WorldRow
import com.smolkat.osrscompanion.worlds.data.WorldRepository

class PresetsScreen(
    private val context: Context,
    private val repo: WorldRepository,
    private val onJumpToWorlds: () -> Unit
) {
    val rootView: ScrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    private val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiTheme.dp(context, 14f), UiTheme.dp(context, 12f), UiTheme.dp(context, 14f), UiTheme.dp(context, 24f))
    }
    private var lastSignature = ""

    init {
        rootView.addView(container)
    }

    fun update(force: Boolean = false) {
        val s = repo.settings
        val palette = UiTheme.resolve(context, s.themeMode, s.accentPalette)
        val rows = repo.snapshotRows()
        val favRows = rows.filter { it.isFavorite }.sortedBy { it.world.id }
        val presets = repo.allPresets()
        val bestP2P = WorldFilter.pickBestWorld(rows, members = true, userTotalLevel = s.userTotalLevel)
        val bestF2P = WorldFilter.pickBestWorld(rows, members = false, userTotalLevel = s.userTotalLevel)

        val sig = buildString {
            append(s.themeMode).append('|').append(s.accentPalette).append('|')
            append(repo.isPinging).append('|')
            append(favRows.joinToString(",") { "${it.world.id}:${it.ping.lastMs}:${it.world.players}:${it.note}" })
            append('|').append(presets.joinToString(",") { it.id })
            append('|').append(bestP2P?.world?.id).append(':').append(bestP2P?.ping?.lastMs)
            append('|').append(bestF2P?.world?.id).append(':').append(bestF2P?.ping?.lastMs)
        }
        if (!force && sig == lastSignature) return
        lastSignature = sig

        rootView.setBackgroundColor(palette.bg)
        container.removeAllViews()

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, UiTheme.dp(context, 12f))
        }
        header.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(UiTheme.label(context, "Saved & Best", 22f, palette.textPrimary, bold = true))
                addView(UiTheme.label(context, "Starred worlds, smart picks & presets", 12f, palette.textMuted))
            }
        )
        header.addView(
            UiTheme.pillButton(context, "+ Save Filter", palette, primary = true, sizeSp = 12f, padH = 12f, padV = 8f) {
                Dialogs.showSavePresetDialog(context, repo, palette) {
                    Toast.makeText(context, "Preset saved", Toast.LENGTH_SHORT).show()
                    update(force = true)
                }
            }
        )
        container.addView(header)

        // Best World Recommendations
        container.addView(
            UiTheme.label(context, "RECOMMENDED RIGHT NOW", 11f, palette.textMuted, bold = true).apply {
                setPadding(UiTheme.dp(context, 2f), 0, 0, UiTheme.dp(context, 8f))
            }
        )
        val recRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 14f)
            }
        }
        recRow.addView(bestPickCard("Best Members", bestP2P, palette.membersGold, palette), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        recRow.addView(bestPickCard("Best Free", bestF2P, palette.freeSilver, palette), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        container.addView(recRow)

        // Starred / Home Worlds
        val favHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(context, 2f), 0, 0, UiTheme.dp(context, 8f))
        }
        favHeader.addView(UiTheme.label(context, "STARRED WORLDS (${favRows.size})", 11f, palette.textMuted, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (favRows.isNotEmpty()) {
            favHeader.addView(
                UiTheme.label(context, "Ping Stars", 12f, palette.accent, bold = true).apply {
                    setPadding(UiTheme.dp(context, 8f), UiTheme.dp(context, 2f), UiTheme.dp(context, 4f), UiTheme.dp(context, 2f))
                    setOnClickListener { repo.pingFavoritesOnly() }
                }
            )
        }
        container.addView(favHeader)

        val favCard = UiTheme.card(context, palette, padDp = 12f)
        if (favRows.isEmpty()) {
            favCard.addView(
                UiTheme.label(context, "Tap the star on any world in the list to pin your home worlds here.", 12.5f, palette.textMuted)
            )
        } else {
            favRows.forEachIndexed { idx, row ->
                if (idx > 0) favCard.addView(UiTheme.divider(context, palette))
                val line = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(UiTheme.dp(context, 2f), UiTheme.dp(context, 9f), UiTheme.dp(context, 2f), UiTheme.dp(context, 9f))
                    setOnClickListener {
                        Dialogs.showWorldDetailDialog(context, row.world.id, repo, palette) { update(force = true) }
                    }
                }
                val star = ImageView(context).apply {
                    setImageResource(R.drawable.ic_star)
                    imageTintList = ColorStateList.valueOf(palette.membersGold)
                    val sz = UiTheme.dp(context, 18f)
                    layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                        marginEnd = UiTheme.dp(context, 8f)
                    }
                    setOnClickListener { repo.toggleFavorite(row.world.id) }
                }
                line.addView(star)
                line.addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        addView(UiTheme.label(context, "W${row.world.id} · ${row.world.displayName}", 13.5f, palette.textPrimary, bold = true, maxLines = 1))
                        val sub = buildString {
                            append(row.world.region.code)
                            append(" · ")
                            append(WorldFormat.formatPlayersCompact(row.world.players))
                            append(" players")
                            if (row.note.isNotEmpty()) append(" · ").append(row.note)
                        }
                        addView(UiTheme.label(context, sub, 11f, palette.textMuted, maxLines = 1))
                    }
                )
                val pCol = palette.pingColor(row.ping, s)
                line.addView(
                    UiTheme.label(context, WorldFormat.formatPing(row.ping), 12.5f, pCol, bold = true, tabular = true)
                )
                favCard.addView(line)
            }
        }
        container.addView(favCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = UiTheme.dp(context, 16f)
        })

        // Filter Presets
        container.addView(
            UiTheme.label(context, "FILTER PRESETS", 11f, palette.textMuted, bold = true).apply {
                setPadding(UiTheme.dp(context, 2f), 0, 0, UiTheme.dp(context, 8f))
            }
        )
        for (preset in presets) {
            val card = UiTheme.card(context, palette, padDp = 13f).apply {
                UiTheme.attachPressScale(this)
                setOnClickListener {
                    repo.applyPreset(preset)
                    Toast.makeText(context, "Applied: ${preset.name}", Toast.LENGTH_SHORT).show()
                    onJumpToWorlds()
                }
            }
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    addView(UiTheme.label(context, preset.name, 14.5f, palette.textPrimary, bold = true))
                    addView(UiTheme.label(context, preset.description, 12f, palette.textMuted, maxLines = 2))
                }
            )
            if (preset.builtIn) {
                top.addView(UiTheme.badge(context, "BUILT-IN", palette.info, UiTheme.withAlpha(palette.info, 32), sizeSp = 9.5f))
            } else {
                val trash = ImageView(context).apply {
                    setImageResource(R.drawable.ic_trash)
                    imageTintList = ColorStateList.valueOf(palette.bad)
                    val sz = UiTheme.dp(context, 32f)
                    val p = UiTheme.dp(context, 7f)
                    setPadding(p, p, p, p)
                    layoutParams = LinearLayout.LayoutParams(sz, sz)
                    setOnClickListener { repo.deleteCustomPreset(preset.id) }
                }
                top.addView(trash)
            }
            card.addView(top)
            container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 8f)
            })
        }
    }

    private fun bestPickCard(title: String, row: WorldRow?, badgeCol: Int, palette: Palette): LinearLayout {
        val card = UiTheme.card(context, palette, padDp = 12f)
        card.addView(UiTheme.label(context, title.uppercase(), 10f, badgeCol, bold = true))
        if (row == null) {
            card.addView(UiTheme.label(context, "—", 20f, palette.textMuted, bold = true).apply {
                setPadding(0, UiTheme.dp(context, 4f), 0, 2)
            })
            card.addView(UiTheme.label(context, "Refresh & ping worlds", 11f, palette.textMuted))
        } else {
            card.addView(UiTheme.label(context, "W${row.world.id}", 20f, palette.textPrimary, bold = true, tabular = true).apply {
                setPadding(0, UiTheme.dp(context, 4f), 0, 0)
            })
            val pingCol = palette.pingColor(row.ping, repo.settings)
            card.addView(
                UiTheme.label(
                    context,
                    "${row.world.region.code} · ${WorldFormat.formatPing(row.ping)} · ${row.world.safePlayers}p",
                    11.5f,
                    pingCol,
                    bold = true,
                    tabular = true,
                    maxLines = 1
                )
            )
            UiTheme.attachPressScale(card)
            card.setOnClickListener {
                Dialogs.showWorldDetailDialog(context, row.world.id, repo, palette) { update(force = true) }
            }
        }
        return card
    }
}

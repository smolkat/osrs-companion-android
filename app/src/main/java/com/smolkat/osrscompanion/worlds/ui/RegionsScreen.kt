package com.smolkat.osrscompanion.worlds.ui

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.smolkat.osrscompanion.worlds.core.MembershipFilter
import com.smolkat.osrscompanion.worlds.core.SortColumn
import com.smolkat.osrscompanion.worlds.core.SortDirection
import com.smolkat.osrscompanion.worlds.core.WorldFilter
import com.smolkat.osrscompanion.worlds.core.WorldFormat
import com.smolkat.osrscompanion.worlds.core.WorldRegion
import com.smolkat.osrscompanion.worlds.data.WorldRepository

class RegionsScreen(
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
        val summaries = WorldFilter.summarizeRegions(rows)
        val sig = buildString {
            append(s.themeMode).append('|').append(s.accentPalette).append('|')
            append(repo.isPinging).append('|').append(rows.size).append('|')
            append(repo.pingedWorldCount()).append('|')
            for (r in summaries) {
                append(r.region.code).append(':').append(r.bestPingMs).append(':').append(r.totalPlayers).append(';')
            }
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
                addView(UiTheme.label(context, "Regions", 22f, palette.textPrimary, bold = true))
                addView(UiTheme.label(context, "Compare server latency & population", 12f, palette.textMuted))
            }
        )
        header.addView(
            UiTheme.pillButton(
                context,
                if (repo.isPinging) "Pinging…" else "Probe Regions",
                palette,
                primary = true,
                sizeSp = 12f,
                padH = 12f,
                padV = 8f
            ) {
                if (repo.isPinging) repo.cancelPinging() else repo.pingRegionRepresentatives()
            }
        )
        container.addView(header)

        // Global summary strip
        val membersPlayers = rows.filter { it.world.isMembers }.sumOf { it.world.safePlayers }
        val freePlayers = rows.filter { !it.world.isMembers }.sumOf { it.world.safePlayers }
        val totalPlayers = (membersPlayers + freePlayers).coerceAtLeast(1)
        val globalCard = UiTheme.card(context, palette, padDp = 14f)
        globalCard.addView(UiTheme.label(context, "GLOBAL POPULATION", 10.5f, palette.textMuted, bold = true))
        val statRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 6f), 0, UiTheme.dp(context, 8f))
        }
        statRow.addView(statBlock("Total Online", WorldFormat.formatNumber(membersPlayers + freePlayers), palette.textPrimary, palette))
        statRow.addView(statBlock("Members", WorldFormat.formatNumber(membersPlayers), palette.membersGold, palette))
        statRow.addView(statBlock("Free-to-Play", WorldFormat.formatNumber(freePlayers), palette.freeSilver, palette))
        globalCard.addView(statRow)
        val ratioBar = PopulationBarView(context)
        ratioBar.bind(membersPlayers, totalPlayers, UiTheme.withAlpha(palette.freeSilver, 90), palette.membersGold)
        globalCard.addView(ratioBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 7f)))
        container.addView(globalCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = UiTheme.dp(context, 12f)
        })

        // Latency comparison scale
        val maxPingScale = summaries.mapNotNull { it.avgPingMs ?: it.bestPingMs }.maxOrNull()?.coerceAtLeast(120) ?: 280

        container.addView(
            UiTheme.label(context, "SERVER REGIONS (${summaries.size})", 11f, palette.textMuted, bold = true).apply {
                setPadding(UiTheme.dp(context, 2f), UiTheme.dp(context, 2f), 0, UiTheme.dp(context, 8f))
            }
        )

        for (sum in summaries) {
            val regColor = palette.regionColor(sum.region)
            val card = UiTheme.card(context, palette, padDp = 13f).apply {
                UiTheme.attachPressScale(this)
                setOnClickListener {
                    repo.updateFilter {
                        it.resetFiltersOnly().copy(
                            regions = if (sum.region == WorldRegion.UNKNOWN) emptySet() else setOf(sum.region),
                            sortColumn = if (sum.bestPingMs != null) SortColumn.PING else SortColumn.PLAYERS,
                            sortDirection = if (sum.bestPingMs != null) SortDirection.ASC else SortDirection.ASC
                        )
                    }
                    onJumpToWorlds()
                }
            }

            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(
                UiTheme.badge(context, sum.region.code, regColor, UiTheme.withAlpha(regColor, 38), sizeSp = 11f, padH = 8f, padV = 4f)
            )
            top.addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = UiTheme.dp(context, 10f)
                    }
                    addView(UiTheme.label(context, sum.region.displayName, 15f, palette.textPrimary, bold = true))
                    addView(
                        UiTheme.label(
                            context,
                            "${sum.worldCount} worlds (${sum.membersCount} P2P · ${sum.freeCount} F2P) · ${WorldFormat.formatNumber(sum.totalPlayers)} online",
                            11.5f,
                            palette.textMuted,
                            tabular = true
                        )
                    )
                }
            )
            val bestLabel = sum.bestPingMs?.let { "$it ms" } ?: "—"
            val bestColor = sum.bestPingMs?.let { ms ->
                when {
                    ms < s.goodPingMaxMs -> palette.good
                    ms < s.fairPingMaxMs -> palette.fair
                    ms < s.highPingMaxMs -> palette.high
                    else -> palette.bad
                }
            } ?: palette.textMuted
            top.addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                    addView(UiTheme.label(context, bestLabel, 16f, bestColor, bold = true, tabular = true))
                    addView(
                        UiTheme.label(
                            context,
                            sum.avgPingMs?.let { "avg $it" } ?: "unpinged",
                            10f,
                            palette.textMuted,
                            tabular = true
                        )
                    )
                }
            )
            card.addView(top)

            val bar = LatencyBarView(context)
            bar.bind(sum.bestPingMs, sum.avgPingMs, maxPingScale, palette.surfaceAlt, bestColor, palette.textPrimary)
            card.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 7f)).apply {
                topMargin = UiTheme.dp(context, 10f)
            })

            val footerParts = ArrayList<String>()
            sum.bestWorldId?.let { footerParts.add("Fastest: W$it") }
            if (sum.quietestMembersWorldId != null && sum.quietestMembersPlayers != null) {
                footerParts.add("Quietest P2P: W${sum.quietestMembersWorldId} (${sum.quietestMembersPlayers})")
            }
            footerParts.add("Avg ${sum.avgPlayers}/w")
            card.addView(
                UiTheme.label(context, footerParts.joinToString("  ·  "), 11f, palette.textSecondary, tabular = true).apply {
                    setPadding(0, UiTheme.dp(context, 7f), 0, 0)
                }
            )

            container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiTheme.dp(context, 10f)
            })
        }

        // Top 5 busiest worlds
        val busiest = rows.filter { it.world.isOnline }.sortedByDescending { it.world.safePlayers }.take(5)
        if (busiest.isNotEmpty()) {
            container.addView(
                UiTheme.label(context, "BUSIEST WORLDS", 11f, palette.textMuted, bold = true).apply {
                    setPadding(UiTheme.dp(context, 2f), UiTheme.dp(context, 8f), 0, UiTheme.dp(context, 8f))
                }
            )
            val busyCard = UiTheme.card(context, palette, padDp = 12f)
            busiest.forEachIndexed { idx, row ->
                if (idx > 0) busyCard.addView(UiTheme.divider(context, palette))
                val line = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(UiTheme.dp(context, 2f), UiTheme.dp(context, 9f), UiTheme.dp(context, 2f), UiTheme.dp(context, 9f))
                    setOnClickListener {
                        Dialogs.showWorldDetailDialog(context, row.world.id, repo, palette) { update(force = true) }
                    }
                }
                line.addView(UiTheme.label(context, "W${row.world.id}", 13.5f, palette.textPrimary, bold = true, tabular = true).apply {
                    layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 52f), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                line.addView(UiTheme.label(context, row.world.displayName, 13f, palette.textSecondary, maxLines = 1).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                line.addView(UiTheme.label(context, "${row.world.safePlayers}", 13f, palette.high, bold = true, tabular = true))
                busyCard.addView(line)
            }
            busyCard.addView(
                UiTheme.pillButton(context, "Browse All Busy Worlds", palette, primary = false, sizeSp = 12f) {
                    repo.updateFilter {
                        it.resetFiltersOnly().copy(
                            membership = MembershipFilter.ALL,
                            sortColumn = SortColumn.PLAYERS,
                            sortDirection = SortDirection.DESC
                        )
                    }
                    onJumpToWorlds()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = UiTheme.dp(context, 8f)
                }
            )
            container.addView(busyCard)
        }
    }

    private fun statBlock(label: String, value: String, color: Int, palette: Palette): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(UiTheme.label(context, value, 16f, color, bold = true, tabular = true))
            addView(UiTheme.label(context, label, 10.5f, palette.textMuted))
        }
}

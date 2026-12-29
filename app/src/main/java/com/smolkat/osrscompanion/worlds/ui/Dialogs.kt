package com.smolkat.osrscompanion.worlds.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.smolkat.osrscompanion.worlds.core.MembershipFilter
import com.smolkat.osrscompanion.worlds.core.PingFilter
import com.smolkat.osrscompanion.worlds.core.PopulationFilter
import com.smolkat.osrscompanion.worlds.core.SortColumn
import com.smolkat.osrscompanion.worlds.core.SortDirection
import com.smolkat.osrscompanion.worlds.core.WorldCategoryFilter
import com.smolkat.osrscompanion.worlds.core.WorldFilter
import com.smolkat.osrscompanion.worlds.core.WorldFilterState
import com.smolkat.osrscompanion.worlds.core.WorldFormat
import com.smolkat.osrscompanion.worlds.core.WorldRegion
import com.smolkat.osrscompanion.worlds.core.WorldRow
import com.smolkat.osrscompanion.worlds.data.WorldRepository

object Dialogs {

    fun showFilterSheet(
        context: Context,
        repo: WorldRepository,
        palette: Palette,
        onApplied: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        var draft = repo.filterState
        val allRows = repo.snapshotRows()
        val userTotal = repo.settings.userTotalLevel

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedBg(
                palette.surface,
                UiTheme.dp(context, 22f).toFloat(),
                palette.border,
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
        }

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(context, 18f), UiTheme.dp(context, 16f), UiTheme.dp(context, 14f), UiTheme.dp(context, 12f))
        }
        header.addView(
            UiTheme.label(context, "Filter & Sort Worlds", 17f, palette.textPrimary, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        val resetBtn = UiTheme.label(context, "Reset", 13f, palette.bad, bold = true).apply {
            setPadding(UiTheme.dp(context, 10f), UiTheme.dp(context, 6f), UiTheme.dp(context, 10f), UiTheme.dp(context, 6f))
        }
        header.addView(resetBtn)
        outer.addView(header)
        outer.addView(UiTheme.divider(context, palette))

        val bodyContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(context, 16f), UiTheme.dp(context, 12f), UiTheme.dp(context, 16f), UiTheme.dp(context, 16f))
        }

        val applyBtn = UiTheme.pillButton(context, "Show Worlds", palette, primary = true) {
            repo.updateFilter { draft }
            onApplied()
            dialog.dismiss()
        }

        fun updateApplyText() {
            val count = allRows.count { WorldFilter.matches(it, draft, userTotal) }
            applyBtn.text = "Show $count world${if (count == 1) "" else "s"}"
        }

        fun renderBody() {
            bodyContainer.removeAllViews()

            fun sectionTitle(text: String) {
                bodyContainer.addView(
                    UiTheme.label(context, text.uppercase(), 11f, palette.textMuted, bold = true).apply {
                        setPadding(0, UiTheme.dp(context, 12f), 0, UiTheme.dp(context, 6f))
                    }
                )
            }

            fun chipFlow(build: (LinearLayout) -> Unit) {
                val scroll = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                build(row)
                scroll.addView(row)
                bodyContainer.addView(scroll)
            }

            fun addGap(v: LinearLayout) {
                v.addView(
                    android.view.View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 7f), 1)
                    }
                )
            }

            // Membership
            sectionTitle("Membership")
            chipFlow { row ->
                MembershipFilter.entries.forEachIndexed { i, mf ->
                    if (i > 0) addGap(row)
                    row.addView(UiTheme.chip(context, mf.label, draft.membership == mf, palette) {
                        draft = draft.copy(membership = mf)
                        renderBody()
                    })
                }
                addGap(row)
                row.addView(UiTheme.chip(context, "★ Favorites", draft.favoritesOnly, palette) {
                    draft = draft.copy(favoritesOnly = !draft.favoritesOnly)
                    renderBody()
                })
                addGap(row)
                row.addView(UiTheme.chip(context, "Named Activity", draft.namedOnly, palette) {
                    draft = draft.copy(namedOnly = !draft.namedOnly)
                    renderBody()
                })
            }

            // Category
            sectionTitle("World Type")
            chipFlow { row ->
                WorldCategoryFilter.entries.forEachIndexed { i, cat ->
                    if (i > 0) addGap(row)
                    row.addView(UiTheme.chip(context, cat.label, draft.category == cat, palette) {
                        draft = draft.copy(category = cat)
                        renderBody()
                    })
                }
            }

            // Regions (multi-select)
            sectionTitle("Regions (multi-select)")
            chipFlow { row ->
                row.addView(UiTheme.chip(context, "All Regions", draft.regions.isEmpty(), palette) {
                    draft = draft.copy(regions = emptySet())
                    renderBody()
                })
                for (r in WorldRegion.KNOWN_REGIONS) {
                    addGap(row)
                    val selected = r in draft.regions
                    row.addView(UiTheme.chip(context, "${r.code} · ${r.shortName}", selected, palette) {
                        val next = LinkedHashSet(draft.regions)
                        if (selected) next.remove(r) else next.add(r)
                        draft = draft.copy(regions = next)
                        renderBody()
                    })
                }
            }

            // Population
            sectionTitle("Population")
            chipFlow { row ->
                PopulationFilter.entries.forEachIndexed { i, pf ->
                    if (i > 0) addGap(row)
                    row.addView(UiTheme.chip(context, pf.label, draft.population == pf, palette) {
                        draft = draft.copy(population = pf)
                        renderBody()
                    })
                }
            }

            // Ping ceiling
            sectionTitle("Latency / Ping")
            chipFlow { row ->
                PingFilter.entries.forEachIndexed { i, pf ->
                    if (i > 0) addGap(row)
                    row.addView(UiTheme.chip(context, pf.label, draft.pingFilter == pf, palette) {
                        draft = draft.copy(pingFilter = pf)
                        renderBody()
                    })
                }
            }

            // Skill total tier
            sectionTitle("Skill Total Tier")
            chipFlow { row ->
                row.addView(UiTheme.chip(context, "Any", draft.maxSkillTotal == null, palette) {
                    draft = draft.copy(maxSkillTotal = null)
                    renderBody()
                })
                for (tier in WorldFilter.SKILL_TOTAL_TIERS) {
                    addGap(row)
                    row.addView(UiTheme.chip(context, "≤$tier", draft.maxSkillTotal == tier, palette) {
                        draft = draft.copy(maxSkillTotal = tier)
                        renderBody()
                    })
                }
                if (userTotal > 0) {
                    addGap(row)
                    row.addView(UiTheme.chip(context, "Eligible (≤$userTotal)", draft.hideIneligibleSkillTotal, palette) {
                        draft = draft.copy(hideIneligibleSkillTotal = !draft.hideIneligibleSkillTotal)
                        renderBody()
                    })
                }
            }

            // Sort
            sectionTitle("Sort By")
            chipFlow { row ->
                SortColumn.entries.forEachIndexed { i, col ->
                    if (i > 0) addGap(row)
                    val active = draft.sortColumn == col
                    val arrow = if (active) (if (draft.sortDirection == SortDirection.ASC) " ▲" else " ▼") else ""
                    row.addView(UiTheme.chip(context, col.headerLabel + arrow, active, palette) {
                        draft = if (active) {
                            draft.copy(sortDirection = draft.sortDirection.flipped())
                        } else {
                            draft.copy(sortColumn = col, sortDirection = col.defaultDirection())
                        }
                        renderBody()
                    })
                }
            }

            updateApplyText()
        }

        resetBtn.setOnClickListener {
            draft = draft.resetFiltersOnly()
            renderBody()
        }

        renderBody()

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        scroll.addView(bodyContainer)
        outer.addView(scroll)
        outer.addView(UiTheme.divider(context, palette))

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(context, 16f), UiTheme.dp(context, 12f), UiTheme.dp(context, 16f), UiTheme.dp(context, 14f))
        }
        val cancelBtn = UiTheme.pillButton(context, "Cancel", palette, primary = false) {
            dialog.dismiss()
        }
        footer.addView(cancelBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.36f).apply {
            marginEnd = UiTheme.dp(context, 10f)
        })
        footer.addView(applyBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.64f))
        outer.addView(footer)

        dialog.setContentView(outer)
        val dm = context.resources.displayMetrics
        dialog.window?.setLayout((dm.widthPixels * 0.94f).toInt(), (dm.heightPixels * 0.80f).toInt())
        dialog.show()
    }

    fun showWorldDetailDialog(
        context: Context,
        worldId: Int,
        repo: WorldRepository,
        palette: Palette,
        onChanged: () -> Unit
    ) {
        val initialRow = repo.rowForWorld(worldId) ?: return
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiTheme.roundedBg(
                palette.surface,
                UiTheme.dp(context, 22f).toFloat(),
                palette.border,
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiTheme.dp(context, 18f), UiTheme.dp(context, 16f), UiTheme.dp(context, 18f), UiTheme.dp(context, 16f))
        }

        val titleView = UiTheme.label(context, "World ${initialRow.world.id}", 22f, palette.textPrimary, bold = true, tabular = true)
        val subtitleView = UiTheme.label(context, initialRow.world.displayName, 14f, palette.textSecondary, maxLines = 2)
        val hostView = UiTheme.label(context, "${initialRow.world.host} · ${initialRow.world.region.displayName}", 12f, palette.textMuted)
        val pingMainView = UiTheme.label(context, "—", 24f, palette.textPrimary, bold = true, tabular = true)
        val pingMetaView = UiTheme.label(context, "", 11f, palette.textMuted, tabular = true)
        val popTextView = UiTheme.label(context, "", 13f, palette.textPrimary, bold = true, tabular = true)
        val popBar = PopulationBarView(context)
        val sparkline = PingSparklineView(context)
        val favBtn = UiTheme.pillButton(context, "", palette, primary = false) {}

        val noteInput = EditText(context).apply {
            setText(initialRow.note)
            hint = "Add personal note (e.g. Home world, ToA, CG)…"
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textMuted)
            textSize = 13f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = UiTheme.roundedBg(
                palette.surfaceAlt,
                UiTheme.dp(context, 12f).toFloat(),
                palette.border,
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
            setPadding(UiTheme.dp(context, 12f), UiTheme.dp(context, 10f), UiTheme.dp(context, 12f), UiTheme.dp(context, 10f))
        }

        fun bind(row: WorldRow) {
            val settings = repo.settings
            val pingCol = palette.pingColor(row.ping, settings)
            titleView.text = "World ${row.world.id}"
            subtitleView.text = row.world.displayName
            hostView.text = "${row.world.host} · ${row.world.region.displayName} (${row.world.region.code})"
            pingMainView.text = WorldFormat.formatPing(row.ping)
            pingMainView.setTextColor(pingCol)

            val minS = row.ping.minMs?.let { "${it}" } ?: "—"
            val avgS = row.ping.avgMs?.let { "${it}" } ?: "—"
            val maxS = row.ping.maxMs?.let { "${it}" } ?: "—"
            val jitS = row.ping.jitterMs?.let { "${it}" } ?: "—"
            val portS = row.ping.portUsed?.let { " · TCP $it" } ?: ""
            pingMetaView.text = "Min $minS  ·  Avg $avgS  ·  Max $maxS  ·  Jitter $jitS ms$portS"

            val popColor = when {
                row.world.safePlayers >= 1600 -> palette.bad
                row.world.safePlayers >= 1000 -> palette.high
                row.world.safePlayers >= 400 -> palette.fair
                else -> palette.good
            }
            popTextView.text = "${WorldFormat.formatPlayersCompact(row.world.players)} / 2,000 players"
            popBar.bind(row.world.safePlayers, 2000, palette.surfaceAlt, popColor)
            sparkline.bind(row.ping.samples, palette, pingCol)

            favBtn.text = if (row.isFavorite) "★ Starred" else "☆ Star"
            favBtn.setTextColor(if (row.isFavorite) palette.membersGold else palette.textPrimary)
        }

        // Top row: World ID + region badge + close button
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(titleView)
        topRow.addView(
            UiTheme.badge(
                context,
                if (initialRow.world.isMembers) "MEMBERS" else "FREE",
                if (initialRow.world.isMembers) palette.membersGold else palette.freeSilver,
                UiTheme.withAlpha(if (initialRow.world.isMembers) palette.membersGold else palette.freeSilver, 38),
                sizeSp = 10f
            ).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = UiTheme.dp(context, 10f)
                }
            }
        )
        val catBadge = WorldFormat.formatCategoryBadge(initialRow.world)
        if (catBadge.isNotEmpty()) {
            val badgeCol = if (initialRow.world.isPvp || initialRow.world.isHighRisk || initialRow.world.isDeadman) palette.pvpRed else palette.info
            topRow.addView(
                UiTheme.badge(context, catBadge, badgeCol, UiTheme.withAlpha(badgeCol, 36), sizeSp = 10f).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = UiTheme.dp(context, 6f)
                    }
                }
            )
        }
        topRow.addView(android.view.View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        topRow.addView(
            UiTheme.label(context, "✕", 16f, palette.textMuted, bold = true).apply {
                setPadding(UiTheme.dp(context, 10f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f))
                setOnClickListener { dialog.dismiss() }
            }
        )
        content.addView(topRow)
        content.addView(subtitleView.apply {
            setPadding(0, UiTheme.dp(context, 4f), 0, 0)
        })
        content.addView(hostView.apply {
            setPadding(0, UiTheme.dp(context, 2f), 0, UiTheme.dp(context, 12f))
        })

        // Ping card + Sparkline
        val pingCard = UiTheme.card(context, palette, padDp = 12f, radiusDp = 14f).apply {
            background = UiTheme.roundedBg(palette.surfaceAlt, UiTheme.dp(context, 14f).toFloat(), palette.border, UiTheme.dp(context, 1f).coerceAtLeast(1))
        }
        val pingTop = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pingTop.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(UiTheme.label(context, "LIVE TCP LATENCY", 10f, palette.textMuted, bold = true))
                addView(pingMainView)
            }
        )
        val burstBtn = UiTheme.pillButton(context, "Ping ×3", palette, primary = true, sizeSp = 12f, padH = 12f, padV = 7f) {
            repo.pingSingleWorld(initialRow.world, samples = 3) {
                repo.rowForWorld(worldId)?.let { bind(it) }
                onChanged()
            }
            repo.rowForWorld(worldId)?.let { bind(it) }
        }
        pingTop.addView(burstBtn)
        pingCard.addView(pingTop)
        pingCard.addView(sparkline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 78f)).apply {
            topMargin = UiTheme.dp(context, 6f)
        })
        pingCard.addView(pingMetaView.apply {
            setPadding(0, UiTheme.dp(context, 4f), 0, 0)
        })
        content.addView(pingCard)

        // Population row
        val popRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiTheme.dp(context, 14f), 0, UiTheme.dp(context, 6f))
        }
        popRow.addView(UiTheme.label(context, "POPULATION", 10f, palette.textMuted, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        popRow.addView(popTextView)
        content.addView(popRow)
        content.addView(popBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 8f)))

        // Personal note
        content.addView(UiTheme.label(context, "PERSONAL NOTE", 10f, palette.textMuted, bold = true).apply {
            setPadding(0, UiTheme.dp(context, 14f), 0, UiTheme.dp(context, 6f))
        })
        val noteRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        noteRow.addView(noteInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        noteRow.addView(UiTheme.pillButton(context, "Save", palette, primary = false, sizeSp = 12f, padH = 12f, padV = 9f) {
            repo.saveNote(worldId, noteInput.text.toString())
            Toast.makeText(context, "Note saved", Toast.LENGTH_SHORT).show()
            onChanged()
        })
        content.addView(noteRow)

        // Action row 1
        favBtn.setOnClickListener {
            repo.toggleFavorite(worldId)
            repo.rowForWorld(worldId)?.let { bind(it) }
            onChanged()
        }
        val actRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 14f), 0, 0)
        }
        actRow1.addView(favBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        actRow1.addView(UiTheme.pillButton(context, "Copy W${initialRow.world.id}", palette, primary = false, sizeSp = 12f) {
            copyText(context, "OSRS World", "W${initialRow.world.id}")
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        actRow1.addView(UiTheme.pillButton(context, "Copy Host", palette, primary = false, sizeSp = 12f) {
            copyText(context, "World Host", initialRow.world.host)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(actRow1)

        // Action row 2
        val actRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 8f), 0, 0)
        }
        actRow2.addView(UiTheme.pillButton(context, "Share", palette, primary = false, sizeSp = 12f) {
            val latest = repo.rowForWorld(worldId) ?: initialRow
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, WorldFormat.buildShareSummary(latest))
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share World ${initialRow.world.id}"))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })
        actRow2.addView(UiTheme.pillButton(context, "Open World Link", palette, primary = false, sizeSp = 12f) {
            runCatching {
                val url = "https://oldschool.runescape.com/game?world=${initialRow.world.id}"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f))
        content.addView(actRow2)

        bind(initialRow)
        val liveListener = object : WorldRepository.Listener {
            override fun onStateChanged() {
                repo.rowForWorld(worldId)?.let { bind(it) }
            }
        }
        repo.addListener(liveListener)
        dialog.setOnDismissListener { repo.removeListener(liveListener) }

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(content)
        root.addView(scroll)
        dialog.setContentView(root)
        val dm = context.resources.displayMetrics
        dialog.window?.setLayout((dm.widthPixels * 0.94f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    fun showSavePresetDialog(
        context: Context,
        repo: WorldRepository,
        palette: Palette,
        onSaved: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = UiTheme.card(context, palette, padDp = 18f, radiusDp = 20f)
        card.addView(UiTheme.label(context, "Save Filter Preset", 17f, palette.textPrimary, bold = true))
        card.addView(UiTheme.label(context, "Saves current filters, region selection, and sort order.", 12f, palette.textMuted).apply {
            setPadding(0, UiTheme.dp(context, 4f), 0, UiTheme.dp(context, 12f))
        })

        fun input(hintText: String): EditText = EditText(context).apply {
            hint = hintText
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textMuted)
            textSize = 14f
            background = UiTheme.roundedBg(
                palette.surfaceAlt,
                UiTheme.dp(context, 12f).toFloat(),
                palette.border,
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
            setPadding(UiTheme.dp(context, 12f), UiTheme.dp(context, 10f), UiTheme.dp(context, 12f), UiTheme.dp(context, 10f))
        }

        val nameInput = input("Preset name (e.g. Low Ping UK P2P)")
        val descInput = input("Short note (optional)")
        card.addView(nameInput)
        card.addView(descInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = UiTheme.dp(context, 10f)
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiTheme.dp(context, 16f), 0, 0)
        }
        btnRow.addView(UiTheme.pillButton(context, "Cancel", palette, primary = false) {
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = UiTheme.dp(context, 10f)
        })
        btnRow.addView(UiTheme.pillButton(context, "Save Preset", palette, primary = true) {
            val name = nameInput.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(context, "Enter a preset name", Toast.LENGTH_SHORT).show()
                return@pillButton
            }
            repo.saveCurrentAsPreset(name, descInput.text.toString())
            onSaved()
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f))
        card.addView(btnRow)

        dialog.setContentView(card)
        val dm = context.resources.displayMetrics
        dialog.window?.setLayout((dm.widthPixels * 0.90f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun copyText(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
    }
}

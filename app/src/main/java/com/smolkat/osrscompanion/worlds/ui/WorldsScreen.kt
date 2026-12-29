package com.smolkat.osrscompanion.worlds.ui

import com.smolkat.osrscompanion.R

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import com.smolkat.osrscompanion.worlds.R
import com.smolkat.osrscompanion.worlds.core.MembershipFilter
import com.smolkat.osrscompanion.worlds.core.PingStatus
import com.smolkat.osrscompanion.worlds.core.SortColumn
import com.smolkat.osrscompanion.worlds.core.SortDirection
import com.smolkat.osrscompanion.worlds.core.WorldCategoryFilter
import com.smolkat.osrscompanion.worlds.core.WorldFormat
import com.smolkat.osrscompanion.worlds.core.WorldRegion
import com.smolkat.osrscompanion.worlds.core.WorldRow
import com.smolkat.osrscompanion.worlds.data.RowDensity
import com.smolkat.osrscompanion.worlds.data.WorldRepository

class WorldsScreen(
    private val context: Context,
    private val repo: WorldRepository
) {
    val rootView: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private var palette: Palette = UiTheme.resolve(context, repo.settings.themeMode, repo.settings.accentPalette)
    private var lastThemeSignature: String = ""
    private var lastChipSignature: String = ""

    private lateinit var titleView: TextView
    private lateinit var statsView: TextView
    private lateinit var refreshBtn: ImageView
    private lateinit var pingBtn: TextView
    private lateinit var pingProgress: ProgressBar
    private lateinit var bannerView: LinearLayout
    private lateinit var bannerText: TextView
    private lateinit var searchInput: EditText
    private lateinit var clearSearchBtn: ImageView
    private lateinit var filterBtn: LinearLayout
    private lateinit var filterBadge: TextView
    private lateinit var chipRow: LinearLayout
    private lateinit var headerBar: LinearLayout
    private val headerLabels = HashMap<SortColumn, TextView>()
    private lateinit var listView: ListView
    private lateinit var emptyView: LinearLayout
    private lateinit var emptyTitle: TextView
    private lateinit var emptySubtitle: TextView
    private lateinit var emptyActionBtn: TextView
    private var suppressingSearchWatcher = false

    private val listAdapter = WorldListAdapter()

    init {
        buildSkeleton()
        update(forceRebuildTheme = true)
    }

    private fun buildSkeleton() {
        rootView.removeAllViews()
        val padH = UiTheme.dp(context, 14f)

        // Top app bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, UiTheme.dp(context, 12f), padH, UiTheme.dp(context, 8f))
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleView = UiTheme.label(context, "OSRS Worlds", 22f, palette.textPrimary, bold = true)
        statsView = UiTheme.label(context, "Connecting to Jagex…", 12f, palette.textMuted, tabular = true, maxLines = 1)
        titleCol.addView(titleView)
        titleCol.addView(statsView)
        topBar.addView(titleCol)

        pingBtn = UiTheme.pillButton(context, "Ping All", palette, primary = true, sizeSp = 12f, padH = 12f, padV = 8f) {
            if (repo.isPinging) {
                repo.cancelPinging()
            } else {
                val visible = repo.filteredRows().map { it.world }
                repo.pingWorlds(if (visible.isNotEmpty()) visible else repo.worlds)
            }
        }
        topBar.addView(pingBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = UiTheme.dp(context, 8f)
        })

        refreshBtn = UiTheme.iconButton(
            context,
            R.drawable.ic_refresh,
            palette.textPrimary,
            palette.surfaceAlt,
            palette.border,
            sizeDp = 36f,
            contentDesc = "Refresh world list"
        ) {
            repo.refreshWorlds()
        }
        topBar.addView(refreshBtn)
        rootView.addView(topBar)

        // Ping progress strip
        pingProgress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(context, 3f))
        }
        rootView.addView(pingProgress)

        // Status / offline banner
        bannerView = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(UiTheme.dp(context, 12f), UiTheme.dp(context, 7f), UiTheme.dp(context, 12f), UiTheme.dp(context, 7f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(padH, UiTheme.dp(context, 6f), padH, 0)
            }
        }
        bannerText = UiTheme.label(context, "", 12f, palette.textPrimary, maxLines = 2).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        bannerView.addView(bannerText)
        bannerView.addView(
            UiTheme.label(context, "Retry", 12f, palette.accent, bold = true).apply {
                setPadding(UiTheme.dp(context, 10f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f), UiTheme.dp(context, 4f))
                setOnClickListener { repo.refreshWorlds() }
            }
        )
        rootView.addView(bannerView)

        // Search + Filter button row
        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, UiTheme.dp(context, 8f), padH, UiTheme.dp(context, 6f))
        }
        val searchBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "searchBox"
            setPadding(UiTheme.dp(context, 10f), 0, UiTheme.dp(context, 8f), 0)
            layoutParams = LinearLayout.LayoutParams(0, UiTheme.dp(context, 40f), 1f).apply {
                marginEnd = UiTheme.dp(context, 8f)
            }
        }
        val searchIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_search)
            tag = "searchIcon"
            val sz = UiTheme.dp(context, 17f)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = UiTheme.dp(context, 8f)
            }
        }
        searchInput = EditText(context).apply {
            hint = "Search W#, activity, region, note…"
            background = null
            setSingleLine(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (suppressingSearchWatcher) return
                    val q = s?.toString().orEmpty()
                    clearSearchBtn.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                    repo.updateFilter { it.copy(query = q) }
                }
            })
        }
        clearSearchBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            visibility = View.GONE
            val sz = UiTheme.dp(context, 24f)
            val p = UiTheme.dp(context, 5f)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            setOnClickListener {
                searchInput.setText("")
            }
        }
        searchBox.addView(searchIcon)
        searchBox.addView(searchInput)
        searchBox.addView(clearSearchBtn)
        searchRow.addView(searchBox)

        filterBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(UiTheme.dp(context, 11f), 0, UiTheme.dp(context, 11f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiTheme.dp(context, 40f))
            UiTheme.attachPressScale(this)
            setOnClickListener {
                Dialogs.showFilterSheet(context, repo, palette) {
                    update(forceRebuildTheme = false)
                }
            }
        }
        filterBtn.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_filter)
                tag = "filterIcon"
                val sz = UiTheme.dp(context, 17f)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    marginEnd = UiTheme.dp(context, 5f)
                }
            }
        )
        filterBtn.addView(UiTheme.label(context, "Filter", 12.5f, palette.textPrimary, bold = true).apply {
            tag = "filterText"
        })
        filterBadge = UiTheme.label(context, "", 10f, palette.onAccent, bold = true, tabular = true).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(UiTheme.dp(context, 5f), UiTheme.dp(context, 1f), UiTheme.dp(context, 5f), UiTheme.dp(context, 1f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = UiTheme.dp(context, 5f)
            }
        }
        filterBtn.addView(filterBadge)
        searchRow.addView(filterBtn)
        rootView.addView(searchRow)

        // Quick horizontal filter chips
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(padH, UiTheme.dp(context, 2f), padH, UiTheme.dp(context, 8f))
            clipToPadding = false
        }
        chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipScroll.addView(chipRow)
        rootView.addView(chipScroll)

        // Sortable table column header
        headerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiTheme.dp(context, 8f), UiTheme.dp(context, 8f), UiTheme.dp(context, 12f), UiTheme.dp(context, 8f))
        }
        addSortHeader(SortColumn.WORLD, 0f, UiTheme.dp(context, 68f), Gravity.START or Gravity.CENTER_VERTICAL)
        addSortHeader(SortColumn.ACTIVITY, 1f, 0, Gravity.START or Gravity.CENTER_VERTICAL)
        addSortHeader(SortColumn.REGION, 0f, UiTheme.dp(context, 42f), Gravity.CENTER)
        addSortHeader(SortColumn.PLAYERS, 0f, UiTheme.dp(context, 60f), Gravity.END or Gravity.CENTER_VERTICAL)
        addSortHeader(SortColumn.PING, 0f, UiTheme.dp(context, 58f), Gravity.END or Gravity.CENTER_VERTICAL)
        rootView.addView(headerBar)
        rootView.addView(UiTheme.divider(context, palette).apply { tag = "headerDivider" })

        // Content stack: ListView + Empty state
        val contentFrame = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listView = ListView(context).apply {
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            adapter = listAdapter
            setOnItemClickListener { _, _, position, _ ->
                val row = listAdapter.getItem(position)
                Dialogs.showWorldDetailDialog(context, row.world.id, repo, palette) {
                    update(forceRebuildTheme = false)
                }
            }
        }
        contentFrame.addView(listView)

        emptyView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(UiTheme.dp(context, 32f), UiTheme.dp(context, 32f), UiTheme.dp(context, 32f), UiTheme.dp(context, 32f))
        }
        emptyTitle = UiTheme.label(context, "No matching worlds", 17f, palette.textPrimary, bold = true)
        emptySubtitle = UiTheme.label(context, "Try clearing filters or refreshing.", 13f, palette.textMuted).apply {
            gravity = Gravity.CENTER
            setPadding(0, UiTheme.dp(context, 6f), 0, UiTheme.dp(context, 16f))
        }
        emptyActionBtn = UiTheme.pillButton(context, "Clear Filters", palette, primary = true) {
            if (repo.worlds.isEmpty()) {
                repo.refreshWorlds()
            } else {
                searchInput.setText("")
                repo.updateFilter { it.resetFiltersOnly().copy(query = "") }
            }
        }
        emptyView.addView(emptyTitle)
        emptyView.addView(emptySubtitle)
        emptyView.addView(emptyActionBtn)
        contentFrame.addView(emptyView)

        rootView.addView(contentFrame)
    }

    private fun addSortHeader(col: SortColumn, weight: Float, fixedWidthPx: Int, grav: Int) {
        val label = UiTheme.label(context, col.headerLabel, 10.5f, palette.textMuted, bold = true, maxLines = 1).apply {
            gravity = grav
            val lp = if (weight > 0f) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
            } else {
                LinearLayout.LayoutParams(fixedWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            layoutParams = lp
            setPadding(UiTheme.dp(context, 3f), UiTheme.dp(context, 3f), UiTheme.dp(context, 3f), UiTheme.dp(context, 3f))
            setOnClickListener {
                repo.updateFilter { state ->
                    if (state.sortColumn == col) {
                        state.copy(sortDirection = state.sortDirection.flipped())
                    } else {
                        state.copy(sortColumn = col, sortDirection = col.defaultDirection())
                    }
                }
            }
        }
        headerLabels[col] = label
        headerBar.addView(label)
    }

    fun update(forceRebuildTheme: Boolean) {
        val settings = repo.settings
        palette = UiTheme.resolve(context, settings.themeMode, settings.accentPalette)
        val themeSig = "${settings.themeMode.name}|${settings.accentPalette.name}"
        if (forceRebuildTheme || themeSig != lastThemeSignature) {
            lastThemeSignature = themeSig
            applyThemeStyles()
        }

        // Sync search box if preset/reset changed query externally
        val desiredQuery = repo.filterState.query
        if (searchInput.text.toString() != desiredQuery) {
            suppressingSearchWatcher = true
            searchInput.setText(desiredQuery)
            searchInput.setSelection(desiredQuery.length)
            clearSearchBtn.visibility = if (desiredQuery.isEmpty()) View.GONE else View.VISIBLE
            suppressingSearchWatcher = false
        }

        val rows = repo.filteredRows()
        val totalWorlds = repo.worlds.size
        val onlinePlayers = repo.totalPlayersOnline()
        val pinged = repo.pingedWorldCount()

        statsView.text = when {
            repo.isRefreshing && totalWorlds == 0 -> "Fetching official Jagex world list…"
            repo.isRefreshing -> "Refreshing… · ${rows.size}/$totalWorlds worlds"
            totalWorlds == 0 -> "No worlds loaded yet"
            else -> {
                val age = WorldFormat.formatRelativeTime(repo.lastFetchedAtMs, System.currentTimeMillis())
                val pingPart = if (pinged > 0) " · $pinged pinged" else ""
                "${rows.size}/$totalWorlds · ${WorldFormat.formatNumber(onlinePlayers)} online$pingPart · $age"
            }
        }

        // Ping button + progress
        if (repo.isPinging) {
            val done = repo.pingCompleted
            val tot = repo.pingTargetTotal.coerceAtLeast(1)
            pingBtn.text = "Stop ($done/$tot)"
            pingBtn.background = UiTheme.rippleBg(palette.bad, UiTheme.withAlpha(0xFFFFFFFF.toInt(), 64), UiTheme.dp(context, 20f).toFloat())
            pingBtn.setTextColor(0xFFFFFFFF.toInt())
            pingProgress.visibility = View.VISIBLE
            pingProgress.progress = ((done * 100) / tot).coerceIn(0, 100)
            pingProgress.progressTintList = ColorStateList.valueOf(palette.accent)
            pingProgress.progressBackgroundTintList = ColorStateList.valueOf(palette.surfaceAlt)
        } else {
            pingBtn.text = if (rows.size in 1 until totalWorlds) "Ping ${rows.size}" else "Ping All"
            pingBtn.background = UiTheme.rippleBg(palette.accent, UiTheme.withAlpha(0xFFFFFFFF.toInt(), 64), UiTheme.dp(context, 20f).toFloat())
            pingBtn.setTextColor(palette.onAccent)
            pingProgress.visibility = View.GONE
        }

        // Error / offline cache banner
        val err = repo.lastError
        if (err != null && totalWorlds > 0) {
            bannerView.visibility = View.VISIBLE
            bannerView.background = UiTheme.roundedBg(
                UiTheme.withAlpha(palette.fair, 30),
                UiTheme.dp(context, 12f).toFloat(),
                UiTheme.withAlpha(palette.fair, 90),
                UiTheme.dp(context, 1f).coerceAtLeast(1)
            )
            bannerText.text = "Offline cache · $err"
            bannerText.setTextColor(palette.fair)
        } else {
            bannerView.visibility = View.GONE
        }

        // Filter badge
        val badgeCount = repo.filterState.activeBadgeCount()
        if (badgeCount > 0) {
            filterBadge.visibility = View.VISIBLE
            filterBadge.text = badgeCount.toString()
            filterBadge.setTextColor(palette.onAccent)
            filterBadge.background = UiTheme.roundedBg(palette.accent, UiTheme.dp(context, 10f).toFloat())
        } else {
            filterBadge.visibility = View.GONE
        }

        // Refresh quick chips only when filter state or theme changes
        val fs = repo.filterState
        val chipSig = "$themeSig|${fs.membership}|${fs.category}|${fs.favoritesOnly}|${fs.regions.joinToString(",") { it.code }}"
        if (chipSig != lastChipSignature) {
            lastChipSignature = chipSig
            rebuildQuickChips()
        }

        // Update sortable column headers
        for ((col, label) in headerLabels) {
            val active = fs.sortColumn == col
            val arrow = if (active) (if (fs.sortDirection == SortDirection.ASC) " ▲" else " ▼") else ""
            label.text = col.headerLabel + arrow
            label.setTextColor(if (active) palette.accent else palette.textMuted)
        }

        // Empty state vs list
        if (rows.isEmpty()) {
            listView.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
            if (totalWorlds == 0) {
                emptyTitle.text = if (repo.isRefreshing) "Loading OSRS worlds…" else "Could not load worlds"
                emptySubtitle.text = repo.lastError ?: "Check your internet connection and tap Retry."
                emptyActionBtn.text = if (repo.isRefreshing) "Loading…" else "Retry Fetch"
            } else {
                emptyTitle.text = "No matching worlds"
                emptySubtitle.text = "Adjust your search or active filters to see more worlds."
                emptyActionBtn.text = "Reset Filters"
            }
        } else {
            emptyView.visibility = View.GONE
            listView.visibility = View.VISIBLE
            listAdapter.submit(rows, palette, settings.rowDensity)
        }
    }

    private fun applyThemeStyles() {
        rootView.setBackgroundColor(palette.bg)
        titleView.setTextColor(palette.textPrimary)
        statsView.setTextColor(palette.textMuted)
        refreshBtn.imageTintList = ColorStateList.valueOf(palette.textPrimary)
        refreshBtn.background = UiTheme.rippleBg(
            palette.surfaceAlt,
            UiTheme.withAlpha(palette.accent, 60),
            UiTheme.dp(context, 12f).toFloat(),
            palette.border,
            UiTheme.dp(context, 1f).coerceAtLeast(1)
        )
        rootView.findViewWithTag<LinearLayout>("searchBox")?.background = UiTheme.roundedBg(
            palette.surface,
            UiTheme.dp(context, 12f).toFloat(),
            palette.border,
            UiTheme.dp(context, 1f).coerceAtLeast(1)
        )
        rootView.findViewWithTag<ImageView>("searchIcon")?.imageTintList = ColorStateList.valueOf(palette.textMuted)
        clearSearchBtn.imageTintList = ColorStateList.valueOf(palette.textMuted)
        searchInput.setTextColor(palette.textPrimary)
        searchInput.setHintTextColor(palette.textMuted)
        filterBtn.background = UiTheme.rippleBg(
            palette.surface,
            UiTheme.withAlpha(palette.accent, 60),
            UiTheme.dp(context, 12f).toFloat(),
            palette.border,
            UiTheme.dp(context, 1f).coerceAtLeast(1)
        )
        filterBtn.findViewWithTag<ImageView>("filterIcon")?.imageTintList = ColorStateList.valueOf(palette.textPrimary)
        filterBtn.findViewWithTag<TextView>("filterText")?.setTextColor(palette.textPrimary)
        headerBar.setBackgroundColor(palette.surface)
        rootView.findViewWithTag<View>("headerDivider")?.setBackgroundColor(palette.border)
        emptyTitle.setTextColor(palette.textPrimary)
        emptySubtitle.setTextColor(palette.textMuted)
        emptyActionBtn.background = UiTheme.rippleBg(palette.accent, UiTheme.withAlpha(0xFFFFFFFF.toInt(), 64), UiTheme.dp(context, 20f).toFloat())
        emptyActionBtn.setTextColor(palette.onAccent)
    }

    private fun rebuildQuickChips() {
        chipRow.removeAllViews()
        val fs = repo.filterState
        val gap = UiTheme.dp(context, 6f)

        fun add(label: String, selected: Boolean, onClick: () -> Unit) {
            if (chipRow.childCount > 0) {
                chipRow.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(gap, 1) })
            }
            chipRow.addView(UiTheme.chip(context, label, selected, palette, sizeSp = 11.5f, padH = 10f, padV = 5f, onClick = onClick))
        }

        val isAll = fs.membership == MembershipFilter.ALL &&
            fs.category == WorldCategoryFilter.ALL &&
            !fs.favoritesOnly &&
            fs.regions.isEmpty()

        add("All", isAll) {
            repo.updateFilter { it.resetFiltersOnly().copy(query = it.query) }
        }
        add("★ Favs", fs.favoritesOnly) {
            repo.updateFilter { it.copy(favoritesOnly = !it.favoritesOnly) }
        }
        add("Members", fs.membership == MembershipFilter.MEMBERS) {
            repo.updateFilter {
                it.copy(membership = if (it.membership == MembershipFilter.MEMBERS) MembershipFilter.ALL else MembershipFilter.MEMBERS)
            }
        }
        add("Free", fs.membership == MembershipFilter.FREE) {
            repo.updateFilter {
                it.copy(membership = if (it.membership == MembershipFilter.FREE) MembershipFilter.ALL else MembershipFilter.FREE)
            }
        }
        add("Standard", fs.category == WorldCategoryFilter.STANDARD) {
            repo.updateFilter {
                it.copy(category = if (it.category == WorldCategoryFilter.STANDARD) WorldCategoryFilter.ALL else WorldCategoryFilter.STANDARD)
            }
        }
        add("Skill Total", fs.category == WorldCategoryFilter.SKILL_TOTAL) {
            repo.updateFilter {
                it.copy(category = if (it.category == WorldCategoryFilter.SKILL_TOTAL) WorldCategoryFilter.ALL else WorldCategoryFilter.SKILL_TOTAL)
            }
        }
        add("PvP", fs.category == WorldCategoryFilter.PVP) {
            repo.updateFilter {
                it.copy(category = if (it.category == WorldCategoryFilter.PVP) WorldCategoryFilter.ALL else WorldCategoryFilter.PVP)
            }
        }
        add("Hardcore", fs.category == WorldCategoryFilter.HARDCORE) {
            repo.updateFilter {
                it.copy(category = if (it.category == WorldCategoryFilter.HARDCORE) WorldCategoryFilter.ALL else WorldCategoryFilter.HARDCORE)
            }
        }
        add("Activity", fs.category == WorldCategoryFilter.MINIGAME) {
            repo.updateFilter {
                it.copy(category = if (it.category == WorldCategoryFilter.MINIGAME) WorldCategoryFilter.ALL else WorldCategoryFilter.MINIGAME)
            }
        }
        for (region in WorldRegion.KNOWN_REGIONS) {
            val active = region in fs.regions
            add(region.code, active) {
                repo.updateFilter {
                    val next = LinkedHashSet(it.regions)
                    if (active) next.remove(region) else next.add(region)
                    it.copy(regions = next)
                }
            }
        }
    }

    private inner class WorldListAdapter : BaseAdapter() {
        private var items: List<WorldRow> = emptyList()
        private var rowPalette: Palette = palette
        private var density: RowDensity = RowDensity.COMFORTABLE

        fun submit(newItems: List<WorldRow>, p: Palette, d: RowDensity) {
            items = newItems
            rowPalette = p
            density = d
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): WorldRow = items[position]
        override fun getItemId(position: Int): Long = items[position].world.id.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val holder: RowHolder
            val view: LinearLayout
            if (convertView == null) {
                val created = createRowView()
                view = created.first
                holder = created.second
                view.tag = holder
            } else {
                view = convertView as LinearLayout
                holder = view.tag as RowHolder
            }
            bindRow(holder, items[position], position)
            return view
        }

        private fun createRowView(): Pair<LinearLayout, RowHolder> {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(UiTheme.dp(context, 4f), 0, UiTheme.dp(context, 12f), 0)
            }

            val starView = ImageView(context).apply {
                val sz = UiTheme.dp(context, 28f)
                val p = UiTheme.dp(context, 6f)
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(sz, sz)
            }
            line.addView(starView)

            val worldCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 44f), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val worldIdView = UiTheme.label(context, "", 14f, rowPalette.textPrimary, bold = true, tabular = true, maxLines = 1)
            val tierView = UiTheme.label(context, "", 9.5f, rowPalette.textMuted, bold = true, maxLines = 1)
            worldCol.addView(worldIdView)
            worldCol.addView(tierView)
            line.addView(worldCol)

            val nameCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = UiTheme.dp(context, 4f)
                    marginEnd = UiTheme.dp(context, 4f)
                }
            }
            val nameTop = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val activityView = UiTheme.label(context, "", 13f, rowPalette.textPrimary, maxLines = 1).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val catBadge = UiTheme.badge(context, "", rowPalette.info, rowPalette.surfaceAlt, sizeSp = 9f, padH = 5f, padV = 1.5f).apply {
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = UiTheme.dp(context, 4f)
                }
            }
            nameTop.addView(activityView)
            nameTop.addView(catBadge)
            val noteView = UiTheme.label(context, "", 10.5f, rowPalette.accent, maxLines = 1).apply {
                visibility = View.GONE
            }
            nameCol.addView(nameTop)
            nameCol.addView(noteView)
            line.addView(nameCol)

            val regionBadge = UiTheme.badge(context, "", rowPalette.textSecondary, rowPalette.surfaceAlt, sizeSp = 10f, padH = 6f, padV = 3f).apply {
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 38f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiTheme.dp(context, 6f)
                }
            }
            line.addView(regionBadge)

            val playersCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 54f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiTheme.dp(context, 6f)
                }
            }
            val playersView = UiTheme.label(context, "", 13f, rowPalette.textPrimary, bold = false, tabular = true, maxLines = 1).apply {
                gravity = Gravity.END
            }
            val popBar = PopulationBarView(context).apply {
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 42f), UiTheme.dp(context, 3.5f)).apply {
                    topMargin = UiTheme.dp(context, 3f)
                }
            }
            playersCol.addView(playersView)
            playersCol.addView(popBar)
            line.addView(playersCol)

            val pingPill = TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                fontFeatureSettings = "tnum"
                typeface = Typeface.DEFAULT_BOLD
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(UiTheme.dp(context, 5f), UiTheme.dp(context, 4f), UiTheme.dp(context, 5f), UiTheme.dp(context, 4f))
                layoutParams = LinearLayout.LayoutParams(UiTheme.dp(context, 52f), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            line.addView(pingPill)

            val divider = UiTheme.divider(context, rowPalette)
            row.addView(line)
            row.addView(divider)

            return row to RowHolder(
                row = row,
                line = line,
                starView = starView,
                worldIdView = worldIdView,
                tierView = tierView,
                activityView = activityView,
                catBadge = catBadge,
                noteView = noteView,
                regionBadge = regionBadge,
                playersView = playersView,
                popBar = popBar,
                pingPill = pingPill,
                divider = divider
            )
        }

        private fun bindRow(h: RowHolder, row: WorldRow, position: Int) {
            val w = row.world
            val p = rowPalette
            val settings = repo.settings
            val isCompact = density == RowDensity.COMPACT
            val padV = UiTheme.dp(context, if (isCompact) 7f else 11f)
            h.line.setPadding(UiTheme.dp(context, 4f), padV, UiTheme.dp(context, 12f), padV)

            val stripeBg = when {
                row.isFavorite -> UiTheme.withAlpha(p.membersGold, if (p.isLight) 16 else 18)
                position % 2 == 1 -> UiTheme.withAlpha(p.surfaceAlt, if (p.isLight) 100 else 65)
                else -> p.bg
            }
            h.row.background = UiTheme.rippleBg(stripeBg, UiTheme.withAlpha(p.accent, 45), 0f)
            h.divider.setBackgroundColor(UiTheme.withAlpha(p.border, 150))

            // Ineligible skill-total dimming
            val req = w.requiredSkillTotal
            val ineligible = settings.userTotalLevel > 0 && req != null && req > settings.userTotalLevel
            h.line.alpha = if (ineligible) 0.50f else 1f

            // Star button
            h.starView.setImageResource(if (row.isFavorite) R.drawable.ic_star else R.drawable.ic_star_outline)
            h.starView.imageTintList = ColorStateList.valueOf(if (row.isFavorite) p.membersGold else p.textMuted)
            h.starView.setOnClickListener {
                repo.toggleFavorite(w.id)
            }

            // World ID + Members/Free
            h.worldIdView.text = w.id.toString()
            h.worldIdView.setTextColor(if (w.isMembers) p.textPrimary else p.textSecondary)
            h.tierView.text = if (w.isMembers) "P2P" else "F2P"
            h.tierView.setTextColor(if (w.isMembers) p.membersGold else p.freeSilver)

            // Activity / name
            h.activityView.text = if (w.hasNamedActivity) w.activity else "Standard"
            h.activityView.setTextColor(
                when {
                    w.isPvp || w.isDeadman -> p.pvpRed
                    w.hasNamedActivity -> p.textPrimary
                    else -> p.textMuted
                }
            )
            h.activityView.typeface = if (w.hasNamedActivity) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

            val cat = WorldFormat.formatCategoryBadge(w)
            if (cat.isNotEmpty() && !isCompact) {
                h.catBadge.visibility = View.VISIBLE
                h.catBadge.text = cat
                val col = when {
                    w.isPvp || w.isHighRisk || w.isDeadman -> p.pvpRed
                    w.isHardcore -> p.high
                    w.isSkillTotal -> p.membersGold
                    else -> p.info
                }
                h.catBadge.setTextColor(col)
                h.catBadge.background = UiTheme.roundedBg(UiTheme.withAlpha(col, 34), UiTheme.dp(context, 5f).toFloat())
            } else {
                h.catBadge.visibility = View.GONE
            }

            if (settings.showNotesInline && row.note.isNotEmpty()) {
                h.noteView.visibility = View.VISIBLE
                h.noteView.text = row.note
                h.noteView.setTextColor(p.accent)
            } else {
                h.noteView.visibility = View.GONE
            }

            // Region badge
            val regColor = p.regionColor(w.region)
            h.regionBadge.text = w.region.code
            h.regionBadge.setTextColor(regColor)
            h.regionBadge.background = UiTheme.roundedBg(UiTheme.withAlpha(regColor, 34), UiTheme.dp(context, 6f).toFloat())

            // Players + bar
            h.playersView.text = WorldFormat.formatPlayersCompact(w.players)
            val popCol = when {
                !w.isOnline -> p.bad
                w.safePlayers >= 1600 -> p.bad
                w.safePlayers >= 1000 -> p.high
                w.safePlayers >= 400 -> p.fair
                else -> p.good
            }
            h.playersView.setTextColor(if (w.isOnline) p.textPrimary else p.bad)
            h.popBar.visibility = if (isCompact) View.GONE else View.VISIBLE
            h.popBar.bind(w.safePlayers, 2000, p.surfaceAlt, popCol)

            // Ping pill
            val pingColor = p.pingColor(row.ping, settings)
            h.pingPill.text = when (row.ping.status) {
                PingStatus.OK -> "${row.ping.lastMs}"
                PingStatus.PINGING -> "…"
                PingStatus.TIMEOUT -> "T/O"
                PingStatus.UNKNOWN -> "—"
            }
            val pillBg = when (row.ping.status) {
                PingStatus.OK -> UiTheme.withAlpha(pingColor, 36)
                PingStatus.TIMEOUT -> UiTheme.withAlpha(p.bad, 32)
                else -> p.surfaceAlt
            }
            h.pingPill.setTextColor(if (row.ping.status == PingStatus.UNKNOWN) p.textMuted else pingColor)
            h.pingPill.background = UiTheme.roundedBg(pillBg, UiTheme.dp(context, 8f).toFloat())
        }
    }

    private class RowHolder(
        val row: LinearLayout,
        val line: LinearLayout,
        val starView: ImageView,
        val worldIdView: TextView,
        val tierView: TextView,
        val activityView: TextView,
        val catBadge: TextView,
        val noteView: TextView,
        val regionBadge: TextView,
        val playersView: TextView,
        val popBar: PopulationBarView,
        val pingPill: TextView,
        val divider: View
    )
}

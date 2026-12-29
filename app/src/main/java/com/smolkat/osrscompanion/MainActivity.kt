package com.smolkat.osrscompanion

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.smolkat.osrscompanion.bossdex.data.AccentPalette as BdAccent
import com.smolkat.osrscompanion.bossdex.data.AppController as BossController
import com.smolkat.osrscompanion.bossdex.data.ThemeMode as BdTheme
import com.smolkat.osrscompanion.bossdex.core.GameMode as BdGameMode
import com.smolkat.osrscompanion.bossdex.ui.BossDetailScreen
import com.smolkat.osrscompanion.bossdex.ui.BossesScreen
import com.smolkat.osrscompanion.bossdex.ui.LoadoutScreen
import com.smolkat.osrscompanion.bossdex.ui.Palette as BdPalette
import com.smolkat.osrscompanion.bossdex.ui.ProfileScreen as BossProfileScreen
import com.smolkat.osrscompanion.bossdex.ui.ProgressScreen
import com.smolkat.osrscompanion.bossdex.ui.UiTheme as BdThemeUi
import com.smolkat.osrscompanion.skilldex.core.AccentPalette as SkAccent
import com.smolkat.osrscompanion.skilldex.core.OsrsMath
import com.smolkat.osrscompanion.skilldex.core.ThemeMode as SkTheme
import com.smolkat.osrscompanion.skilldex.data.AppController as SkillController
import com.smolkat.osrscompanion.skilldex.ui.GoalsScreen
import com.smolkat.osrscompanion.skilldex.ui.ProfileScreen as SkillProfileScreen
import com.smolkat.osrscompanion.skilldex.ui.ProfitScreen
import com.smolkat.osrscompanion.skilldex.ui.SkillsScreen
import com.smolkat.osrscompanion.skilldex.ui.UiTheme as SkThemeUi
import com.smolkat.osrscompanion.worlds.data.AccentPalette as WdAccent
import com.smolkat.osrscompanion.worlds.data.ThemeMode as WdTheme
import com.smolkat.osrscompanion.worlds.data.WorldRepository
import com.smolkat.osrscompanion.worlds.ui.PresetsScreen
import com.smolkat.osrscompanion.worlds.ui.RegionsScreen
import com.smolkat.osrscompanion.worlds.ui.SettingsScreen as WorldSettingsScreen
import com.smolkat.osrscompanion.worlds.ui.WorldsScreen

class MainActivity : Activity() {

    private enum class Tab(val label: String, val iconRes: Int) {
        SKILLS("Skills", R.drawable.ic_tab_skills),
        BOSSES("Bosses", R.drawable.ic_nav_bosses),
        LOADOUT("Loadout", R.drawable.ic_nav_loadout),
        WORLDS("Worlds", R.drawable.ic_tab_worlds),
        PROFILE("Profile", R.drawable.ic_tab_profile)
    }

    private lateinit var skillCtrl: SkillController
    private lateinit var bossCtrl: BossController
    private lateinit var worldRepo: WorldRepository

    private lateinit var skillsScreen: SkillsScreen
    private lateinit var profitScreen: ProfitScreen
    private lateinit var goalsScreen: GoalsScreen
    private lateinit var skillProfileScreen: SkillProfileScreen

    private lateinit var bossesScreen: BossesScreen
    private lateinit var progressScreen: ProgressScreen
    private lateinit var loadoutScreen: LoadoutScreen
    private lateinit var bossProfileScreen: BossProfileScreen
    private lateinit var bossDetailScreen: BossDetailScreen

    private lateinit var worldsScreen: WorldsScreen
    private lateinit var regionsScreen: RegionsScreen
    private lateinit var presetsScreen: PresetsScreen
    private lateinit var worldSettingsScreen: WorldSettingsScreen

    private lateinit var rootFrame: FrameLayout
    private lateinit var mainCol: LinearLayout
    private lateinit var subBarHost: LinearLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var navDivider: View
    private lateinit var navBar: LinearLayout

    private lateinit var palette: BdPalette
    private var activeTab = Tab.SKILLS
    private var skillSubTab = 0 // 0=Skills, 1=Profit, 2=Goals
    private var bossSubTab = 0 // 0=Bosses, 1=Roadmap
    private var worldSubTab = 0 // 0=Worlds, 1=Regions, 2=Saved, 3=Config
    private var profileSubTab = 0 // 0=Unified Account, 1=SkillDex Setup, 2=BossDex Setup
    private var showingBossDetail = false

    private var lastBossImportMs: Long = 0L
    private var lastSkillImportMs: Long = 0L
    private var isResumed = false
    private var lastThemeSig = ""
    private var selectedImportMode: BdGameMode = BdGameMode.NORMAL
    private var savedRsnInput: String = ""

    private val refreshHandler = Handler(Looper.getMainLooper())
    private val worldAutoRefresh = object : Runnable {
        override fun run() {
            if (!isResumed) return
            val sec = worldRepo.settings.autoRefreshSeconds
            if (sec > 0) {
                val ageMs = System.currentTimeMillis() - worldRepo.lastFetchedAtMs
                if (ageMs >= sec * 1000L && !worldRepo.isRefreshing) {
                    worldRepo.refreshWorlds()
                }
                refreshHandler.postDelayed(this, (sec.coerceAtLeast(20) * 1000L))
            }
        }
    }

    private val skillListener = object : SkillController.Listener {
        override fun onStateChanged() {
            // Sync preset/manual skill edits back to BossDex when newer than BossDex
            val sp = skillCtrl.profile
            if (sp.lastImportedMs > lastSkillImportMs && sp.xpMap.isNotEmpty() && sp.lastImportedMs > bossCtrl.profile.lastImportedMs) {
                lastSkillImportMs = sp.lastImportedMs
                val lvls = sp.xpMap.mapValues { (_, xp) -> OsrsMath.levelForXp(xp) }
                bossCtrl.syncLevelsFromExternal(sp.rsn, sp.mode.name, sp.xpMap, lvls)
            }
            refreshActiveUi()
        }

        override fun onToast(message: String) {
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }

        override fun onNavigateToSkill(skill: String, targetLevel: Int, goalLabel: String?) {
            skillSubTab = 0
            skillsScreen.openSkill(skill, targetLevel, goalLabel)
            switchTab(Tab.SKILLS, force = true)
        }
    }

    private val bossListener = object : BossController.Listener {
        override fun onStateChanged() {
            // Sync BossDex Hiscores import (skills + XP + mode) immediately to SkillDex
            val bp = bossCtrl.profile
            if (bp.isImported && bp.lastImportedMs > lastBossImportMs) {
                lastBossImportMs = bp.lastImportedMs
                lastSkillImportMs = bp.lastImportedMs
                skillCtrl.syncFromExternal(bp.rsn, bp.mode.name, bp.xp, bp.levels, bp.lastImportedMs)
            }
            refreshActiveUi()
        }

        override fun onToast(message: String) {
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }
    }

    private val worldListener = object : WorldRepository.Listener {
        override fun onStateChanged() {
            if (activeTab == Tab.WORLDS) {
                updateWorldViews(force = false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)

        skillCtrl = SkillController(applicationContext)
        bossCtrl = BossController(applicationContext)
        worldRepo = WorldRepository(applicationContext)

        lastBossImportMs = bossCtrl.profile.lastImportedMs
        lastSkillImportMs = skillCtrl.profile.lastImportedMs
        savedRsnInput = bossCtrl.profile.rsn.ifBlank { skillCtrl.profile.rsn }
        selectedImportMode = bossCtrl.profile.mode

        // Align SkillDex & Worlds theme with BossDex on launch
        syncThemesFromBoss(bossCtrl.themeMode, bossCtrl.accent)
        palette = BdThemeUi.resolve(this, bossCtrl.themeMode, bossCtrl.accent)
        lastThemeSig = "${bossCtrl.themeMode}|${bossCtrl.accent}"

        skillsScreen = SkillsScreen(this, skillCtrl)
        profitScreen = ProfitScreen(this, skillCtrl)
        goalsScreen = GoalsScreen(this, skillCtrl)
        skillProfileScreen = SkillProfileScreen(this, skillCtrl)

        bossesScreen = BossesScreen(
            this, bossCtrl,
            onOpenBoss = { openBossDetail(it) },
            onGoImport = {
                profileSubTab = 0
                switchTab(Tab.PROFILE, force = true)
            }
        )
        progressScreen = ProgressScreen(
            this, bossCtrl,
            onOpenBoss = { openBossDetail(it) },
            onOpenLoadout = { openLoadoutForBoss(it) }
        )
        loadoutScreen = LoadoutScreen(
            this, bossCtrl,
            onOpenBoss = { openBossDetail(it) }
        )
        bossProfileScreen = BossProfileScreen(this, bossCtrl)
        bossDetailScreen = BossDetailScreen(
            this, bossCtrl,
            onBack = { closeBossDetail() },
            onOpenLoadout = { openLoadoutForBoss(it) }
        )

        worldsScreen = WorldsScreen(this, worldRepo)
        regionsScreen = RegionsScreen(this, worldRepo) {
            worldSubTab = 0
            renderActiveTab(force = true)
        }
        presetsScreen = PresetsScreen(this, worldRepo) {
            worldSubTab = 0
            renderActiveTab(force = true)
        }
        worldSettingsScreen = WorldSettingsScreen(this, worldRepo) {
            // Reflect Worlds theme choice back across all modules if changed inside Worlds Config
            val mappedTheme = BdTheme.entries.firstOrNull { it.name == worldRepo.settings.themeMode.name } ?: bossCtrl.themeMode
            val mappedAccent = when (worldRepo.settings.accentPalette) {
                WdAccent.GOLD -> BdAccent.GOLD
                WdAccent.EMERALD -> BdAccent.EMERALD
                WdAccent.CYAN, WdAccent.VIOLET -> BdAccent.ARCANE
                WdAccent.AMBER -> BdAccent.EMBER
                WdAccent.ROSE -> BdAccent.ZAMORAK
            }
            applyUnifiedTheme(mappedTheme, mappedAccent)
        }

        rootFrame = FrameLayout(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        subBarHost = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                BdThemeUi.dp(this@MainActivity, 12f),
                BdThemeUi.dp(this@MainActivity, 8f),
                BdThemeUi.dp(this@MainActivity, 12f),
                BdThemeUi.dp(this@MainActivity, 4f)
            )
        }
        contentHost = FrameLayout(this)
        navDivider = View(this)
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        mainCol.addView(subBarHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        mainCol.addView(contentHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        mainCol.addView(navDivider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, BdThemeUi.dp(this, 1f).coerceAtLeast(1)))
        mainCol.addView(navBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, BdThemeUi.dp(this, 62f)))
        rootFrame.addView(mainCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        applyEdgeToEdge()
        setContentView(rootFrame)
        applySystemBars()
        rebuildNavBar()

        skillCtrl.addListener(skillListener)
        bossCtrl.addListener(bossListener)
        worldRepo.addListener(worldListener)

        bossCtrl.initialize()
        switchTab(Tab.SKILLS, force = true)

        // Lazy background refresh if stale
        if (System.currentTimeMillis() - skillCtrl.pricesUpdatedAtMs > 15L * 60L * 1000L) {
            skillCtrl.refreshLivePrices()
        }
        if (worldRepo.worlds.isEmpty() || System.currentTimeMillis() - worldRepo.lastFetchedAtMs > 5L * 60L * 1000L) {
            worldRepo.refreshWorlds(triggerAutoPing = worldRepo.settings.autoPingOnRefresh)
        }
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        refreshHandler.removeCallbacks(worldAutoRefresh)
        refreshHandler.postDelayed(worldAutoRefresh, 30_000L)
    }

    override fun onPause() {
        isResumed = false
        refreshHandler.removeCallbacks(worldAutoRefresh)
        super.onPause()
    }

    override fun onDestroy() {
        skillCtrl.removeListener(skillListener)
        bossCtrl.removeListener(bossListener)
        worldRepo.removeListener(worldListener)
        skillCtrl.shutdown()
        worldRepo.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            showingBossDetail -> closeBossDetail()
            activeTab == Tab.SKILLS && skillSubTab == 0 && skillsScreen.closePlanner() -> {
                skillsScreen.render(SkThemeUi.resolve(this, skillCtrl.settings.themeMode, skillCtrl.settings.accentPalette))
            }
            activeTab != Tab.SKILLS -> switchTab(Tab.SKILLS)
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    private fun applyEdgeToEdge() {
        rootFrame.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
            }
            insets
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars() {
        rootFrame.setBackgroundColor(palette.bg)
        subBarHost.setBackgroundColor(palette.bg)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = palette.surface
        navDivider.setBackgroundColor(palette.border)
        navBar.setBackgroundColor(palette.surface)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (palette.isLight) mask else 0, mask)
        } else {
            var flags = window.decorView.systemUiVisibility
            flags = if (palette.isLight) {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            } else {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun syncThemesFromBoss(mode: BdTheme, accent: BdAccent) {
        val skTheme = SkTheme.entries.firstOrNull { it.name == mode.name } ?: SkTheme.DARK
        val skAccent = SkAccent.entries.firstOrNull { it.name == accent.name } ?: SkAccent.GOLD
        if (skillCtrl.settings.themeMode != skTheme || skillCtrl.settings.accentPalette != skAccent) {
            skillCtrl.updateSettings { it.copy(themeMode = skTheme, accentPalette = skAccent) }
        }
        val wdTheme = WdTheme.entries.firstOrNull { it.name == mode.name } ?: WdTheme.DARK
        val wdAccent = when (accent) {
            BdAccent.GOLD -> WdAccent.GOLD
            BdAccent.EMERALD -> WdAccent.EMERALD
            BdAccent.ARCANE -> WdAccent.CYAN
            BdAccent.EMBER -> WdAccent.AMBER
            BdAccent.ZAMORAK -> WdAccent.ROSE
        }
        if (worldRepo.settings.themeMode != wdTheme || worldRepo.settings.accentPalette != wdAccent) {
            worldRepo.updateSettings { it.copy(themeMode = wdTheme, accentPalette = wdAccent) }
        }
    }

    private fun applyUnifiedTheme(mode: BdTheme, accent: BdAccent) {
        bossCtrl.setTheme(mode)
        bossCtrl.setAccent(accent)
        syncThemesFromBoss(mode, accent)
        palette = BdThemeUi.resolve(this, mode, accent)
        lastThemeSig = "$mode|$accent"
        applySystemBars()
        rebuildNavBar()
        renderActiveTab(force = true)
    }

    private fun rebuildNavBar() {
        navBar.removeAllViews()
        for (tab in Tab.entries) {
            val sel = !showingBossDetail && activeTab == tab
            val col = if (sel) palette.accent else palette.textMuted
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = BdThemeUi.rippleBg(
                    if (sel) palette.accentSoft else Color.TRANSPARENT,
                    BdThemeUi.withAlpha(palette.accent, 38),
                    BdThemeUi.dp(this@MainActivity, 12f).toFloat()
                )
                setPadding(0, BdThemeUi.dp(this@MainActivity, 6f), 0, BdThemeUi.dp(this@MainActivity, 6f))
                setOnClickListener { switchTab(tab) }
            }
            val iv = ImageView(this).apply {
                setImageResource(tab.iconRes)
                setColorFilter(col)
            }
            item.addView(iv, LinearLayout.LayoutParams(BdThemeUi.dp(this, 21f), BdThemeUi.dp(this, 21f)))
            val lbl = BdThemeUi.label(this, tab.label, 10f, col, bold = sel, maxLines = 1).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setPadding(0, BdThemeUi.dp(this@MainActivity, 3f), 0, 0)
            }
            item.addView(lbl)
            navBar.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun switchTab(tab: Tab, force: Boolean = false) {
        showingBossDetail = false
        activeTab = tab
        rebuildNavBar()
        renderActiveTab(force = force)
    }

    private fun refreshActiveUi() {
        val nextSig = "${bossCtrl.themeMode}|${bossCtrl.accent}"
        if (nextSig != lastThemeSig) {
            lastThemeSig = nextSig
            palette = BdThemeUi.resolve(this, bossCtrl.themeMode, bossCtrl.accent)
            applySystemBars()
            rebuildNavBar()
            renderActiveTab(force = true)
            return
        }
        if (showingBossDetail) {
            bossDetailScreen.render(palette)
        } else {
            renderActiveTab(force = false)
        }
    }

    private fun renderSubBar(options: List<String>, selectedIdx: Int, onPick: (Int) -> Unit) {
        subBarHost.removeAllViews()
        subBarHost.visibility = View.VISIBLE
        val pillWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = BdThemeUi.roundedBg(
                palette.surfaceAlt,
                BdThemeUi.dp(this@MainActivity, 11f).toFloat(),
                palette.border,
                BdThemeUi.dp(this@MainActivity, 1f)
            )
            val pad = BdThemeUi.dp(this@MainActivity, 3f)
            setPadding(pad, pad, pad, pad)
        }
        options.forEachIndexed { idx, lbl ->
            val sel = idx == selectedIdx
            val tv = BdThemeUi.label(
                this, lbl, 11.5f,
                if (sel) palette.onAccent else palette.textSecondary,
                bold = true, maxLines = 1
            ).apply {
                gravity = Gravity.CENTER
                background = if (sel) {
                    BdThemeUi.roundedBg(palette.accent, BdThemeUi.dp(this@MainActivity, 8f).toFloat())
                } else null
                setPadding(
                    BdThemeUi.dp(this@MainActivity, 6f),
                    BdThemeUi.dp(this@MainActivity, 6f),
                    BdThemeUi.dp(this@MainActivity, 6f),
                    BdThemeUi.dp(this@MainActivity, 6f)
                )
                setOnClickListener {
                    if (idx != selectedIdx) onPick(idx)
                }
            }
            pillWrap.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        subBarHost.addView(pillWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun renderActiveTab(force: Boolean = false) {
        val skPal = SkThemeUi.resolve(this, skillCtrl.settings.themeMode, skillCtrl.settings.accentPalette)
        contentHost.removeAllViews()
        when (activeTab) {
            Tab.SKILLS -> {
                renderSubBar(listOf("Skills", "Profit", "Goals"), skillSubTab) {
                    skillSubTab = it
                    renderActiveTab(force = true)
                }
                val view: View = when (skillSubTab) {
                    0 -> skillsScreen.root.also { skillsScreen.render(skPal) }
                    1 -> profitScreen.root.also { profitScreen.render(skPal) }
                    else -> goalsScreen.root.also { goalsScreen.render(skPal) }
                }
                detachAndAdd(view)
            }
            Tab.BOSSES -> {
                renderSubBar(listOf("Bosses", "Roadmap"), bossSubTab) {
                    bossSubTab = it
                    renderActiveTab(force = true)
                }
                val view: View = if (bossSubTab == 0) {
                    bossesScreen.root.also { bossesScreen.render(palette, force = force) }
                } else {
                    progressScreen.root.also { progressScreen.render(palette, force = force) }
                }
                detachAndAdd(view)
            }
            Tab.LOADOUT -> {
                subBarHost.visibility = View.GONE
                loadoutScreen.render(palette, force = force)
                detachAndAdd(loadoutScreen.root)
            }
            Tab.WORLDS -> {
                renderSubBar(listOf("Worlds", "Regions", "Saved", "Config"), worldSubTab) {
                    worldSubTab = it
                    renderActiveTab(force = true)
                }
                val view: View = when (worldSubTab) {
                    0 -> worldsScreen.rootView
                    1 -> regionsScreen.rootView
                    2 -> presetsScreen.rootView
                    else -> worldSettingsScreen.rootView
                }
                updateWorldViews(force = force)
                detachAndAdd(view)
            }
            Tab.PROFILE -> {
                renderSubBar(listOf("Account", "SkillDex", "BossDex"), profileSubTab) {
                    profileSubTab = it
                    renderActiveTab(force = true)
                }
                val view: View = when (profileSubTab) {
                    0 -> buildUnifiedAccountView()
                    1 -> skillProfileScreen.root.also { skillProfileScreen.render(skPal) }
                    else -> bossProfileScreen.root.also { bossProfileScreen.render(palette, force = force) }
                }
                detachAndAdd(view)
            }
        }
    }

    private fun updateWorldViews(force: Boolean) {
        when (worldSubTab) {
            0 -> worldsScreen.update(forceRebuildTheme = force)
            1 -> regionsScreen.update(force = force)
            2 -> presetsScreen.update(force = force)
            else -> worldSettingsScreen.update(force = force)
        }
    }

    private fun detachAndAdd(v: View) {
        (v.parent as? ViewGroup)?.removeView(v)
        contentHost.addView(
            v,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun openBossDetail(bossId: String) {
        showingBossDetail = true
        subBarHost.visibility = View.GONE
        contentHost.removeAllViews()
        detachAndAdd(bossDetailScreen.root)
        bossDetailScreen.show(bossId, palette)
        rebuildNavBar()
    }

    private fun closeBossDetail() {
        switchTab(activeTab, force = false)
    }

    private fun openLoadoutForBoss(bossId: String) {
        bossCtrl.selectBossForLoadout(bossId, 0)
        switchTab(Tab.LOADOUT, force = true)
    }

    private fun buildUnifiedAccountView(): View {
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = BdThemeUi.dp(this@MainActivity, 14f)
            setPadding(pad, BdThemeUi.dp(this@MainActivity, 10f), pad, BdThemeUi.dp(this@MainActivity, 28f))
        }
        scroll.addView(body)

        val bp = bossCtrl.profile
        val sp = skillCtrl.profile

        // Hero card
        val hero = BdThemeUi.card(this, palette, padDp = 14f)
        hero.addView(BdThemeUi.label(this, "OSRS Companion", 21f, palette.textPrimary, bold = true))
        val sub = if (bp.isImported) {
            "${bp.rsn} (${bp.mode.shortLabel}) · Total ${OsrsMath.formatInt(sp.totalLevel.toLong())} · CB ${bp.combatLevel} · ${bp.totalBossKc} Boss KC"
        } else {
            "Import your RSN once to unlock SkillDex paths, BossDex readiness & GearDex loadouts."
        }
        hero.addView(BdThemeUi.label(this, sub, 12f, palette.textSecondary, tabular = true))
        body.addView(hero)
        body.addView(vGap(12f))

        // Unified Hiscores Import
        val impCard = BdThemeUi.card(this, palette, padDp = 14f)
        impCard.addView(BdThemeUi.label(this, "UNIFIED HISCORES SYNC (24 SKILLS + BOSS KC)", 10.5f, palette.accent, bold = true))
        impCard.addView(vGap(8f))

        val rsnEt = EditText(this).apply {
            hint = "Enter RuneScape Name (RSN)…"
            setText(savedRsnInput.ifBlank { bp.rsn })
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textMuted)
            textSize = 14f
            isSingleLine = true
            background = BdThemeUi.roundedBg(
                palette.surfaceAlt,
                BdThemeUi.dp(this@MainActivity, 10f).toFloat(),
                palette.border,
                BdThemeUi.dp(this@MainActivity, 1f)
            )
            setPadding(BdThemeUi.dp(this@MainActivity, 12f), BdThemeUi.dp(this@MainActivity, 10f), BdThemeUi.dp(this@MainActivity, 12f), BdThemeUi.dp(this@MainActivity, 10f))
        }
        impCard.addView(rsnEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        impCard.addView(vGap(8f))

        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        BdGameMode.entries.forEachIndexed { idx, gm ->
            if (idx > 0) modeRow.addView(hGap(5f))
            val sel = gm == selectedImportMode
            val chip = BdThemeUi.chip(
                this, gm.shortLabel, selected = sel, palette = palette,
                sizeSp = 11f, padH = 6f, padV = 6f,
                onClick = {
                    selectedImportMode = gm
                    savedRsnInput = rsnEt.text?.toString() ?: ""
                    renderActiveTab(force = true)
                }
            )
            modeRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        impCard.addView(modeRow)
        impCard.addView(vGap(10f))

        val busy = bossCtrl.isBusyHiscores
        impCard.addView(
            BdThemeUi.pillButton(
                this,
                if (busy) "Syncing Hiscores…" else "Sync Skills + Boss KC",
                palette, primary = true
            ) {
                val rsn = rsnEt.text?.toString()?.trim().orEmpty()
                savedRsnInput = rsn
                if (rsn.isEmpty()) {
                    Toast.makeText(this, "Enter an RSN first", Toast.LENGTH_SHORT).show()
                } else {
                    bossCtrl.importHiscores(rsn, selectedImportMode)
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        body.addView(impCard)
        body.addView(vGap(12f))

        // Live Data Sync Card
        val syncCard = BdThemeUi.card(this, palette, padDp = 14f)
        syncCard.addView(BdThemeUi.label(this, "LIVE DATA", 10.5f, palette.accent, bold = true))
        syncCard.addView(vGap(6f))
        syncCard.addView(
            BdThemeUi.label(
                this,
                "SkillDex GE: ${skillCtrl.latestPrices.size} items · BossDex GE: ${bossCtrl.lastPriceCount} items · Worlds: ${worldRepo.worlds.size}",
                12f, palette.textSecondary, tabular = true
            )
        )
        syncCard.addView(vGap(9f))
        val sBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sBtnRow.addView(
            BdThemeUi.pillButton(this, "Refresh GE Prices", palette, primary = false) {
                skillCtrl.refreshLivePrices()
                bossCtrl.refreshLivePrices()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        sBtnRow.addView(hGap(8f))
        sBtnRow.addView(
            BdThemeUi.pillButton(this, "Refresh Worlds", palette, primary = false) {
                worldRepo.refreshWorlds(triggerAutoPing = true)
                Toast.makeText(this, "Refreshing Jagex worlds…", Toast.LENGTH_SHORT).show()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        syncCard.addView(sBtnRow)
        body.addView(syncCard)
        body.addView(vGap(12f))

        // Unified Appearance Card
        val themeCard = BdThemeUi.card(this, palette, padDp = 14f)
        themeCard.addView(BdThemeUi.label(this, "UNIFIED THEME & ACCENT", 10.5f, palette.accent, bold = true))
        themeCard.addView(vGap(8f))
        val tRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        BdTheme.entries.forEachIndexed { idx, tm ->
            if (idx > 0) tRow.addView(hGap(5f))
            tRow.addView(
                BdThemeUi.chip(this, tm.label, selected = bossCtrl.themeMode == tm, palette = palette, sizeSp = 11f, padH = 6f, padV = 6f) {
                    applyUnifiedTheme(tm, bossCtrl.accent)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        themeCard.addView(tRow)
        themeCard.addView(vGap(8f))
        val aRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        BdAccent.entries.forEachIndexed { idx, ac ->
            if (idx > 0) aRow.addView(hGap(5f))
            aRow.addView(
                BdThemeUi.chip(this, ac.label, selected = bossCtrl.accent == ac, palette = palette, sizeSp = 10.5f, padH = 4f, padV = 6f) {
                    applyUnifiedTheme(bossCtrl.themeMode, ac)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        themeCard.addView(aRow)
        body.addView(themeCard)
        body.addView(vGap(12f))

        // Module Shortcuts
        val moreCard = BdThemeUi.card(this, palette, padDp = 14f)
        moreCard.addView(BdThemeUi.label(this, "MODULE SETTINGS", 10.5f, palette.accent, bold = true))
        moreCard.addView(vGap(6f))
        moreCard.addView(BdThemeUi.label(this, "Use the sub-tabs above for SkillDex presets, ironman/time-value tuning, and BossDex prayers, quests, & owned gear.", 12f, palette.textSecondary))
        body.addView(moreCard)

        return scroll
    }

    private fun vGap(dp: Float): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, BdThemeUi.dp(this@MainActivity, dp))
    }

    private fun hGap(dp: Float): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(BdThemeUi.dp(this@MainActivity, dp), 1)
    }
}

# OSRS Companion (Android)

A fast, lightweight, zero-runtime-dependency native Kotlin Android companion app combining **SkillDex**, **BossDex**, and **OSRS Worlds** under one unified Hiscores profile, theme system, and 5-tab interface.

## Features

### 1. Skills (`SkillDex`)
- **24-Skill Grid (incl. Sailing)**: Optimal pathing (`Fastest`, `Cheapest`, `Best AFK`, `Time-Valued`), live GE profit/XP estimates, prayer altar multipliers, and boost solver.
- **Profit & Goals**: Live profitable skilling methods and quest/diary/boss level gap analyzer with one-tap navigation straight into each skill planner.

### 2. Bosses (`BossDex`)
- **Boss Catalog & Detail View**: Progression tiers (`Early → Master`), readiness scoring based on your stats and quests, mechanics, drops, and pet/drop collection tracking.
- **Progression Roadmap**: Ranked next-boss recommendations tailored to your account.

### 3. Loadout (`GearDex`)
- **Budget-Aware Loadout Generator**: Optimal gear per combat style (`Melee`, `Ranged`, `Magic`), slot overrides, owned item tracking, live DPS calculation, and ranked upgrade paths using live GE prices.

### 4. Worlds (`OSRS Worlds`)
- **Live Jagex SLR Browser**: Filter and sort official OSRS worlds by region, membership, activity, ping, and player count with concurrent TCP ping testing.
- **Regions, Saved Presets & Config**: Favorite worlds, add notes, save custom filter presets, and tune ping concurrency & auto-refresh intervals.

### 5. Unified Profile
- **Single RSN Hiscores Sync**: Imports all 24 skills (incl. Sailing) and boss KCs in one request and syncs immediately to both SkillDex and BossDex.
- **Unified Theme & Accent**: `System / Dark / AMOLED / Light` modes and 5 accent palettes applied across every module.
- **Module Settings**: Full access to SkillDex (Ironman, F2P, price mode, time value, presets, manual skill levels) and BossDex (prayers, quests, untradeables, dataset refresh).

## Architecture

Pure Kotlin + Android SDK (`minSdk 26`, `targetSdk 35`, `android.useAndroidX=false`, zero runtime third-party dependencies):

```text
app/src/main/
├── assets/
│   ├── skill_data.json           # SkillDex training methods & goals
│   └── boss_data.json            # BossDex catalog, gear & stats
├── java/com/smolkat/osrscompanion/
│   ├── skilldex/                 # SkillDex core, data & UI
│   ├── bossdex/                  # BossDex core, data & UI
│   ├── worlds/                   # OSRS Worlds SLR parser, ping & UI
│   └── MainActivity.kt           # Unified 5-tab shell & Profile sync
└── res/                          # Lightweight vector drawables & adaptive icon
```

## Build & Download APK

Built automatically via GitHub Actions (`.github/workflows/build.yml`):

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
gh run download <RUN_ID> -R smolkat/osrs-companion-android -n OSRSCompanion-release-apk
```

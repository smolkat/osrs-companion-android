package com.smolkat.osrscompanion.worlds.core

object WorldFilter {

    val SKILL_TOTAL_TIERS: List<Int> = listOf(500, 750, 1250, 1500, 1750, 2000, 2200, 2350)

    fun builtInPresets(): List<FilterPreset> = listOf(
        FilterPreset(
            id = "builtin_best_p2p",
            name = "Low Ping Members",
            description = "Standard Members worlds under 150 ms, sorted by ping",
            filter = WorldFilterState(
                membership = MembershipFilter.MEMBERS,
                category = WorldCategoryFilter.STANDARD,
                pingFilter = PingFilter.UNDER_150,
                sortColumn = SortColumn.PING,
                sortDirection = SortDirection.ASC
            ),
            builtIn = true
        ),
        FilterPreset(
            id = "builtin_quiet_p2p",
            name = "Quiet Bossing",
            description = "Standard Members worlds under 300 players",
            filter = WorldFilterState(
                membership = MembershipFilter.MEMBERS,
                category = WorldCategoryFilter.STANDARD,
                population = PopulationFilter.LOW,
                sortColumn = SortColumn.PLAYERS,
                sortDirection = SortDirection.ASC
            ),
            builtIn = true
        ),
        FilterPreset(
            id = "builtin_f2p_active",
            name = "Free-to-Play Active",
            description = "Online F2P worlds sorted by player count",
            filter = WorldFilterState(
                membership = MembershipFilter.FREE,
                population = PopulationFilter.ONLINE_ONLY,
                sortColumn = SortColumn.PLAYERS,
                sortDirection = SortDirection.DESC
            ),
            builtIn = true
        ),
        FilterPreset(
            id = "builtin_skill_total",
            name = "Skill Total Worlds",
            description = "All total-level worlds sorted by ping",
            filter = WorldFilterState(
                category = WorldCategoryFilter.SKILL_TOTAL,
                sortColumn = SortColumn.PING,
                sortDirection = SortDirection.ASC
            ),
            builtIn = true
        ),
        FilterPreset(
            id = "builtin_activities",
            name = "Minigames & Activities",
            description = "Named activity worlds sorted A–Z",
            filter = WorldFilterState(
                namedOnly = true,
                category = WorldCategoryFilter.ALL,
                sortColumn = SortColumn.ACTIVITY,
                sortDirection = SortDirection.ASC
            ),
            builtIn = true
        ),
        FilterPreset(
            id = "builtin_pvp",
            name = "PvP & High Risk",
            description = "All PvP worlds sorted by players",
            filter = WorldFilterState(
                category = WorldCategoryFilter.PVP,
                sortColumn = SortColumn.PLAYERS,
                sortDirection = SortDirection.DESC
            ),
            builtIn = true
        )
    )

    fun matches(
        row: WorldRow,
        state: WorldFilterState,
        userTotalLevel: Int
    ): Boolean {
        val w = row.world

        if (state.favoritesOnly && !row.isFavorite) return false

        when (state.membership) {
            MembershipFilter.ALL -> Unit
            MembershipFilter.MEMBERS -> if (!w.isMembers) return false
            MembershipFilter.FREE -> if (w.isMembers) return false
        }

        if (!matchesCategory(w, state.category)) return false

        if (state.regions.isNotEmpty() && w.region !in state.regions) return false

        if (state.namedOnly && !w.hasNamedActivity) return false

        when (state.population) {
            PopulationFilter.ANY -> Unit
            PopulationFilter.LOW -> if (!w.isOnline || w.safePlayers >= 300) return false
            PopulationFilter.MEDIUM -> if (!w.isOnline || w.safePlayers !in 300..999) return false
            PopulationFilter.BUSY -> if (!w.isOnline || w.safePlayers < 1000) return false
            PopulationFilter.NOT_FULL -> if (!w.isOnline || w.safePlayers >= 1950) return false
            PopulationFilter.ONLINE_ONLY -> if (!w.isOnline || w.safePlayers <= 0) return false
        }

        when (state.pingFilter) {
            PingFilter.ANY -> Unit
            PingFilter.PINGED_ONLY -> if (row.ping.lastMs == null) return false
            else -> {
                val max = state.pingFilter.maxMs ?: Int.MAX_VALUE
                val ms = row.ping.lastMs ?: return false
                if (ms >= max) return false
            }
        }

        val maxSkill = state.maxSkillTotal
        if (maxSkill != null) {
            val req = w.requiredSkillTotal
            if (req == null || req > maxSkill) return false
        }

        if (state.hideIneligibleSkillTotal && userTotalLevel > 0) {
            val req = w.requiredSkillTotal
            if (req != null && req > userTotalLevel) return false
        }

        val rawQuery = state.query.trim().lowercase()
        if (rawQuery.isNotEmpty()) {
            val tokens = rawQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val noteLower = row.note.lowercase()
            for (token in tokens) {
                val hitWorld = w.searchableText.contains(token)
                val hitNote = noteLower.isNotEmpty() && noteLower.contains(token)
                if (!hitWorld && !hitNote) return false
            }
        }

        return true
    }

    fun matchesCategory(w: WorldEntry, category: WorldCategoryFilter): Boolean = when (category) {
        WorldCategoryFilter.ALL -> true
        WorldCategoryFilter.STANDARD -> w.isStandard
        WorldCategoryFilter.SKILL_TOTAL -> w.isSkillTotal
        WorldCategoryFilter.PVP -> w.isPvp
        WorldCategoryFilter.HIGH_RISK -> w.isHighRisk
        WorldCategoryFilter.HARDCORE -> w.isHardcore
        WorldCategoryFilter.MINIGAME ->
            w.hasNamedActivity && !w.isSkillTotal && !w.isPvp && !w.isHighRisk && !w.isSpeedrunning && !w.isFreshStart
        WorldCategoryFilter.BOUNTY -> w.isBounty
        WorldCategoryFilter.LMS -> w.isLms
        WorldCategoryFilter.DEADMAN -> w.isDeadman
        WorldCategoryFilter.SPEEDRUN -> w.isSpeedrunning
        WorldCategoryFilter.FRESH -> w.isFreshStart
    }

    fun apply(
        rows: List<WorldRow>,
        state: WorldFilterState,
        userTotalLevel: Int,
        pinFavorites: Boolean
    ): List<WorldRow> {
        val filtered = ArrayList<WorldRow>(rows.size)
        for (row in rows) {
            if (matches(row, state, userTotalLevel)) {
                filtered.add(row)
            }
        }
        return WorldSorter.sort(filtered, state.sortColumn, state.sortDirection, pinFavorites)
    }

    fun summarizeRegions(rows: List<WorldRow>): List<RegionSummary> {
        val grouped = rows.groupBy { it.world.region }
        val orderedRegions = ArrayList<WorldRegion>()
        for (r in WorldRegion.KNOWN_REGIONS) {
            if (grouped.containsKey(r)) orderedRegions.add(r)
        }
        for (r in grouped.keys) {
            if (r !in orderedRegions) orderedRegions.add(r)
        }

        return orderedRegions.map { region ->
            val list = grouped[region].orEmpty()
            val membersCount = list.count { it.world.isMembers }
            val freeCount = list.size - membersCount
            val totalPlayers = list.sumOf { it.world.safePlayers }
            val avgPlayers = if (list.isEmpty()) 0 else totalPlayers / list.size
            val pinged = list.mapNotNull { r -> r.ping.lastMs?.let { r.world.id to it } }
            val bestPair = pinged.minByOrNull { it.second }
            val avgPing = if (pinged.isEmpty()) null else pinged.sumOf { it.second } / pinged.size
            val quietest = list
                .filter { it.world.isMembers && it.world.isStandard && it.world.isOnline }
                .minByOrNull { it.world.safePlayers }

            RegionSummary(
                region = region,
                worldCount = list.size,
                membersCount = membersCount,
                freeCount = freeCount,
                totalPlayers = totalPlayers,
                avgPlayers = avgPlayers,
                pingedCount = pinged.size,
                bestPingMs = bestPair?.second,
                avgPingMs = avgPing,
                bestWorldId = bestPair?.first,
                quietestMembersWorldId = quietest?.world?.id,
                quietestMembersPlayers = quietest?.world?.safePlayers
            )
        }.sortedWith(
            compareBy<RegionSummary>(
                { it.bestPingMs == null },
                { it.bestPingMs ?: Int.MAX_VALUE },
                { -it.worldCount },
                { it.region.code }
            )
        )
    }

    fun pickBestWorld(
        rows: List<WorldRow>,
        members: Boolean,
        userTotalLevel: Int
    ): WorldRow? {
        return rows
            .filter { row ->
                val w = row.world
                w.isMembers == members &&
                    w.isStandard &&
                    w.isOnline &&
                    w.safePlayers < 1900 &&
                    (w.requiredSkillTotal == null || (userTotalLevel > 0 && w.requiredSkillTotal <= userTotalLevel))
            }
            .sortedWith(
                compareBy<WorldRow>(
                    { it.ping.lastMs == null },
                    { it.ping.lastMs ?: Int.MAX_VALUE },
                    { it.world.safePlayers },
                    { it.world.id }
                )
            )
            .firstOrNull()
    }
}

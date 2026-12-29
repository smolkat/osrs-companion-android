package com.smolkat.osrscompanion.worlds.core

object WorldSorter {

    fun sort(
        rows: List<WorldRow>,
        column: SortColumn,
        direction: SortDirection,
        pinFavorites: Boolean
    ): List<WorldRow> {
        if (rows.size <= 1) return rows
        val copy = ArrayList(rows)
        val comparator = Comparator<WorldRow> { a, b ->
            if (pinFavorites && a.isFavorite != b.isFavorite) {
                return@Comparator if (a.isFavorite) -1 else 1
            }

            val primary = when (column) {
                SortColumn.WORLD -> {
                    val c = a.world.id.compareTo(b.world.id)
                    if (direction == SortDirection.ASC) c else -c
                }

                SortColumn.ACTIVITY -> {
                    val aNamed = a.world.hasNamedActivity
                    val bNamed = b.world.hasNamedActivity
                    if (aNamed != bNamed) {
                        // Named worlds always group before generic "-" worlds regardless of ASC/DESC
                        if (aNamed) -1 else 1
                    } else {
                        val c = a.world.displayName.lowercase().compareTo(b.world.displayName.lowercase())
                        if (direction == SortDirection.ASC) c else -c
                    }
                }

                SortColumn.REGION -> {
                    val c = a.world.region.code.compareTo(b.world.region.code)
                    if (direction == SortDirection.ASC) c else -c
                }

                SortColumn.PLAYERS -> {
                    val aOnline = a.world.isOnline
                    val bOnline = b.world.isOnline
                    if (aOnline != bOnline) {
                        if (aOnline) -1 else 1
                    } else {
                        val c = a.world.safePlayers.compareTo(b.world.safePlayers)
                        if (direction == SortDirection.ASC) c else -c
                    }
                }

                SortColumn.PING -> {
                    val aMs = a.ping.lastMs
                    val bMs = b.ping.lastMs
                    when {
                        aMs == null && bMs == null -> {
                            // Keep currently pinging worlds ahead of timed-out / unknown
                            val aRank = pingNullRank(a.ping.status)
                            val bRank = pingNullRank(b.ping.status)
                            aRank.compareTo(bRank)
                        }
                        aMs == null -> 1
                        bMs == null -> -1
                        else -> {
                            val c = aMs.compareTo(bMs)
                            if (direction == SortDirection.ASC) c else -c
                        }
                    }
                }
            }

            if (primary != 0) primary else a.world.id.compareTo(b.world.id)
        }

        copy.sortWith(comparator)
        return copy
    }

    private fun pingNullRank(status: PingStatus): Int = when (status) {
        PingStatus.OK -> 0
        PingStatus.PINGING -> 1
        PingStatus.UNKNOWN -> 2
        PingStatus.TIMEOUT -> 3
    }
}

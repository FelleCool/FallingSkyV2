package sw.surasnipers.fallingsky.client.systems

import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.world.scores.DisplaySlot
import net.minecraft.world.scores.PlayerTeam

/**
 * Where the player is in SkyBlock, read from what Hypixel shows on screen.
 *
 * - **Area**: the sidebar (scoreboard) line with `⏣` (or `ф` in the Rift), e.g. `⏣ Village`.
 * - **Island**: the tab list line `Area: Hub` (or `Dungeon: Catacombs`).
 *
 * Both are `null` when not shown (not on SkyBlock, or still loading).
 */
object SkyblockLocation {

    private val AREA_SYMBOLS = listOf('⏣', 'ф')
    private val ISLAND_PREFIXES = listOf("Area:", "Dungeon:")

    /** The area from the sidebar, e.g. "Village". */
    fun area(): String? {
        val level = Minecraft.getInstance().level ?: return null
        val scoreboard = level.scoreboard
        val objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) ?: return null
        for (entry in scoreboard.listPlayerScores(objective)) {
            // Hypixel puts the line's text in the team prefix / suffix around the entry name.
            val team = scoreboard.getPlayersTeam(entry.owner())
            val line = clean(PlayerTeam.formatNameForTeam(team, entry.ownerName()).string)
            val symbol = line.indexOfFirst { it in AREA_SYMBOLS }
            if (symbol >= 0) return line.substring(symbol + 1).trim().ifEmpty { null }
        }
        return null
    }

    /** The island from the tab list, e.g. "Hub" or "The Park". */
    fun island(): String? {
        val connection = Minecraft.getInstance().connection ?: return null
        for (info in connection.listedOnlinePlayers) {
            val line = clean(info.tabListDisplayName?.string ?: continue)
            val prefix = ISLAND_PREFIXES.firstOrNull { line.startsWith(it) } ?: continue
            return line.removePrefix(prefix).trim().ifEmpty { null }
        }
        return null
    }

    /**
     * Removes color codes and the emoji Hypixel adds to keep scoreboard lines unique,
     * so "§7⏣ §bVillage🎂" becomes "⏣ Village".
     */
    private fun clean(text: String): String =
        (ChatFormatting.stripFormatting(text) ?: text).filterNot { it.isSurrogate() }.trim()
}

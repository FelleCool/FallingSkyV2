package sw.surasnipers.fallingsky.client.systems

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.resources.Identifier
import sw.surasnipers.fallingsky.client.config.CollectionGroup
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig
import sw.surasnipers.fallingsky.client.gui.CollectionHudPositionScreen
import sw.surasnipers.fallingsky.client.utils.ChatUtils
import java.util.Locale

/**
 * Tracks the items Hypixel puts into your sacks, and how many of each you get per hour.
 *
 * Every ~30 seconds while items go into sacks, Hypixel sends a chat message like
 * `[Sacks] +45 items. (Last 30s.)`. Hovering over "+45 items" shows the list:
 * ```
 * Added items:
 *   +12 Enchanted Bone (Combat Sack)
 *   +33 Rotten Flesh (Combat Sack)
 * ```
 * This reads that hover text, the same way SkyHanni's SackApi does.
 *
 * The per-hour rate is items / time spent collecting. Time is only counted between sack messages
 * (and not across long breaks), so AFK time doesn't drag the numbers down. The data is saved, so the
 * average gets more accurate the longer you play.
 */
object CollectionTrackerSystem {

    private val HUD_ID = Identifier.fromNamespaceAndPath("fallingsky", "collection_tracker")

    /** One line of the hover text, e.g. "  +12 Enchanted Bone (Combat Sack)". Same pattern as SkyHanni. */
    private val CHANGE_PATTERN = Regex(""" *(?<delta>[+-][\d,]+) (?<item>.+) \((?<sacks>.+)\)""")

    /** "[Sacks] +1,234 items" -> 1,234. Counts every item, even those cut off as "and N other items". */
    private val TOTAL_PATTERN = Regex("""^\[Sacks] \+(?<count>[\d,]+) items?""")

    /** "(Last 30s.)" -> how much time the message covers. */
    private val WINDOW_PATTERN = Regex("""\(Last (?<seconds>\d+)s\.\)""")

    private const val SACKS_PREFIX = "[Sacks]"
    private const val ADDED_PREFIX = "Added"
    private const val DEFAULT_WINDOW_MILLIS = 30_000L

    /**
     * How long the timer keeps ticking after the last message. Hypixel sends a message every 5-30 seconds
     * while items come in, so a longer silence means you stopped collecting, and that gap isn't counted.
     */
    private const val LIVE_MILLIS = 30_000L

    /** Below this much data the per-hour numbers are too unreliable to show. */
    private const val MIN_RATE_MILLIS = 60_000L

    private const val MILLIS_PER_HOUR = 3_600_000.0
    /** Without a group, the HUD shows this many of the most collected items. */
    private const val HUD_MAX_ITEMS = 10
    private const val HUD_PADDING = 3
    private const val HUD_BACKGROUND = 0x80000000.toInt()
    private const val GOLD = 0xFFFFAA00.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val GRAY = 0xFFAAAAAA.toInt()
    private const val COIN_COLOR = 0xFFFFFF55.toInt()

    /** Key in [lastMessageAt] for the "All items" data. Can't clash with a group, since group names are never empty. */
    private const val ALL_ITEMS_KEY = ""

    /** When the last sack message with items for each group (or for all items) came, this session. */
    private val lastMessageAt = HashMap<String, Long>()

    /** Where the player was at the last check, to only switch groups when it changes. */
    private var lastLocation: Pair<String?, String?>? = null
    private var ticksUntilLocationCheck = 0

    /** How often to look at the sidebar / tab list for the area. 20 ticks = 1 second. */
    private const val LOCATION_CHECK_TICKS = 20

    /**
     * Switches the HUD to the group set for the area or island you are in, when you get there.
     * A group set to the area wins over one set to the whole island. Only happens when the location
     * changes, so picking another group by hand sticks until you move somewhere else.
     */
    fun tick() {
        SkyblockPrices.tick()
        if (--ticksUntilLocationCheck > 0) return
        ticksUntilLocationCheck = LOCATION_CHECK_TICKS
        val area = SkyblockLocation.area()
        val island = SkyblockLocation.island()
        val location = area to island
        if (location == lastLocation) return
        lastLocation = location

        val groups = CollectionTrackerConfig.groups
        val match = groups.entries.firstOrNull { area != null && it.value.location.equals(area, ignoreCase = true) }
            ?: groups.entries.firstOrNull { island != null && it.value.location.equals(island, ignoreCase = true) }
            ?: return
        if (CollectionTrackerConfig.activeGroup == match.key) return
        CollectionTrackerConfig.activeGroup = match.key
        CollectionTrackerConfig.save()
        ChatUtils.send("Collection tracker: showing group '${match.key}' (${match.value.location})")
    }

    fun register() {
        CollectionTrackerConfig.load()
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (!overlay && !ChatUtils.isSending) onMessage(message)
        }
        HudElementRegistry.addLast(HUD_ID) { graphics, _ -> renderHud(graphics) }
    }

    private fun onMessage(message: Component) {
        val text = ChatFormatting.stripFormatting(message.string) ?: return
        if (!text.startsWith(SACKS_PREFIX)) return
        val total = TOTAL_PATTERN.find(text)?.groups?.get("count")?.value?.toNumber() ?: return

        // The item list is in the hover text of one part of the message.
        val added = message.toFlatList().firstNotNullOfOrNull { part ->
            val hover = part.style.hoverEvent as? HoverEvent.ShowText ?: return@firstNotNullOfOrNull null
            ChatFormatting.stripFormatting(hover.value().string)?.takeIf { it.startsWith(ADDED_PREFIX) }
        }.orEmpty()

        val gained = CHANGE_PATTERN.findAll(added).mapNotNull { match ->
            val count = match.groups["delta"]!!.value.toNumber()
            (match.groups["item"]!!.value.trim() to count).takeIf { count > 0 }
        }.toList()

        val window = WINDOW_PATTERN.find(text)?.groups?.get("seconds")?.value?.toLongOrNull()?.times(1000)
            ?: DEFAULT_WINDOW_MILLIS
        recordGains(gained, total, window)
    }

    /**
     * Adds items gained (from a sack message, or that came into the inventory) to the totals and groups.
     * [total] is the number of items for "All items"; [window] is how long the gains took to come in.
     */
    fun recordGains(gained: List<Pair<String, Long>>, total: Long, window: Long) {
        if (gained.isEmpty() && total == 0L) return
        val now = System.currentTimeMillis()
        for ((item, count) in gained) CollectionTrackerConfig.items.merge(item, count, Long::plus)
        CollectionTrackerConfig.totalItems += total
        CollectionTrackerConfig.trackedMillis += collectingTime(ALL_ITEMS_KEY, now, window)

        // A group is left alone unless one of its items came in: its counts, time and per-hour don't change.
        // Inside a group, an item only gets time when it came in itself.
        for ((name, group) in CollectionTrackerConfig.groups) {
            val ours = gained.filter { it.first in group.items }
            if (ours.isEmpty()) continue
            group.trackedMillis += collectingTime(name, now, window)
            for ((item, count) in ours) {
                group.counts.merge(item, count, Long::plus)
                group.addItemTime(item, collectingTime(itemKey(name, item), now, window))
            }
        }
        CollectionTrackerConfig.save()
    }

    /** Key in [lastMessageAt] for one item of a group. */
    private fun itemKey(group: String, item: String) = "$group\u0000${item.lowercase()}"

    /**
     * How much collecting time a message adds for [key] (a group name, an [itemKey] or [ALL_ITEMS_KEY]).
     * If the last message for it came at most [LIVE_MILLIS] ago, you were collecting it the whole time
     * in between. Otherwise there was a gap where none of it came in, which isn't counted: only the time
     * this message says it covers, e.g. "(Last 8s.)".
     */
    private fun collectingTime(key: String, now: Long, window: Long): Long {
        val last = lastMessageAt.put(key, now)
        return if (last != null && now - last <= LIVE_MILLIS) now - last else minOf(window, LIVE_MILLIS)
    }

    /**
     * Time since [key]'s last message that isn't saved yet, so the timer keeps ticking between messages.
     * If nothing comes in for [LIVE_MILLIS], the timer is paused and that time is dropped again, since
     * nothing was collected during it.
     */
    private fun pendingMillis(key: String): Long {
        val last = lastMessageAt[key] ?: return 0
        val since = System.currentTimeMillis() - last
        return if (since in 0..LIVE_MILLIS) since else 0
    }

    /** True if no items for [key] came in for a while (or none yet this session): the timer isn't running. */
    private fun isPaused(key: String): Boolean {
        val last = lastMessageAt[key] ?: return true
        return System.currentTimeMillis() - last > LIVE_MILLIS
    }

    /** "All items" collecting time, ticking live. */
    fun allItemsMillis(): Long = CollectionTrackerConfig.trackedMillis + pendingMillis(ALL_ITEMS_KEY)

    /** A group's collecting time, ticking live. */
    fun groupMillis(name: String, group: CollectionGroup): Long = group.trackedMillis + pendingMillis(name)

    /** How long an item of a group was actually coming in, ticking live. */
    fun groupItemMillis(name: String, group: CollectionGroup, item: String): Long =
        group.itemMillisOf(item) + pendingMillis(itemKey(name, item))

    /** The group's [items] per hour of collecting the group. `null` if there isn't enough data yet. */
    fun groupPerHour(name: String, group: CollectionGroup, items: Collection<String> = group.items): Long? =
        perHour(items.sumOf { group.countOf(it) }, groupMillis(name, group))

    /** Coins [counts] (item name to count) are worth at the chosen price. Items without a price count as 0. */
    fun coinValue(counts: Iterable<Pair<String, Long>>): Long {
        val mode = CollectionTrackerConfig.priceMode
        return counts.sumOf { (item, count) -> count * (SkyblockPrices.priceOf(item, mode) ?: 0.0) }.toLong()
    }

    /** The coin estimate line, e.g. "Coins: 1.2M (350.5k/h, insta-sell)". */
    fun coinText(value: Long, millis: Long): String {
        val mode = CollectionTrackerConfig.priceMode.shortLabel
        if (!SkyblockPrices.isLoaded) return "Coins: loading prices..."
        val rate = perHour(value, millis)?.let { "${formatCoins(it)}/h" } ?: "--/h"
        return "Coins: ${formatCoins(value)} ($rate, $mode)"
    }

    /** Coins of a group's [items], and its coin estimate line. */
    fun groupCoinText(name: String, group: CollectionGroup, items: Collection<String> = group.items): String =
        coinText(coinValue(items.map { it to group.countOf(it) }), groupMillis(name, group))

    /** Coin estimate line for all items. */
    fun allItemsCoinText(): String =
        coinText(coinValue(CollectionTrackerConfig.items.entries.map { it.key to it.value }), allItemsMillis())

    /** e.g. "950", "12.3k", "1.25M", "2.10B". */
    fun formatCoins(coins: Long): String = when {
        coins >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", coins / 1e9)
        coins >= 1_000_000 -> String.format(Locale.US, "%.2fM", coins / 1e6)
        coins >= 1_000 -> String.format(Locale.US, "%.1fk", coins / 1e3)
        else -> coins.toString()
    }

    private fun String.toNumber(): Long = replace(",", "").replace("+", "").toLong()

    /** Items sorted with the most collected first. */
    fun sortedItems(): List<Pair<String, Long>> =
        CollectionTrackerConfig.items.entries.sortedByDescending { it.value }.map { it.key to it.value }

    /**
     * How many of [count] you get per hour over [millis] of collecting time (all items' time by default,
     * or a group's own time), or `null` if there isn't enough data yet.
     */
    fun perHour(count: Long, millis: Long): Long? {
        if (millis < MIN_RATE_MILLIS) return null
        return (count / (millis / MILLIS_PER_HOUR)).toLong()
    }

    fun formatNumber(number: Long): String = String.format(Locale.US, "%,d", number)

    fun formatPerHour(perHour: Long?): String = perHour?.let { "${formatNumber(it)}/h" } ?: "--/h"

    fun formatRate(count: Long, millis: Long): String = formatPerHour(perHour(count, millis))

    /** e.g. "1h 23m 05s", "4m 10s" or "45s". */
    fun formatDuration(millis: Long): String {
        val seconds = millis / 1000
        val hours = seconds / 3600
        val minutes = seconds % 3600 / 60
        val secs = seconds % 60
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, secs)
            minutes > 0 -> "${minutes}m ${secs}s"
            else -> "${secs}s"
        }
    }

    /** The timer for the HUD title, e.g. "1h 02m 03s" or "1h 02m 03s, paused". */
    private fun timerText(millis: Long, key: String): String =
        formatDuration(millis) + if (isPaused(key)) ", paused" else ""

    private fun renderHud(graphics: GuiGraphicsExtractor) {
        if (!CollectionTrackerConfig.hudEnabled) return
        // The move screen draws its own preview; drawing the HUD too would show it twice.
        if (Minecraft.getInstance().gui.screen() is CollectionHudPositionScreen) return
        drawHud(graphics, hudLines())
    }

    /** A line of HUD text and its color. */
    data class HudLine(val text: String, val color: Int)

    /**
     * What the HUD shows: the active group's items, or the top items if no group is active.
     * Hidden items are left out. Empty if there is nothing to show yet.
     */
    fun hudLines(): List<HudLine> {
        val name = CollectionTrackerConfig.activeGroup
        val group = CollectionTrackerConfig.activeGroup()
        val hidden = CollectionTrackerConfig.hiddenItems
        val lines = ArrayList<HudLine>()

        if (name != null && group != null) {
            // The group's own counts and time. Each item's per-hour uses only the time that item was coming in.
            val shown = group.items.filter { it !in hidden }.sortedByDescending { group.countOf(it) }
            lines += HudLine("Collection Tracker: $name (${timerText(groupMillis(name, group), name)})", GOLD)
            val groupTotal = shown.sumOf { group.countOf(it) }
            val totalRate = formatPerHour(groupPerHour(name, group, shown))
            lines += HudLine("Group total: ${formatNumber(groupTotal)} ($totalRate)", WHITE)
            lines += HudLine(groupCoinText(name, group, shown), COIN_COLOR)
            if (shown.isEmpty()) lines += HudLine("No items in this group (/sk collection)", GRAY)
            shown.mapTo(lines) { itemLine(it, group.countOf(it), groupItemMillis(name, group, it)) }
        } else {
            val total = CollectionTrackerConfig.totalItems
            if (total == 0L) return emptyList()
            val millis = allItemsMillis()
            lines += HudLine("Collection Tracker (${timerText(millis, ALL_ITEMS_KEY)})", GOLD)
            lines += HudLine("All items: ${formatNumber(total)} (${formatRate(total, millis)})", WHITE)
            lines += HudLine(allItemsCoinText(), COIN_COLOR)
            sortedItems().filter { it.first !in hidden }.take(HUD_MAX_ITEMS)
                .mapTo(lines) { (item, count) -> itemLine(item, count, millis) }
        }
        return lines
    }

    private fun itemLine(item: String, count: Long, millis: Long) =
        HudLine("$item: ${formatNumber(count)} (${formatRate(count, millis)})", GRAY)

    /** Width and height of the HUD in GUI pixels, background included. */
    fun hudSize(lines: List<HudLine>): Pair<Float, Float> {
        val font = Minecraft.getInstance().font
        val scale = CollectionTrackerConfig.hudScale
        val width = (lines.maxOfOrNull { font.width(it.text) } ?: 0) + 2 * HUD_PADDING
        val height = lines.size * font.lineHeight + 2 * HUD_PADDING
        return width * scale to height * scale
    }

    /** Draws [lines] at the saved HUD position and size. */
    fun drawHud(graphics: GuiGraphicsExtractor, lines: List<HudLine>) {
        if (lines.isEmpty()) return
        val font = Minecraft.getInstance().font
        val scale = CollectionTrackerConfig.hudScale
        val width = lines.maxOf { font.width(it.text) }
        val pose = graphics.pose()
        pose.pushMatrix()
        pose.translate(graphics.guiWidth() * CollectionTrackerConfig.hudX, graphics.guiHeight() * CollectionTrackerConfig.hudY)
        pose.scale(scale, scale)
        graphics.fill(0, 0, width + 2 * HUD_PADDING, lines.size * font.lineHeight + 2 * HUD_PADDING, HUD_BACKGROUND)
        lines.forEachIndexed { i, line ->
            graphics.text(font, line.text, HUD_PADDING, HUD_PADDING + i * font.lineHeight, line.color)
        }
        pose.popMatrix()
    }
}

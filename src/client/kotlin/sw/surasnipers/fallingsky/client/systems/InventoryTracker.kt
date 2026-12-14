package sw.surasnipers.fallingsky.client.systems

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.item.ItemStack
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig

/**
 * Tracks items that come into your inventory (not only into sacks) for the collection tracker.
 *
 * Every tick it counts the items in the inventory by name and compares with the last count. Items that
 * went up are gained. To not count things you didn't actually get:
 * - **Dropped items:** dropping an item (Q, or throwing it out of a menu) remembers it for a few minutes.
 *   If the same item comes back (you pick it up again), it isn't counted.
 * - **Taken from sacks:** "Moved 64 X from your Sacks to your inventory" is remembered the same way.
 * - **Menus:** while a chest, sack, bazaar or inventory menu is open nothing is counted, so taking items
 *   out of a chest, buying, trading or moving items around doesn't count.
 * - **Joining / switching servers:** the inventory loads in after a world change; it waits for that.
 *
 * Gains wait a second before being counted, so a drop or sack message that comes a bit late still cancels them.
 */
object InventoryTracker {

    private val MOVED_FROM_SACKS = Regex("""Moved (?<count>[\d,]+) (?<item>.+?) from your Sacks to your inventory""")

    /** Ticks to wait after a world change before counting, while the server sends the inventory. */
    private const val WORLD_SETTLE_TICKS = 60

    /** Ticks to wait after closing a menu before counting again. */
    private const val MENU_SETTLE_TICKS = 10

    /** How long a dropped item cancels the same item coming back. */
    private const val IGNORE_MILLIS = 3 * 60_000L

    /** How long a gain waits before it's counted, so a late drop / sack message can still cancel it. */
    private const val PENDING_MILLIS = 1_000L

    /** The time each counted gain covers, for the collection tracker's timer. */
    private const val GAIN_WINDOW_MILLIS = 1_000L

    private class Ignored(var count: Long, var expiresAt: Long)
    private class Pending(val item: String, var count: Long, val at: Long)

    /** Item counts at the last check, or `null` if it has to be counted again first. */
    private var snapshot: Map<String, Long>? = null
    private var settleTicks = 0
    private var lastLevel: ClientLevel? = null

    /** Items that shouldn't be counted when they come in, by lowercase name. */
    private val ignored = HashMap<String, Ignored>()
    private val pending = ArrayList<Pending>()

    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (overlay) return@register
            val text = ChatFormatting.stripFormatting(message.string) ?: return@register
            val match = MOVED_FROM_SACKS.find(text) ?: return@register
            val count = match.groups["count"]!!.value.replace(",", "").toLongOrNull() ?: return@register
            ignore(match.groups["item"]!!.value.trim(), count)
        }
    }

    /** Called by the mixins when the player drops or throws out [stack] ([count] of it). */
    @JvmStatic
    fun onDrop(stack: ItemStack, count: Int) {
        if (stack.isEmpty || count <= 0) return
        ignore(nameOf(stack) ?: return, count.toLong())
    }

    /** Don't count [count] of [item] if it comes into the inventory soon, e.g. because it was already counted from chat. */
    fun ignore(item: String, count: Long) {
        val entry = ignored.getOrPut(item.lowercase()) { Ignored(0, 0) }
        entry.count += count
        entry.expiresAt = System.currentTimeMillis() + IGNORE_MILLIS
    }

    fun tick() {
        val mc = Minecraft.getInstance()
        val player = mc.player
        if (!CollectionTrackerConfig.trackInventory || player == null || mc.level == null) {
            reset()
            return
        }
        if (mc.level !== lastLevel) {
            lastLevel = mc.level
            snapshot = null
            settleTicks = WORLD_SETTLE_TICKS
        }
        if (mc.gui.screen() is AbstractContainerScreen<*>) {
            snapshot = null
            settleTicks = maxOf(settleTicks, MENU_SETTLE_TICKS)
        } else if (settleTicks > 0) {
            settleTicks--
        } else {
            val now = countItems()
            snapshot?.let { before ->
                val time = System.currentTimeMillis()
                for ((item, count) in now) {
                    val gained = count - (before[item] ?: 0)
                    if (gained > 0) pending += Pending(item, gained, time)
                }
            }
            snapshot = now
        }
        commitPending()
    }

    /** Counts gains that waited long enough, minus dropped / taken-from-sacks items. */
    private fun commitPending() {
        val now = System.currentTimeMillis()
        ignored.values.removeIf { it.expiresAt < now || it.count <= 0 }
        val ready = pending.filter { now - it.at >= PENDING_MILLIS }
        if (ready.isEmpty()) return
        pending.removeAll(ready.toSet())

        val gained = LinkedHashMap<String, Long>()
        for (gain in ready) {
            val skip = ignored[gain.item.lowercase()]
            if (skip != null) {
                val used = minOf(skip.count, gain.count)
                skip.count -= used
                gain.count -= used
            }
            if (gain.count > 0) gained.merge(gain.item, gain.count, Long::plus)
        }
        if (gained.isEmpty()) return
        CollectionTrackerSystem.recordGains(gained.toList(), gained.values.sum(), GAIN_WINDOW_MILLIS)
    }

    /** Item counts by name: every inventory slot (armor and offhand too), plus the item on the cursor. */
    private fun countItems(): Map<String, Long> {
        val player = Minecraft.getInstance().player ?: return emptyMap()
        val inventory = player.inventory
        val counts = HashMap<String, Long>()
        val stacks = (0 until inventory.containerSize).map(inventory::getItem) + player.containerMenu.carried
        for (stack in stacks) {
            if (stack.isEmpty) continue
            val name = nameOf(stack) ?: continue
            counts.merge(name, stack.count.toLong(), Long::plus)
        }
        return counts
    }

    private fun nameOf(stack: ItemStack): String? =
        ChatFormatting.stripFormatting(stack.hoverName.string)?.trim()?.ifEmpty { null }

    private fun reset() {
        snapshot = null
        lastLevel = null
        pending.clear()
    }
}

package sw.surasnipers.fallingsky.client.systems

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.ChatFormatting
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * Tracks attribute shards for the collection tracker. Shards go to the Hunting Box, not into sacks, so
 * they're read from the chat message you get for each one. Same messages as SkyHanni's AttributeShardsData.
 *
 * Shards are added as items named "<name> Shard", e.g. "Lapis Zombie Shard", so they work in groups and
 * the coin estimate like any other item. Fusing shards isn't counted, since it uses up other shards.
 */
object ShardTracker {

    /**
     * Chat messages for gaining shards. Each has a `name` group (the shard name without "Shard") and
     * maybe an `amount` group; no amount means one.
     */
    private val GAIN_PATTERNS = listOf(
        // Hunting: "You caught x2 Bal Shards!", "You caught a Birries Shard!"
        Regex("""You caught(?: [an]+)?(?: x(?<amount>\d+))? (?<name>.+?) Shards?!"""),
        // Fishing: "GOOD CATCH! You caught Water Snake Shard x3!"
        Regex("""CATCH! You caught (?:[an ]+ )?(?<name>.+?) Shard(?: x(?<amount>\d+))?!"""),
        Regex("""LOOT SHARE!? You received (?:an?|(?<amount>\d+)x?) (?<name>.+?) Shards? (?:for assisting .*|from .*)!"""),
        Regex("""CHARM! You charmed the .+ and received (?<amount>\d+) (?<name>.+?) Shards?!"""),
        Regex("""CAPTURE! You (?:caught an?|found) .+ and (?:gained|as a reward (?:he|she|they|it) gave you) (?:an?|(?<amount>\d+)x) (?<name>.+?) Shard!"""),
        Regex("""FLOOR DROP! You found (?<name>.+?) Shard on the ground!"""),
        Regex("""SHARD! Your contribution earned you the (?<name>.+?) Shard!"""),
    )

    /**
     * Shards come in one at a time, often far apart. Each one counts as up to this much collecting time
     * (less if the last shard came sooner), so the per-hour isn't based on a few seconds of data.
     */
    private const val SHARD_WINDOW_MILLIS = 30_000L

    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (!overlay && !ChatUtils.isSending && CollectionTrackerConfig.trackShards) {
                ChatFormatting.stripFormatting(message.string)?.let(::onMessage)
            }
        }
    }

    private fun onMessage(text: String) {
        val match = GAIN_PATTERNS.firstNotNullOfOrNull { it.find(text) } ?: return
        val name = match.groups["name"]?.value?.trim()?.ifEmpty { null } ?: return
        val amount = match.groups["amount"]?.value?.toLongOrNull() ?: 1L
        if (amount <= 0) return
        val item = "$name Shard"
        CollectionTrackerSystem.recordGains(listOf(item to amount), amount, SHARD_WINDOW_MILLIS)
        // If the shard also lands in the inventory, don't count it a second time.
        InventoryTracker.ignore(item, amount)
    }
}

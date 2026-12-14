package sw.surasnipers.fallingsky.client.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import sw.surasnipers.fallingsky.client.systems.PriceMode
import java.io.IOException
import java.nio.file.Files

/**
 * A saved group of items. It has its own counts and its own collecting time, so its per-hour numbers
 * only cover the time you spent getting this group's items, not time spent farming something else.
 */
class CollectionGroup {
    /** Item names in the group. Upper/lower case is ignored, so typed names match Hypixel's. */
    val items: MutableSet<String> = sortedSetOf(String.CASE_INSENSITIVE_ORDER)

    /** How many of each item came in since it was added to this group. */
    val counts: MutableMap<String, Long> = sortedMapOf(String.CASE_INSENSITIVE_ORDER)

    /** Time spent collecting this group's items (any of them), in milliseconds. */
    var trackedMillis: Long = 0

    /**
     * Collecting time per item: only the time that item was actually coming in. Time spent collecting
     * other items (in this group or not) doesn't count, so it doesn't drag the item's per-hour down.
     */
    val itemMillis: MutableMap<String, Long> = sortedMapOf(String.CASE_INSENSITIVE_ORDER)

    /**
     * Area or island this group is for, e.g. "Village" or "Hub". When you go there, the HUD switches to this
     * group. Matches the sidebar area (`⏣ Village`) or the tab list island (`Area: Hub`). `null` means none.
     */
    var location: String? = null

    fun countOf(item: String): Long = counts[item] ?: 0

    fun itemMillisOf(item: String): Long = itemMillis[item] ?: 0

    /** Adds collecting time to one item. Only called for items that actually came in. */
    fun addItemTime(item: String, millis: Long) {
        itemMillis.merge(item, millis, Long::plus)
    }

    /** Clears the counts and time, keeps the items. */
    fun reset() {
        counts.clear()
        itemMillis.clear()
        trackedMillis = 0
    }
}

/**
 * Items the collection tracker has seen go into sacks, how long it has been tracking, item groups,
 * hidden items and where the HUD is.
 *
 * Saved to `config/fallingsky/collection_tracker.json` so the per-hour numbers keep improving across game sessions.
 */
object CollectionTrackerConfig {
    private val LOGGER = LoggerFactory.getLogger("fallingsky")
    private val GSON = GsonBuilder().setPrettyPrinting().create()
    private val FILE = FabricLoader.getInstance().configDir.resolve("fallingsky").resolve("collection_tracker.json")

    /** Where the data was saved when this was called the sack tracker. Moved to [FILE] on first load. */
    private val OLD_FILE = FILE.resolveSibling("sack_tracker.json")

    const val DEFAULT_HUD_X = 0.01f
    const val DEFAULT_HUD_Y = 0.3f
    const val DEFAULT_HUD_SCALE = 1f
    private const val MIN_HUD_SCALE = 0.5f
    private const val MAX_HUD_SCALE = 4f

    /** How many of each item went into sacks, by item name (e.g. "Enchanted Bone"). */
    val items: MutableMap<String, Long> = HashMap()

    /**
     * All items added, from the "+1,234 items" part of the message. Can be higher than the sum of [items],
     * because Hypixel only lists the first few items and writes "and N other items" for the rest.
     */
    var totalItems: Long = 0

    /** Time spent collecting items, in milliseconds. Used to work out the per-hour numbers. */
    var trackedMillis: Long = 0

    /** Whether the on-screen list (HUD) is shown. */
    var hudEnabled: Boolean = true

    /** Items never shown on the HUD. */
    val hiddenItems: MutableSet<String> = sortedSetOf(String.CASE_INSENSITIVE_ORDER)

    /** Saved item groups, by lowercase group name. */
    val groups: MutableMap<String, CollectionGroup> = sortedMapOf()

    /** Whether items that come into the inventory (not only into sacks) are tracked too. */
    var trackInventory: Boolean = true

    /** Whether attribute shards (from hunting, fishing, ...) are tracked. */
    var trackShards: Boolean = true

    /** Which price the coin estimate uses. */
    var priceMode: PriceMode = PriceMode.INSTA_SELL

    /** The group shown on the HUD. `null` means show all items. */
    var activeGroup: String? = null

    /** Top-left corner of the HUD, as a fraction of the screen width / height. */
    var hudX: Float = DEFAULT_HUD_X
        set(value) {
            field = value.coerceIn(0f, 1f)
        }
    var hudY: Float = DEFAULT_HUD_Y
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** Size of the HUD text; 1 is normal size. */
    var hudScale: Float = DEFAULT_HUD_SCALE
        set(value) {
            field = value.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
        }

    /** How many of [item] were collected. Ignores upper/lower case, so typed names match. */
    fun countOf(item: String): Long =
        items[item] ?: items.entries.firstOrNull { it.key.equals(item, ignoreCase = true) }?.value ?: 0

    /** The active group, or `null` if no group is active. */
    fun activeGroup(): CollectionGroup? = activeGroup?.let { groups[it] }

    /** Creates an empty group. Returns false if it already exists. Saves. */
    fun createGroup(name: String): Boolean {
        val key = name.lowercase()
        if (key in groups) return false
        groups[key] = CollectionGroup()
        save()
        return true
    }

    /** Deletes a group (and turns it off if it was active). Saves. */
    fun deleteGroup(name: String) {
        val key = name.lowercase()
        groups.remove(key)
        if (activeGroup == key) activeGroup = null
        save()
    }

    /**
     * Adds [item] to a group, or removes it (and its count) if it is already there.
     * Returns true if it is now in the group. Saves.
     */
    fun toggleInGroup(group: String, item: String): Boolean {
        val collectionGroup = groups[group.lowercase()] ?: return false
        val added = collectionGroup.items.add(item)
        if (added) {
            // Starts from zero, so its per-hour only covers time from now on.
            collectionGroup.itemMillis[item] = 0
        } else {
            collectionGroup.items.remove(item)
            collectionGroup.counts.remove(item)
            collectionGroup.itemMillis.remove(item)
        }
        save()
        return added
    }

    /** Hides [item] on the HUD, or shows it again. Saves. */
    fun toggleHidden(item: String) {
        if (!hiddenItems.add(item)) hiddenItems.remove(item)
        save()
    }

    /** Clears the "All items" counts and time. Groups (and their data), hidden items and the HUD position are kept. Saves. */
    fun reset() {
        items.clear()
        totalItems = 0
        trackedMillis = 0
        save()
    }

    fun load() {
        if (!Files.exists(FILE) && Files.exists(OLD_FILE)) {
            try {
                Files.move(OLD_FILE, FILE)
            } catch (e: IOException) {
                LOGGER.error("Could not move {} to {}", OLD_FILE, FILE, e)
            }
        }
        if (!Files.exists(FILE)) return
        try {
            val root = Files.newBufferedReader(FILE).use { JsonParser.parseReader(it) }.asJsonObject
            items.clear()
            root.getAsJsonObject("items")?.entrySet()?.forEach { (name, count) -> items[name] = count.asLong }
            totalItems = root.get("totalItems")?.asLong ?: items.values.sum()
            trackedMillis = root.get("trackedMillis")?.asLong ?: 0
            hudEnabled = root.get("hudEnabled")?.asBoolean ?: true
            trackInventory = root.get("trackInventory")?.asBoolean ?: true
            trackShards = root.get("trackShards")?.asBoolean ?: true
            hiddenItems.clear()
            root.getAsJsonArray("hiddenItems")?.forEach { hiddenItems += it.asString }
            groups.clear()
            root.getAsJsonObject("groups")?.entrySet()?.forEach { (name, json) ->
                groups[name.lowercase()] = parseGroup(json)
            }
            activeGroup = root.get("activeGroup")?.takeUnless { it.isJsonNull }?.asString?.takeIf { it in groups }
            hudX = root.get("hudX")?.asFloat ?: DEFAULT_HUD_X
            hudY = root.get("hudY")?.asFloat ?: DEFAULT_HUD_Y
            hudScale = root.get("hudScale")?.asFloat ?: DEFAULT_HUD_SCALE
            priceMode = root.get("priceMode")?.asString
                ?.let { name -> PriceMode.entries.firstOrNull { it.name == name } } ?: PriceMode.INSTA_SELL
        } catch (e: IOException) {
            LOGGER.error("Could not read {}", FILE, e)
        } catch (e: RuntimeException) {
            // JsonParseException, or IllegalStateException / ClassCastException from a file with the wrong shape.
            LOGGER.error("Could not parse {}", FILE, e)
        }
    }

    /** Groups are objects; a plain array of item names is from an older save, before groups had their own data. */
    private fun parseGroup(json: JsonElement): CollectionGroup {
        val group = CollectionGroup()
        if (json.isJsonArray) {
            json.asJsonArray.forEach { group.items += it.asString }
            return group
        }
        val obj = json.asJsonObject
        obj.getAsJsonArray("items")?.forEach { group.items += it.asString }
        obj.getAsJsonObject("counts")?.entrySet()?.forEach { (item, count) -> group.counts[item] = count.asLong }
        group.trackedMillis = obj.get("trackedMillis")?.asLong ?: 0
        obj.getAsJsonObject("itemMillis")?.entrySet()?.forEach { (item, millis) -> group.itemMillis[item] = millis.asLong }
        group.location = obj.get("location")?.takeUnless { it.isJsonNull }?.asString?.ifBlank { null }
        // Saves from before per-item time: the best guess is the group's time.
        for (item in group.items) group.itemMillis.putIfAbsent(item, group.trackedMillis)
        return group
    }

    private fun groupToJson(group: CollectionGroup): JsonObject {
        val obj = JsonObject()
        obj.add("items", GSON.toJsonTree(group.items))
        obj.add("counts", GSON.toJsonTree(group.counts))
        obj.addProperty("trackedMillis", group.trackedMillis)
        obj.add("itemMillis", GSON.toJsonTree(group.itemMillis))
        group.location?.let { obj.addProperty("location", it) }
        return obj
    }

    fun save() {
        val root = JsonObject()
        root.add("items", GSON.toJsonTree(items))
        root.addProperty("totalItems", totalItems)
        root.addProperty("trackedMillis", trackedMillis)
        root.addProperty("hudEnabled", hudEnabled)
        root.addProperty("trackInventory", trackInventory)
        root.addProperty("trackShards", trackShards)
        root.add("hiddenItems", GSON.toJsonTree(hiddenItems))
        root.add("groups", JsonObject().apply { groups.forEach { (name, group) -> add(name, groupToJson(group)) } })
        activeGroup?.let { root.addProperty("activeGroup", it) }
        root.addProperty("hudX", hudX)
        root.addProperty("hudY", hudY)
        root.addProperty("hudScale", hudScale)
        root.addProperty("priceMode", priceMode.name)
        try {
            Files.createDirectories(FILE.parent)
            Files.newBufferedWriter(FILE).use { GSON.toJson(root, it) }
        } catch (e: IOException) {
            LOGGER.error("Could not write {}", FILE, e)
        }
    }
}

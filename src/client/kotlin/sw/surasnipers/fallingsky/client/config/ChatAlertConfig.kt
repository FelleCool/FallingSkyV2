package sw.surasnipers.fallingsky.client.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files

/** One text to look for in chat, and what to show on screen when it is found. */
data class AlertEntry(
    val trigger: String,
    /** Text shown on screen; `null` means use [ChatAlertConfig.displayText]. */
    val display: String? = null,
) {
    fun displayText(): String = display ?: ChatAlertConfig.displayText
}

/**
 * Chat alert settings.
 *
 * Saved to `config/fallingsky/chat_alerts.json`: the lists, which list is active and the default display text.
 * The temp text is not saved; it is cleared when the game closes.
 */
object ChatAlertConfig {
    private const val DEFAULT_DISPLAY_TEXT = "&eText found!"
    const val DEFAULT_SOUND = "minecraft:block.anvil.place"

    private val LOGGER = LoggerFactory.getLogger("fallingsky")
    private val GSON = GsonBuilder().setPrettyPrinting().create()
    private val FILE = FabricLoader.getInstance().configDir.resolve("fallingsky").resolve("chat_alerts.json")

    /** A single text to look for, used without a list. `null` means none. */
    var tempTrigger: String? = null

    /** Default text shown on screen (set with `/sk textut`). Supports `&` color codes, e.g. `&cDanger!`. */
    var displayText: String = DEFAULT_DISPLAY_TEXT

    /** Id of the Minecraft sound played with the alert, e.g. `minecraft:block.anvil.place`. `null` means no sound. */
    var sound: String? = DEFAULT_SOUND

    /** Saved lists of texts to look for, by lowercase list name. */
    val lists: MutableMap<String, MutableList<AlertEntry>> = sortedMapOf()

    /** Name of the list being watched. `null` means no list is active. */
    var activeList: String? = null

    /** Volume of the alert sound, from 0 (silent) to 1 (full). */
    var soundVolume: Float = 1.0f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    const val DEFAULT_ALERT_X = 0.5f
    const val DEFAULT_ALERT_Y = 0.3f
    const val DEFAULT_ALERT_SCALE = 2.5f
    const val MIN_ALERT_SCALE = 0.5f
    const val MAX_ALERT_SCALE = 8f

    /** Center of the on-screen text, as a fraction of the screen width (0 = left edge, 1 = right edge). */
    var alertX: Float = DEFAULT_ALERT_X
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** Center of the on-screen text, as a fraction of the screen height (0 = top, 1 = bottom). */
    var alertY: Float = DEFAULT_ALERT_Y
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** Size of the on-screen text; 1 is normal chat size. */
    var alertScale: Float = DEFAULT_ALERT_SCALE
        set(value) {
            field = value.coerceIn(MIN_ALERT_SCALE, MAX_ALERT_SCALE)
        }

    /** Creates an empty list. Returns false if it already exists. Saves. */
    fun createList(name: String): Boolean {
        val key = name.lowercase()
        if (key in lists) return false
        lists[key] = mutableListOf()
        save()
        return true
    }

    /** Deletes a list (and turns it off if it was active). Returns false if it does not exist. Saves. */
    fun deleteList(name: String): Boolean {
        val key = name.lowercase()
        if (lists.remove(key) == null) return false
        if (activeList == key) activeList = null
        save()
        return true
    }

    /**
     * Adds [entry] to a list, or replaces the entry with the same trigger.
     * Returns true if an entry was replaced, false if it was added. The list must exist. Saves.
     */
    fun putEntry(list: String, entry: AlertEntry): Boolean {
        val entries = lists.getValue(list.lowercase())
        val index = entries.indexOfFirst { it.trigger.equals(entry.trigger, ignoreCase = true) }
        if (index >= 0) entries[index] = entry else entries += entry
        save()
        return index >= 0
    }

    /** Removes the entry with this trigger from a list. Returns false if it was not there. Saves. */
    fun removeEntry(list: String, trigger: String): Boolean {
        val removed = lists[list.lowercase()]?.removeIf { it.trigger.equals(trigger, ignoreCase = true) } == true
        if (removed) save()
        return removed
    }

    /** Every entry currently being looked for: the temp text first, then the active list. */
    fun activeEntries(): List<AlertEntry> =
        listOfNotNull(tempTrigger?.let { AlertEntry(it) }) + (activeList?.let { lists[it] }.orEmpty())

    fun load() {
        if (!Files.exists(FILE)) return
        try {
            val root = Files.newBufferedReader(FILE).use { JsonParser.parseReader(it) }.asJsonObject
            lists.clear()
            root.getAsJsonObject("lists")?.entrySet()?.forEach { (name, entries) ->
                lists[name.lowercase()] = entries.asJsonArray.map(::parseEntry).toMutableList()
            }
            activeList = root.stringOrNull("activeList")?.lowercase()?.takeIf { it in lists }
            displayText = root.stringOrNull("displayText") ?: DEFAULT_DISPLAY_TEXT
            // A missing key means an older save: use the default. An empty string means the sound was turned off.
            sound = if (root.has("sound")) root.stringOrNull("sound")?.ifEmpty { null } else DEFAULT_SOUND
            soundVolume = root.floatOrNull("soundVolume") ?: 1.0f
            alertX = root.floatOrNull("alertX") ?: DEFAULT_ALERT_X
            alertY = root.floatOrNull("alertY") ?: DEFAULT_ALERT_Y
            alertScale = root.floatOrNull("alertScale") ?: DEFAULT_ALERT_SCALE
        } catch (e: IOException) {
            LOGGER.error("Could not read {}", FILE, e)
        } catch (e: RuntimeException) {
            // JsonParseException, or IllegalStateException / ClassCastException from a file with the wrong shape.
            LOGGER.error("Could not parse {}", FILE, e)
        }
    }

    /** Entries are objects; plain strings are from older saves, before entries had their own display text. */
    private fun parseEntry(json: JsonElement): AlertEntry =
        if (json.isJsonPrimitive) {
            AlertEntry(json.asString)
        } else {
            val obj = json.asJsonObject
            AlertEntry(obj.stringOrNull("trigger") ?: throw JsonParseException("Entry without trigger"), obj.stringOrNull("display"))
        }

    private fun JsonObject.stringOrNull(key: String): String? = get(key)?.takeUnless { it.isJsonNull }?.asString

    private fun JsonObject.floatOrNull(key: String): Float? = get(key)?.takeUnless { it.isJsonNull }?.asFloat

    fun save() {
        val root = JsonObject()
        root.add("lists", GSON.toJsonTree(lists))
        activeList?.let { root.addProperty("activeList", it) }
        root.addProperty("displayText", displayText)
        root.addProperty("sound", sound.orEmpty())
        root.addProperty("soundVolume", soundVolume)
        root.addProperty("alertX", alertX)
        root.addProperty("alertY", alertY)
        root.addProperty("alertScale", alertScale)
        try {
            Files.createDirectories(FILE.parent)
            Files.newBufferedWriter(FILE).use { GSON.toJson(root, it) }
        } catch (e: IOException) {
            LOGGER.error("Could not write {}", FILE, e)
        }
    }
}

package sw.surasnipers.fallingsky.client.systems

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.ChatFormatting
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Which price an item is worth, for the collection tracker's coin estimate. */
enum class PriceMode(val label: String, val shortLabel: String) {
    /** Sell right away to the highest buy order. */
    INSTA_SELL("Bazaar insta-sell", "insta-sell"),

    /** List a sell offer at the lowest current offer. More coins, but you have to wait for it to fill. */
    SELL_OFFER("Bazaar sell offer", "sell offer"),

    /** Sell to an NPC. */
    NPC("NPC sell price", "NPC"),
    ;

    fun next(): PriceMode = entries[(ordinal + 1) % entries.size]
}

/**
 * Item prices from Hypixel's public API (no API key needed):
 * - `resources/skyblock/items`: every item's name, id and NPC sell price. Loaded once.
 * - `skyblock/bazaar`: bazaar prices by item id. Loaded again every few minutes.
 *
 * Sack messages use item names ("Enchanted Bone"), so names are mapped to ids ("ENCHANTED_BONE").
 */
object SkyblockPrices {
    private val LOGGER = LoggerFactory.getLogger("fallingsky")
    private const val ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items"
    private const val BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
    private const val BAZAAR_REFRESH_MILLIS = 5 * 60_000L
    private const val RETRY_MILLIS = 60_000L

    private class BazaarPrice(val instaSell: Double, val sellOffer: Double)

    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    // Replaced whole when new data comes in, so the game thread never sees a half-filled map.
    @Volatile private var idsByName: Map<String, List<String>> = emptyMap()
    @Volatile private var npcPrices: Map<String, Double> = emptyMap()
    @Volatile private var bazaar: Map<String, BazaarPrice> = emptyMap()

    @Volatile private var itemsLoading = false
    @Volatile private var bazaarLoading = false
    @Volatile private var nextItemsLoad = 0L
    @Volatile private var nextBazaarLoad = 0L

    /** True once item names are known, so prices can be looked up. */
    val isLoaded: Boolean get() = idsByName.isNotEmpty()

    /** Starts a download when it's time. Cheap to call every tick. */
    fun tick() {
        val now = System.currentTimeMillis()
        if (!itemsLoading && idsByName.isEmpty() && now >= nextItemsLoad) loadItems()
        if (!bazaarLoading && now >= nextBazaarLoad) loadBazaar()
    }

    /**
     * Coins one [item] (by name, as in the sack message) is worth, or `null` if unknown.
     * Items that aren't on the bazaar use their NPC price in the bazaar modes too.
     */
    fun priceOf(item: String, mode: PriceMode): Double? {
        val ids = idsByName[item.lowercase()] ?: shardId(item)?.let(::listOf) ?: return null
        if (mode != PriceMode.NPC) {
            for (id in ids) {
                val price = bazaar[id] ?: continue
                return if (mode == PriceMode.INSTA_SELL) price.instaSell else price.sellOffer
            }
        }
        return ids.firstNotNullOfOrNull { npcPrices[it] }
    }

    /**
     * Attribute shards aren't in the item list, but are on the bazaar as `SHARD_<NAME>`:
     * "Lapis Zombie Shard" -> `SHARD_LAPIS_ZOMBIE`. They can't be sold to an NPC.
     */
    private fun shardId(item: String): String? {
        if (!item.endsWith(" Shard", ignoreCase = true)) return null
        val name = item.dropLast(" Shard".length).uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_')
        return "SHARD_$name".takeIf { name.isNotEmpty() }
    }

    private fun loadItems() {
        itemsLoading = true
        fetch(ITEMS_URL) { root ->
            val names = HashMap<String, MutableList<String>>()
            val npc = HashMap<String, Double>()
            root.getAsJsonArray("items")?.forEach { element ->
                val item = element.asJsonObject
                val id = item.get("id")?.asString ?: return@forEach
                val name = item.get("name")?.asString?.let(ChatFormatting::stripFormatting)?.trim() ?: return@forEach
                names.getOrPut(name.lowercase()) { ArrayList() } += id
                item.get("npc_sell_price")?.asDouble?.let { npc[id] = it }
            }
            npcPrices = npc
            idsByName = names
            LOGGER.info("Loaded {} SkyBlock items", names.size)
        }.whenComplete { _, error ->
            itemsLoading = false
            if (error != null || idsByName.isEmpty()) nextItemsLoad = System.currentTimeMillis() + RETRY_MILLIS
        }
    }

    private fun loadBazaar() {
        bazaarLoading = true
        fetch(BAZAAR_URL) { root ->
            val prices = HashMap<String, BazaarPrice>()
            root.getAsJsonObject("products")?.entrySet()?.forEach { (id, product) ->
                val quick = product.asJsonObject.getAsJsonObject("quick_status") ?: return@forEach
                // sellPrice: what an insta-sell gets (top buy order). buyPrice: the lowest sell offer.
                val instaSell = quick.get("sellPrice")?.asDouble ?: return@forEach
                val sellOffer = quick.get("buyPrice")?.asDouble ?: return@forEach
                prices[id] = BazaarPrice(instaSell, sellOffer)
            }
            bazaar = prices
        }.whenComplete { _, error ->
            bazaarLoading = false
            val wait = if (error != null || bazaar.isEmpty()) RETRY_MILLIS else BAZAAR_REFRESH_MILLIS
            nextBazaarLoad = System.currentTimeMillis() + wait
        }
    }

    /** Downloads [url] in the background and passes the JSON to [handle]. Errors are logged. */
    private fun fetch(url: String, handle: (JsonObject) -> Unit) =
        client.sendAsync(
            HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", "FallingSky-mod")
                .GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        ).thenAccept { response ->
            if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
            handle(JsonParser.parseString(response.body()).asJsonObject)
        }.exceptionally { error ->
            LOGGER.warn("Could not load {}: {}", url, error.message)
            throw error
        }
}

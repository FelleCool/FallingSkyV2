package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.minecraft.commands.SharedSuggestionProvider
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig
import sw.surasnipers.fallingsky.client.gui.CollectionHudPositionScreen
import sw.surasnipers.fallingsky.client.gui.CollectionTrackerScreen
import sw.surasnipers.fallingsky.client.gui.ScreenOpener
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * `/sk collection`              - open the collection tracker screen (groups, hiding items, reset).
 * `/sk collection hud`          - show or hide the collection tracker HUD.
 * `/sk collection move`         - move and resize the HUD.
 * `/sk collection inventory`    - also count items that come into the inventory (on / off).
 * `/sk collection shards`       - track attribute shards (on / off).
 * `/sk collection price`      - switch the coin estimate between insta-sell, sell offer and NPC price.
 * `/sk collection group <name>` - show a saved group on the HUD.
 * `/sk collection group all`    - show all items on the HUD.
 */
object CollectionTrackerCommand {

    private const val ALL = "all"

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("collection")
                .executes {
                    ScreenOpener.open(CollectionTrackerScreen())
                    Command.SINGLE_SUCCESS
                }
                .then(ClientCommands.literal("hud").executes {
                    CollectionTrackerConfig.hudEnabled = !CollectionTrackerConfig.hudEnabled
                    CollectionTrackerConfig.save()
                    ChatUtils.send(if (CollectionTrackerConfig.hudEnabled) "Collection tracker HUD shown" else "Collection tracker HUD hidden")
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("price").executes {
                    CollectionTrackerConfig.priceMode = CollectionTrackerConfig.priceMode.next()
                    CollectionTrackerConfig.save()
                    ChatUtils.send("Collection tracker coin estimate uses: ${CollectionTrackerConfig.priceMode.label}")
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("inventory").executes {
                    CollectionTrackerConfig.trackInventory = !CollectionTrackerConfig.trackInventory
                    CollectionTrackerConfig.save()
                    ChatUtils.send(
                        if (CollectionTrackerConfig.trackInventory) "Collection tracker counts inventory items too" else "Collection tracker counts only sack items",
                    )
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("shards").executes {
                    CollectionTrackerConfig.trackShards = !CollectionTrackerConfig.trackShards
                    CollectionTrackerConfig.save()
                    ChatUtils.send(if (CollectionTrackerConfig.trackShards) "Collection tracker counts shards" else "Collection tracker ignores shards")
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("move").executes {
                    ScreenOpener.open(CollectionHudPositionScreen(null))
                    Command.SINGLE_SUCCESS
                })
                .then(
                    ClientCommands.literal("group").then(
                        ClientCommands.argument("name", StringArgumentType.greedyString())
                            .suggests { _, builder ->
                                SharedSuggestionProvider.suggest(CollectionTrackerConfig.groups.keys + ALL, builder)
                            }
                            .executes {
                                val name = StringArgumentType.getString(it, "name").trim().lowercase()
                                when {
                                    name == ALL -> {
                                        CollectionTrackerConfig.activeGroup = null
                                        ChatUtils.send("Collection tracker shows all items")
                                    }
                                    name in CollectionTrackerConfig.groups -> {
                                        CollectionTrackerConfig.activeGroup = name
                                        ChatUtils.send("Collection tracker shows group '$name'")
                                    }
                                    else -> ChatUtils.send("No group named '$name'. Create one in /sk collection")
                                }
                                CollectionTrackerConfig.save()
                                Command.SINGLE_SUCCESS
                            }
                    )
                )
        )
    }
}

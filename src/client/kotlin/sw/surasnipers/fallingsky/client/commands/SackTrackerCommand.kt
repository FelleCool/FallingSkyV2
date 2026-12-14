package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.minecraft.commands.SharedSuggestionProvider
import sw.surasnipers.fallingsky.client.config.SackTrackerConfig
import sw.surasnipers.fallingsky.client.gui.SackHudPositionScreen
import sw.surasnipers.fallingsky.client.gui.SackTrackerScreen
import sw.surasnipers.fallingsky.client.gui.ScreenOpener
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * `/sk sacks`              - open the sack tracker screen (groups, hiding items, reset).
 * `/sk sacks hud`          - show or hide the sack tracker HUD.
 * `/sk sacks move`         - move and resize the HUD.
 * `/sk sacks inventory`    - also count items that come into the inventory (on / off).
 * `/sk sacks price`      - switch the coin estimate between insta-sell, sell offer and NPC price.
 * `/sk sacks group <name>` - show a saved group on the HUD.
 * `/sk sacks group all`    - show all items on the HUD.
 */
object SackTrackerCommand {

    private const val ALL = "all"

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("sacks")
                .executes {
                    ScreenOpener.open(SackTrackerScreen())
                    Command.SINGLE_SUCCESS
                }
                .then(ClientCommands.literal("hud").executes {
                    SackTrackerConfig.hudEnabled = !SackTrackerConfig.hudEnabled
                    SackTrackerConfig.save()
                    ChatUtils.send(if (SackTrackerConfig.hudEnabled) "Sack tracker HUD shown" else "Sack tracker HUD hidden")
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("price").executes {
                    SackTrackerConfig.priceMode = SackTrackerConfig.priceMode.next()
                    SackTrackerConfig.save()
                    ChatUtils.send("Sack tracker coin estimate uses: ${SackTrackerConfig.priceMode.label}")
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("inventory").executes {
                    SackTrackerConfig.trackInventory = !SackTrackerConfig.trackInventory
                    SackTrackerConfig.save()
                    ChatUtils.send(
                        if (SackTrackerConfig.trackInventory) "Sack tracker counts inventory items too" else "Sack tracker counts only sack items",
                    )
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("move").executes {
                    ScreenOpener.open(SackHudPositionScreen(null))
                    Command.SINGLE_SUCCESS
                })
                .then(
                    ClientCommands.literal("group").then(
                        ClientCommands.argument("name", StringArgumentType.greedyString())
                            .suggests { _, builder ->
                                SharedSuggestionProvider.suggest(SackTrackerConfig.groups.keys + ALL, builder)
                            }
                            .executes {
                                val name = StringArgumentType.getString(it, "name").trim().lowercase()
                                when {
                                    name == ALL -> {
                                        SackTrackerConfig.activeGroup = null
                                        ChatUtils.send("Sack tracker shows all items")
                                    }
                                    name in SackTrackerConfig.groups -> {
                                        SackTrackerConfig.activeGroup = name
                                        ChatUtils.send("Sack tracker shows group '$name'")
                                    }
                                    else -> ChatUtils.send("No group named '$name'. Create one in /sk sacks")
                                }
                                SackTrackerConfig.save()
                                Command.SINGLE_SUCCESS
                            }
                    )
                )
        )
    }
}

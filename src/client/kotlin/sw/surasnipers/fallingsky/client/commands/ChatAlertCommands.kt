package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.gui.AlertPositionScreen
import sw.surasnipers.fallingsky.client.gui.ChatAlertScreen
import sw.surasnipers.fallingsky.client.gui.ScreenOpener
import sw.surasnipers.fallingsky.client.systems.ChatAlertSystem
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * `/sk text <input>`   - set the temp text: one text to look for without using a list.
 * `/sk textstop` (or `/sk text`) - clear the temp text, turn off the active list and hide the alert.
 * `/sk textut <input>` - set the text shown on screen (`&` color codes work).
 * `/sk textmenu`       - open the settings screen.
 * `/sk textpos`        - move and resize the on-screen text.
 *
 * Saved lists are handled by [ChatAlertListCommand].
 */
object ChatAlertCommands {

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("text")
                .then(
                    ClientCommands.argument("input", StringArgumentType.greedyString())
                        .executes {
                            val input = StringArgumentType.getString(it, "input")
                            ChatAlertConfig.tempTrigger = input
                            ChatUtils.send("Temp text set: $input")
                            Command.SINGLE_SUCCESS
                        }
                )
                .executes(::stop)
        )

        root.register(ClientCommands.literal("textstop").executes(::stop))

        root.register(ClientCommands.literal("textmenu").executes {
            ScreenOpener.open(ChatAlertScreen())
            Command.SINGLE_SUCCESS
        })

        root.register(ClientCommands.literal("textpos").executes {
            ScreenOpener.open(AlertPositionScreen(null))
            Command.SINGLE_SUCCESS
        })

        root.register(
            ClientCommands.literal("textut")
                .then(
                    ClientCommands.argument("input", StringArgumentType.greedyString())
                        .executes {
                            val input = StringArgumentType.getString(it, "input")
                            ChatAlertConfig.displayText = input
                            ChatAlertConfig.save()
                            ChatUtils.send("Alert text set to: $input")
                            Command.SINGLE_SUCCESS
                        }
                )
        )
    }

    private fun stop(context: CommandContext<FabricClientCommandSource>): Int {
        ChatAlertSystem.stop()
        ChatUtils.send("Chat alert off (temp text cleared, no list active)")
        return Command.SINGLE_SUCCESS
    }
}

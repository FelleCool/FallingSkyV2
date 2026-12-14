package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import sw.surasnipers.fallingsky.client.config.GlowColor
import sw.surasnipers.fallingsky.client.config.GlowConfig
import sw.surasnipers.fallingsky.client.utils.ChatUtils

object GlowColorCommand {

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("glowC")
                .then(
                    ClientCommands.argument("color", StringArgumentType.word())
                        .executes {
                            val input = StringArgumentType.getString(it, "color")
                            val color = GlowColor.fromId(input)

                            if (color == null) {
                                ChatUtils.send("Unknown color: $input (use ${GlowColor.ids.joinToString(", ")})")
                            } else {
                                GlowConfig.currentColor = color.argb
                                ChatUtils.send("Color set to ${color.id}")
                            }
                            Command.SINGLE_SUCCESS
                        }
                )
        )
    }
}

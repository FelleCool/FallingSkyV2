package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.BoolArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import sw.surasnipers.fallingsky.client.systems.GlowSystem

object GlowCommand {

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("glow")
                .then(
                    ClientCommands.argument("value", BoolArgumentType.bool())
                        .executes {
                            GlowSystem.setEnabled(BoolArgumentType.getBool(it, "value"))
                            Command.SINGLE_SUCCESS
                        }
                )
                .executes {
                    GlowSystem.toggle()
                    Command.SINGLE_SUCCESS
                }
        )
    }
}

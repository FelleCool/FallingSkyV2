package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource

/** Prefix of every mod command: `/sk glow`, `/sk collection`, ... */
const val ROOT_COMMAND = "sk"

/**
 * The `/sk` command that every mod command goes under.
 * Commands call [register] with their own literal, e.g. `literal("collection")`, which becomes `/sk collection`.
 */
class SkCommandRoot(private val root: LiteralArgumentBuilder<FabricClientCommandSource>) {
    fun register(command: LiteralArgumentBuilder<FabricClientCommandSource>) {
        root.then(command)
    }
}

object ModCommands {

    fun register() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            val literal = ClientCommands.literal(ROOT_COMMAND)
            val root = SkCommandRoot(literal)
            GlowCommand.register(root)
            GlowColorCommand.register(root)
            GlowEntityCommand.register(root)
            ChatAlertCommands.register(root)
            ChatAlertListCommand.register(root)
            ChatAlertSoundCommand.register(root)
            CollectionTrackerCommand.register(root)
            dispatcher.register(literal)
        }
    }
}

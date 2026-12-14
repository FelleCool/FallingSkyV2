package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.suggestion.SuggestionProvider
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.systems.ChatAlertSystem
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * `/sk textsound`          - show the current alert sound
 * `/sk textsound <sound>`  - set the alert sound to any Minecraft sound, e.g. `block.anvil.place`
 * `/sk textsound default`  - go back to the anvil place sound
 * `/sk textsound off`      - no sound
 * `/sk textsound test`     - play the current sound
 */
object ChatAlertSoundCommand {

    private const val SOUND = "sound"

    private val SOUND_SUGGESTIONS = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        SharedSuggestionProvider.suggestResource(BuiltInRegistries.SOUND_EVENT.keySet(), builder)
    }

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("textsound")
                .executes {
                    ChatUtils.send("Alert sound: ${ChatAlertConfig.sound ?: "off"}")
                    Command.SINGLE_SUCCESS
                }
                .then(ClientCommands.literal("off").executes {
                    setSound(null)
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("default").executes {
                    setSound(ChatAlertConfig.DEFAULT_SOUND)
                    Command.SINGLE_SUCCESS
                })
                .then(ClientCommands.literal("test").executes {
                    if (ChatAlertConfig.sound == null) ChatUtils.send("Alert sound is off")
                    ChatAlertSystem.playSound()
                    Command.SINGLE_SUCCESS
                })
                .then(
                    ClientCommands.argument(SOUND, StringArgumentType.greedyString())
                        .suggests(SOUND_SUGGESTIONS)
                        .executes {
                            val input = StringArgumentType.getString(it, SOUND).trim()
                            val id = Identifier.tryParse(input)
                            if (id == null || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) {
                                ChatUtils.send("Unknown sound: $input (press Tab to see the sounds)")
                            } else {
                                setSound(id.toString())
                            }
                            Command.SINGLE_SUCCESS
                        }
                )
        )
    }

    private fun setSound(sound: String?) {
        ChatAlertConfig.sound = sound
        ChatAlertConfig.save()
        ChatUtils.send("Alert sound: ${sound ?: "off"}")
        ChatAlertSystem.playSound()
    }
}

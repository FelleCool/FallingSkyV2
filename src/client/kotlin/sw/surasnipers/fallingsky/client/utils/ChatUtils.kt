package sw.surasnipers.fallingsky.client.utils

import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

object ChatUtils {
    /** True while the mod is printing its own message, so chat listeners can ignore it. */
    var isSending = false
        private set

    fun send(msg: String) {
        isSending = true
        try {
            Minecraft.getInstance().player?.sendSystemMessage(Component.literal(msg))
        } finally {
            isSending = false
        }
    }
}

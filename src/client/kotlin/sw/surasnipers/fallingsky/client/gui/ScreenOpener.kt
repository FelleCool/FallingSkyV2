package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

/**
 * Opens a screen on the next client tick.
 *
 * Commands run while the chat screen is open, and the chat screen closes right after,
 * which would close a screen opened directly from a command.
 */
object ScreenOpener {
    private var pending: Screen? = null

    fun open(screen: Screen) {
        pending = screen
    }

    fun tick(client: Minecraft) {
        val screen = pending ?: return
        pending = null
        client.gui.setScreen(screen)
    }
}

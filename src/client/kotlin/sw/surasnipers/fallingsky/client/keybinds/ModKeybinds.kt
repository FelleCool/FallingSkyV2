package sw.surasnipers.fallingsky.client.keybinds

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import org.lwjgl.glfw.GLFW
import sw.surasnipers.fallingsky.client.systems.GlowSystem

object ModKeybinds {

    private lateinit var toggleGlow: KeyMapping

    fun register() {
        toggleGlow = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "key.fallingsky.toggle_glow",
                GLFW.GLFW_KEY_G,
                KeyMapping.Category.MISC
            )
        )
    }

    /** Call once per client tick to handle queued key presses. */
    fun tick() {
        while (toggleGlow.consumeClick()) {
            GlowSystem.toggle()
        }
    }
}

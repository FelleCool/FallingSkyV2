package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import sw.surasnipers.fallingsky.client.config.SackTrackerConfig
import sw.surasnipers.fallingsky.client.systems.SackTrackerSystem
import kotlin.math.roundToInt

/**
 * Move and resize the sack tracker HUD.
 * Open it with `/sk sacks move` or the "Move HUD" button in `/sk sacks`.
 *
 * The HUD's position is its top-left corner.
 */
class SackHudPositionScreen(parent: Screen?) : PositionEditorScreen(Component.literal("Move Sack Tracker"), parent) {

    private companion object {
        /** Shown when there is no data yet, so there is still something to drag. */
        val PLACEHOLDER = listOf(
            SackTrackerSystem.HudLine("Sack Tracker", 0xFFFFAA00.toInt()),
            SackTrackerSystem.HudLine("No sack items yet", 0xFFAAAAAA.toInt()),
        )
    }

    override var posX by SackTrackerConfig::hudX
    override var posY by SackTrackerConfig::hudY
    override var scale by SackTrackerConfig::hudScale

    private val lines get() = SackTrackerSystem.hudLines().ifEmpty { PLACEHOLDER }

    override fun drawPreview(graphics: GuiGraphicsExtractor) = SackTrackerSystem.drawHud(graphics, lines)

    override fun bounds(): Bounds {
        val (hudWidth, hudHeight) = SackTrackerSystem.hudSize(lines)
        val left = width * posX
        val top = height * posY
        return Bounds(left.roundToInt(), top.roundToInt(), (left + hudWidth).roundToInt(), (top + hudHeight).roundToInt())
    }

    override fun resetPosition() {
        SackTrackerConfig.hudX = SackTrackerConfig.DEFAULT_HUD_X
        SackTrackerConfig.hudY = SackTrackerConfig.DEFAULT_HUD_Y
        SackTrackerConfig.hudScale = SackTrackerConfig.DEFAULT_HUD_SCALE
    }

    override fun save() = SackTrackerConfig.save()
}

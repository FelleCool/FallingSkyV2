package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig
import sw.surasnipers.fallingsky.client.systems.CollectionTrackerSystem
import kotlin.math.roundToInt

/**
 * Move and resize the collection tracker HUD.
 * Open it with `/sk collection move` or the "Move HUD" button in `/sk collection`.
 *
 * The HUD's position is its top-left corner.
 */
class CollectionHudPositionScreen(parent: Screen?) : PositionEditorScreen(Component.literal("Move Collection Tracker"), parent) {

    private companion object {
        /** Shown when there is no data yet, so there is still something to drag. */
        val PLACEHOLDER = listOf(
            CollectionTrackerSystem.HudLine("Collection Tracker", 0xFFFFAA00.toInt()),
            CollectionTrackerSystem.HudLine("No items yet", 0xFFAAAAAA.toInt()),
        )
    }

    override var posX by CollectionTrackerConfig::hudX
    override var posY by CollectionTrackerConfig::hudY
    override var scale by CollectionTrackerConfig::hudScale

    private val lines get() = CollectionTrackerSystem.hudLines().ifEmpty { PLACEHOLDER }

    override fun drawPreview(graphics: GuiGraphicsExtractor) = CollectionTrackerSystem.drawHud(graphics, lines)

    override fun bounds(): Bounds {
        val (hudWidth, hudHeight) = CollectionTrackerSystem.hudSize(lines)
        val left = width * posX
        val top = height * posY
        return Bounds(left.roundToInt(), top.roundToInt(), (left + hudWidth).roundToInt(), (top + hudHeight).roundToInt())
    }

    override fun resetPosition() {
        CollectionTrackerConfig.hudX = CollectionTrackerConfig.DEFAULT_HUD_X
        CollectionTrackerConfig.hudY = CollectionTrackerConfig.DEFAULT_HUD_Y
        CollectionTrackerConfig.hudScale = CollectionTrackerConfig.DEFAULT_HUD_SCALE
    }

    override fun save() = CollectionTrackerConfig.save()
}

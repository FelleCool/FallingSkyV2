package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.systems.ChatAlertSystem
import kotlin.math.roundToInt

/**
 * Move and resize the on-screen alert text.
 * Open it with `/sk textpos` or the "Move text" button in `/sk textmenu`.
 *
 * The alert's position is its center.
 */
class AlertPositionScreen(parent: Screen?) : PositionEditorScreen(Component.literal("Move Alert Text"), parent) {

    override var posX by ChatAlertConfig::alertX
    override var posY by ChatAlertConfig::alertY
    override var scale by ChatAlertConfig::alertScale

    /** Shows the `/sk textut` text so you can see how big a real alert will be. */
    private val previewText: Component
        get() = ChatAlertSystem.colored(ChatAlertConfig.displayText)

    override fun drawPreview(graphics: GuiGraphicsExtractor) = ChatAlertSystem.drawAlert(graphics, previewText)

    override fun bounds(): Bounds {
        val (textWidth, textHeight) = ChatAlertSystem.alertSize(previewText)
        val centerX = width * posX
        val centerY = height * posY
        return Bounds(
            (centerX - textWidth / 2).roundToInt(),
            (centerY - textHeight / 2).roundToInt(),
            (centerX + textWidth / 2).roundToInt(),
            (centerY + textHeight / 2).roundToInt(),
        )
    }

    override fun resetPosition() {
        ChatAlertConfig.alertX = ChatAlertConfig.DEFAULT_ALERT_X
        ChatAlertConfig.alertY = ChatAlertConfig.DEFAULT_ALERT_Y
        ChatAlertConfig.alertScale = ChatAlertConfig.DEFAULT_ALERT_SCALE
    }

    override fun save() = ChatAlertConfig.save()
}

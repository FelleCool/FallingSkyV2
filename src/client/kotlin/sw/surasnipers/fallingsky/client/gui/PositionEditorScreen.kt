package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

/**
 * Base for screens that move and resize something on the HUD: drag it with the mouse, scroll to change its size.
 *
 * The position is stored as a fraction of the screen size ([posX], [posY]), so it stays in the same
 * place when the window or GUI scale changes. Subclasses say what to draw and where its edges are.
 *
 * @param parent screen to go back to when closed, or `null` to return to the game.
 */
abstract class PositionEditorScreen(title: Component, private val parent: Screen?) : Screen(title) {

    protected companion object {
        const val SCALE_STEP = 0.25f
        const val BUTTON_WIDTH = 80
        const val BUTTON_HEIGHT = 20
        const val BOX_PADDING = 4
        const val BOX_COLOR = 0x60FFFFFF
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GRAY = 0xFFAAAAAA.toInt()
        const val LEFT_MOUSE_BUTTON = 0
    }

    /** Edges of the element in GUI pixels. */
    protected data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /** Position of the element, as a fraction of the screen width / height. */
    protected abstract var posX: Float
    protected abstract var posY: Float

    /** Size of the element; 1 is normal size. */
    protected abstract var scale: Float

    /** Where the element is on screen right now. */
    protected abstract fun bounds(): Bounds

    protected abstract fun drawPreview(graphics: GuiGraphicsExtractor)

    /** Puts position and size back to their defaults. */
    protected abstract fun resetPosition()

    protected abstract fun save()

    private var dragging = false

    // Where the mouse grabbed the element, so it doesn't jump to the cursor.
    private var grabOffsetX = 0.0
    private var grabOffsetY = 0.0

    override fun init() {
        val y = height - BUTTON_HEIGHT - 10
        addRenderableWidget(
            Button.builder(Component.literal("Reset")) { resetPosition() }
                .bounds(width / 2 - BUTTON_WIDTH - 5, y, BUTTON_WIDTH, BUTTON_HEIGHT).build()
        )
        addRenderableWidget(
            Button.builder(Component.literal("Done")) { onClose() }
                .bounds(width / 2 + 5, y, BUTTON_WIDTH, BUTTON_HEIGHT).build()
        )
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, delta)
        graphics.centeredText(font, "Drag to move it. Scroll to change its size.", width / 2, 10, WHITE)
        graphics.centeredText(font, "Size: ${(scale * 100).roundToInt()}%", width / 2, 22, GRAY)

        // Box around the element, so you can see what to grab.
        val (left, top, right, bottom) = bounds()
        graphics.fill(left - BOX_PADDING, top - BOX_PADDING, right + BOX_PADDING, bottom + BOX_PADDING, BOX_COLOR)
        drawPreview(graphics)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        val (left, top, right, bottom) = bounds()
        val inside = event.x() >= left - BOX_PADDING && event.x() <= right + BOX_PADDING &&
            event.y() >= top - BOX_PADDING && event.y() <= bottom + BOX_PADDING
        if (event.button() != LEFT_MOUSE_BUTTON || !inside) return false
        dragging = true
        grabOffsetX = event.x() - width * posX
        grabOffsetY = event.y() - height * posY
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (!dragging) return super.mouseDragged(event, dragX, dragY)
        posX = ((event.x() - grabOffsetX) / width).toFloat()
        posY = ((event.y() - grabOffsetY) / height).toFloat()
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging = false
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        scale += (scrollY * SCALE_STEP).toFloat()
        return true
    }

    /** Saves when the screen closes for any reason. */
    override fun removed() {
        save()
        super.removed()
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }
}

package sw.surasnipers.fallingsky.client.systems

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundSource
import sw.surasnipers.fallingsky.client.config.AlertEntry
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/** Watches chat for the active entries and shows the matching entry's display text on screen. */
object ChatAlertSystem {

    /** How long the alert stays on screen. 20 ticks = 1 second. */
    private const val DISPLAY_TICKS = 60

    private const val TEXT_COLOR = 0xFFFFFFFF.toInt()

    private const val SOUND_PITCH = 1.0f

    private val HUD_ID = Identifier.fromNamespaceAndPath("fallingsky", "chat_alert")

    private var ticksLeft = 0

    /** The entry whose text is on screen. */
    private var shown: AlertEntry? = null

    fun register() {
        ChatAlertConfig.load()
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            // Skip action-bar messages: Hypixel updates them constantly.
            if (!overlay) onMessage(message)
        }
        ClientReceiveMessageEvents.CHAT.register { message, _, _, _, _ -> onMessage(message) }
        HudElementRegistry.addLast(HUD_ID) { graphics, _ -> render(graphics) }
    }

    /** Clears the temp text, turns off the active list and hides the alert if it is on screen. */
    fun stop() {
        ChatAlertConfig.tempTrigger = null
        ChatAlertConfig.activeList = null
        ChatAlertConfig.save()
        ticksLeft = 0
    }

    fun tick() {
        if (ticksLeft > 0) ticksLeft--
    }

    private fun onMessage(message: Component) {
        // Our own feedback (e.g. "Trigger set: ...") would otherwise trigger the alert.
        if (ChatUtils.isSending) return
        val entries = ChatAlertConfig.activeEntries()
        if (entries.isEmpty()) return
        val text = ChatFormatting.stripFormatting(message.string) ?: return
        val match = entries.firstOrNull { text.contains(it.trigger, ignoreCase = true) } ?: return
        shown = match
        ticksLeft = DISPLAY_TICKS
        playSound()
    }

    /**
     * Plays [ChatAlertConfig.sound], if one is set.
     *
     * Uses the Master channel, so only the Master volume slider affects it. (UI sounds use the
     * separate "UI" slider, which is often turned down to silence menu clicks.)
     */
    fun playSound() {
        val id = ChatAlertConfig.sound?.let(Identifier::tryParse) ?: return
        if (!BuiltInRegistries.SOUND_EVENT.containsKey(id)) return
        val volume = ChatAlertConfig.soundVolume
        if (volume <= 0f) return
        val sound = SimpleSoundInstance(
            id, SoundSource.MASTER, volume, SOUND_PITCH, SoundInstance.createUnseededRandom(),
            false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true,
        )
        Minecraft.getInstance().soundManager.play(sound)
    }

    /** Turns `&` color codes into a text component, e.g. `&cDanger` -> red "Danger". */
    fun colored(text: String): Component = Component.literal(text.replace('&', '§'))

    private fun render(graphics: GuiGraphicsExtractor) {
        val entry = shown
        if (ticksLeft <= 0 || entry == null) return
        drawAlert(graphics, colored(entry.displayText()))
    }

    /** Draws [text] where the alert goes, at the configured position and size. */
    fun drawAlert(graphics: GuiGraphicsExtractor, text: Component) {
        val font = Minecraft.getInstance().font
        val scale = ChatAlertConfig.alertScale
        val pose = graphics.pose()
        pose.pushMatrix()
        pose.translate(graphics.guiWidth() * ChatAlertConfig.alertX, graphics.guiHeight() * ChatAlertConfig.alertY)
        pose.scale(scale, scale)
        graphics.centeredText(font, text, 0, -font.lineHeight / 2, TEXT_COLOR)
        pose.popMatrix()
    }

    /** Width and height (in GUI pixels) the alert [text] takes up on screen. */
    fun alertSize(text: Component): Pair<Float, Float> {
        val font = Minecraft.getInstance().font
        val scale = ChatAlertConfig.alertScale
        return font.width(text) * scale to font.lineHeight * scale
    }
}

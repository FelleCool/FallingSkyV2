package sw.surasnipers.fallingsky.client.systems

import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ArmorStand
import sw.surasnipers.fallingsky.client.config.GlowConfig
import sw.surasnipers.fallingsky.client.utils.ChatUtils

object GlowSystem {

    /** Block light level forced on glowing entities (Minecraft's maximum). */
    const val GLOW_LIGHT_LEVEL = 15

    /** The name-tag armor stand is spawned right after its mob, so its id is one higher. */
    private const val NAME_TAG_ID_OFFSET = 1

    /** Max distance (in blocks) between a mob and its name-tag armor stand. */
    private const val NAME_TAG_MAX_DISTANCE = 4.0
    private const val NAME_TAG_MAX_DISTANCE_SQR = NAME_TAG_MAX_DISTANCE * NAME_TAG_MAX_DISTANCE

    private var glowing: Set<Int> = emptySet()

    fun shouldGlow(entity: Entity): Boolean = entity.id in glowing || SoulSystem.isSoul(entity)

    fun outlineColor(entity: Entity): Int =
        if (SoulSystem.isSoul(entity)) GlowConfig.soulColor else GlowConfig.currentColor

    fun setEnabled(enabled: Boolean) {
        GlowConfig.glowEnabled = enabled
        ChatUtils.send("Glow: $enabled")
    }

    fun toggle() = setEnabled(!GlowConfig.glowEnabled)

    fun tick(client: Minecraft) {
        val level = client.level
        val player = client.player
        if (!GlowConfig.glowEnabled || level == null || player == null) {
            glowing = emptySet()
            SoulSystem.reset()
            return
        }

        val targets = level.entitiesForRendering()
            .filter { it !== player && it !is ArmorStand && matches(it) }
        glowing = targets
            .filter { player.hasLineOfSight(it) }
            .mapTo(HashSet()) { it.id }
        SoulSystem.tick(level, targets)
    }

    private fun matches(entity: Entity): Boolean {
        val nameTag = entity.level().getEntity(entity.id + NAME_TAG_ID_OFFSET) as? ArmorStand ?: return false
        if (nameTag.distanceToSqr(entity) > NAME_TAG_MAX_DISTANCE_SQR) return false
        return GlowConfig.targetRegex.containsMatchIn(nameTag.name.string)
    }
}

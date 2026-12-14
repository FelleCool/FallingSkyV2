package sw.surasnipers.fallingsky.client.systems

import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

/**
 * Finds the souls dropped by highlighted mobs.
 *
 * A soul has nothing that ties it to its mob: it is just an armor stand wearing a
 * player head. So we remember where every highlighted mob was last seen. When one
 * disappears, we treat that spot as a death, and a player-head armor stand that
 * appears close to it at about the same time is taken to be its soul.
 */
object SoulSystem {

    /** How far (in ticks) the soul's spawn may be from the mob's death. 20 ticks = 1 second. */
    private const val SPAWN_WINDOW_TICKS = 40L

    /** Max horizontal distance (in blocks) between the death spot and the soul. */
    private const val MAX_HORIZONTAL_DISTANCE = 3.0
    private const val MAX_HORIZONTAL_DISTANCE_SQR = MAX_HORIZONTAL_DISTANCE * MAX_HORIZONTAL_DISTANCE

    /** Max vertical distance (in blocks); mobs can die mid-air while the soul sits on the ground. */
    private const val MAX_VERTICAL_DISTANCE = 4.0

    private data class Death(val pos: Vec3, val tick: Long)

    private var currentTick = 0L

    /** Last known position of each highlighted mob, by entity id. */
    private val trackedMobs = HashMap<Int, Vec3>()

    /** Recent deaths that have not been matched to a soul yet. */
    private val deaths = ArrayList<Death>()

    /** Tick each player-head armor stand was first seen, by entity id. */
    private val headStandFirstSeen = HashMap<Int, Long>()

    /** Entity ids of armor stands identified as souls. */
    private val souls = HashSet<Int>()

    fun isSoul(entity: Entity): Boolean = entity.id in souls

    fun reset() {
        trackedMobs.clear()
        deaths.clear()
        headStandFirstSeen.clear()
        souls.clear()
    }

    /** @param targets the mobs currently highlighted (matching the name regex), regardless of line of sight. */
    fun tick(level: ClientLevel, targets: List<Entity>) {
        currentTick++
        recordDeaths(targets)
        scanHeadStands(level)
        matchSouls(level)
        deaths.removeAll { currentTick - it.tick > SPAWN_WINDOW_TICKS }
    }

    /** A tracked mob that is no longer among the targets has died (or left render distance). */
    private fun recordDeaths(targets: List<Entity>) {
        val currentIds = targets.mapTo(HashSet()) { it.id }
        trackedMobs.entries.removeIf { (id, lastPos) ->
            val gone = id !in currentIds
            if (gone) deaths += Death(lastPos, currentTick)
            gone
        }
        for (mob in targets) trackedMobs[mob.id] = mob.position()
    }

    private fun scanHeadStands(level: ClientLevel) {
        val present = HashSet<Int>()
        for (entity in level.entitiesForRendering()) {
            if (entity is ArmorStand && hasPlayerHead(entity)) {
                present += entity.id
                headStandFirstSeen.putIfAbsent(entity.id, currentTick)
            }
        }
        headStandFirstSeen.keys.retainAll(present)
        souls.retainAll(present)
    }

    private fun matchSouls(level: ClientLevel) {
        if (deaths.isEmpty()) return
        for ((id, firstSeen) in headStandFirstSeen) {
            if (id in souls) continue
            val stand = level.getEntity(id) ?: continue
            val death = deaths.firstOrNull { isSoulOf(stand, firstSeen, it) } ?: continue
            souls += id
            deaths -= death
            if (deaths.isEmpty()) return
        }
    }

    private fun isSoulOf(stand: Entity, firstSeen: Long, death: Death): Boolean {
        if (abs(firstSeen - death.tick) > SPAWN_WINDOW_TICKS) return false
        val pos = stand.position()
        val dx = pos.x - death.pos.x
        val dz = pos.z - death.pos.z
        return dx * dx + dz * dz <= MAX_HORIZONTAL_DISTANCE_SQR &&
            abs(pos.y - death.pos.y) <= MAX_VERTICAL_DISTANCE
    }

    private fun hasPlayerHead(stand: ArmorStand): Boolean =
        stand.getItemBySlot(EquipmentSlot.HEAD).`is`(Items.PLAYER_HEAD)
}

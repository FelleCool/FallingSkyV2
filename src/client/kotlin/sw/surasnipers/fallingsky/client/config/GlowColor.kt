package sw.surasnipers.fallingsky.client.config

/** Outline colors selectable with `/sk glowC`, stored as ARGB with full alpha. */
enum class GlowColor(val argb: Int) {
    GREEN(0xFF00FF00.toInt()),
    YELLOW(0xFFFFFF00.toInt()),
    RED(0xFFFF0000.toInt()),
    AQUA(0xFF00FFFF.toInt());

    val id: String get() = name.lowercase()

    companion object {
        fun fromId(id: String): GlowColor? = entries.firstOrNull { it.id == id.lowercase() }

        val ids: List<String> get() = entries.map { it.id }
    }
}

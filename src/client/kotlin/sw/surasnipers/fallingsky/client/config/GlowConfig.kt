package sw.surasnipers.fallingsky.client.config

object GlowConfig {
    private const val DEFAULT_TARGET = "Crypt Ghoul"

    var glowEnabled = false
    var currentColor: Int = GlowColor.GREEN.argb
    var soulColor: Int = GlowColor.AQUA.argb
    var targetRegex: Regex = Regex(DEFAULT_TARGET, RegexOption.IGNORE_CASE)
}

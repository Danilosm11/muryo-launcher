package dev.muryo.launcher.icons

/**
 * Percebe quando o icon pack em uso é desinstalado. A escolha continua guardada: o pack pode só estar faltando
 * por um tempo, como depois de restaurar um backup.
 */
class PackWatch {
    private var seen: String? = null

    /** `true` só na primeira vez em que um pack já visto some. */
    fun removed(pack: String, installed: Set<String>): Boolean {
        if (pack in installed) {
            seen = pack
            return false
        }
        return (seen == pack).also { seen = null }
    }
}

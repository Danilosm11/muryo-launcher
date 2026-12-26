package dev.muryo.launcher.settings

/** Tira [key] das pastas da gaveta, menos de [except]. Uma pasta que fica com um app só se desfaz. */
private fun DrawerSettings.without(key: AppKey, installed: Set<AppKey>, except: String? = null): DrawerSettings = copy(
    folders = folders.mapNotNull { folder ->
        val left = folder.apps.filter { it != key && installed.current(it) != key }
        if (folder.id == except || left.size == folder.apps.size) folder else folder.copy(apps = left).takeIf { left.size > 1 }
    },
)

/** Junta [key] a [onto]: uma pasta recebe o app; com outro app, os dois formam a pasta [newId]. */
fun DrawerSettings.join(key: AppKey, onto: AppKey, installed: Set<AppKey>, newId: String): DrawerSettings {
    if (key == onto || key.folderId != null) return this
    val id = onto.folderId ?: return without(key, installed).without(onto, installed).let { it.copy(folders = it.folders + Folder(newId, "", listOf(onto, key))) }
    val target = folders.firstOrNull { it.id == id } ?: return this
    if (target.apps.any { installed.current(it) == key }) return this
    return without(key, installed, except = id).let { rest ->
        rest.copy(folders = rest.folders.map { if (it.id == id) it.copy(apps = it.apps + key) else it })
    }
}

/** Uma pasta só com [key], para encher depois. */
fun DrawerSettings.startFolder(key: AppKey, installed: Set<AppKey>, newId: String): DrawerSettings =
    without(key, installed).let { it.copy(folders = it.folders + Folder(newId, "", listOf(key))) }

/**
 * A pasta [id] passa a ter [chosen]; se ela não existe, nasce com [name]. Só muda o que estava em [listed], a lista mostrada:
 * um app escondido que já era da pasta continua nela. Sem nenhum app, a pasta some.
 */
fun DrawerSettings.fillFolder(id: String, name: String, chosen: List<AppKey>, listed: Set<AppKey>, installed: Set<AppKey>): DrawerSettings {
    val old = folders.firstOrNull { it.id == id }
    val kept = old?.apps.orEmpty().filter { key -> installed.current(key).let { it in chosen || it !in listed } }
    val now = kept.mapTo(HashSet()) { installed.current(it) }
    val whole = Folder(id, old?.name ?: name.trim(), kept + chosen.filter { it !in now })
    val rest = chosen.fold(this) { all, key -> all.without(key, installed, except = id) }
    val spread = if (old != null) rest.folders.map { if (it.id == id) whole else it } else rest.folders + whole
    return rest.copy(folders = spread.filter { it.apps.isNotEmpty() })
}

fun DrawerSettings.takeOut(id: String, key: AppKey, installed: Set<AppKey> = emptySet()): DrawerSettings = copy(
    folders = folders.mapNotNull { folder ->
        if (folder.id != id) folder else folder.copy(apps = folder.apps.filterNot { installed.same(it, key) }).takeIf { it.apps.size > 1 }
    },
)

fun DrawerSettings.renameFolder(id: String, name: String): DrawerSettings =
    copy(folders = folders.map { if (it.id == id) it.copy(name = name.trim()) else it })

/** Os apps voltam para a lista. */
fun DrawerSettings.undoFolder(id: String): DrawerSettings = copy(folders = folders.filterNot { it.id == id })

/** Cada app numa pasta só, e nenhuma pasta vazia ou repetida. */
internal fun List<Folder>.checked(): List<Folder> {
    val seen = HashSet<AppKey>()
    return distinctBy { it.id }.map { folder -> folder.copy(apps = folder.apps.filter { it.folderId == null && seen.add(it) }) }.filter { it.apps.isNotEmpty() }
}

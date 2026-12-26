package dev.muryo.launcher.settings

import kotlinx.serialization.Serializable

/** [name] vazio não aparece na tela: a pasta fica sem nada escrito. */
@Serializable
data class Folder(val id: String, val name: String, val apps: List<AppKey>)

/** Nenhum pacote do Android pode ter dois pontos no nome. */
private const val FOLDER = "muryo:pasta"

/** Uma pasta ocupa um lugar como se fosse um app: mover e trocar funcionam igual. */
fun folderKey(id: String) = AppKey(FOLDER, id, 0)

val AppKey.folderId: String?
    get() = activity.takeIf { packageName == FOLDER }

fun HomeSettings.folder(id: String): Folder? = folders.firstOrNull { it.id == id }

private fun HomeSettings.withFolder(folder: Folder) = copy(folders = folders.filterNot { it.id == folder.id } + folder)

/** O app de [ref] vira uma pasta só com ele. */
fun HomeSettings.makeFolder(ref: SlotRef, id: String): HomeSettings {
    val key = visible(ref.slots).getOrNull(ref.index)?.takeIf { it.folderId == null } ?: return this
    return put(ref, folderKey(id)).withFolder(Folder(id, "", listOf(key)))
}

fun HomeSettings.renameFolder(id: String, name: String): HomeSettings =
    folder(id)?.let { withFolder(it.copy(name = name.trim())) } ?: this

/** Tira [key] da pasta. Com um app só, a pasta vira esse app; sem nenhum, some. */
fun HomeSettings.takeOut(id: String, key: AppKey, installed: Set<AppKey> = emptySet()): HomeSettings {
    val folder = folder(id) ?: return this
    val left = folder.apps.filterNot { installed.same(it, key) }
    if (left.size > 1) return withFolder(folder.copy(apps = left))
    fun List<AppKey?>.replaced() = map { if (it == folderKey(id)) left.firstOrNull() else it }
    return copy(
        dockApps = dockApps?.replaced(), rowApps = rowApps.replaced(), gridApps = gridApps.replaced(),
        folders = folders.filterNot { it.id == id },
    )
}

/** Tira [key] da pasta e o põe num lugar livre perto dela ou, sem lugar ali, na tela. */
fun HomeSettings.takeOutToHome(id: String, key: AppKey, installed: Set<AppKey>): HomeSettings {
    val near = Slots.entries.firstOrNull { folderKey(id) in visible(it) } ?: return this
    val out = takeOut(id, key, installed)
    for (slots in listOf(near, Slots.GRID)) {
        when (val place = out.placeFor(slots, installed.current(key) ?: key, installed)) {
            AddPlace.Already -> return out
            is AddPlace.At -> return out.put(SlotRef(slots, place.index), key)
            AddPlace.Full -> Unit
        }
    }
    return out
}

/**
 * Solta [saved] em [to], vindo de um lugar ([from]), de uma pasta ([folder]) ou da gaveta.
 * Sobre uma pasta, entra nela; sobre um app com [join], os dois formam a pasta [newId]; senão, vale [drop].
 */
fun HomeSettings.dropOn(
    saved: AppKey,
    from: SlotRef?,
    folder: String?,
    to: SlotRef,
    join: Boolean,
    installed: Set<AppKey>,
    newId: String,
): HomeSettings {
    // Uma pasta pode guardar o app com a activity de antes de uma atualização.
    val key = installed.current(saved) ?: saved
    val there = visible(to.slots).getOrNull(to.index)?.takeIf { present(it, installed) != null }
    if (from == to || (to.slots == Slots.GRID && to.index in covered) || (folder != null && there?.folderId == folder)) return this
    val lifted = if (folder != null) takeOut(folder, key, installed) else this
    if (key.folderId != null || there == null || installed.same(there, key) || (there.folderId == null && !join)) {
        val alone = there != null && !installed.same(there, key) && visible(to.slots).none { it != null && installed.current(it) == key }
        if (folder != null && alone && lifted.firstFree(to.slots, installed) == null) {
            // Sem lugar para quem estava ali, os dois trocam: ele vai para a pasta.
            val kept = folder(folder) ?: return this
            return put(to, key).withFolder(kept.copy(apps = kept.apps.map { if (installed.same(it, key)) there else it }.filterNotNull().distinct()))
        }
        return lifted.drop(key, from, to, installed)
    }
    val ready = if (there.folderId != null) lifted else lifted.makeFolder(to, newId)
    val target = ready.folder(there.folderId ?: newId) ?: return this
    val joined = ready.withFolder(target.copy(apps = (target.apps.map { if (installed.current(it) == key) key else it } + key).distinct()))
    // Vindo da gaveta, sai do lugar que já tinha na mesma área, como em [drop].
    val origin = from ?: ready.visible(to.slots).indexOfFirst { it != null && installed.current(it) == key }
        .takeIf { it >= 0 }?.let { SlotRef(to.slots, it) }
    return if (origin != null) joined.put(origin, null) else joined
}

/** Remove pastas vazias ou que não estão em nenhum lugar, pastas dentro de pastas e lugares cuja pasta não existe. */
internal fun HomeSettings.withoutLooseFolders(): HomeSettings {
    val whole = folders.map { folder -> folder.copy(apps = folder.apps.filter { it.folderId == null }) }.filter { it.apps.isNotEmpty() }
    val known = whole.mapTo(HashSet()) { it.id }
    fun List<AppKey?>.checked() = map { key -> key?.takeIf { it.folderId == null || it.folderId in known } }
    val used = (dockApps.orEmpty() + rowApps + gridApps).mapNotNullTo(HashSet()) { it?.folderId }
    return copy(
        dockApps = dockApps?.checked(), rowApps = rowApps.checked(), gridApps = gridApps.checked(),
        folders = whole.filter { it.id in used }.distinctBy { it.id },
    )
}

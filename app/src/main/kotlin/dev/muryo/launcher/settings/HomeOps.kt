package dev.muryo.launcher.settings

/** [GRID] são os lugares livres da tela inicial, da esquerda para a direita e de cima para baixo. */
enum class Slots { DOCK, ROW, GRID }

data class SlotRef(val slots: Slots, val index: Int)

/** As posições mostradas na tela, com `null` nas vazias. */
fun HomeSettings.visible(slots: Slots): List<AppKey?> = when (slots) {
    Slots.DOCK -> List(dockCount) { dockApps?.getOrNull(it) }
    Slots.ROW -> List(ROW_SLOTS) { rowApps.getOrNull(it) }
    Slots.GRID -> List(GRID_SLOTS) { gridApps.getOrNull(it) }
}

fun HomeSettings.put(ref: SlotRef, key: AppKey?): HomeSettings {
    val current = when (ref.slots) {
        Slots.DOCK -> dockApps.orEmpty()
        Slots.ROW -> rowApps
        Slots.GRID -> gridApps
    }
    // Apps além das posições visíveis continuam guardados para quando o dock crescer de novo.
    val size = maxOf(current.size, visible(ref.slots).size, ref.index + 1)
    val changed = List(size) { if (it == ref.index) key else current.getOrNull(it) }
    return when (ref.slots) {
        Slots.DOCK -> copy(dockApps = changed)
        Slots.ROW -> copy(rowApps = changed)
        Slots.GRID -> copy(gridApps = changed)
    }
}

fun HomeSettings.move(ref: SlotRef, delta: Int): HomeSettings {
    val shown = visible(ref.slots)
    val target = ref.index + delta
    if (ref.index !in shown.indices || target !in shown.indices || underWidget(ref.slots, target)) return this
    return put(ref, shown[target]).put(ref.copy(index = target), shown[ref.index])
}

/** Quantas páginas mostrar: até a última com alguma coisa que ainda esteja instalada. */
fun HomeSettings.pages(installed: Set<AppKey>): Int {
    val last = gridApps.take(GRID_SLOTS).indexOfLast { it != null && installed.current(it) != null }
    return maxOf(last, widgets.maxOfOrNull { it.at } ?: 0, 0) / PAGE_SLOTS + 1
}

/** O app guardado como [key], mesmo que uma atualização tenha trocado a activity de entrada; `null` se não está instalado. */
fun Set<AppKey>.current(key: AppKey): AppKey? =
    if (key in this || key.folderId != null) key else filter { it.packageName == key.packageName && it.userSerial == key.userSerial }.singleOrNull()

/** O que [saved] é hoje, sem o que foi desinstalado. */
fun Set<AppKey>.allCurrent(saved: Set<AppKey>): Set<AppKey> = saved.mapNotNullTo(HashSet()) { current(it) }

/** Primeira posição vazia ou ocupada por um app que não está instalado. */
fun HomeSettings.firstFree(slots: Slots, installed: Set<AppKey>): Int? {
    val shown = visible(slots)
    val under = if (slots == Slots.GRID) covered else emptySet()
    return shown.indices.firstOrNull { i -> i !in under && shown[i].let { it == null || installed.current(it) == null } }
}

private fun HomeSettings.underWidget(slots: Slots, index: Int) = slots == Slots.GRID && index in covered

sealed interface AddPlace {
    data class At(val index: Int) : AddPlace
    data object Already : AddPlace
    data object Full : AddPlace
}

/** Onde [key] entraria. */
fun HomeSettings.placeFor(slots: Slots, key: AppKey, installed: Set<AppKey>): AddPlace {
    if (visible(slots).any { it != null && installed.current(it) == key }) return AddPlace.Already
    return firstFree(slots, installed)?.let(AddPlace::At) ?: AddPlace.Full
}

/**
 * Solta [key] em [to]. Vindo de [from], troca de lugar com quem estava lá. Vindo da gaveta ([from] nulo),
 * empurra quem estava lá para o primeiro lugar vazio e, sem lugar vazio, substitui.
 */
fun HomeSettings.drop(key: AppKey, from: SlotRef?, to: SlotRef, installed: Set<AppKey>): HomeSettings {
    val shown = visible(to.slots)
    val origin = from ?: shown.indexOfFirst { it != null && installed.current(it) == key }
        .takeIf { it >= 0 }?.let { SlotRef(to.slots, it) }
    if (origin == to || underWidget(to.slots, to.index)) return this
    val there = shown[to.index]?.takeIf { installed.current(it) != null }
    val placed = put(to, key)
    if (origin != null) return placed.put(origin, there)
    val free = there?.let { placed.firstFree(to.slots, installed) } ?: return placed
    return placed.put(SlotRef(to.slots, free), there)
}

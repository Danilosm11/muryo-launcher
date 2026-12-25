package dev.muryo.launcher.settings

enum class Slots { DOCK, ROW }

data class SlotRef(val slots: Slots, val index: Int)

/** As posições mostradas na tela, com `null` nas vazias. */
fun HomeSettings.visible(slots: Slots): List<AppKey?> = when (slots) {
    Slots.DOCK -> List(dockCount) { dockApps?.getOrNull(it) }
    Slots.ROW -> List(ROW_SLOTS) { rowApps.getOrNull(it) }
}

fun HomeSettings.put(ref: SlotRef, key: AppKey?): HomeSettings {
    val current = when (ref.slots) {
        Slots.DOCK -> dockApps.orEmpty()
        Slots.ROW -> rowApps
    }
    // Apps além das posições visíveis continuam guardados para quando o dock crescer de novo.
    val size = maxOf(current.size, visible(ref.slots).size, ref.index + 1)
    val changed = List(size) { if (it == ref.index) key else current.getOrNull(it) }
    return when (ref.slots) {
        Slots.DOCK -> copy(dockApps = changed)
        Slots.ROW -> copy(rowApps = changed)
    }
}

fun HomeSettings.move(ref: SlotRef, delta: Int): HomeSettings {
    val shown = visible(ref.slots)
    val target = ref.index + delta
    if (ref.index !in shown.indices || target !in shown.indices) return this
    return put(ref, shown[target]).put(ref.copy(index = target), shown[ref.index])
}

/** O app guardado como [key], mesmo que uma atualização tenha trocado a activity de entrada; `null` se não está instalado. */
fun Set<AppKey>.current(key: AppKey): AppKey? =
    if (key in this) key else filter { it.packageName == key.packageName && it.userSerial == key.userSerial }.singleOrNull()

/** Primeira posição vazia ou ocupada por um app que não está instalado. */
fun HomeSettings.firstFree(slots: Slots, installed: Set<AppKey>): Int? =
    visible(slots).indexOfFirst { it == null || installed.current(it) == null }.takeIf { it >= 0 }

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

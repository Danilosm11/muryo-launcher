package dev.muryo.launcher.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.muryo.launcher.settings.SlotRef

sealed interface DrawerMode {
    data object Browse : DrawerMode

    /** Escolher um app para uma posição da tela inicial ou, com [into], para a pasta que está nela. */
    data class Pick(val ref: SlotRef, val into: Boolean = false) : DrawerMode
}

@Stable
class DrawerState {
    var open by mutableStateOf(false)
        private set
    var mode by mutableStateOf<DrawerMode>(DrawerMode.Browse)
        private set
    var query by mutableStateOf("")
    var wantsKeyboard by mutableStateOf(false)
        internal set

    /** 0 fechada, 1 aberta. Entre os dois durante o arraste e a animação. */
    var progress by mutableFloatStateOf(0f)
        internal set
    var dragging by mutableStateOf(false)
        private set

    /** Se a pessoa está marcando apps para uma pasta. */
    internal var choosing = false

    /** Muda a cada pedido de abrir ou fechar, para a animação recomeçar mesmo com o destino igual. */
    var request by mutableIntStateOf(0)
        private set

    /** Quantas vezes já fechou: cada abertura começa no topo da lista. */
    var visits by mutableIntStateOf(0)
        private set

    fun show(mode: DrawerMode = DrawerMode.Browse, focusSearch: Boolean = false) {
        this.mode = mode
        query = ""
        wantsKeyboard = focusSearch
        open = true
        settle()
    }

    fun hide() {
        open = false
        wantsKeyboard = false
        settle()
    }

    /** Fecha sem animação, para quando o launcher já saiu da tela. */
    fun hideNow() {
        // Apagar a tela no meio da escolha não pode perder o que já foi marcado.
        if (choosing) return
        hide()
        progress = 0f
        closed()
    }

    /** Já fora da tela: limpar antes faria a lista mudar enquanto a gaveta desce. */
    internal fun closed() {
        query = ""
        mode = DrawerMode.Browse
        visits++
    }

    fun drag(fraction: Float) {
        dragging = true
        progress = (progress + fraction).coerceIn(0f, 1f)
    }

    /** Volta para onde estava antes do arraste. */
    fun settle() {
        dragging = false
        request++
    }
}

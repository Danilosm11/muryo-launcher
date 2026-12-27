package dev.muryo.launcher.settings

import kotlinx.serialization.Serializable

enum class GestureAction { NONE, NOTIFICATIONS, LOCK, SEARCH, DRAWER, SETTINGS, BROWSER, APP }

/** [app] só vale com [GestureAction.APP], mas fica guardado quando a pessoa experimenta outra ação. */
@Serializable
data class Gesture(val action: GestureAction = GestureAction.NONE, val app: AppKey? = null)

/**
 * Gestos da tela inicial. Deslizar para cima é sempre da gaveta.
 * [swipeRight] vale também na gaveta, e em qualquer ponto; na tela inicial, só a partir da primeira página.
 */
@Serializable
data class Gestures(
    val doubleTap: Gesture = Gesture(),
    val swipeDown: Gesture = Gesture(GestureAction.NOTIFICATIONS),
    val swipeRight: Gesture = Gesture(GestureAction.BROWSER),
)

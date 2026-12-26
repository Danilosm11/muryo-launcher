package dev.muryo.launcher.settings

import kotlinx.serialization.Serializable

enum class GestureAction { NONE, NOTIFICATIONS, LOCK, SEARCH, DRAWER, SETTINGS, APP }

/** [app] só vale com [GestureAction.APP], mas fica guardado quando a pessoa experimenta outra ação. */
@Serializable
data class Gesture(val action: GestureAction = GestureAction.NONE, val app: AppKey? = null)

/** Gestos num espaço vazio da tela inicial. Deslizar para cima é sempre da gaveta. */
@Serializable
data class Gestures(
    val doubleTap: Gesture = Gesture(),
    val swipeDown: Gesture = Gesture(GestureAction.NOTIFICATIONS),
)

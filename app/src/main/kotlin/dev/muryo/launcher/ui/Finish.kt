package dev.muryo.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.settings.Finish

/** Com o vidro no máximo, o quanto do wallpaper aparece. Mais que isso, as letras sumiriam em alguns wallpapers. */
private const val CLEAREST = 0.4f

/** Num painel alto, o reflexo continua sendo uma faixa. */
private val SHEEN = 72.dp

/** O fundo de um painel: cor, luz que sobe de baixo e reflexo curvo em cima. Tudo fica atrás das letras. */
internal fun DrawScope.drawFinish(base: Color, glow: Color, finish: Finish, below: Color = base) {
    val alpha = 1f - CLEAREST * finish.glass
    drawRect(if (below == base) Brush.verticalGradient(listOf(base.copy(alpha), base.copy(alpha))) else Brush.verticalGradient(listOf(base.copy(alpha), below.copy(alpha))))
    if (finish.gloss <= 0f || size.minDimension <= 0f) return
    val radius = maxOf(size.width * 0.6f, 1f)
    drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f * finish.gloss), glow.copy(alpha = 0f)), Offset(size.width / 2, size.height * 1.05f), radius))
    val height = minOf(size.height * 0.46f, SHEEN.toPx())
    // Numa superfície escura, um reflexo forte apagaria as letras claras.
    val white = (if (base.luminance() > 0.5f) 0.85f else 0.2f) * finish.gloss
    val sheen = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, height * 0.8f)
        quadraticTo(size.width / 2, height * 1.2f, 0f, height * 0.8f)
        close()
    }
    drawPath(sheen, Brush.verticalGradient(listOf(Color.White.copy(alpha = white), Color.White.copy(alpha = white * 0.25f)), 0f, height))
}

/** A borda recebe luz em cima. */
internal fun finishBorder(color: Color, finish: Finish): Brush =
    Brush.verticalGradient(listOf(lerp(color, Color.White, 0.7f * finish.gloss), color))

/** O fundo da tela toda; com brilho, clareia em cima como um céu. */
@Composable
internal fun Modifier.themedBackground(): Modifier {
    val color = Color(LocalColors.current.background)
    val gloss = LocalFinish.current.gloss
    if (gloss <= 0f) return background(color)
    val light = if (color.luminance() > 0.5f) 0.7f else 0.08f
    return background(Brush.verticalGradient(listOf(lerp(color, Color.White, light * gloss), color)))
}

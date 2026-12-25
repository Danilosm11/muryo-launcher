package dev.muryo.launcher.icons

import dev.muryo.launcher.icons.IconRecipe.MONOCHROME_ON_SURFACE
import dev.muryo.launcher.icons.IconRecipe.ORIGINAL
import dev.muryo.launcher.icons.IconRecipe.ORIGINAL_ON_SURFACE
import dev.muryo.launcher.icons.IconRecipe.PACK
import dev.muryo.launcher.icons.IconRecipe.PACK_TINTED
import dev.muryo.launcher.icons.IconRecipe.TONED_ON_SURFACE
import org.junit.Assert.assertEquals
import org.junit.Test

class IconRecipeTest {
    @Test
    fun receitas() {
        assertEquals(PACK, iconRecipe(packSelected = true, inPack = true, tint = false, hasMonochrome = true))
        assertEquals(PACK_TINTED, iconRecipe(true, true, true, true))
        assertEquals(ORIGINAL, iconRecipe(false, false, false, true))
        assertEquals(ORIGINAL_ON_SURFACE, iconRecipe(true, false, false, true))
        assertEquals(MONOCHROME_ON_SURFACE, iconRecipe(true, false, true, true))
        assertEquals(MONOCHROME_ON_SURFACE, iconRecipe(false, false, true, true))
        assertEquals(TONED_ON_SURFACE, iconRecipe(false, false, true, false))
        assertEquals(TONED_ON_SURFACE, iconRecipe(true, false, true, false))
    }
}

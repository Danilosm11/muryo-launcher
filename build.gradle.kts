plugins {
    alias(libs.plugins.android.application) apply false
    // Só fixa a versão do Kotlin usada pelo suporte embutido do AGP.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

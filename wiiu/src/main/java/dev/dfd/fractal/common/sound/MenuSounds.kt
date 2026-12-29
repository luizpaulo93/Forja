// Forja: as telas do Fractal chamam sons de menu; aqui eles não existem
package dev.dfd.fractal.common.sound

enum class MenuSfx { NAVIGATE, COVER, SWAP, CONFIRM }

object MenuSounds {
    @Suppress("UNUSED_PARAMETER")
    fun play(sfx: MenuSfx) {}
}

@Suppress("UNUSED_PARAMETER")
fun withSfx(sfx: MenuSfx = MenuSfx.CONFIRM, action: () -> Unit): () -> Unit = action

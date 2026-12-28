package com.armsx2

import android.content.Intent
import android.os.Bundle
import app.forja.ps2.Ponte
import com.armsx2.runtime.MainActivityRuntime

/** Forja: as pastas e a página pedida chegam pela Ponte, antes e depois do que o ARMSX2 faz ao abrir */
class Main : MainActivityRuntime() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Ponte.antes(this, intent)
        super.onCreate(savedInstanceState)
        Ponte.depois(intent)
    }

    override fun onNewIntent(intent: Intent) {
        Ponte.antes(this, intent)
        super.onNewIntent(intent)
        Ponte.depois(intent)
    }

    // O jogo e as páginas do núcleo ficam numa tarefa própria: ao fechar, a do Forja volta para a frente como estava
    override fun finish() {
        Ponte.volta(this)
        super.finish()
    }

    override fun finishAndRemoveTask() {
        Ponte.volta(this)
        super.finishAndRemoveTask()
    }
}

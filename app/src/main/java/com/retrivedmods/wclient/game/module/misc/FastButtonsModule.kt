package com.retrivedmods.wclient.game.module.misc

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.overlay.hud.FastButtonsOverlay
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket

/**
 * Muestra tus comandos rapidos (.fast add ...) como botones en pantalla.
 * Un toque envia el texto/comando al servidor sin abrir el chat. Arrastra la asa ✥ para moverlos.
 */
class FastButtonsModule : Module("Fast Buttons", ModuleCategory.Misc) {

    private val maxButtons by intValue("Max Buttons", 6, 1..12)
    private val textSize by intValue("Text Size", 14, 10..24)

    private fun apply() {
        FastButtonsOverlay.configure(maxButtons, textSize) { text ->
            if (isSessionCreated) session.sendCommandOrChat(text)
        }
    }

    override fun onEnabled() {
        super.onEnabled()
        if (!isSessionCreated) return
        apply()
        FastButtonsOverlay.setEnabled(true)
    }

    override fun onDisabled() {
        super.onDisabled()
        FastButtonsOverlay.setEnabled(false)
    }

    override fun onDisconnect(reason: String) {
        FastButtonsOverlay.setEnabled(false)
    }

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled || interceptablePacket.packet !is PlayerAuthInputPacket) return
        apply()
        FastButtonsOverlay.setEnabled(true) // si estaba activo desde la config, se muestra al entrar
    }
}

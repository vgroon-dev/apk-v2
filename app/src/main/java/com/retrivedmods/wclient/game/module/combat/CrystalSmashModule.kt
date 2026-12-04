package com.retrivedmods.wclient.game.module.combat

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket

/**
 * Crystal Smash (RNK): rompe de inmediato cualquier cristal cercano, sin calcular dano.
 * Util para destruir los cristales del enemigo antes de que exploten junto a ti.
 */
class CrystalSmashModule : Module("Crystal Smash", ModuleCategory.Combat) {

    private val range by floatValue("Range", 5.0f, 2.0f..7.0f)
    private val cps by intValue("CPS", 12, 1..20)
    private val packets by intValue("Packets", 1, 1..5)
    private val swing by boolValue("Swing", true)

    private var lastHit = 0L

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled || interceptablePacket.packet !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - lastHit < 1000L / cps) return
        val lp = session.localPlayer
        val crystals = session.kiwiWorld.crystalsNear(range)
        if (crystals.isEmpty()) return
        for (c in crystals) repeat(packets) { lp.attack(c) }
        if (swing) lp.swing()
        lastHit = now
    }
}

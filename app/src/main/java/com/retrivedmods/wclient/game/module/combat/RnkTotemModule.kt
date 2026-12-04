package com.retrivedmods.wclient.game.module.combat

import com.retrivedmods.wclient.game.ActionBarManager
import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.kiwi.BlockPlacer
import com.retrivedmods.wclient.game.utils.constants.Attribute
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket

/**
 * Totem "anti-fail": mantiene siempre un totem en el offhand y reacciona al instante a gasto de totem,
 * a cualquier golpe recibido y a cada tick. Si la vida esta muy baja y el offhand aun no se repuso,
 * pone en silencio un totem de la hotbar en la mano principal (un solo paquete, el servidor lo
 * procesa antes que el movimiento de inventario) y despues restaura tu slot.
 */
class RnkTotemModule : Module("RNK Totem", ModuleCategory.Combat) {

    private val retryMs by intValue("Retry (ms)", 60, 20..400)
    private val panicHealth by intValue("Panic Health", 8, 2..20)
    private val hotbarFallback by boolValue("Hotbar Fallback", true)
    private val warnLast by boolValue("Warn Last Totem", true)
    private val showCount by boolValue("Show Count", true)

    private var pendingUntil = 0L
    private var silentSlot = -1
    private var warned = false

    private fun isTotem(i: ItemData) =
        i != ItemData.AIR && i.definition?.identifier == "minecraft:totem_of_undying"

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        val p = interceptablePacket.packet
        val lp = session.localPlayer
        val hurtSelf = p is EntityEventPacket && p.type == EntityEventType.HURT &&
            p.runtimeEntityId == lp.runtimeEntityId
        if (p !is PlayerAuthInputPacket && !hurtSelf && !TotemTrigger.shouldReact(p, lp.runtimeEntityId)) return

        val inv = lp.inventory
        val now = System.currentTimeMillis()
        val health = lp.attributes[Attribute.HEALTH]?.value ?: 20f
        val offTotem = isTotem(inv.offhand)

        var total = if (offTotem) 1 else 0
        var src = -1      // totem a mover al offhand: empieza por el fondo/arriba del inventario
        var hotSrc = -1   // totem de la hotbar (solo para el respaldo silencioso)
        for (i in TOTEM_SCAN_ORDER) {
            if (isTotem(inv.content[i])) {
                total++
                if (src < 0) src = i
                if (i < 9 && hotSrc < 0) hotSrc = i
            }
        }

        try {
            if (offTotem) {
                if (silentSlot >= 0) { BlockPlacer.sendServerSlot(session, inv.heldItemSlot); silentSlot = -1 }
            } else if (src >= 0) {
                if (now >= pendingUntil) {
                    inv.moveItem(src, 40, inv, session)
                    pendingUntil = now + retryMs
                }
                if (hotbarFallback && health <= panicHealth && silentSlot < 0 && hotSrc >= 0) {
                    if (BlockPlacer.sendServerSlot(session, hotSrc)) silentSlot = hotSrc
                }
            }
            if (silentSlot >= 0 && health > panicHealth + 6) {
                BlockPlacer.sendServerSlot(session, inv.heldItemSlot); silentSlot = -1
            }
        } catch (_: Exception) {
        }

        if (p is PlayerAuthInputPacket) {
            if (warnLast) {
                if (total <= 1 && !warned) { warned = true; session.displayClientMessage("§c[RNK Totem] ULTIMO TOTEM / LAST TOTEM!") }
                else if (total >= 2) warned = false
            }
            if (showCount) {
                ActionBarManager.updateModule("rnktotem", "§eTotems: §f$total")
                ActionBarManager.display(session)
            }
        }
    }

    override fun onDisabled() {
        super.onDisabled()
        silentSlot = -1
        if (isSessionCreated) {
            ActionBarManager.removeModule("rnktotem")
            ActionBarManager.display(session)
        }
    }
}

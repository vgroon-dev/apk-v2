package com.retrivedmods.wclient.game.module.combat

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket

/** Se pone solo la armadura del inventario en los slots vacios (y opcionalmente mejora la que llevas). */
class AutoArmorModule : Module("Auto Armor", ModuleCategory.Combat) {

    private val delay by intValue("Delay (ms)", 150, 0..1000)
    private val upgrade by boolValue("Upgrade Better Armor", false)

    private var last = 0L

    private val parts = listOf("_helmet", "_chestplate", "_leggings", "_boots")

    private fun partOf(i: ItemData): Int {
        if (i == ItemData.AIR) return -1
        val id = i.definition?.identifier ?: return -1
        return parts.indexOfFirst { id.endsWith(it) }
    }

    private fun tier(i: ItemData): Int {
        val id = i.definition?.identifier ?: return 0
        return when {
            id.contains("netherite") -> 5
            id.contains("diamond") -> 4
            id.contains("iron") -> 3
            id.contains("chainmail") || id.contains("golden") || id.contains("turtle") -> 2
            id.contains("leather") -> 1
            else -> 0
        }
    }

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        if (interceptablePacket.packet !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - last < delay) return

        val inv = session.localPlayer.inventory
        for (part in 0 until 4) {
            val worn = inv.content[36 + part]
            val wornTier = if (worn == ItemData.AIR) -1 else tier(worn)
            var best = -1
            var bestTier = wornTier
            for (i in TOTEM_SCAN_ORDER) {
                val it = inv.content[i]
                if (partOf(it) != part) continue
                val t = tier(it)
                if (t > bestTier) { bestTier = t; best = i }
            }
            if (best < 0) continue
            if (worn != ItemData.AIR && !upgrade) continue
            try {
                inv.moveItem(best, 36 + part, inv, session)
                last = now
            } catch (_: Exception) {
            }
            return // una pieza por ciclo
        }
    }
}

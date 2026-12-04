package com.retrivedmods.wclient.game.module.visual

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.entity.Player
import com.retrivedmods.wclient.game.kiwi.entityFeetY
import org.cloudburstmc.math.vector.Vector3f
import org.cloudburstmc.protocol.bedrock.data.LevelEvent
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Anillo visual (solo en tu pantalla, no se envia nada al servidor): un circulo de particulas
 * alrededor del jugador al que estas atacando que sube y baja a lo largo de su cuerpo.
 */
class TargetRingModule : Module("Target Ring", ModuleCategory.Visual) {

    private val particle by stringValue("Particle", "Fizz", listOf("Fizz", "Bubbles", "Eye of Ender"))
    private val radius by floatValue("Radius", 1.0f, 0.5f..2.5f)
    private val points by intValue("Points", 10, 4..24)
    private val speed by floatValue("Speed", 1.0f, 0.3f..4.0f)
    private val spin by boolValue("Spin", true)
    private val holdMs by intValue("Hold Ms", 1500, 300..5000)
    private val fallbackNearest by boolValue("Nearest Player If Idle", false)

    private var targetId = -1L
    private var lastHit = 0L
    private var lastEmit = 0L

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        val packet = interceptablePacket.packet

        if (packet is InventoryTransactionPacket &&
            packet.transactionType == InventoryTransactionType.ITEM_USE_ON_ENTITY &&
            packet.actionType == 1
        ) {
            targetId = packet.runtimeEntityId
            lastHit = System.currentTimeMillis()
            return
        }

        if (packet !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - lastEmit < 50) return
        lastEmit = now

        var target = if (now - lastHit <= holdMs) session.level.entityMap[targetId] else null
        if (target == null && fallbackNearest) {
            val lp = session.localPlayer
            var best = 7.0f
            for (e in session.level.entityMap.values) {
                if (e !is Player || e === lp) continue
                val dx = e.posX - lp.posX
                val dz = e.posZ - lp.posZ
                val d = sqrt(dx * dx + dz * dz)
                if (d < best) { best = d; target = e }
            }
        }
        val t = target ?: return

        val feet = session.entityFeetY(t)
        // sube y baja de los pies a la cabeza (seno), periodo ~ 1.4 s / speed
        val phase = (now % 100000L) / 1000.0 * speed * (2.0 * PI / 1.4)
        val y = feet + 0.9f + sin(phase).toFloat() * 0.9f
        val base = if (spin) phase * 1.5 else 0.0

        val type = when (particle) {
            "Bubbles" -> LevelEvent.PARTICLE_BUBBLES
            "Eye of Ender" -> LevelEvent.PARTICLE_EYE_OF_ENDER_DEATH
            else -> LevelEvent.PARTICLE_FIZZ_EFFECT
        }
        for (i in 0 until points) {
            val a = base + i * (2.0 * PI / points)
            session.clientBound(LevelEventPacket().apply {
                this.type = type
                this.position = Vector3f.from(
                    t.posX + (cos(a) * radius).toFloat(), y, t.posZ + (sin(a) * radius).toFloat()
                )
                this.data = 0
            })
        }
    }
}

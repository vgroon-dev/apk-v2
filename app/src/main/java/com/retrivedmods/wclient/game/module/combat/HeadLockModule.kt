package com.retrivedmods.wclient.game.module.combat

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.RotationBus
import com.retrivedmods.wclient.game.entity.LocalPlayer
import com.retrivedmods.wclient.game.entity.Player
import com.retrivedmods.wclient.game.kiwi.FriendManager
import com.retrivedmods.wclient.game.kiwi.entityFeetY
import com.retrivedmods.wclient.game.kiwi.localEyeY
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Head Lock: mantiene tu rotacion (la que ve el servidor) clavada en un jugador cercano.
 *  - Ya no intercepta el paquete: pide la rotacion por RotationBus, asi los demas modulos
 *    (auras, crystal, fly...) siguen funcionando con Head Lock activo.
 *  - Aim: Head / Body / Feet, "Predict" adelanta un poco la posicion segun su movimiento
 *    (siempre dentro de su hitbox), "Turn Speed" limita los grados por tick (180 = instantaneo).
 *  - Mantiene el mismo objetivo mientras siga valido.
 */
class HeadLockModule : Module("Head Lock", ModuleCategory.Combat) {

    private val range by floatValue("Range", 6.0f, 2.0f..12.0f)
    private val aim by stringValue("Aim", "Head", listOf("Head", "Body", "Feet"))
    private val predict by floatValue("Predict", 1.0f, 0.0f..3.0f)
    private val turnSpeed by intValue("Turn Speed", 180, 20..180)

    private var locked: Player? = null
    private var lastYaw = Float.NaN
    private var lastPitch = 0f

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        val packet = interceptablePacket.packet
        if (packet !is PlayerAuthInputPacket) return

        val lp = session.localPlayer
        val target = pickTarget(lp)
        if (target == null) {
            locked = null
            lastYaw = Float.NaN
            return
        }

        val feet = session.entityFeetY(target)
        var aimY = when (aim) {
            "Feet" -> feet + 0.1f
            "Body" -> feet + 0.9f
            else -> feet + 1.5f
        }
        aimY = (aimY + target.motionY * predict).coerceIn(feet + 0.1f, feet + 1.7f)
        // La prediccion nunca saca el punto de la hitbox (ancho 0.6)
        val tx = target.posX + (target.motionX * predict).coerceIn(-0.3f, 0.3f)
        val tz = target.posZ + (target.motionZ * predict).coerceIn(-0.3f, 0.3f)

        val dx = tx - lp.posX
        val dy = aimY - session.localEyeY()
        val dz = tz - lp.posZ
        val horizontal = sqrt(dx * dx + dz * dz)
        if (horizontal < 0.05f && abs(dy) < 0.05f) return

        var yaw = Math.toDegrees(atan2(-dx.toDouble(), dz.toDouble())).toFloat()
        var pitch = (-Math.toDegrees(atan2(dy.toDouble(), horizontal.toDouble()))).toFloat()
        if (turnSpeed < 180 && !lastYaw.isNaN()) {
            var d = yaw - lastYaw
            while (d > 180f) d -= 360f
            while (d < -180f) d += 360f
            yaw = lastYaw + d.coerceIn(-turnSpeed.toFloat(), turnSpeed.toFloat())
            pitch = lastPitch + (pitch - lastPitch).coerceIn(-turnSpeed.toFloat(), turnSpeed.toFloat())
        }
        lastYaw = yaw
        lastPitch = pitch
        RotationBus.request(pitch, yaw)
    }

    private fun pickTarget(lp: LocalPlayer): Player? {
        val current = locked
        if (current != null && isValid(current, lp)) return current
        locked = session.level.entityMap.values
            .filterIsInstance<Player>()
            .filter { isValid(it, lp) }
            .minByOrNull { it.vec3Position.distance(lp.vec3Position) }
        return locked
    }

    private fun isValid(e: Player, lp: LocalPlayer): Boolean =
        e !== lp && e !is LocalPlayer &&
            !FakePlayerModule.isFake(e.uniqueEntityId) &&
            !FriendManager.isFriend(e.uuid) &&
            e.vec3Position.distance(lp.vec3Position) <= range

    override fun onDisabled() {
        super.onDisabled()
        locked = null
        lastYaw = Float.NaN
    }
}

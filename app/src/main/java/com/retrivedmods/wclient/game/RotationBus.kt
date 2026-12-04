package com.retrivedmods.wclient.game

import org.cloudburstmc.math.vector.Vector3f

/**
 * Los modulos piden aqui la rotacion del tick (en vez de editar el paquete a mano o interceptarlo).
 * Al terminar de pasar el PlayerAuthInput por TODOS los modulos, GameSession envia una copia con la
 * rotacion pedida, asi que ningun modulo posterior se queda sin ver el paquete.
 */
object RotationBus {
    @Volatile
    var pending: Vector3f? = null

    fun request(pitch: Float, yaw: Float) {
        pending = Vector3f.from(pitch, yaw, yaw)
    }

    fun clear() {
        pending = null
    }
}

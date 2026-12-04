package com.retrivedmods.wclient.game.module.visual

import android.annotation.SuppressLint
import com.retrivedmods.wclient.game.ActionBarManager
import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket
import kotlin.math.floor

/** Coordinates (RNK): muestra tus coordenadas, la direccion y el equivalente Nether/Overworld en la action bar. */
class RnkCoordinatesModule : Module("Coordinates", ModuleCategory.Visual) {

    private val showDirection by boolValue("Show Direction", true)
    private val showConverted by boolValue("Show Nether/Overworld", true)
    private val decimals by intValue("Decimal Places", 0, 0..2)
    private val updateMs by intValue("Update Rate (ms)", 200, 50..1000)

    private var last = 0L
    private val dirs = arrayOf("S", "SW", "W", "NW", "N", "NE", "E", "SE")

    @SuppressLint("DefaultLocale")
    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled || interceptablePacket.packet !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - last < updateMs) return
        last = now
        val lp = session.localPlayer
        val f = "%.${decimals}f"
        var text = "§l§7[XYZ] §r§f${String.format(f, lp.posX)} ${String.format(f, lp.posY)} ${String.format(f, lp.posZ)}"
        if (showDirection) {
            val yaw = ((lp.vec3Rotation.y % 360f) + 360f) % 360f
            text += " §8| §f" + dirs[floor((yaw + 22.5f) / 45f).toInt() % 8]
        }
        if (showConverted) {
            text += " §8| §7N/8: §f${floor(lp.posX / 8f).toInt()} ${floor(lp.posZ / 8f).toInt()}" +
                " §7O*8: §f${floor(lp.posX * 8f).toInt()} ${floor(lp.posZ * 8f).toInt()}"
        }
        ActionBarManager.updateModule("coords", text)
        ActionBarManager.display(session)
    }

    override fun onDisabled() {
        super.onDisabled()
        if (isSessionCreated) {
            ActionBarManager.removeModule("coords")
            ActionBarManager.display(session)
        }
    }
}

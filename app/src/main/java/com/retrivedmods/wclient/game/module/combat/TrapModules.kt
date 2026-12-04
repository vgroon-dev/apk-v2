package com.retrivedmods.wclient.game.module.combat

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.entity.Player
import com.retrivedmods.wclient.game.kiwi.BlockPlacer
import com.retrivedmods.wclient.game.kiwi.FriendManager
import com.retrivedmods.wclient.game.kiwi.entityFeetY
import org.cloudburstmc.math.vector.Vector3i
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket
import kotlin.math.floor

/**
 * Base de Self Trap / Auto Trap: encierra a una persona en una "jaula" de obsidiana.
 *  - Anillo a la altura de los pies (4 lados) y de la cabeza (4 lados), mas tejado encima de la cabeza.
 *  - Solo coloca en celdas libres y conocidas (sin entidades) y con apoyo real (BlockPlacer).
 *  - Necesita obsidiana en la barra de acceso rapido. Cambia de ranura solo en el servidor y la restaura.
 *  - Se apaga solo cuando la jaula esta completa si "Auto Disable" esta activo.
 */
abstract class TrapBase(name: String, private val selfMode: Boolean) : Module(name, ModuleCategory.Combat) {

    private val delay by intValue("Delay (ms)", 30, 0..500)
    private val maxPerTick by intValue("Max Per Tick", 4, 1..8)
    private val reach by floatValue("Reach", 5.5f, 2.0f..6.0f)
    private val feetLevel by boolValue("Feet Level", true)
    private val headLevel by boolValue("Head Level", true)
    private val roof by boolValue("Roof", true)
    private val roofSupport by boolValue("Roof Support", true)
    private val floorBlocks by boolValue("Floor", false)
    private val autoDisable by boolValue("Auto Disable", false)
    private val targetRange by floatValue("Target Range", 6.0f, 2.0f..10.0f)

    private var lastPlace = 0L
    private var idleTicks = 0
    private var lastWarn = 0L

    override fun onEnabled() {
        super.onEnabled()
        lastPlace = 0L
        idleTicks = 0
    }

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled || interceptablePacket.packet !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - lastPlace < delay) return

        val lp = session.localPlayer
        val slot = BlockPlacer.findObsidianSlot(session)
        if (slot == null) {
            if (now - lastWarn > 3000) {
                lastWarn = now
                session.displayClientMessage("§c[$name] Obsidian hotbar'da yok (slot 1-9'a koy)")
            }
            return
        }

        // Centro de la jaula: tu propia celda (Self Trap) o la del enemigo mas cercano (Auto Trap).
        val cx: Int
        val cy: Int
        val cz: Int
        if (selfMode) {
            cx = floor(lp.posX).toInt()
            cy = floor(session.entityFeetY(lp) + 0.5f).toInt()
            cz = floor(lp.posZ).toInt()
        } else {
            val target = findTarget() ?: return
            cx = floor(target.posX).toInt()
            cy = floor(session.entityFeetY(target) + 0.5f).toInt()
            cz = floor(target.posZ).toInt()
        }

        val sides = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
        val cells = ArrayList<Vector3i>()
        if (floorBlocks) cells.add(Vector3i.from(cx, cy - 1, cz))
        if (feetLevel) for (s in sides) cells.add(Vector3i.from(cx + s[0], cy, cz + s[1]))
        if (headLevel) for (s in sides) cells.add(Vector3i.from(cx + s[0], cy + 1, cz + s[1]))
        if (roof) {
            // El tejado no tiene vecino solido por debajo (es el hueco de la cabeza): primero un bloque de
            // apoyo encima del anillo de la cabeza, y el tejado se coloca apoyado en ese.
            if (roofSupport && headLevel) cells.add(Vector3i.from(cx + 1, cy + 2, cz))
            cells.add(Vector3i.from(cx, cy + 2, cz))
        }

        var placed = 0
        var switched = false
        var pending = 0
        for (cell in cells) {
            if (!BlockPlacer.isPlaceableCell(session, cell, reach)) continue
            pending++
            if (placed >= maxPerTick) continue
            if (!switched) {
                BlockPlacer.sendServerSlot(session, slot)
                switched = true
            }
            if (BlockPlacer.tryPlaceWithSupport(session, cell, slot, reach, "minecraft:obsidian", 2)) placed++
        }
        if (switched) {
            BlockPlacer.sendServerSlot(session, lp.inventory.heldItemSlot)
            lastPlace = now
        }
        if (autoDisable) {
            idleTicks = if (pending == 0) idleTicks + 1 else 0
            if (idleTicks > 10) isEnabled = false
        }
    }

    private fun findTarget(): Player? {
        val lp = session.localPlayer
        var best: Player? = null
        var bestD = Float.MAX_VALUE
        for (e in session.level.entityMap.values) {
            if (e !is Player || e === lp || FriendManager.isFriend(e.uuid)) continue
            if (FakePlayerModule.isFake(e.uniqueEntityId)) continue
            val d = e.distance(lp)
            if (d <= targetRange && d < bestD) { best = e; bestD = d }
        }
        return best
    }
}

/** Self Cage: te encierras tu mismo en obsidiana (pies, cabeza y tejado). */
class SelfTrapModule : TrapBase("Self Cage", true)

/** Auto Trap: encierra al enemigo mas cercano en obsidiana (pies, cabeza y tejado). */
class AutoTrapModule : TrapBase("Auto Trap", false)

package com.retrivedmods.wclient.game.module.visual

import androidx.compose.ui.graphics.Color
import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.entity.Entity
import com.retrivedmods.wclient.game.entity.LocalPlayer
import com.retrivedmods.wclient.game.entity.Player
import com.retrivedmods.wclient.game.utils.constants.Attribute
import com.retrivedmods.wclient.overlay.hud.StatusHudOverlay
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData
import org.cloudburstmc.protocol.bedrock.packet.MobArmorEquipmentPacket
import org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket
import org.cloudburstmc.protocol.bedrock.packet.PlayerAuthInputPacket
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket
import kotlin.math.sqrt

/**
 * Nametags propios del cliente (solo los ves tu, el servidor no recibe nada):
 *  - Tu propio nombre sobre tu personaje (se ve en tercera persona, tambien por detras).
 *  - Para cada rival: nombre, distancia, armadura con % de durabilidad real y objeto en mano.
 *  - Panel abajo a la izquierda con tu vida, tu armadura y tus totems.
 */
class RnkTagsModule : Module("RNK Tags", ModuleCategory.Visual) {

    private val selfTag by boolValue("Self Tag", true)
    private val selfText by stringValue("Self Text", "RNK Client", listOf("RNK Client", "KillJoy", "RNK", "Hidden"))
    private val othersTags by boolValue("Enemy Tags", true)
    private val showDistance by boolValue("Distance", true)
    private val showArmor by boolValue("Armor", true)
    private val showHeld by boolValue("Held Item", true)
    private val statusHud by boolValue("Status HUD (bottom-left)", true)
    private val interval by intValue("Update (ms)", 250, 100..1000)

    private var last = 0L
    private val tagged = HashSet<Long>()

    // ---- datos de armadura ----
    private val maxDur = mapOf(
        "leather" to intArrayOf(55, 80, 75, 65),
        "chainmail" to intArrayOf(165, 240, 225, 195),
        "iron" to intArrayOf(165, 240, 225, 195),
        "golden" to intArrayOf(77, 112, 105, 91),
        "diamond" to intArrayOf(363, 528, 495, 429),
        "netherite" to intArrayOf(407, 592, 555, 481),
        "turtle" to intArrayOf(275, 0, 0, 0)
    )
    private val partIds = listOf("_helmet", "_chestplate", "_leggings", "_boots")
    private val partLetter = listOf("H", "C", "L", "B")

    private fun material(id: String): String? = maxDur.keys.firstOrNull { id.contains(it) }

    private fun matCode(m: String) = when (m) {
        "netherite" -> "§5"; "diamond" -> "§b"; "iron" -> "§f"; "golden" -> "§6"
        "chainmail" -> "§7"; "leather" -> "§c"; else -> "§a"
    }

    private fun matColor(m: String) = when (m) {
        "netherite" -> Color(0xFFB07CFF); "diamond" -> Color(0xFF5CE6E0); "iron" -> Color(0xFFE6E8EC)
        "golden" -> Color(0xFFFFD84D); "chainmail" -> Color(0xFFA0A4AA); "leather" -> Color(0xFFD98B4F)
        else -> Color(0xFF7BE07B)
    }

    /** % de durabilidad restante (0..100) o -1 si no se conoce. */
    private fun durPercent(item: ItemData, part: Int): Int {
        val id = item.definition?.identifier ?: return -1
        val m = material(id) ?: return -1
        val max = maxDur[m]?.getOrNull(part) ?: 0
        if (max <= 0) return -1
        return (((max - item.damage).coerceAtLeast(0)) * 100 / max).coerceIn(0, 100)
    }

    private fun durCode(p: Int) = when { p < 0 -> "§7"; p >= 66 -> "§a"; p >= 33 -> "§e"; else -> "§c" }

    private fun armorItems(inv: com.retrivedmods.wclient.game.inventory.EntityInventory): List<ItemData> =
        listOf(inv.helmet, inv.chestplate, inv.leggings, inv.boots)

    private fun armorLine(items: List<ItemData>): String = items.withIndex().joinToString(" ") { (i, it) ->
        if (it == ItemData.AIR) "§8${partLetter[i]}-"
        else {
            val id = it.definition?.identifier ?: ""
            val p = durPercent(it, i)
            matCode(material(id) ?: "") + partLetter[i] + durCode(p) + (if (p >= 0) "$p" else "?")
        }
    }

    private fun prettyItem(item: ItemData): String {
        if (item == ItemData.AIR) return ""
        return (item.definition?.identifier ?: "").removePrefix("minecraft:").replace('_', ' ')
    }

    private fun baseName(e: Player): String {
        val m = e.metadata[EntityDataTypes.NAME] as? String
        if (!m.isNullOrBlank()) return m
        if (e.username.isNotBlank()) return e.username
        return session.level.playerMap[e.uuid]?.name?.toString().orEmpty()
    }

    private fun sendName(e: Entity, text: String) {
        val md = EntityDataMap()
        md.put(EntityDataTypes.NAME, text)
        md.put(EntityDataTypes.NAMETAG_ALWAYS_SHOW, 1.toByte())
        session.clientBound(SetEntityDataPacket().apply {
            runtimeEntityId = e.runtimeEntityId
            this.metadata = md
        })
    }

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        val pk = interceptablePacket.packet
        // Mantener al dia armadura/mano de los rivales (igual que hace el ESP).
        if (pk is MobArmorEquipmentPacket || pk is MobEquipmentPacket) {
            val id = if (pk is MobArmorEquipmentPacket) pk.runtimeEntityId else (pk as MobEquipmentPacket).runtimeEntityId
            if (id != session.localPlayer.runtimeEntityId) session.level.entityMap[id]?.inventory?.onPacketBound(pk)
            return
        }
        if (pk !is PlayerAuthInputPacket) return
        val now = System.currentTimeMillis()
        if (now - last < interval) return
        last = now

        val lp = session.localPlayer
        val health = lp.attributes[Attribute.HEALTH]?.value ?: 20f

        if (selfTag) {
            val name = if (selfText == "Hidden") "" else "§b§l$selfText §r§f" +
                (lp.username.ifBlank { session.level.playerMap[lp.uuid]?.name?.toString().orEmpty() })
            val hp = "§c❤ §f${"%.1f".format(health)}"
            val arm = if (showArmor) "\n" + armorLine(armorItems(lp.inventory)) else ""
            sendName(lp, "$name  $hp$arm")
            tagged.add(lp.runtimeEntityId)
        }

        if (othersTags) {
            for (e in session.level.entityMap.values) {
                if (e !is Player || e === lp || e is LocalPlayer) continue
                val name = baseName(e)
                if (name.isBlank()) continue
                val dx = e.posX - lp.posX; val dy = e.posY - lp.posY; val dz = e.posZ - lp.posZ
                val dist = sqrt(dx * dx + dy * dy + dz * dz)
                val sb = StringBuilder("§f$name")
                if (showDistance) sb.append(" §7${"%.0f".format(dist)}m")
                if (showArmor) sb.append("\n").append(armorLine(armorItems(e.inventory)))
                if (showHeld) {
                    val held = prettyItem(e.inventory.hand)
                    if (held.isNotEmpty()) sb.append("\n§8» §7").append(held)
                }
                sendName(e, sb.toString())
                tagged.add(e.runtimeEntityId)
            }
        }

        if (statusHud) {
            val rows = ArrayList<StatusHudOverlay.Row>()
            rows.add(StatusHudOverlay.Row("❤ ${"%.1f".format(health)}", Color(0xFFFF6B6B)))
            val items = armorItems(lp.inventory)
            val names = listOf("Helmet", "Chest", "Legs", "Boots")
            for (i in 0 until 4) {
                val it = items[i]
                if (it == ItemData.AIR) { rows.add(StatusHudOverlay.Row("${names[i]}: -", Color(0xFF6B6F76))); continue }
                val m = material(it.definition?.identifier ?: "") ?: ""
                val p = durPercent(it, i)
                rows.add(StatusHudOverlay.Row("${names[i]}: ${if (p >= 0) "$p%" else "?"}", matColor(m)))
            }
            var totems = 0
            for (i in 0 until 36) if (lp.inventory.content[i].definition?.identifier == "minecraft:totem_of_undying") totems += lp.inventory.content[i].count
            if (lp.inventory.offhand.definition?.identifier == "minecraft:totem_of_undying") totems += lp.inventory.offhand.count
            rows.add(StatusHudOverlay.Row("Totems: $totems", Color(0xFFFFD84D)))
            StatusHudOverlay.update(rows)
            StatusHudOverlay.setEnabled(true)
        } else {
            StatusHudOverlay.setEnabled(false)
        }
    }

    override fun onDisabled() {
        super.onDisabled()
        StatusHudOverlay.setEnabled(false)
        if (!isSessionCreated) return
        // Restaura los nombres originales
        for (id in tagged) {
            val e = session.level.entityMap[id] ?: (if (id == session.localPlayer.runtimeEntityId) session.localPlayer else null) ?: continue
            val orig = (e.metadata[EntityDataTypes.NAME] as? String)
                ?: (e as? Player)?.username.orEmpty()
            val md = EntityDataMap()
            md.put(EntityDataTypes.NAME, orig)
            session.clientBound(SetEntityDataPacket().apply { runtimeEntityId = e.runtimeEntityId; metadata = md })
        }
        tagged.clear()
    }

    override fun onDisconnect(reason: String) {
        StatusHudOverlay.setEnabled(false)
        tagged.clear()
    }
}

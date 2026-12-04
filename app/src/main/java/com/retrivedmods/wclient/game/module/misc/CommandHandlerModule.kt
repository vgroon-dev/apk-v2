package com.retrivedmods.wclient.game.module.misc

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import com.retrivedmods.wclient.game.ModuleManager
import com.retrivedmods.wclient.game.friend.FriendManager
import com.retrivedmods.wclient.game.entity.Player
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginData
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginType
import org.cloudburstmc.protocol.bedrock.packet.CommandRequestPacket
import org.cloudburstmc.protocol.bedrock.packet.TextPacket
import java.util.UUID

class CommandHandlerModule : Module("command_handler", ModuleCategory.Misc, true) {

    private val prefix = "."

    private companion object {
        const val FRIEND_ADDED_MESSAGE = "RNK Client: seni friend listeme ekledim :>"
        const val FRIEND_REMOVED_MESSAGE = "RNK Client: seni friend listemden cikardim"
    }

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return

        val packet = interceptablePacket.packet

        // `/msg <grupo> texto` -> mensaje de grupo
        if (packet is CommandRequestPacket && GroupChat.enabled && GroupChat.members.isNotEmpty()) {
            val cmd = packet.command
            // `/msg <nombre-del-grupo> texto`
            GroupChat.parseGroupCommand(cmd)?.let { text ->
                interceptablePacket.intercept()
                GroupChat.send(session, myName(), text)
                return
            }
            // `/msg <miembro> texto` -> a todo el grupo (si Broadcast esta activo)
            if (GroupChat.broadcast) {
                val m = Regex("^/(?:msg|w|tell)\\s+\"?([^\"\\s]+)\"?\\s+(.+)$", RegexOption.IGNORE_CASE).find(cmd.trim())
                if (m != null && GroupChat.isMember(m.groupValues[1])) {
                    interceptablePacket.intercept()
                    GroupChat.send(session, myName(), m.groupValues[2], echo = false)
                    return
                }
            }
        }

        if (packet !is TextPacket) return

        val message = packet.message.toString()
        if (!message.startsWith(prefix)) {
            // Susurro entrante de un miembro del grupo: mostrarlo y reenviarlo a los demas.
            if (GroupChat.enabled && GroupChat.members.isNotEmpty()) {
                GroupChat.parseIncoming(packet)?.let { (who, body) -> GroupChat.onIncoming(session, who, body) }
            }
            return
        }

        interceptablePacket.intercept()

        val args = message.substring(prefix.length).split(" ")
        val command = args[0].lowercase()

        when (command) {

            "help" -> displayHelp(args.getOrNull(1))

            "friend", "f" -> handleFriendCommand(args)

            "replay" -> handleReplayCommand(args)

            "g", "group" -> handleGroupCommand(args)

            "gc" -> {
                val text = args.drop(1).joinToString(" ")
                if (text.isBlank()) usage(".gc <mensaje>")
                else if (GroupChat.members.isEmpty()) session.displayClientMessage("§cGrupo vacio. Usa .g add <nombre>")
                else GroupChat.send(session, myName(), text)
            }

            "fast", "fc" -> handleFastCommand(args)

            "k" -> runFast(args.getOrNull(1) ?: return usage(".k <clave>"))

            else -> toggleModule(command)
        }
    }


    private fun handleFriendCommand(args: List<String>) {

        if (args.size < 2) {
            usage()
            return
        }

        when (args[1].lowercase()) {

            "add" -> {
                val query = args.getOrNull(2) ?: return usage(".f add <name>")
                val (uuid, name) = findPlayerByPartial(query) ?: return notFound(query)

                if (FriendManager.isFriend(uuid)) {
                    session.displayClientMessage("§e$name §cis already in your friend list.")
                    return
                }

                FriendManager.addFriend(uuid, name)
                session.displayClientMessage("§aAdded §f$name §aas friend.")
                // Aviso privado (susurro) al jugador agregado, como en KiwiMods.
                sendWhisper(name, FRIEND_ADDED_MESSAGE)
            }

            "remove" -> {
                val query = args.getOrNull(2) ?: return usage(".f remove <name>")
                val (uuid, name) = findFriendByPartial(query) ?: run {
                    session.displayClientMessage("§cNo friend matching \"§f$query§c\" found.")
                    return
                }

                FriendManager.removeFriend(uuid)
                session.displayClientMessage("§eRemoved §f$name §efrom friend list.")
                sendWhisper(name, FRIEND_REMOVED_MESSAGE)
            }

            "list" -> {
                val friends = FriendManager.getFriends()
                if (friends.isEmpty()) {
                    session.displayClientMessage("§7Friend list is empty")
                    return
                }

                session.displayClientMessage("§l§bFriends §7(${friends.size}):")
                friends.forEach { uuid ->
                    val name = session.level.playerMap[uuid]?.name?.toString() ?: uuid.toString()
                    session.displayClientMessage("§7- §f$name")
                }
            }

            "clear" -> {
                FriendManager.clear()
                session.displayClientMessage("§cFriend list cleared.")
            }

            else -> usage()
        }
    }

    private fun resolveUsername(player: Player): String {
        if (player.username.isNotBlank()) return player.username
        return session.level.playerMap[player.uuid]?.name?.toString().orEmpty()
    }

    /**
     * Busca por nombre parcial como KiwiMods: primero los jugadores cercanos (empieza por, luego
     * contiene, el mas cercano primero) y, si no hay, cualquier jugador de la lista del servidor.
     */
    private fun findPlayerByPartial(query: String): Pair<UUID, String>? {
        val q = query.lowercase()
        val lp = session.localPlayer
        val nearby = session.level.entityMap.values
            .filterIsInstance<Player>()
            .filter { it !== lp && it.uuid != lp.uuid }
            .sortedBy { it.distanceSq(lp) }
            .map { it.uuid to resolveUsername(it) }
            .filter { it.second.isNotBlank() }

        nearby.firstOrNull { it.second.lowercase().startsWith(q) }?.let { return it }
        nearby.firstOrNull { it.second.lowercase().contains(q) }?.let { return it }

        val listed = session.level.playerMap.entries
            .filter { it.key != lp.uuid }
            .mapNotNull { e -> e.value.name?.toString()?.takeIf { it.isNotBlank() }?.let { e.key to it } }

        listed.firstOrNull { it.second.lowercase().startsWith(q) }?.let { return it }
        return listed.firstOrNull { it.second.lowercase().contains(q) }
    }

    private fun findFriendByPartial(query: String): Pair<UUID, String>? {
        val q = query.lowercase()
        val named = FriendManager.getFriends().mapNotNull { uuid ->
            session.level.playerMap[uuid]?.name?.toString()?.takeIf { it.isNotBlank() }?.let { uuid to it }
        }
        named.firstOrNull { it.second.lowercase().startsWith(q) }?.let { return it }
        return named.firstOrNull { it.second.lowercase().contains(q) }
    }

    private fun sendWhisper(targetName: String, message: String) {
        val lp = session.localPlayer
        val packet = CommandRequestPacket()
        packet.command = "/msg $targetName $message"
        packet.commandOriginData = CommandOriginData(
            CommandOriginType.PLAYER, lp.uuid, "", lp.runtimeEntityId
        )
        packet.setInternal(false)
        packet.version = 0
        session.serverBound(packet)
    }

    private fun displayHelp(category: String?) {
        session.displayClientMessage(
            """
            §l§c[WClient] §r§7Commands:
            §f.help <category> §7- Show modules
            §f.f §7- Manage friends (.f add/remove/list/clear)
            §f.<module> §7- Toggle module
            """.trimIndent()
        )

        if (category == null) {
            ModuleCategory.entries.forEach { displayCategory(it) }
            return
        }

        try {
            displayCategory(ModuleCategory.valueOf(category.uppercase()))
        } catch (_: Exception) {
            session.displayClientMessage("§cInvalid category")
        }
    }

    private fun displayCategory(category: ModuleCategory) {
        val modules = ModuleManager.modules.filter {
            it.category == category && !it.private
        }

        if (modules.isEmpty()) return

        session.displayClientMessage("§l§b${category.name}:")
        modules.chunked(3).forEach { row ->
            session.displayClientMessage(
                row.joinToString("   ") {
                    val s = if (it.isEnabled) "§a✔" else "§c✘"
                    "$s §f${it.name}"
                }
            )
        }
    }

    private fun handleReplayCommand(args: List<String>) {
        val replay = ModuleManager.modules.find { it is ReplayModule } as? ReplayModule
            ?: return session.displayClientMessage("§cReplay module not found")

        when (args.getOrNull(1)?.lowercase()) {
            "record" -> replay.startRecording()
            "play" -> replay.startPlayback()
            "stop" -> {
                replay.stopRecording()
                replay.stopPlayback()
            }
            "save" -> replay.saveReplay(args.getOrNull(2) ?: return)
            "load" -> replay.loadReplay(args.getOrNull(2) ?: return)
            else -> session.displayClientMessage("§7.replay record | play | stop | save | load")
        }
    }

    private fun myName(): String {
        val lp = session.localPlayer
        return lp.username.ifBlank { session.level.playerMap[lp.uuid]?.name?.toString().orEmpty() }
            .ifBlank { "me" }
    }

    private fun handleGroupCommand(args: List<String>) {
        when (args.getOrNull(1)?.lowercase()) {
            "add" -> {
                val q = args.getOrNull(2) ?: return usage(".g add <nombre>")
                val (_, name) = findPlayerByPartial(q) ?: return notFound(q)
                if (GroupChat.isMember(name)) return session.displayClientMessage("§e$name ya esta en el grupo")
                GroupChat.members.add(name)
                session.displayClientMessage("§aGrupo: §f$name §aagregado (${GroupChat.members.size})")
            }
            "remove", "rm" -> {
                val q = args.getOrNull(2) ?: return usage(".g remove <nombre>")
                val m = GroupChat.members.firstOrNull { it.lowercase().contains(q.lowercase()) }
                    ?: return session.displayClientMessage("§cNo esta en el grupo: §f$q")
                GroupChat.members.remove(m)
                session.displayClientMessage("§eGrupo: §f$m §equitado")
            }
            null, "info", "list" -> GroupChat.info(session, myName())
            "name" -> {
                val n = args.getOrNull(2) ?: return usage(".g name <nombre>")
                GroupChat.name = n.lowercase()
                session.displayClientMessage("§aGrupo renombrado: §f${GroupChat.name} §7(usa /msg ${GroupChat.name} hola)")
            }
            "clear" -> { GroupChat.members.clear(); session.displayClientMessage("§cGrupo vaciado") }
            "on", "off" -> {
                GroupChat.enabled = args[1].lowercase() == "on"
                session.displayClientMessage("§7Grupo: " + if (GroupChat.enabled) "§aACTIVO" else "§cAPAGADO")
            }
            "history", "h" -> {
                val n = args.getOrNull(2)?.toIntOrNull() ?: return usage(".g history <1-5>")
                GroupChat.historyLines = n.coerceIn(1, 5)
                session.displayClientMessage("§7Lineas que se reenvian juntas: §f${GroupChat.historyLines}")
            }
            "me" -> {
                val l = args.getOrNull(2) ?: return usage(".g me <etiqueta>")
                GroupChat.myLabel = l
                session.displayClientMessage("§7Apareces como: §f$l §7(tu nombre real no se envia)")
            }
            "broadcast" -> {
                GroupChat.broadcast = !GroupChat.broadcast
                session.displayClientMessage("§7/msg <miembro> -> todo el grupo: §f${GroupChat.broadcast}")
            }
            "sender" -> {
                GroupChat.showSender = !GroupChat.showSender
                session.displayClientMessage("§7Anteponer nombre al reenviar: §f${GroupChat.showSender}")
            }
            "relay" -> {
                GroupChat.relay = !GroupChat.relay
                session.displayClientMessage("§7Reenviar respuestas a los demas: §f${GroupChat.relay}")
            }
            else -> usage(".g add <n> | remove <n> | list | clear | relay   ·   .gc <mensaje>")
        }
    }

    private fun handleFastCommand(args: List<String>) {
        when (args.getOrNull(1)?.lowercase()) {
            "add" -> {
                val key = args.getOrNull(2) ?: return usage(".fast add <clave> <texto o /comando>")
                val text = args.drop(3).joinToString(" ")
                if (text.isBlank()) return usage(".fast add <clave> <texto o /comando>")
                FastCommands.add(key, text)
                session.displayClientMessage("§aGuardado: §f.$key §7-> §f$text")
            }
            "remove", "del" -> {
                val key = args.getOrNull(2) ?: return usage(".fast remove <clave>")
                session.displayClientMessage(if (FastCommands.remove(key)) "§eBorrado: $key" else "§cNo existe: $key")
            }
            "list" -> {
                FastCommands.load()
                if (FastCommands.map.isEmpty()) session.displayClientMessage("§7Sin comandos rapidos")
                FastCommands.map.forEach { (k, v) -> session.displayClientMessage("§f.$k §7-> §f$v") }
            }
            else -> usage(".fast add <clave> <texto> | remove <clave> | list   ·   .k <clave>  o  .<clave>")
        }
    }

    private fun runFast(key: String): Boolean {
        val text = FastCommands.get(key) ?: return false
        session.sendCommandOrChat(text)
        return true
    }

    private fun toggleModule(name: String) {
        val module = ModuleManager.modules.find {
            it.name.equals(name, true)
        }

        if (module != null && !module.private) {
            module.isEnabled = !module.isEnabled
        } else if (runFast(name)) {
            // comando rapido ejecutado
        } else {
            session.displayClientMessage("§cModule not found: §f$name")
        }
    }

    private fun usage(msg: String = ".friend add <name> | remove <name> | list | clear") {
        session.displayClientMessage("§cUsage: $msg")
    }

    private fun notFound(name: String) {
        session.displayClientMessage("§cPlayer not found: §f$name")
    }
}

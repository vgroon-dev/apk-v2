package com.retrivedmods.wclient.game.module.misc

import com.retrivedmods.wclient.application.AppContext
import com.retrivedmods.wclient.game.GameSession
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginData
import org.cloudburstmc.protocol.bedrock.data.command.CommandOriginType
import org.cloudburstmc.protocol.bedrock.packet.CommandRequestPacket
import org.cloudburstmc.protocol.bedrock.packet.TextPacket
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Lleva un comando "/..." o un mensaje de chat al servidor. */
fun GameSession.sendCommandOrChat(text: String) {
    if (text.startsWith("/")) {
        val lp = localPlayer
        serverBound(CommandRequestPacket().apply {
            command = text
            commandOriginData = CommandOriginData(CommandOriginType.PLAYER, lp.uuid, "", lp.runtimeEntityId)
            setInternal(false)
            version = 0
        })
    } else {
        serverBound(TextPacket().apply {
            type = TextPacket.Type.CHAT
            sourceName = ""
            message = text
            xuid = ""
            platformChatId = ""
            needsTranslation = false
        })
    }
}

/**
 * Chat de grupo por susurros (/msg). Tu envias con `.gc <mensaje>` y se susurra a cada miembro;
 * cuando un miembro te susurra, se muestra como grupo y se reenvia a los demas miembros.
 * Los miembros NO necesitan el cliente: solo reciben susurros con el prefijo [RNK Group].
 */
object GroupChat {
    val members = mutableListOf<String>()
    var relay = true
    /** Nombre del grupo: tambien funciona `/msg <nombre> mensaje` (o /w, /tell) para escribirle al grupo. */
    var name = "rnk"

    const val TAG = "[RNK Group]"

    private fun q(n: String) = if (n.contains(' ')) "\"$n\"" else n

    fun whisper(session: GameSession, member: String, text: String) =
        session.sendCommandOrChat("/msg ${q(member)} $text")

    /** true: un `/msg <miembro> texto` tuyo se envia a TODO el grupo (los mensajes salen limpios, sin prefijo). */
    var broadcast = true
    /** true: al reenviar la respuesta de un miembro a los demas se antepone su nombre ("kilic: texto"). */
    var showSender = true
    /** Interruptor del grupo (.g on / .g off): apagado no intercepta ni reenvia nada. */
    var enabled = true
    /** Cuantas lineas recientes (incluida la nueva) se reenvian juntas a los demas. */
    var historyLines = 3
    /** Como apareces tu en el historial que ven los demas (no se envia tu nombre real). */
    var myLabel = "RNK"
    private val history = ArrayDeque<String>()

    private fun remember(line: String) {
        history.addLast(line)
        while (history.size > 10) history.removeFirst()
    }

    private fun recent(): String {
        val joined = history.takeLast(historyLines.coerceIn(1, 5)).joinToString(" | ")
        return if (joined.length > 230) joined.takeLast(230) else joined
    }

    /** Los susurros salen EXACTAMENTE como `/msg <jugador> <texto>`: sin tag, sin tu nombre, sin nombre de grupo. */
    fun send(session: GameSession, me: String, text: String, echo: Boolean = true) {
        if (echo) session.displayClientMessage(line(me, text, mine = true))
        remember("$myLabel > $text")
        members.forEach { whisper(session, it, text) }
    }

    /** Linea de chat de grupo con estilo: [RNK Group] nombre » mensaje */
    fun line(who: String, text: String, mine: Boolean): String =
        "§8[§b§lRNK§r §3Group§8] " + (if (mine) "§a" else "§b") + who + " §8» §f" + text

    fun info(session: GameSession, me: String) {
        val online = session.level.playerMap.values.mapNotNull { it.name?.toString() }
        session.displayClientMessage("§8§m        §r §b§lRNK Group §7\"$name\" §8§m        ")
        session.displayClientMessage("§a● §f$me §7(tu)")
        members.forEach { m ->
            val on = online.any { it.equals(m, true) }
            session.displayClientMessage((if (on) "§a● " else "§7○ ") + "§f$m" + if (on) "" else " §8(no visible)")
        }
        session.displayClientMessage("§7.gc <msg>  ·  /msg $name <msg>  ·  .g add/remove/on/off/history/me/relay/clear")
    }

    /** Si el comando es `/msg <nombre-del-grupo> texto` devuelve el texto. */
    fun parseGroupCommand(cmd: String): String? {
        val m = Regex("^/(?:msg|w|tell)\\s+\"?${Regex.escape(name)}\"?\\s+(.+)$", RegexOption.IGNORE_CASE).find(cmd.trim())
        return m?.groupValues?.get(1)
    }

    fun isMember(name: String) = members.any { it.equals(name, true) }

    /** Devuelve (remitente, mensaje) si el texto es un susurro entrante, si no null. */
    fun parseIncoming(p: TextPacket): Pair<String, String>? {
        val params = p.parameters
        if (params != null && params.size >= 2 && p.message.contains("message", true)) {
            return params[0].trim() to params[1].trim()
        }
        val raw = p.message.replace(Regex("§."), "").trim()
        Regex("^\\[?(.+?)\\]? whispers(?: to you)?:? (.*)$", RegexOption.IGNORE_CASE).find(raw)
            ?.let { return it.groupValues[1] to it.groupValues[2] }
        Regex("^\\[(.+?) ?(?:->|=>|>) ?(?:me|you)\\] (.*)$", RegexOption.IGNORE_CASE).find(raw)
            ?.let { return it.groupValues[1] to it.groupValues[2] }
        return null
    }

    fun onIncoming(session: GameSession, sender: String, body: String) {
        if (!isMember(sender)) return
        session.displayClientMessage(line(sender, body, mine = false))
        remember("$sender > $body")
        if (relay) {
            // Los demas reciben "wedged > tamam | Killjoy > ne zaman | Pyr > xplionda gelsin" (ultimas lineas juntas).
            val payload = if (showSender) recent() else body
            members.filter { !it.equals(sender, true) }.forEach { whisper(session, it, payload) }
        }
    }
}

/** Comandos rapidos del usuario: `.fast add <clave> <texto o /comando>`; se lanzan con `.k <clave>` o `.<clave>`. */
object FastCommands {
    val map = linkedMapOf<String, String>()
    /** Sube cada vez que cambia la lista (para que los botones en pantalla se redibujen). */
    var rev by mutableIntStateOf(0)
    private var loaded = false

    private fun file(): File? {
        if (!AppContext.isInitialized) return null
        val dir = AppContext.instance.filesDir.resolve("configs"); dir.mkdirs()
        return dir.resolve("fast_commands.txt")
    }

    fun load() {
        if (loaded) return
        loaded = true
        val f = file() ?: return
        if (!f.exists()) { map["ez"] = "EZZZZZ RUNN"; return }
        runCatching {
            f.readLines().forEach { l ->
                val i = l.indexOf('\t')
                if (i > 0) map[l.substring(0, i)] = l.substring(i + 1)
            }
        }
    }

    private fun save() {
        runCatching { file()?.writeText(map.entries.joinToString("\n") { "${it.key}\t${it.value}" }) }
    }

    fun add(key: String, text: String) { load(); map[key.lowercase()] = text; save(); rev++ }
    fun remove(key: String): Boolean { load(); val r = map.remove(key.lowercase()) != null; save(); rev++; return r }
    fun get(key: String): String? { load(); return map[key.lowercase()] }
}

package com.retrivedmods.wclient.game.module.misc

import com.retrivedmods.wclient.game.InterceptablePacket
import com.retrivedmods.wclient.game.Module
import com.retrivedmods.wclient.game.ModuleCategory
import org.cloudburstmc.protocol.bedrock.packet.TextPacket
import kotlin.random.Random

/** Base: reescribe los mensajes de chat que TU escribes. Ignora comandos (. / !) y mensajes vacios. */
abstract class ChatRewriteBase(name: String) : Module(name, ModuleCategory.Misc) {

    protected abstract fun rewrite(message: String): String

    override fun beforePacketBound(interceptablePacket: InterceptablePacket) {
        if (!isEnabled) return
        val packet = interceptablePacket.packet as? TextPacket ?: return
        if (packet.type != TextPacket.Type.CHAT) return
        val msg = packet.message ?: return
        if (msg.isBlank() || msg.startsWith("/") || msg.startsWith(".") || msg.startsWith("!")) return
        val out = rewrite(msg.toString())
        if (out == msg) return
        // El relay reenvia los bytes originales: se manda un paquete nuevo y se descarta el original.
        val copy = TextPacket()
        copy.type = packet.type
        copy.needsTranslation = false
        copy.sourceName = packet.sourceName
        copy.message = out
        copy.xuid = packet.xuid
        copy.platformChatId = packet.platformChatId
        session.serverBound(copy)
        interceptablePacket.intercept()
    }
}

/** Chat Prefix: pone "> " (greentext) al inicio de lo que escribes. */
class ChatPrefixModule : ChatRewriteBase("Chat Prefix") {
    private val prefix by stringValue("Prefix", ">", listOf())
    private val space by boolValue("Space After Prefix", true)

    override fun rewrite(message: String): String {
        val p = prefix.ifEmpty { ">" }
        return if (message.startsWith(p)) message else if (space) "$p $message" else "$p$message"
    }
}

/** Chat Suffix: pone "| RNK Client" al final y, si quieres, una palabra al azar despues. */
class ChatSuffixModule : ChatRewriteBase("Chat Suffix") {
    private val clientName by stringValue("Client Text", "RNK Client", listOf())
    private val randomTail by boolValue("Random Tail", true)

    private val tails = listOf(
        "ez", "gg", "op", "wp", "clean", "next", "hvh", "sweaty", "cooked", "locked in", "no cap", "built different"
    )

    override fun rewrite(message: String): String {
        val tail = if (randomTail) " | " + tails[Random.nextInt(tails.size)] else ""
        return "$message | $clientName$tail"
    }
}

/**
 * Chat Random: cada mensaje usa un formato distinto (15 plantillas); el nombre del cliente
 * a veces va antes y a veces despues del mensaje, con una palabra al azar de relleno.
 */
class ChatRandomModule : ChatRewriteBase("Chat Random") {
    private val clientName by stringValue("Client Text", "RNK Client", listOf())

    private val words = listOf("ez", "gg", "op", "wp", "clean", "next", "hvh", "sweaty", "cooked", "locked in", "no cap", "w")

    override fun rewrite(message: String): String {
        val c = clientName
        val r = words[Random.nextInt(words.size)]
        return when (Random.nextInt(15)) {
            0 -> "$message | $c"
            1 -> "$message | $c | $r"
            2 -> "$message / $r / $c"
            3 -> "[$c] $message"
            4 -> "$c | $message"
            5 -> "$message ~ $c ~ $r"
            6 -> "$message » $c"
            7 -> "$r | $message | $c"
            8 -> "($c) $message"
            9 -> "$message :: $c :: $r"
            10 -> "$c » $message » $r"
            11 -> "$message • $c • $r"
            12 -> "$message // $c"
            13 -> "$r / $message / $c"
            else -> "$message ✦ $r ✦ $c"
        }
    }
}

/**
 * RNK Chat: todo en uno. Ejemplo: "la gel adam burda" ->
 * "> la gel adam burda | RNK Client /oaneisndikejd9928/"
 * (prefijo ">", nombre del cliente y un texto aleatorio entre barras).
 */
class RnkChatModule : ChatRewriteBase("RNK Chat") {
    private val usePrefix by boolValue("Prefix >", true)
    private val prefix by stringValue("Prefix", ">", listOf())
    private val useSuffix by boolValue("Suffix", true)
    private val clientName by stringValue("Client Text", "RNK Client", listOf())
    private val randomJunk by boolValue("Random Text", true)
    private val junkMin by intValue("Random Min Length", 8, 3..30)
    private val junkMax by intValue("Random Max Length", 16, 3..30)

    private val chars = "abcdefghijklmnopqrstuvwxyz0123456789"

    override fun rewrite(message: String): String {
        var out = message
        if (usePrefix) {
            val p = prefix.ifEmpty { ">" }
            if (!out.startsWith(p)) out = "$p $out"
        }
        if (useSuffix) {
            out += " | $clientName"
            if (randomJunk) {
                val lo = minOf(junkMin, junkMax)
                val hi = maxOf(junkMin, junkMax)
                val len = Random.nextInt(lo, hi + 1)
                val junk = buildString { repeat(len) { append(chars[Random.nextInt(chars.length)]) } }
                out += " /$junk/"
            }
        }
        return out
    }
}

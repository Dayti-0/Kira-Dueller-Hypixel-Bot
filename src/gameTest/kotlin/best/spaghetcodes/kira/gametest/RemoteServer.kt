package best.spaghetcodes.kira.gametest

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Un serveur distant réduit au minimum : il laisse entrer le joueur dans un monde vide, note ce qu'il écrit,
 * et coupe la connexion quand l'essai le demande. Celui du jeu ne convient pas : il s'arrête dès que le
 * joueur le quitte.
 *
 * Il parle lui-même le protocole de Minecraft 1.8 : https://minecraft.wiki/w/Protocol?oldid=2772100
 */
class RemoteServer(private val port: Int = 25_599) {

    val address = "127.0.0.1:$port"

    /** Nombre de fois où le joueur est entré. */
    @Volatile var logins = 0
        private set

    /** Nombre de parties demandées. */
    val requests: Int
        get() = messages.count { it.startsWith("/play") }

    private val messages = CopyOnWriteArrayList<String>()
    private var door: ServerSocket? = null
    @Volatile private var visit: Visit? = null

    fun open() {
        val door = ServerSocket(port, 5, InetAddress.getByName("127.0.0.1"))
        this.door = door
        background { while (true) visit = Visit(door.accept()) }
    }

    /** Coupe la connexion sans prévenir. */
    fun cut() {
        visit?.close()
    }

    /** Arrêt complet : plus personne ne peut entrer. */
    fun close() {
        door?.close()
        cut()
    }

    fun kick(reason: String) {
        visit?.send(DISCONNECT) { writeText(json(reason)) }
    }

    fun say(line: String) {
        visit?.send(CHAT_LINE) { writeText(json(line)); writeByte(0) }
    }

    private inner class Visit(private val socket: Socket) {
        private val input = DataInputStream(socket.getInputStream().buffered())

        init {
            background(::serve)
        }

        fun close() = socket.close()

        private fun serve() {
            receive()
            val name = receive().second.readText()
            send(LOGIN_SUCCESS) {
                writeText(UUID.nameUUIDFromBytes(name.toByteArray()).toString())
                writeText(name)
            }
            send(JOIN_GAME) {
                writeInt(1)
                // Mode survie, monde normal, paisible, 100 places
                write(byteArrayOf(0, 0, 0, 100))
                writeText("flat")
                writeBoolean(false)
            }
            send(POSITION) {
                for (coordinate in listOf(0.5, 64.0, 0.5)) writeDouble(coordinate)
                repeat(2) { writeFloat(0f) }
                writeByte(0)
            }
            logins++
            // Sans nouvelles pendant 30 s, le jeu se croirait déconnecté
            background { while (true) { Thread.sleep(5000); send(KEEP_ALIVE) { writeByte(1) } } }
            while (true) {
                val (id, content) = receive()
                if (id == CHAT_MESSAGE) messages += content.readText()
            }
        }

        private fun receive(): Pair<Int, DataInputStream> {
            val content = ByteArray(input.readVarInt()).also(input::readFully).inputStream().let(::DataInputStream)
            return content.readVarInt() to content
        }

        @Synchronized
        fun send(id: Int, write: DataOutputStream.() -> Unit) {
            val packet = ByteArrayOutputStream()
            DataOutputStream(packet).run { writeVarInt(id); write() }
            val frame = ByteArrayOutputStream()
            DataOutputStream(frame).run { writeVarInt(packet.size()); write(packet.toByteArray()) }
            socket.getOutputStream().write(frame.toByteArray())
        }
    }

    private companion object {
        // Numéros des messages, dans la version 1.8 du protocole
        const val LOGIN_SUCCESS = 0x02
        const val KEEP_ALIVE = 0x00
        const val JOIN_GAME = 0x01
        const val POSITION = 0x08
        const val CHAT_LINE = 0x02
        const val DISCONNECT = 0x40
        const val CHAT_MESSAGE = 0x01

        fun json(text: String) = "{\"text\":\"$text\"}"

        /** S'arrête de lui-même quand la connexion est fermée. */
        fun background(action: () -> Unit) {
            thread(isDaemon = true) { try { action() } catch (_: IOException) {} }
        }

        fun DataInputStream.readVarInt(): Int {
            var value = 0
            for (shift in 0..28 step 7) {
                val byte = readUnsignedByte()
                value = value or (byte and 0x7F shl shift)
                if (byte < 0x80) break
            }
            return value
        }

        fun DataOutputStream.writeVarInt(value: Int) {
            var left = value
            while (left > 0x7F) {
                writeByte(left and 0x7F or 0x80)
                left = left ushr 7
            }
            writeByte(left)
        }

        fun DataInputStream.readText() = String(ByteArray(readVarInt()).also(::readFully))

        fun DataOutputStream.writeText(text: String) {
            val bytes = text.toByteArray()
            writeVarInt(bytes.size)
            write(bytes)
        }
    }
}

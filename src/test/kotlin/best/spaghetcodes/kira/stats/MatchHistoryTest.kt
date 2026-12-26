package best.spaghetcodes.kira.stats

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.GregorianCalendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MatchHistoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "Kira/history.csv") }
    private val evening = GregorianCalendar(2026, 11, 24, 21, 5, 9).timeInMillis

    private fun game(mode: String, won: Boolean = true) = GameRecord(evening, mode, won, 83_000, "Rival")

    @Test
    fun `each game adds one line below the header`() {
        val history = MatchHistory(file)

        history.add(game("Sumo"))
        history.add(GameRecord(evening, "Classic", won = false, byBot = false))

        assertEquals(
            listOf(
                "\uFEFFdate;heure;mode;résultat;durée;adversaire;joueur",
                "2026-12-24;21:05:09;Sumo;victoire;1:23;Rival;bot",
                "2026-12-24;21:05:09;Classic;défaite;;;moi",
            ),
            file.readLines()
        )
    }

    @Test
    fun `games are read back after a restart`() {
        val games = listOf(game("OP"), GameRecord(evening, "Bow", won = false, durationMs = null, opponent = null, byBot = false))
        games.forEach(MatchHistory(file)::add)

        assertEquals(games, MatchHistory(file).load())
    }

    @Test
    fun `a file from the previous version is continued with the new columns`() {
        file.parentFile.mkdirs()
        file.writeText("\uFEFFdate;heure;mode;résultat\r\n2026-12-24;21:05:09;Sumo;victoire\r\n")

        val history = MatchHistory(file)
        assertEquals(listOf(GameRecord(evening, "Sumo", won = true)), history.load())
        history.add(game("OP"))

        val lines = file.readLines()
        assertEquals("\uFEFFdate;heure;mode;résultat;durée;adversaire;joueur", lines[0])
        assertEquals("2026-12-24;21:05:09;Sumo;victoire", lines[1])
        assertTrue(lines[2].endsWith("OP;victoire;1:23;Rival;bot"))
    }

    @Test
    fun `lines edited by hand never prevent the others from being read`() {
        file.parentFile.mkdirs()
        file.writeText("\uFEFFdate;heure;mode;résultat;durée;adversaire;joueur\r\nnote à moi-même\r\n;;;\r\n2026-13-99;x;OP;victoire\r\n2026-12-24;21:05:09;OP;défaite;abc;;bot\r\n")

        assertEquals(listOf(GameRecord(evening, "OP", won = false)), MatchHistory(file).load())
    }

    @Test
    fun `games are written later when the file is locked`() {
        // Un dossier à la place du fichier : l'écriture échoue comme quand Excel le tient ouvert
        file.mkdirs()
        val history = MatchHistory(file)
        history.add(game("OP"))

        file.delete()
        history.add(game("Sumo", won = false))

        assertEquals(listOf("OP", "Sumo"), file.readLines().drop(1).map { it.split(";")[2] })
    }
}

package best.spaghetcodes.kira.stats

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.GregorianCalendar
import kotlin.test.Test
import kotlin.test.assertEquals

class MatchHistoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "Kira/history.csv") }
    private val evening = GregorianCalendar(2026, 11, 24, 21, 5, 9).time

    @Test
    fun `each game adds one line below the header`() {
        val history = MatchHistory(file) { evening }

        history.add(true, "Sumo")
        history.add(false, "ClassicV2")

        assertEquals(
            listOf(
                "\uFEFFdate;heure;mode;résultat",
                "2026-12-24;21:05:09;Sumo;victoire",
                "2026-12-24;21:05:09;ClassicV2;défaite",
            ),
            file.readLines()
        )
    }

    @Test
    fun `a restart continues the same file`() {
        MatchHistory(file) { evening }.add(true, "OP")
        MatchHistory(file) { evening }.add(true, "Bow")

        assertEquals(3, file.readLines().size)
    }

    @Test
    fun `games are written later when the file is locked`() {
        // Un dossier à la place du fichier : l'écriture échoue comme quand Excel le tient ouvert
        file.mkdirs()
        val history = MatchHistory(file) { evening }
        history.add(true, "OP")

        file.delete()
        history.add(false, "Sumo")

        assertEquals(listOf("OP", "Sumo"), file.readLines().drop(1).map { it.split(";")[2] })
    }
}

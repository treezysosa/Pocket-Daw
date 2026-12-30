package studio.pocket

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlin.test.*

class NotebookTest {
    @Test fun recall() {
        val dir=Files.createTempDirectory("writer").toFile()
        try {
            val book=Notebook("Midnight","Artist","[Verse]\n夜 🎙","[01:20] Double","late")
            val projects=Session.entries.map { it.create().copy(writing=book) }
            val store=ProjectStore(dir)
            store.save(projects)
            assertEquals(projects,ProjectStore(dir).load())
            val out=ByteArrayOutputStream()
            store.export(projects[2],out)
            assertEquals(book,store.importProject(out.toByteArray().inputStream()).writing)
            assertTrue(book.text("").contains("夜 🎙"))
            assertEquals(5,projects.count { it.arrangement.rack.triggers().isNotEmpty() })
            assertFails { Notebook(notes="a".repeat(20001)) }
        } finally { dir.deleteRecursively() }
    }
}

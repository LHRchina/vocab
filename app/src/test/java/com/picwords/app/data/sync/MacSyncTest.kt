package com.picwords.app.data.sync

import com.picwords.app.data.db.CardEntity
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.CRC32

class MacSyncTest {
    @Test fun restrictPairingLinks() {
        val valid = "picwords://sync/192.168.0.2/52001/" + "a".repeat(64) + "/" + "9".repeat(48)
        assertNotNull(MacLink.parse(valid))
        for (host in listOf("127.0.0.1","169.254.169.254","8.8.8.8","192.168.2.256","example.org"))
            assertNull(MacLink.parse(valid.replace("192.168.0.2",host)))
        assertNull(MacLink.parse(valid + "?x"))
        assertNull(MacLink.parse(valid.replace("52001","99999")))
    }

    @Test fun updatesKeepReviewState() {
        val old = CardEntity(id = 4, deckId = 3, word = "review", reps = 6, ease = 1.9f, starred = true,
            dueAt = 200, state = 2, illustration = "file://local")
        val fields = CardEntity(deckId = 0, word = "review", meaning = "复习")
        val updated = old.withMacText(fields)
        assertEquals(old.copy(meaning = "复习"), updated)
        assertEquals(updated, updated.withMacText(fields))
    }

    private fun archive(name: String, body: String): ByteArray {
        val out = ByteArrayOutputStream()
        val bytes = body.toByteArray()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                crc = CRC32().apply { update(bytes) }.value
            })
            it.write(bytes)
            it.closeEntry()
        }
        return out.toByteArray()
    }

    @Test fun checkFormatAndNames() {
        val manifest = """{"version":1,"format":"picwords-sync","cards":[{"id":"f90004dc-e921-40b6-9801-59026d6637e1","deck":"A","word":"exercise","meaning":"练习"}],"episodes":[]}"""
        val stage = Files.createTempDirectory("staging").toFile()
        try {
            assertEquals("exercise", MacReader.read(archive("manifest.json",manifest).inputStream(),stage).cards.single().fields.word)
            for (bad in listOf(archive("../manifest.json", manifest),archive("manifest.json",manifest.replace("sync","other")),
                archive("manifest.json",manifest).apply { this[60] = 42 })) {
                assertThrows(Exception::class.java) { MacReader.read(bad.inputStream(),stage) }
            }
            assertTrue(stage.listFiles()!!.isEmpty())
        } finally { stage.deleteRecursively() }
    }

    @Test fun swiftArchiveRoundTrip() {
        val source = System.getProperty("picwords.fixture") ?: return
        val stage = Files.createTempDirectory("mac-fixture").toFile()
        try {
            val parsed = MacReader.read(File(source).inputStream(),stage)
            val second = MacReader.read(File(source).inputStream(),stage)
            assertEquals(parsed.episodes.map { it.key },second.episodes.map { it.key })
            assertEquals(parsed.cards.map { it.id },second.cards.map { it.id })
            println("Mac -> Android: " + parsed.cards.size + " cards, " + parsed.episodes.size + " episodes, " +
                parsed.episodes.count { it.audio != null } + " downloaded, " + parsed.episodes.sumOf { it.cues.size } + " cues")
            assertTrue(parsed.episodes.all { it.cues.isNotEmpty() && it.extras.contains("question") })
        } finally { stage.deleteRecursively() }
    }
}

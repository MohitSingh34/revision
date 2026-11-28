package com.example.revision.domain.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PieceTableTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testAppend() {
        val table = PieceTable()
        val file1 = tempFolder.newFile("test1.wav")
        file1.writeBytes(ByteArray(100) { it.toByte() })

        table.append(file1, 0, 100)
        assertEquals(100L, table.totalLengthBytes())
    }

    @Test
    fun testDeleteAndCompile() {
        val table = PieceTable()
        val file1 = tempFolder.newFile("test1.wav")
        file1.writeBytes(ByteArray(10) { it.toByte() })
        table.append(file1, 0, 10)

        table.delete(2, 3) // aligned to even bytes: deletes 2 bytes at offset 2
        assertEquals(8L, table.totalLengthBytes())

        val outFile = tempFolder.newFile("out.wav")
        table.compileToFile(outFile)

        val bytes = outFile.readBytes()
        assertEquals(8, bytes.size)
        assertArrayEquals(byteArrayOf(0, 1, 4, 5, 6, 7, 8, 9), bytes)
    }

    @Test
    fun testReRecordTailShift() {
        val table = PieceTable()
        val orig = tempFolder.newFile("orig.pcm")
        orig.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)) // 8 bytes
        table.append(orig, 0, 8)

        val replacement = tempFolder.newFile("rep.pcm")
        replacement.writeBytes(byteArrayOf(90, 91, 92, 93, 94, 95)) // 6 bytes replacing 2 bytes at offset 2
        table.reRecord(startByte = 2, lengthBytes = 2, newFile = replacement, newOffset = 0, newLength = 6)

        assertEquals(12L, table.totalLengthBytes())
        val outFile = tempFolder.newFile("rerecorded.pcm")
        table.compileToFile(outFile)
        assertArrayEquals(
            byteArrayOf(1, 2, 90, 91, 92, 93, 94, 95, 5, 6, 7, 8),
            outFile.readBytes()
        )
    }

    @Test
    fun testUndoRedo() {
        val table = PieceTable()
        val file1 = tempFolder.newFile("test1.wav")
        file1.writeBytes(ByteArray(100))
        table.append(file1, 0, 100)
        assertEquals(100L, table.totalLengthBytes())

        table.delete(10, 20)
        assertEquals(80L, table.totalLengthBytes())

        table.undo()
        assertEquals(100L, table.totalLengthBytes())

        table.redo()
        assertEquals(80L, table.totalLengthBytes())
    }

    @Test
    fun testWavHeaderEncodeAndRead() {
        val table = PieceTable()
        val pcm = tempFolder.newFile("sample.pcm")
        pcm.writeBytes(ByteArray(4800) { 10 })
        table.append(pcm, 0, 4800)

        val wavFile = tempFolder.newFile("compiled.wav")
        table.compileToWavWithFade(wavFile, sampleRate = 24000, fadeMs = 8)

        val info = WavFormat.readHeader(wavFile)
        assertNotNull(info)
        assertEquals(24000, info!!.sampleRate)
        assertEquals(1, info.channels)
        assertEquals(16, info.bitsPerSample)
        assertEquals(44L, info.dataOffset)
        assertEquals(4800L, info.dataLength)
    }
}

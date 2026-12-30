package dev.romaddit.patcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.Inflater

class BaselineProfileFilterTest {
    private fun buildP010(entries: List<Pair<ByteArray, ByteArray>>): ByteArray {
        val raw = ByteArrayOutputStream()
        for ((h, _) in entries) raw.write(h)
        for ((_, b) in entries) raw.write(b)
        val rawBytes = raw.toByteArray()
        val def = Deflater(Deflater.DEFAULT_COMPRESSION)
        def.setInput(rawBytes)
        def.finish()
        val compOut = ByteArrayOutputStream()
        val tmp = ByteArray(1024)
        while (!def.finished()) {
            val n = def.deflate(tmp)
            if (n > 0) compOut.write(tmp, 0, n)
        }
        def.end()
        val comp = compOut.toByteArray()
        val out = ByteBuffer.allocate(17 + comp.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put(byteArrayOf('p'.code.toByte(), 'r'.code.toByte(), 'o'.code.toByte(), 0))
        out.put(byteArrayOf('0'.code.toByte(), '1'.code.toByte(), '0'.code.toByte(), 0))
        out.put(entries.size.toByte())
        out.putInt(rawBytes.size)
        out.putInt(comp.size)
        out.put(comp)
        return out.array()
    }

    private fun makeDexEntry(name: String, crc: Int, numMethods: Int, hotMid: Int, classTid: Int): Pair<ByteArray, ByteArray> {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val hotBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        hotBuf.putShort(hotMid.toShort())
        hotBuf.putShort(0)
        val clsBuf = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN)
        clsBuf.putShort(classTid.toShort())
        val bitmap = ByteArray(((numMethods * 2) + 7) / 8)
        bitmap[hotMid ushr 3] = (1 shl (hotMid and 7)).toByte()
        val header = ByteBuffer.allocate(16 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
        header.putShort(nameBytes.size.toShort())
        header.putShort(1)
        header.putInt(4)
        header.putInt(crc)
        header.putInt(numMethods)
        header.put(nameBytes)
        val body = hotBuf.array() + clsBuf.array() + bitmap
        return header.array() to body
    }

    private fun inflateBody(p010: ByteArray): Pair<Int, ByteArray> {
        val bb = ByteBuffer.wrap(p010).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(8)
        val numDex = bb.get().toInt() and 0xFF
        val uncompSize = bb.int
        val compSize = bb.int
        val inf = Inflater()
        inf.setInput(p010, 17, compSize)
        val out = ByteArray(uncompSize)
        val read = inf.inflate(out)
        inf.end()
        assertEquals(uncompSize, read)
        return numDex to out
    }

    @Test
    fun rechecksumsDexAndAppendsSyntheticPayloadDex() {
        val original = buildP010(
            listOf(
                makeDexEntry("classes2.dex", crc = 0x11111111, numMethods = 16, hotMid = 3, classTid = 5),
                makeDexEntry("classes3.dex", crc = 0x22222222, numMethods = 16, hotMid = 4, classTid = 2),
            )
        )
        val untouchedInfo = mapOf(
            "classes2.dex" to BaselineProfileFilter.UntouchedDexInfo(
                crc32 = 0x99999999.toInt(),
                numMethodIds = 16,
                numTypeIds = 16,
                typeIdToClassDefIdx = IntArray(16) { idx -> if (idx == 5) 2 else -1 }
            ),
            "classes3.dex" to BaselineProfileFilter.UntouchedDexInfo(
                crc32 = 0x22222222,
                numMethodIds = 16,
                numTypeIds = 16,
                typeIdToClassDefIdx = IntArray(16) { idx -> if (idx == 2) 0 else -1 }
            ),
        )
        val synthetic = BaselineProfileFilter.SyntheticDexProfile(
            dexName = "classes12.dex",
            dexCrc32 = 0x33333333,
            numMethodIds = 16,
            classTypeIndices = intArrayOf(7, 2, 7),
            hotMethodIndices = intArrayOf(5, 1, 5),
            startupMethodIndices = intArrayOf(1, 5),
            postStartupMethodIndices = intArrayOf(5),
            numTypeIds = 16,
            typeIdToClassDefIdx = IntArray(16) { idx ->
                when (idx) {
                    2 -> 1
                    7 -> 4
                    else -> -1
                }
            }
        )
        val result = BaselineProfileFilter.remapAndFilterP010WithInfo(
            original = original,
            remaps = emptyMap(),
            untouchedDexInfo = untouchedInfo,
            syntheticEntries = listOf(synthetic)
        )
        assertNotNull(result)
        assertEquals(3, result!!.keptDexCount)
        assertEquals(3, result.totalDexCount)
        assertEquals(1, result.remappedDexCount)
        assertEquals(1, result.syntheticDexCount)
        assertNotNull(result.profmBytes)

        val (numDex, inflated) = inflateBody(result.bytes)
        assertEquals(3, numDex)
        assertTrue(inflated.isNotEmpty())
    }
}

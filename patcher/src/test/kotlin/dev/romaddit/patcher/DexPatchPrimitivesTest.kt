package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DexPatchPrimitivesTest {
    @Test
    fun renameAndStubPreservesOriginalBodyAndWrapsSignature() {
        val origBuilder = MethodImplementationBuilder(2)
        origBuilder.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        val method = ImmutableMethod(
            "Lcom/example/Target;",
            "run",
            listOf(ImmutableMethodParameter("Ljava/lang/String;", emptySet(), null)),
            "V",
            AccessFlags.PUBLIC.value,
            emptySet(),
            emptySet(),
            origBuilder.methodImplementation
        )

        val (wrapper, renamed) = DexPatchPrimitives.renameAndStub(method, localRegisters = 1) { b, origRef, p0, totalParams ->
            b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, p0, totalParams, origRef))
            b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }

        assertEquals("run", wrapper.name)
        assertEquals("run\$romaddit", renamed.name)
        assertTrue((renamed.accessFlags and AccessFlags.PRIVATE.value) != 0)
        assertTrue((renamed.accessFlags and AccessFlags.FINAL.value) != 0)
        assertEquals(3, wrapper.implementation!!.registerCount)
        assertEquals(1, renamed.implementation!!.instructions.count())
    }

    @Test
    fun injectAfterSuperInitPlacesHookStrictlyAfterSuperConstructor() {
        val superRef = DexPatchPrimitives.methodRef("Ljava/lang/Object;", "<init>", emptyList(), "V")
        val hookRef = DexPatchPrimitives.methodRef(
            DexPatchPrimitives.RUNTIME_CLASS,
            "onOkHttpBuilder",
            listOf("Ljava/lang/Object;"),
            "V"
        )
        val b = MethodImplementationBuilder(2)
        b.addInstruction(BuilderInstruction3rc(Opcode.INVOKE_DIRECT_RANGE, 0, 1, superRef))
        b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        val ctor = ImmutableMethod(
            "Lokhttp3/OkHttpClient;",
            "<init>",
            listOf(ImmutableMethodParameter("Lokhttp3/OkHttpClient\$Builder;", emptySet(), null)),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.CONSTRUCTOR.value,
            emptySet(),
            emptySet(),
            b.methodImplementation
        )

        val patched = DexPatchPrimitives.injectAfterSuperInit(ctor) { mutable, insertIndex, p0 ->
            mutable.addInstruction(insertIndex, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0 + 1, 1, hookRef))
        }

        val insns = patched.implementation!!.instructions.toList()
        assertEquals(3, insns.size)
        val firstRef = (insns[0] as ReferenceInstruction).reference as MethodReference
        val secondRef = (insns[1] as ReferenceInstruction).reference as MethodReference
        assertEquals("<init>", firstRef.name)
        assertEquals("onOkHttpBuilder", secondRef.name)
        assertEquals(Opcode.RETURN_VOID, insns[2].opcode)
    }

    @Test
    fun dexLimitCheckUsesExactUnsignedShortCeiling() {
        assertEquals(65536, ApkPatcher.MAX_DEX_TABLE_ITEMS)
        assertEquals(false, ApkPatcher.exceedsDexLimit(65536, 100, 100))
        assertEquals(true, ApkPatcher.exceedsDexLimit(65537, 100, 100))
        assertEquals(true, ApkPatcher.exceedsDexLimit(100, 65537, 100))
        assertEquals(true, ApkPatcher.exceedsDexLimit(100, 100, 65537))
    }
}

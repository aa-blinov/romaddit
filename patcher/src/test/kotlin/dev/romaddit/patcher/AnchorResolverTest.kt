package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnchorResolverTest {
    @Test
    fun resolvesRemappedObfuscatedClassByStringsAndWildcardSignature() {
        val mb = MethodImplementationBuilder(2)
        mb.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference("utm_source")))
        mb.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference("android_app")))
        mb.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, 0))

        val cls = ImmutableClassDef(
            "Lxyz99;",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptySet(),
            emptyList(),
            emptyList(),
            listOf(
                ImmutableMethod(
                    "Lxyz99;",
                    "build",
                    listOf(
                        ImmutableMethodParameter("LrenamedObf;", emptySet(), null),
                        ImmutableMethodParameter("Ljava/lang/String;", emptySet(), null)
                    ),
                    "Ljava/lang/String;",
                    AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
                    emptySet(),
                    emptySet(),
                    mb.methodImplementation
                )
            ),
            emptyList()
        )

        val anchor = ClassAnchor(
            id = "test_share_params",
            knownDescriptor = "La9l;",
            isObfuscated = true,
            requiredStrings = setOf("utm_source", "android_app"),
            requiredMethods = listOf(
                MethodAnchor(
                    siteId = "share_build",
                    knownName = "a",
                    knownParams = listOf("*", "Ljava/lang/String;"),
                    knownReturnType = "Ljava/lang/String;",
                    isStatic = true
                )
            )
        )

        val report = AnchorResolver.matchClassesInMemory(listOf(cls), listOf(anchor), ignoreKnownNames = true)
        assertTrue(report.allVerifiedUnique)
        assertEquals(1, report.remappedCount)
        assertEquals("Lxyz99;", report.targets[0].resolvedDescriptor)
        assertEquals("build(LrenamedObf;Ljava/lang/String;)Ljava/lang/String;", report.targets[0].resolvedMethods["share_build"])
        assertEquals("build", report.targets[0].resolvedMethodDetails["share_build"]!!.name)
    }

    @Test
    fun stampHostSymbolsRewritesClinitWithResolvedValues() {
        val orig = ImmutableClassDef(
            HostSymbolResolver.HOST_SYMBOLS_DESCRIPTOR,
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptySet(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList()
        )
        val symbols = HostSymbolsResolved(
            adPostClass = "zz1",
            promotedCellClass = "aa2",
            recommendationCellClass = "bb3",
            surveyCellClass = "cc4",
            postCellsMethod = "d",
            metadataCellClass = "dd5",
            metadataIsRecommendedField = "z",
            metadataDomainField = "w",
            metadataPathField = "x",
            videoElementClass = "vid9",
            videoUrlField = "k",
            videoIsGifField = "o",
            videoTypeField = "i",
            videoMp4DetailsField = "m",
            videoMediaSynthesisField = "x",
            videoPrefetchField = "G",
            emptyPersistentListClass = "afi0",
            emptyPersistentListField = "b",
            commentAdErrorType = "Lerr9;",
            commentAdWrapperType = "Lwrap9;",
            visibleVisibilityOwner = "Lpnp0;",
            visibleVisibilityFieldName = "a",
            visibleVisibilityFieldType = "Lpnp0;",
            settingsIconOwner = "Llrs0;",
            settingsIconFieldName = "Z",
            settingsIconFieldType = "Landroidx/compose/runtime/internal/a;"
        )
        val stamped = HostSymbolResolver.stampHostSymbols(orig, symbols)
        val clinit = stamped.directMethods.first { it.name == "<clinit>" }
        val map = LinkedHashMap<String, String>()
        var lastStr: String? = null
        for (insn in clinit.implementation!!.instructions) {
            if (insn is ReferenceInstruction) {
                when (val ref = insn.reference) {
                    is StringReference -> lastStr = ref.string
                    is FieldReference -> if (lastStr != null) {
                        map[ref.name] = lastStr
                        lastStr = null
                    }
                }
            }
        }
        assertEquals("zz1", map["AD_POST_CLASS"])
        assertEquals("aa2", map["PROMOTED_CELL_CLASS"])
        assertEquals("bb3", map["RECOMMENDATION_CELL_CLASS"])
        assertEquals("cc4", map["SURVEY_CELL_CLASS"])
        assertEquals("d", map["POST_CELLS_METHOD"])
        assertEquals("dd5", map["METADATA_CELL_CLASS"])
        assertEquals("z", map["METADATA_IS_RECOMMENDED_FIELD"])
        assertEquals("w", map["METADATA_DOMAIN_FIELD"])
        assertEquals("x", map["METADATA_PATH_FIELD"])
        assertEquals("vid9", map["VIDEO_ELEMENT_CLASS"])
        assertEquals("k", map["VIDEO_URL_FIELD"])
        assertEquals("o", map["VIDEO_IS_GIF_FIELD"])
        assertEquals("i", map["VIDEO_TYPE_FIELD"])
        assertEquals("m", map["VIDEO_MP4_DETAILS_FIELD"])
        assertEquals("x", map["VIDEO_MEDIA_SYNTHESIS_FIELD"])
        assertEquals("G", map["VIDEO_PREFETCH_FIELD"])
        assertEquals("afi0", map["EMPTY_PERSISTENT_LIST_CLASS"])
        assertEquals("b", map["EMPTY_PERSISTENT_LIST_FIELD"])
    }
}

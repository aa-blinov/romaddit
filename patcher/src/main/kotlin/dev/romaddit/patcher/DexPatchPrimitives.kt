package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

object DexPatchPrimitives {
    const val RUNTIME_CLASS = "Ldev/romaddit/mod/RomadditRuntime;"

    fun isStatic(method: Method): Boolean = (method.accessFlags and AccessFlags.STATIC.value) != 0

    fun parameterRegisterCount(method: Method): Int {
        var count = if (isStatic(method)) 0 else 1
        for (p in method.parameterTypes) {
            count += if (p == "J" || p == "D") 2 else 1
        }
        return count
    }

    fun methodRef(definingClass: String, name: String, params: List<String>, returnType: String): MethodReference =
        ImmutableMethodReference(definingClass, name, params, returnType)

    fun fieldRef(definingClass: String, name: String, type: String): FieldReference =
        ImmutableFieldReference(definingClass, name, type)

    fun renamedMethodRef(method: Method, newName: String = "${method.name}\$romaddit"): MethodReference {
        val paramDescs = method.parameterTypes.map { it.toString() }
        return ImmutableMethodReference(method.definingClass, newName, paramDescs, method.returnType)
    }

    /**
     * Splits an existing method into:
     * 1) `<name>$romaddit`: private copy retaining the exact original MethodImplementation.
     * 2) `<name>`: original visibility/signature replaced with a tiny wrapper stub.
     */
    fun renameAndStub(
        original: Method,
        localRegisters: Int,
        newName: String = "${original.name}\$romaddit",
        buildStub: (builder: MethodImplementationBuilder, origRef: MethodReference, firstParamReg: Int, totalParams: Int) -> Unit
    ): Pair<Method, Method> {
        val origImpl = original.implementation
            ?: throw IllegalStateException("Cannot wrap abstract/native method: ${original.definingClass}->${original.name}")
        val wasStatic = isStatic(original)
        var renamedFlags = original.accessFlags
        renamedFlags = renamedFlags and AccessFlags.PUBLIC.value.inv()
        renamedFlags = renamedFlags and AccessFlags.PROTECTED.value.inv()
        renamedFlags = renamedFlags or AccessFlags.PRIVATE.value
        if (!wasStatic) {
            renamedFlags = renamedFlags or AccessFlags.FINAL.value
        }

        val renamed = ImmutableMethod(
            original.definingClass,
            newName,
            original.parameters,
            original.returnType,
            renamedFlags,
            emptySet(),
            emptySet(),
            origImpl
        )

        val totalParams = parameterRegisterCount(original)
        val totalRegs = localRegisters + totalParams
        val builder = MethodImplementationBuilder(totalRegs)
        val origRef = renamedMethodRef(original, newName)
        buildStub(builder, origRef, localRegisters, totalParams)

        val wrapper = ImmutableMethod(
            original.definingClass,
            original.name,
            original.parameters,
            original.returnType,
            original.accessFlags,
            original.annotations,
            original.hiddenApiRestrictions,
            builder.methodImplementation
        )
        return wrapper to renamed
    }

    fun invokeOriginalOpcode(method: Method): Opcode =
        if (isStatic(method)) Opcode.INVOKE_STATIC_RANGE else Opcode.INVOKE_DIRECT_RANGE

    /**
     * Finds the first super/this `<init>` invoke-direct instruction in a constructor so
     * ART-verifier-safe instrumentation can be inserted strictly after initialization.
     */
    fun findSuperInitIndex(ctor: Method): Int {
        val impl = ctor.implementation
            ?: throw IllegalStateException("Constructor has no implementation: ${ctor.definingClass}->${ctor.name}")
        for ((idx, insn) in impl.instructions.withIndex()) {
            if (insn.opcode == Opcode.INVOKE_DIRECT || insn.opcode == Opcode.INVOKE_DIRECT_RANGE) {
                val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
                if (ref?.name == "<init>") return idx
            }
        }
        return -1
    }

    /**
     * Injects instructions strictly after the constructor's `invoke-direct <init>` call.
     * The lambda receives the MutableMethodImplementation, insertion index, and `p0` register.
     */
    fun injectAfterSuperInit(
        ctor: Method,
        insert: (mutable: MutableMethodImplementation, insertIndex: Int, p0: Int) -> Unit
    ): Method {
        val impl = ctor.implementation
            ?: throw IllegalStateException("Constructor has no implementation: ${ctor.definingClass}->${ctor.name}")
        val superIdx = findSuperInitIndex(ctor)
        if (superIdx < 0) {
            throw IllegalStateException("No invoke-direct <init> found in ${ctor.definingClass}->${ctor.name}")
        }
        val mutable = MutableMethodImplementation(impl)
        val p0 = impl.registerCount - parameterRegisterCount(ctor)
        insert(mutable, superIdx + 1, p0)
        return ImmutableMethod(
            ctor.definingClass,
            ctor.name,
            ctor.parameters,
            ctor.returnType,
            ctor.accessFlags,
            ctor.annotations,
            ctor.hiddenApiRestrictions,
            mutable
        )
    }

    /**
     * Injects `invoke-static/range {p0 .. p0}, targetMethod` immediately before
     * every `return-void` in a method (zero extra registers needed).
     */
    fun injectBeforeReturnVoid(method: Method, targetMethod: MethodReference): Method {
        val impl = method.implementation
            ?: throw IllegalStateException("Method has no implementation: ${method.definingClass}->${method.name}")
        val mutable = MutableMethodImplementation(impl)
        val p0 = impl.registerCount - parameterRegisterCount(method)
        val instructions = mutable.instructions
        var inserted = 0
        for (i in instructions.size - 1 downTo 0) {
            if (instructions[i].opcode == Opcode.RETURN_VOID) {
                mutable.addInstruction(i, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, p0, 1, targetMethod))
                inserted++
            }
        }
        if (inserted == 0) {
            throw IllegalStateException("No return-void found in ${method.definingClass}->${method.name}")
        }
        return ImmutableMethod(
            method.definingClass,
            method.name,
            method.parameters,
            method.returnType,
            method.accessFlags,
            method.annotations,
            method.hiddenApiRestrictions,
            mutable
        )
    }

    /**
     * Finds `const-string`/`const-string/jumbo` matching [needleString], locates the
     * following `move-result` within 5 instructions, and inserts
     * `targetMethod(reg)` -> `move-result reg` right after it (zero extra registers).
     */
    fun injectAfterStringComparisonResult(
        method: Method,
        needleString: String,
        targetMethod: MethodReference
    ): Method {
        val impl = method.implementation
            ?: throw IllegalStateException("Method has no implementation: ${method.definingClass}->${method.name}")
        val mutable = MutableMethodImplementation(impl)
        val insns = mutable.instructions
        var insertIdx = -1
        var resultReg = -1
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO) {
                val str = ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string
                if (str == needleString) {
                    val limit = minOf(insns.size - 1, i + 5)
                    for (j in i + 1..limit) {
                        if (insns[j].opcode == Opcode.MOVE_RESULT) {
                            insertIdx = j + 1
                            resultReg = (insns[j] as OneRegisterInstruction).registerA
                            break
                        }
                    }
                    if (insertIdx >= 0) break
                }
            }
        }
        if (insertIdx < 0 || resultReg < 0) {
            throw IllegalStateException(
                "No move-result after const-string '$needleString' in ${method.definingClass}->${method.name}"
            )
        }
        mutable.addInstruction(insertIdx, BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, resultReg, 1, targetMethod))
        mutable.addInstruction(insertIdx + 1, BuilderInstruction11x(Opcode.MOVE_RESULT, resultReg))
        return ImmutableMethod(
            method.definingClass,
            method.name,
            method.parameters,
            method.returnType,
            method.accessFlags,
            method.annotations,
            method.hiddenApiRestrictions,
            mutable
        )
    }

    fun methodKey(method: Method): String =
        "${method.name}(${method.parameterTypes.joinToString("")})${method.returnType}"

    fun replaceMethods(
        cls: ClassDef,
        replaceDirect: Map<String, Method> = emptyMap(),
        replaceVirtual: Map<String, Method> = emptyMap(),
        addDirect: List<Method> = emptyList(),
        addVirtual: List<Method> = emptyList()
    ): ClassDef {
        val direct = cls.directMethods.map { replaceDirect[methodKey(it)] ?: it } + addDirect
        val virtual = cls.virtualMethods.map { replaceVirtual[methodKey(it)] ?: it } + addVirtual
        return ImmutableClassDef(
            cls.type,
            cls.accessFlags,
            cls.superclass,
            cls.interfaces,
            cls.sourceFile,
            cls.annotations,
            cls.staticFields,
            cls.instanceFields,
            direct,
            virtual
        )
    }
}

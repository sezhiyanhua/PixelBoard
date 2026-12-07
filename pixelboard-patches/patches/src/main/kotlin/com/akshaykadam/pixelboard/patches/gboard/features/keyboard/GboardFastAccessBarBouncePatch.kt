/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.hasStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.isLiteralWrite
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.MutableClass
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val FAST_ACCESS_BAR_EXTENSION_INTERFACE =
    "Lcom/google/android/apps/inputmethod/libs/search/fastaccessbar/FastAccessBarExtension;"
private const val BINDING_RECYCLER_VIEW_TYPE =
    "Lcom/google/android/libraries/inputmethod/recyclerview/BindingRecyclerView;"
private const val PREF_FAST_ACCESS_BAR_SHOWN = "PREF_FAST_ACCESS_BAR_SHOWN"
private const val EMOJI_SHARES_SQL_PREFIX = "SELECT base_variant_emoji"
private const val EXTENSION_DUMP_CURRENT = "currentExtensionWrapper = "
private const val EXTENSION_DUMP_AVAILABLE = "Available extensions:"
private const val EXPECTED_UI_THREAD_MSG = "Expected in UI thread, but not."

private const val HELPER_DEACTIVATE_EXTENSION = "pixelboardDeactivateExtension"
private const val HELPER_PREPOPULATE_IF_EMPTY = "pixelboardPrepopulateFastAccessBarIfEmpty"

internal val gboardFastAccessBarBouncePatch = bytecodePatch(
    description = "Prevent two-stage IME height bounce when the Fast Access Emoji Row is enabled.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        deferFastAccessBarTeardownInExtensionManager()
        removeFastAccessBarZeroHeightAnimator()
        retainFastAccessBarAdapterAndColdStartSeed()
    }
}

private fun BytecodePatchContext.deferFastAccessBarTeardownInExtensionManager() {
    val extManagerClass = mutableClassDefByOrNull { classDef ->
        classDef.methods.any { method ->
            method.hasStringConstants(EXTENSION_DUMP_CURRENT, EXTENSION_DUMP_AVAILABLE)
        }
    } ?: return

    // Resolve the ExtensionWrapper type from the field printed right before "currentExtensionWrapper = ".
    val dumpMethod = extManagerClass.methods.firstOrNull {
        it.hasStringConstants(EXTENSION_DUMP_CURRENT, EXTENSION_DUMP_AVAILABLE)
    } ?: return
    val wrapperType = resolveCurrentExtensionWrapperType(extManagerClass.type, dumpMethod) ?: return
    val wrapperClass = try {
        mutableClassDefBy(wrapperType)
    } catch (_: Throwable) {
        return
    }
    val wrapperClassField = wrapperClass.fields.firstOrNull { field ->
        field.type == "Ljava/lang/Class;"
    } ?: return

    // Resolve ExtensionManager's built-in deferral boolean field (read in s(View, boolean) before skipping hide).
    val deferHideField = resolveDeferHideField(extManagerClass) ?: return

    // Find onFinishInputView (j()V): 0-arg void method iterating wrapperType and invoking wrapper.deactivate().
    val onFinishMethod = extManagerClass.methods.firstOrNull { method ->
        method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            !method.hasStringConstants(EXPECTED_UI_THREAD_MSG) &&
            findWrapperDeactivateCallInLoop(method, wrapperType) != null
    } ?: return
    val deactivateCall = findWrapperDeactivateCallInLoop(onFinishMethod, wrapperType) ?: return
    val deactivateMethodRef = deactivateCall.second

    extManagerClass.addHelperMethodIfMissing(
        name = HELPER_DEACTIVATE_EXTENSION,
        parameterTypes = listOf(wrapperType),
        returnType = "V",
        accessFlags = AccessFlags.PRIVATE.value,
        registerCount = 4,
        body = """
            iget-object v0, p1, $wrapperType->${wrapperClassField.name}:Ljava/lang/Class;
            ${RuntimeCallEmitter.invoke(RuntimeCallId.FAST_ACCESS_BAR_IS_EXTENSION_CLASS, "v0")}
            move-result v0
            if-eqz v0, :cond_pb_fab_call
            const/4 v1, 0x1
            iput-boolean v1, p0, ${extManagerClass.type}->${deferHideField.name}:Z
            :cond_pb_fab_call
            invoke-virtual {p1}, $wrapperType->${deactivateMethodRef.name}()V
            if-eqz v0, :cond_pb_fab_done
            const/4 v1, 0x0
            iput-boolean v1, p0, ${extManagerClass.type}->${deferHideField.name}:Z
            :cond_pb_fab_done
            return-void
        """.trimIndent(),
    )

    replaceWrapperDeactivateCall(extManagerClass.type, onFinishMethod, deactivateCall.first, wrapperType)

    // Also guard reactivateKeyboard (n()V) where the same wrapper deactivate method is called.
    val reactivateMethod = extManagerClass.methods.firstOrNull { method ->
        method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            method.hasStringConstants(EXPECTED_UI_THREAD_MSG)
    }
    if (reactivateMethod != null) {
        val instructions = reactivateMethod.implementation?.instructions.orEmpty()
        val callIdx = instructions.indexOfFirst { instruction ->
            if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@indexOfFirst false
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@indexOfFirst false
            ref.definingClass == wrapperType &&
                ref.name == deactivateMethodRef.name &&
                ref.parameterTypes.isEmpty() &&
                ref.returnType == "V"
        }
        if (callIdx >= 0) {
            replaceWrapperDeactivateCall(extManagerClass.type, reactivateMethod, callIdx, wrapperType)
        }
    }
}

private fun resolveCurrentExtensionWrapperType(extManagerType: String, dumpMethod: MutableMethod): String? {
    val instructions = dumpMethod.implementation?.instructions ?: return null
    val labelIdx = instructions.indexOfFirst { instruction ->
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
            EXTENSION_DUMP_CURRENT
    }
    if (labelIdx <= 0) return null
    for (idx in labelIdx - 1 downTo maxOf(0, labelIdx - 8)) {
        val ref = (instructions[idx] as? ReferenceInstruction)?.reference as? FieldReference ?: continue
        if (ref.definingClass == extManagerType && ref.type.startsWith("L")) {
            return ref.type
        }
    }
    return null
}

private fun resolveDeferHideField(extManagerClass: MutableClass): FieldReference? {
    for (method in extManagerClass.methods) {
        if (method.parameterTypes.map { it.toString() } != listOf("Landroid/view/View;", "Z") ||
            method.returnType != "V"
        ) {
            continue
        }
        val instructions = method.implementation?.instructions ?: continue
        val booleanReads = instructions.mapNotNull { instruction ->
            if (!instruction.isOpcode("IGET_BOOLEAN")) return@mapNotNull null
            val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference
                ?: return@mapNotNull null
            if (ref.definingClass == extManagerClass.type && ref.type == "Z") ref else null
        }
        val booleanWrites = instructions.mapNotNull { instruction ->
            if (!instruction.isOpcode("IPUT_BOOLEAN")) return@mapNotNull null
            val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference
                ?: return@mapNotNull null
            if (ref.definingClass == extManagerClass.type && ref.type == "Z") ref else null
        }
        if (booleanReads.size == 1 && booleanWrites.size == 1 && booleanReads[0].name != booleanWrites[0].name) {
            return booleanReads[0]
        }
    }
    return null
}

private fun findWrapperDeactivateCallInLoop(
    method: MutableMethod,
    wrapperType: String,
): Pair<Int, MethodReference>? {
    val instructions = method.implementation?.instructions ?: return null
    val castIdx = instructions.indexOfFirst { instruction ->
        instruction.isOpcode("CHECK_CAST") &&
            ((instruction as? ReferenceInstruction)?.reference as? TypeReference)?.type == wrapperType
    }
    if (castIdx < 0) return null
    for (idx in castIdx + 1 until minOf(instructions.size, castIdx + 12)) {
        val instruction = instructions[idx]
        if (!instruction.isOpcode("INVOKE_VIRTUAL")) continue
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference ?: continue
        if (ref.definingClass == wrapperType && ref.parameterTypes.isEmpty() && ref.returnType == "V") {
            return idx to ref
        }
    }
    return null
}

private fun replaceWrapperDeactivateCall(
    extManagerType: String,
    method: MutableMethod,
    callIdx: Int,
    wrapperType: String,
) {
    val impl = method.implementation ?: return
    val callInst = impl.instructions.getOrNull(callIdx) as? FiveRegisterInstruction ?: return
    val thisReg = impl.registerCount - 1 // 0 explicit parameters -> implicit `this` is the last register.
    val wrapperReg = callInst.registerC
    if (thisReg < 0 || thisReg > 15 || wrapperReg > 15) return
    method.replaceInstruction(
        callIdx,
        "invoke-direct {v$thisReg, v$wrapperReg}, $extManagerType->$HELPER_DEACTIVATE_EXTENSION($wrapperType)V",
    )
}

private fun BytecodePatchContext.removeFastAccessBarZeroHeightAnimator() {
    val implClass = mutableClassDefByOrNull { classDef ->
        classDef.interfaces.contains(FAST_ACCESS_BAR_EXTENSION_INTERFACE)
    } ?: return

    val resetMethod = implClass.methods.firstOrNull { method ->
        if (method.parameterTypes.isNotEmpty() || method.returnType != "V") return@firstOrNull false
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        val cancelsAnimator = instructions.any { instruction ->
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ref?.toString() == "Landroid/animation/ValueAnimator;->cancel()V"
        }
        val restoresWrapContent = instructions.any { instruction ->
            val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference
            ref?.toString() == "Landroid/view/ViewGroup\$LayoutParams;->height:I"
        }
        cancelsAnimator && restoresWrapContent
    } ?: return

    val showAnimMethod = implClass.methods.firstOrNull { method ->
        if (method.parameterTypes.map { it.toString() } != listOf("Landroid/view/View;") ||
            method.returnType != "V"
        ) {
            return@firstOrNull false
        }
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        instructions.any { instruction ->
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ref?.definingClass == "Landroid/animation/ValueAnimator;" && ref.name == "start"
        }
    } ?: return

    showAnimMethod.addInstructions(
        0,
        """
            invoke-virtual {p0}, ${implClass.type}->${resetMethod.name}()V
            return-void
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.retainFastAccessBarAdapterAndColdStartSeed() {
    val peerClass = mutableClassDefByOrNull { classDef ->
        classDef.methods.any { it.hasStringConstants(PREF_FAST_ACCESS_BAR_SHOWN) }
    } ?: return

    // 1. In onDeactivate (h()V), stop detaching the RecyclerView adapter with setAdapter(null).
    val deactivateMethod = peerClass.methods.firstOrNull { method ->
        if (method.parameterTypes.isNotEmpty() || method.returnType != "V") return@firstOrNull false
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        val rvCalls = instructions.withIndex().filter { (_, instruction) ->
            if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@filter false
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@filter false
            (ref.definingClass == "Landroid/support/v7/widget/RecyclerView;" ||
                ref.definingClass == "Landroidx/recyclerview/widget/RecyclerView;") &&
                ref.parameterTypes.size == 1 &&
                ref.returnType == "V"
        }
        rvCalls.size >= 2
    }
    if (deactivateMethod != null) {
        val instructions = deactivateMethod.implementation?.instructions.orEmpty()
        val lastRvNullCallIdx = instructions.indices.lastOrNull { idx ->
            val instruction = instructions[idx]
            if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@lastOrNull false
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@lastOrNull false
            if ((ref.definingClass != "Landroid/support/v7/widget/RecyclerView;" &&
                    ref.definingClass != "Landroidx/recyclerview/widget/RecyclerView;") ||
                ref.parameterTypes.size != 1 ||
                ref.returnType != "V"
            ) {
                return@lastOrNull false
            }
            val argReg = (instruction as? FiveRegisterInstruction)?.registerD ?: return@lastOrNull false
            val prevWrite = (idx - 1 downTo 0).firstOrNull { prev ->
                (instructions[prev] as? OneRegisterInstruction)?.registerA == argReg
            } ?: return@lastOrNull false
            instructions[prevWrite].isLiteralWrite(argReg, 0L)
        }
        if (lastRvNullCallIdx != null) {
            deactivateMethod.replaceInstruction(lastRvNullCallIdx, "nop")
        }
    }

    // 2. On cold start (adapter == null) in onActivate (g(EditorInfo, Object)), synchronously seed the bar.
    val activateMethod = peerClass.methods.firstOrNull { method ->
        method.parameterTypes.map { it.toString() } ==
            listOf("Landroid/view/inputmethod/EditorInfo;", "Ljava/lang/Object;") &&
            method.returnType == "V" &&
            method.hasStringConstants(EMOJI_SHARES_SQL_PREFIX)
    } ?: return

    val rvField = peerClass.fields.firstOrNull { it.type == BINDING_RECYCLER_VIEW_TYPE } ?: return
    val getAdapterRef = peerClass.methods.asSequence()
        .flatMap { it.implementation?.instructions.orEmpty().asSequence() }
        .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
        .firstOrNull { ref ->
            ref.definingClass == BINDING_RECYCLER_VIEW_TYPE &&
                ref.parameterTypes.isEmpty() &&
                ref.returnType.startsWith("L") &&
                ref.returnType != "Landroid/content/Context;"
        } ?: return

    val showMethod = peerClass.methods.firstOrNull { method ->
        method.parameterTypes.map { it.toString() } == listOf("Ljava/util/List;") &&
            method.returnType == "V" &&
            method.hasStringConstants(PREF_FAST_ACCESS_BAR_SHOWN)
    } ?: return

    val populateMethodRef = showMethod.implementation?.instructions.orEmpty()
        .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
        .firstOrNull { ref ->
            ref.definingClass == peerClass.type &&
                ref.parameterTypes.map { it.toString() } == listOf("Ljava/util/List;") &&
                ref.returnType == "V"
        } ?: return

    val cachedListField = showMethod.implementation?.instructions.orEmpty()
        .mapNotNull { instruction ->
            if (!instruction.isOpcode("IPUT_OBJECT")) return@mapNotNull null
            val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference
                ?: return@mapNotNull null
            if (ref.definingClass == peerClass.type && ref.type.startsWith("L")) ref else null
        }.firstOrNull() ?: return

    // Find the early-return `if (size <= 5) { show(defaultEmojis); return; }` in activateMethod
    // and insert the cold-start seed right after that `return-void`.
    val actInstructions = activateMethod.implementation?.instructions ?: return
    val earlyShowIdx = actInstructions.indexOfFirst { instruction ->
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
        ref?.definingClass == peerClass.type &&
            ref.name == showMethod.name &&
            ref.parameterTypes.map { it.toString() } == listOf("Ljava/util/List;")
    }
    if (earlyShowIdx < 0) return
    val earlyShowCall = actInstructions[earlyShowIdx] as? FiveRegisterInstruction ?: return
    val peerReg = earlyShowCall.registerC
    val defaultListReg = earlyShowCall.registerD
    val insertIdx = (earlyShowIdx + 1 until minOf(actInstructions.size, earlyShowIdx + 4))
        .firstOrNull { actInstructions[it].isOpcode("RETURN_VOID") }
        ?.plus(1) ?: return
    if (peerReg > 15 || defaultListReg > 15) return

    peerClass.addHelperMethodIfMissing(
        name = HELPER_PREPOPULATE_IF_EMPTY,
        parameterTypes = listOf("Ljava/util/List;"),
        returnType = "V",
        accessFlags = AccessFlags.PRIVATE.value,
        registerCount = 4,
        body = """
            iget-object v0, p0, ${peerClass.type}->${rvField.name}:$BINDING_RECYCLER_VIEW_TYPE
            if-eqz v0, :cond_pb_fab_seed_done
            invoke-virtual {v0}, $BINDING_RECYCLER_VIEW_TYPE->${getAdapterRef.name}()${getAdapterRef.returnType}
            move-result-object v0
            if-nez v0, :cond_pb_fab_seed_done
            iget-object v0, p0, ${peerClass.type}->${cachedListField.name}:${cachedListField.type}
            ${RuntimeCallEmitter.invoke(RuntimeCallId.FAST_ACCESS_BAR_SELECT_COLD_START_SEED, "v0, p1")}
            move-result-object v0
            if-eqz v0, :cond_pb_fab_seed_done
            invoke-virtual {p0, v0}, ${peerClass.type}->${populateMethodRef.name}(Ljava/util/List;)V
            :cond_pb_fab_seed_done
            return-void
        """.trimIndent(),
    )

    activateMethod.addInstruction(
        insertIdx,
        "invoke-direct {v$peerReg, v$defaultListReg}, ${peerClass.type}->$HELPER_PREPOPULATE_IF_EMPTY(Ljava/util/List;)V",
    )
}

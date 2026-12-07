package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

internal const val UNDO_KEYCODE = -10045

internal val gboardParagraphUndoPatch = bytecodePatch(
    description = "Restore paragraph deletions from the native Undo command.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)
    execute {
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute

        val clearHistory = RuntimeCallEmitter.invoke(RuntimeCallId.PARAGRAPH_UNDO_CLEAR, "")
        findMutableMethodOrThrow(
            "Lpki;", "onStartInput", "V", listOf("Landroid/view/inputmethod/EditorInfo;", "Z"),
        ).addInstruction(0, clearHistory)
        findMutableMethodOrThrow("Lpki;", "onFinishInput", "V", emptyList()).addInstruction(0, clearHistory)

        val dispatch = findMutableMethodOrThrow("Lifz;", "m", "Z", listOf("Lojj;"))
        val entry = checkNotNull(dispatch.implementation).instructions.first()
        mutableClassDefBy("Lifz;").addHelperMethodIfMissing(
            "pixelboardTryUndoParagraph", listOf("Lojj;"), "Z", AccessFlags.PRIVATE.value, 11,
            """
                const/16 v0, $UNDO_KEYCODE
                invoke-virtual {p1}, Lojj;->a()I
                move-result v1
                if-ne v0, v1, :pass
                instance-of v0, p0, Lseg;
                if-eqz v0, :pass
                ${RuntimeCallEmitter.invoke(RuntimeCallId.PARAGRAPH_UNDO_HAS_HISTORY, "")}
                move-result v0
                if-eqz v0, :pass
                invoke-virtual {p1}, Lojj;->g()Lqey;
                move-result-object v0
                iget-object v0, v0, Lqey;->e:Ljava/lang/Object;
                instance-of v0, v0, Ljava/lang/Integer;
                if-nez v0, :pass
                move-object v0, p0
                check-cast v0, Lseg;
                invoke-virtual {v0}, Lseg;->aj()Loki;
                move-result-object v0
                if-eqz v0, :pass
                sget-object v1, Lseg;->a:Ljava/util/Map;
                invoke-static {v0, v1}, Lseg;->w(Loki;Ljava/util/Map;)Lpfg;
                move-result-object v0
                if-eqz v0, :pass
                const/16 v1, 10000
                const/4 v2, 0x0
                invoke-virtual {v0, v1, v1, v2}, Lpfg;->m(III)Lpgo;
                move-result-object v8
                if-eqz v8, :pass
                iget-object v1, v8, Lpgo;->b:Ljava/lang/CharSequence;
                iget v2, v8, Lpgo;->c:I
                iget v3, v8, Lpgo;->d:I
                ${RuntimeCallEmitter.invoke(RuntimeCallId.PARAGRAPH_UNDO_MATCH, "v1, v2, v3")}
                move-result-object v8
                if-eqz v8, :pass
                invoke-virtual {v0}, Lpfg;->n()V
                const/4 v1, 0x0
                const/4 v2, 0x0
                aget-object v3, v8, v1
                const-string v4, ""
                const/4 v5, 0x1
                aget-object v5, v8, v5
                move-object v6, v4
                move-object v7, v4
                invoke-virtual/range {v0 .. v7}, Lpfg;->H(IILjava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Z
                move-result v0
                if-eqz v0, :pass
                ${RuntimeCallEmitter.invoke(RuntimeCallId.PARAGRAPH_UNDO_DISCARD, "")}
                const/4 v0, 0x1
                return v0
                :pass
                const/4 v0, 0x0
                return v0
            """,
        )
        dispatch.addInstructionsWithLabels(
            0,
            """
                invoke-direct/range {p0 .. p1}, Lifz;->pixelboardTryUndoParagraph(Lojj;)Z
                move-result v0
                if-eqz v0, :original
                return v0
            """.trimIndent(),
            ExternalLabel("original", entry),
        )
    }
}

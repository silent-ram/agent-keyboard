package com.agentkeyboard.ime

import com.agentkeyboard.ime.panel.EditorSelectionSnapshot

/** Non-content identity for the editor that requested a knowledge answer. */
internal data class EditorTargetIdentity(
    val packageName: String?,
    val fieldId: Int,
    val inputType: Int,
    val privateImeOptions: String?,
)

internal class EditorSessionTracker {
    var generation: Long = 0L
        private set

    private var target: EditorTargetIdentity? = null

    fun onStartInput(next: EditorTargetIdentity?, restarting: Boolean): Long {
        if (!restarting || next != target) generation += 1
        target = next
        return generation
    }
}

internal object KnowledgeInsertGuard {

    enum class Verdict { ALLOWED, SENSITIVE, EDITOR_CHANGED, SELECTION_CHANGED }

    /**
     * [replaceMode] = 替换(回答要覆盖原来选中的那段文字):光标/选区必须还在原地,否则旧文字不会被覆盖,
     * 宁可拒插。纯插入不要求光标仍在发送时的位置——等待回答期间用户继续在同框打字、点一下别的位置,
     * 都是正常操作,插到**当前**光标处就是他们要的;只挡编辑器本身换掉的情况。
     */
    fun verify(
        mode: Mode,
        requestedGeneration: Long?,
        currentGeneration: Long,
        requestedSelection: EditorSelectionSnapshot?,
        currentSelection: EditorSelectionSnapshot?,
        replaceMode: Boolean = false,
    ): Verdict = when {
        mode == Mode.PASSWORD -> Verdict.SENSITIVE
        requestedGeneration == null || requestedGeneration != currentGeneration -> Verdict.EDITOR_CHANGED
        replaceMode && (requestedSelection == null || requestedSelection != currentSelection) -> Verdict.SELECTION_CHANGED
        else -> Verdict.ALLOWED
    }
}

internal object AgentRequestStartGuard {
    fun allows(
        panelVisible: Boolean,
        editorBlocked: Boolean,
        requestId: Long,
        currentRequestId: Long,
        targetGeneration: Long,
        currentGeneration: Long,
    ): Boolean =
        panelVisible &&
            !editorBlocked &&
            requestId == currentRequestId &&
            targetGeneration == currentGeneration
}

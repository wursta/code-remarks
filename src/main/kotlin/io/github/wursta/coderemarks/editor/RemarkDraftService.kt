package io.github.wursta.coderemarks.editor

import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import io.github.wursta.coderemarks.Remark
import io.github.wursta.coderemarks.RemarkContext
import javax.swing.SwingUtilities

@Service(Service.Level.PROJECT)
class RemarkDraftService : Disposable {
    @Volatile private var draft: Draft? = null
    private var disposed = false
    val isOpen: Boolean get() = draft != null

    class Draft(val context: RemarkContext) {
        var closeWindow: () -> Unit = {}
    }

    fun begin(context: RemarkContext): Draft? {
        check(SwingUtilities.isEventDispatchThread())
        if (disposed || isOpen) return null
        return Draft(context).also { draft = it }
    }

    fun finish(current: Draft, comment: String?): Remark? {
        check(SwingUtilities.isEventDispatchThread())
        if (disposed || draft !== current) return null
        if (comment != null && comment.isBlank()) return null
        draft = null
        current.closeWindow = {}
        return comment?.let(current.context::remark)
    }

    override fun dispose() {
        disposed = true
        val current = draft
        draft = null
        current?.closeWindow?.invoke()
    }
}

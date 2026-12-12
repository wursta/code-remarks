package io.github.wursta.coderemarks

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.project.Project
import com.intellij.util.messages.Topic

fun interface RemarksListener { fun changed() }

@Service(Service.Level.PROJECT)
@State(name = "CodeRemarks", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class RemarksService(private val project: Project) : PersistentStateComponent<RemarksState> {
    private var data = RemarksState()

    @Synchronized override fun getState() = RemarksState().also { it.remarks = data.snapshot().toMutableList() }
    override fun loadState(state: RemarksState) {
        synchronized(this) { data = RemarksState().also { it.remarks = state.snapshot().toMutableList() } }
        project.messageBus.syncPublisher(CHANGED).changed()
    }
    @Synchronized fun snapshot() = data.snapshot()

    fun add(remark: Remark) = change { add(remark) }
    fun edit(id: String, text: String) = change { edit(id, text) }
    fun resolve(id: String, resolved: Boolean) = change { resolve(id, resolved) }
    fun remove(id: String) = change { remove(id) }
    fun resolveAll() = change { resolveAll() }
    fun clearResolved() = change { clearResolved() }

    private fun change(action: RemarksState.() -> Unit) {
        synchronized(this) { data.action() }
        project.messageBus.syncPublisher(CHANGED).changed()
    }

    companion object {
        val CHANGED = Topic.create("Code Remarks changed", RemarksListener::class.java)
        fun get(project: Project): RemarksService = project.getService(RemarksService::class.java)
    }
}

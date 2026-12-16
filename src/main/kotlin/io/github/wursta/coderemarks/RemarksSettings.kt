package io.github.wursta.coderemarks

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

class RemarksSettingsState {
    // Null keeps the default tied to the IDE language; empty text explicitly disables it.
    var introduction: String? = null
    var includeCodeSnippets: Boolean = true
}

@Service(Service.Level.APP)
@State(name = "CodeRemarksSettings", storages = [Storage("code-remarks.xml")])
class RemarksSettings : PersistentStateComponent<RemarksSettingsState> {
    private var data = RemarksSettingsState()

    override fun getState() = RemarksSettingsState().also {
        it.introduction = data.introduction
        it.includeCodeSnippets = data.includeCodeSnippets
    }
    override fun loadState(state: RemarksSettingsState) {
        data = RemarksSettingsState().also {
            it.introduction = state.introduction
            it.includeCodeSnippets = state.includeCodeSnippets
        }
    }

    var introduction: String
        get() = data.introduction ?: DEFAULT_INTRODUCTION
        set(value) { data.introduction = value.takeUnless { it == DEFAULT_INTRODUCTION } }

    var includeCodeSnippets: Boolean
        get() = data.includeCodeSnippets
        set(value) { data.includeCodeSnippets = value }

    companion object {
        val DEFAULT_INTRODUCTION: String
            get() = CodeRemarksBundle.message("settings.introduction.default")

        fun get(): RemarksSettings = ApplicationManager.getApplication().getService(RemarksSettings::class.java)
    }
}

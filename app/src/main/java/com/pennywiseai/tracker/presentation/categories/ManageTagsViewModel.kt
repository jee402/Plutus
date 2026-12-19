package com.pennywiseai.tracker.presentation.categories

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.dao.ManagedTag
import com.pennywiseai.tracker.data.repository.TagChangeResult
import com.pennywiseai.tracker.data.repository.TagManagementRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TagEditorState(
    val tag: ManagedTag? = null,
    val name: String = "",
    val deleting: Boolean = false,
    val busy: Boolean = false,
    @StringRes val error: Int? = null
)

@HiltViewModel
class ManageTagsViewModel @Inject constructor(
    private val repository: TagManagementRepository
) : ViewModel() {
    val tags: StateFlow<List<ManagedTag>?> = repository.observeTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private val _editor = MutableStateFlow<TagEditorState?>(null)
    val editor = _editor.asStateFlow()

    fun edit(tag: ManagedTag? = null) {
        if (_editor.value?.busy == true) return
        _editor.value = TagEditorState(tag = tag, name = tag?.name.orEmpty())
    }

    fun delete(tag: ManagedTag) {
        if (_editor.value?.busy == true) return
        _editor.value = TagEditorState(tag = tag, name = tag.name, deleting = true)
    }

    fun changeName(name: String) {
        _editor.value?.takeUnless { it.busy }?.let {
            _editor.value = it.copy(name = name, error = null)
        }
    }

    fun dismiss() {
        if (_editor.value?.busy != true) _editor.value = null
    }

    fun commit() {
        val current = _editor.value ?: return
        if (current.busy) return
        _editor.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val result = when {
                    current.deleting -> repository.delete(requireNotNull(current.tag).id)
                    current.tag != null -> repository.rename(current.tag.id, current.name)
                    else -> repository.create(current.name)
                }
                if (result == TagChangeResult.SUCCESS) {
                    _editor.value = null
                } else {
                    _editor.value = current.copy(error = when (result) {
                        TagChangeResult.INVALID_NAME -> R.string.plutus_tags_invalid
                        TagChangeResult.DUPLICATE -> R.string.plutus_tags_duplicate
                        TagChangeResult.NOT_FOUND -> R.string.plutus_tags_missing
                        TagChangeResult.USED_BY_RULE -> R.string.plutus_tags_rule_reference
                        TagChangeResult.SUCCESS -> null
                    })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _editor.value = current.copy(error = R.string.plutus_tags_error)
            }
        }
    }
}

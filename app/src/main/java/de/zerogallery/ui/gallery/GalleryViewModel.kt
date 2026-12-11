package de.zerogallery.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.zerogallery.domain.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Holds the permission state and exposes the resulting [GalleryUiState] as a single source of
 * truth for the gallery screen. Media is only queried from [MediaRepository] once permission has
 * been granted; the screen falls back to [GalleryUiState.PermissionRequired] otherwise.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModel(
    private val repository: MediaRepository,
) : ViewModel() {

    private val hasPermission = MutableStateFlow(false)

    // Bumped by refresh() to force re-subscribing to repository.observeMedia() even when
    // hasPermission's value hasn't changed - needed after the user grants "All files access" in
    // system Settings and returns to the app, since that's a separate special permission
    // MediaStoreRepository can't observe changes to the way it observes MediaStore itself.
    private val refreshSignal = MutableStateFlow(0)

    // Ids the UI has already acted on a delete for, hidden from uiState immediately rather than
    // waiting for repository.observeMedia() to actually confirm it. MediaStoreRepository's query
    // re-scans the *entire* MediaStore plus a full recursive filesystem walk for hidden folders
    // (see HiddenMediaScanner) on every single refresh - noticeably slow on a device with a lot of
    // media, which made the grid visibly lag behind for a moment after every delete even though
    // the delete itself had already succeeded. Entries are pruned once a fresh emission from
    // [repository] confirms the item is actually gone, so a (extremely unlikely) id reused by a
    // genuinely new item later on isn't hidden forever.
    private val pendingRemovedIds = MutableStateFlow<Set<Long>>(emptySet())

    val uiState: StateFlow<GalleryUiState> = combine(hasPermission, refreshSignal) { granted, _ -> granted }
        .flatMapLatest { granted ->
            if (!granted) {
                flowOf(GalleryUiState.PermissionRequired)
            } else {
                combine(repository.observeMedia(), pendingRemovedIds) { items, removedIds ->
                    if (removedIds.isNotEmpty()) {
                        // Reconcile against the real data: once observeMedia() itself no longer
                        // contains a removed id, there's nothing left to optimistically hide.
                        val stillPresent = removedIds.intersect(items.map { it.id }.toSet())
                        if (stillPresent != removedIds) pendingRemovedIds.value = stillPresent
                    }
                    items.filterNot { it.id in removedIds }
                }.map { items ->
                    if (items.isEmpty()) GalleryUiState.Empty else GalleryUiState.Content(items)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = GalleryUiState.Loading,
        )

    /** Called after the runtime permission request completes. */
    fun onPermissionResult(granted: Boolean) {
        hasPermission.value = granted
    }

    /** Forces media to be re-queried, e.g. after returning from the "All files access" Settings screen. */
    fun refresh() {
        refreshSignal.value++
    }

    /**
     * Called right after [ids] were actually deleted (system dialog confirmed, or deleted
     * directly with no dialog needed) so the grid/detail viewer reflects it immediately instead
     * of waiting for [repository]'s next (potentially slow, see [pendingRemovedIds]) emission.
     * Also triggers [refresh] since plain filesystem deletes (hidden folder items) don't notify
     * MediaStoreRepository's ContentObserver the way MediaStore deletes do.
     */
    fun onItemsDeleted(ids: Collection<Long>) {
        pendingRemovedIds.value = pendingRemovedIds.value + ids
        refresh()
    }

    class Factory(private val repository: MediaRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GalleryViewModel(repository) as T
        }
    }
}


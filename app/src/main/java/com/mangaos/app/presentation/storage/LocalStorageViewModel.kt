package com.mangaos.app.presentation.storage

import androidx.lifecycle.ViewModel
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.StoredWork
import kotlinx.coroutines.flow.StateFlow

class LocalStorageViewModel : ViewModel() {

    private val repository = ServiceLocator.localStorage

    val works: StateFlow<List<StoredWork>> = repository.works

    /**
     * Deletes only the local chapter files of the given works. The library entry, the reading
     * history and the source's own data are untouched, and a work that is open in the reader is
     * refused rather than pulled out from under it.
     */
    fun deleteWorks(keys: Set<String>): Boolean {
        var allDeleted = true
        keys.forEach { key ->
            if (!repository.deleteWork(key)) allDeleted = false
        }
        return allDeleted
    }
}

package com.mangaos.app.core.ui.selection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * The one multi-selection model in MangaOS.
 *
 * Every list that can be selected (chapters, library works, downloads, notifications) speaks
 * this model instead of owning a private pair of `selectionMode` / `selectedIds` variables.
 * Keeping it as a plain immutable value means the rules — starting on a long press, toggling,
 * selecting everything the list currently shows, dropping items that disappeared — live in one
 * testable place rather than in each screen.
 *
 * [active] is deliberately separate from [ids]: a list stays in selection mode after the last
 * item is deselected, so the reader can pick another item without long-pressing again.
 */
data class Selection(
    val ids: Set<String> = emptySet(),
    val active: Boolean = false,
) {
    val count: Int get() = ids.size

    /** A long press: the pressed item becomes the whole selection. */
    fun start(id: String): Selection = Selection(ids = setOf(id), active = true)

    fun toggle(id: String): Selection = copy(
        ids = if (id in ids) ids - id else ids + id,
        active = true,
    )

    fun select(id: String): Selection = copy(ids = ids + id, active = true)

    /** "Select all": adds what the list shows, never discards a selection made earlier. */
    fun selectAll(available: Collection<String>): Selection =
        copy(ids = ids + available, active = true)

    /** Replaces the selection with exactly [available], used when the all box is unticked. */
    fun replaceAll(available: Collection<String>): Selection =
        Selection(ids = available.toSet(), active = true)

    /** Leaves selection mode and forgets the ids. */
    fun clear(): Selection = Selection()

    /**
     * Drops ids that are no longer on screen (a chapter list refreshed, a download removed), so
     * an action can never target an item the reader can no longer see.
     */
    fun retain(available: Collection<String>): Selection = copy(ids = ids.intersect(available.toSet()))

    fun contains(id: String): Boolean = id in ids

    fun allSelected(available: Collection<String>): Boolean =
        available.isNotEmpty() && available.all { it in ids }

    /** The selected ids in the order the list shows them, for deterministic bulk work. */
    fun targets(ordered: List<String>): List<String> = ordered.filter { it in ids }

    companion object {
        val EMPTY = Selection()
    }
}

/**
 * Compose holder for a [Selection]. It survives configuration changes and process death through
 * [Saver], so rotating the device on a selected chapter list does not lose the selection.
 */
@Stable
class SelectionState(initial: Selection = Selection()) {

    var value by mutableStateOf(initial)
        private set

    val ids: Set<String> get() = value.ids
    val active: Boolean get() = value.active
    val count: Int get() = value.count

    fun start(id: String) {
        value = value.start(id)
    }

    fun toggle(id: String) {
        value = value.toggle(id)
    }

    fun select(id: String) {
        value = value.select(id)
    }

    fun selectAll(available: Collection<String>) {
        value = value.selectAll(available)
    }

    fun replaceAll(available: Collection<String>) {
        value = value.replaceAll(available)
    }

    fun clear() {
        value = value.clear()
    }

    fun retain(available: Collection<String>) {
        val retained = value.retain(available)
        if (retained != value) value = retained
    }

    fun contains(id: String): Boolean = value.contains(id)

    fun allSelected(available: Collection<String>): Boolean = value.allSelected(available)

    fun targets(ordered: List<String>): List<String> = value.targets(ordered)

    companion object {
        val Saver: Saver<SelectionState, Any> = mapSaver(
            save = {
                mapOf(
                    "ids" to ArrayList(it.ids),
                    "active" to it.active,
                )
            },
            restore = { saved ->
                SelectionState(
                    Selection(
                        ids = (saved["ids"] as? List<*>)?.filterIsInstance<String>()?.toSet()
                            ?: emptySet(),
                        active = saved["active"] as? Boolean ?: false,
                    ),
                )
            },
        )
    }
}

@Composable
fun rememberSelectionState(): SelectionState =
    rememberSaveable(saver = SelectionState.Saver) { SelectionState() }

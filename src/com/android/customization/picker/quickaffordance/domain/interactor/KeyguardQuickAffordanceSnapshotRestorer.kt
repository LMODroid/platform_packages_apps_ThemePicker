/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.android.customization.picker.quickaffordance.domain.interactor

import android.content.Context
import android.content.pm.PackageManager
import com.android.systemui.shared.customization.data.content.CustomizationProviderClient
import com.android.systemui.shared.customization.data.content.CustomizationProviderContract
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotRestorer
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotStore
import com.android.wallpaper.picker.undo.shared.model.RestorableSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Handles state restoration for the quick affordances system. */
@Singleton
class KeyguardQuickAffordanceSnapshotRestorer
@Inject
constructor(
    private val client: CustomizationProviderClient,
    @ApplicationContext private val context: Context? = null,
) : SnapshotRestorer {

    private var snapshotStore: SnapshotStore = SnapshotStore.NOOP

    suspend fun storeSnapshot() {
        snapshotStore.store(snapshot())
    }

    override suspend fun setUpSnapshotRestorer(
        store: SnapshotStore,
    ): RestorableSnapshot {
        snapshotStore = store
        return snapshot()
    }

    override suspend fun restoreToSnapshot(snapshot: RestorableSnapshot) {
        // reset all current selections
        client.querySlots().forEach { client.deleteAllSelections(it.id) }

        val allSelections = checkNotNull(snapshot.args[KEY_SELECTIONS])
        if (allSelections.isEmpty()) return

        val selections: List<Pair<String, String>> =
            allSelections.split(SELECTION_SEPARATOR).map { selection ->
                val (slotId, affordanceId) = selection.split(SLOT_AFFORDANCE_SEPARATOR)
                slotId to affordanceId
            }

        selections.forEach { (slotId, affordanceId) ->
            client.insertSelection(
                slotId = slotId,
                affordanceId = affordanceId,
            )
        }
    }

    override suspend fun getDefaultSnapshot(): RestorableSnapshot? {
        val defaults = withContext(Dispatchers.IO) { getDefaultSelections() } ?: return null
        val affordanceIds = client.queryAffordances().map { it.id }.toSet()
        return snapshot(defaults.filter { (_, affordanceId) -> affordanceId in affordanceIds })
    }

    private fun getDefaultSelections(): List<Pair<String, String>>? {
        val packageManager = context?.packageManager ?: return null
        val packageName =
            packageManager
                .resolveContentProvider(CustomizationProviderContract.AUTHORITY, 0)
                ?.packageName ?: return null
        val resources =
            try {
                packageManager.getResourcesForApplication(packageName)
            } catch (e: PackageManager.NameNotFoundException) {
                return null
            }
        val id = resources.getIdentifier(DEFAULTS_RESOURCE_NAME, "array", packageName)
        if (id == 0) return null
        return resources.getStringArray(id).flatMap { item ->
            val slotId = item.substringBefore(SLOT_AFFORDANCES_DELIMITER)
            item
                .substringAfter(SLOT_AFFORDANCES_DELIMITER)
                .split(AFFORDANCE_DELIMITER)
                .filter { it.isNotEmpty() }
                .map { affordanceId -> slotId to affordanceId }
        }
    }

    private suspend fun snapshot(): RestorableSnapshot {
        return snapshot(client.querySelections().map { it.slotId to it.affordanceId })
    }

    private fun snapshot(selections: List<Pair<String, String>>): RestorableSnapshot {
        return RestorableSnapshot(
            mapOf(
                KEY_SELECTIONS to
                    selections.sortedBy { it.first }.joinToString(SELECTION_SEPARATOR) {
                        (slotId, affordanceId) ->
                        "${slotId}${SLOT_AFFORDANCE_SEPARATOR}${affordanceId}"
                    }
            )
        )
    }

    companion object {
        private const val KEY_SELECTIONS = "selections"
        private const val SLOT_AFFORDANCE_SEPARATOR = "->"
        private const val SELECTION_SEPARATOR = "|"
        private const val DEFAULTS_RESOURCE_NAME = "config_keyguardQuickAffordanceDefaults"
        private const val SLOT_AFFORDANCES_DELIMITER = ":"
        private const val AFFORDANCE_DELIMITER = ","
    }
}

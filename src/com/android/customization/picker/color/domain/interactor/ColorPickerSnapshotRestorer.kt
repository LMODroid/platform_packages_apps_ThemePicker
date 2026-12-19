/*
 * Copyright (C) 2023 The Android Open Source Project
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

package com.android.customization.picker.color.domain.interactor

import com.android.customization.model.ResourceConstants.OVERLAY_CATEGORY_COLOR
import com.android.customization.model.ResourceConstants.OVERLAY_CATEGORY_SYSTEM_PALETTE
import com.android.customization.model.color.ColorOptionImpl
import com.android.customization.model.color.ColorOptionsProvider
import com.android.customization.picker.color.data.repository.ColorPickerRepository
import com.android.customization.picker.color.shared.model.ColorOptionModel
import com.android.systemui.monet.Style
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotRestorer
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotStore
import com.android.wallpaper.picker.undo.shared.model.RestorableSnapshot
import javax.inject.Inject
import javax.inject.Singleton

/** Handles state restoration for the color picker system. */
@Singleton
class ColorPickerSnapshotRestorer
@Inject
constructor(
    private val repository: ColorPickerRepository,
) : SnapshotRestorer {

    private var snapshotStore: SnapshotStore = SnapshotStore.NOOP

    fun storeSnapshot(colorOptionModel: ColorOptionModel) {
        snapshotStore.store(snapshot(colorOptionModel))
    }

    override suspend fun setUpSnapshotRestorer(
        store: SnapshotStore,
    ): RestorableSnapshot {
        snapshotStore = store
        return snapshot(repository.getCurrentColorOption())
    }

    override suspend fun restoreToSnapshot(snapshot: RestorableSnapshot) {
        if (snapshot.args[KEY_COLOR_OPTION_PACKAGES].isNullOrEmpty()) {
            val style = snapshot.args[KEY_COLOR_OPTION_STYLE]?.toIntOrNull() ?: return
            val defaultOption =
                ColorOptionModel(
                    key = "",
                    colorOption =
                        ColorOptionImpl.Builder()
                            .apply {
                                isDefault = true
                                source = ColorOptionsProvider.COLOR_SOURCE_HOME
                                this.style = style
                                index = 1
                            }
                            .build(),
                    isSelected = false,
                )
            repository.select(defaultOption)
            storeSnapshot(defaultOption)
        }
    }

    override suspend fun getDefaultSnapshot(): RestorableSnapshot {
        return RestorableSnapshot(
            mapOf(
                KEY_COLOR_OPTION_PACKAGES to "",
                KEY_COLOR_OPTION_STYLE to Style.TONAL_SPOT.toString(),
            )
        )
    }

    private fun snapshot(colorOptionModel: ColorOptionModel): RestorableSnapshot {
        val colorOption = colorOptionModel.colorOption
        val packages = colorOption.packagesByCategory
        val hasSeed =
            !packages[OVERLAY_CATEGORY_SYSTEM_PALETTE].isNullOrEmpty() ||
                !packages[OVERLAY_CATEGORY_COLOR].isNullOrEmpty()
        return RestorableSnapshot(
            mapOf(
                KEY_COLOR_OPTION_PACKAGES to
                    if (hasSeed) colorOption.serializedPackages else "",
                KEY_COLOR_OPTION_STYLE to colorOption.style.toString(),
            )
        )
    }

    companion object {
        private const val KEY_COLOR_OPTION_PACKAGES = "color_packages"
        private const val KEY_COLOR_OPTION_STYLE = "color_style"
    }
}

/*
 * Copyright (C) 2026 The LibreMobileOS Foundation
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

package com.android.customization.model

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotRestorer
import com.android.wallpaper.picker.undo.domain.interactor.SnapshotStore
import com.android.wallpaper.picker.undo.shared.model.RestorableSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Handles state restoration for one overlay category of the theme, like the font. */
class ThemeOverlaySnapshotRestorer(
    private val context: Context,
    private val category: String,
    private val applyPackage: (packageName: String?) -> Unit,
) : SnapshotRestorer {

    private var store: SnapshotStore = SnapshotStore.NOOP
    private var observer: ContentObserver? = null

    override suspend fun setUpSnapshotRestorer(store: SnapshotStore): RestorableSnapshot {
        this.store = store
        if (observer == null) {
            observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            this@ThemeOverlaySnapshotRestorer.store.store(
                                snapshot(getPackageName())
                            )
                        }
                    }
                    .also {
                        context.contentResolver.registerContentObserver(
                            Settings.Secure.getUriFor(ResourceConstants.THEME_SETTING),
                            /* notifyForDescendants= */ false,
                            it,
                        )
                    }
        }
        return snapshot(getPackageName())
    }

    override suspend fun restoreToSnapshot(snapshot: RestorableSnapshot) {
        val packageName = snapshot.args[KEY_PACKAGE_NAME]?.ifEmpty { null }
        withContext(Dispatchers.Main) { applyPackage(packageName) }
    }

    override suspend fun getDefaultSnapshot(): RestorableSnapshot {
        return snapshot(null)
    }

    private fun getPackageName(): String? {
        val value =
            Settings.Secure.getString(context.contentResolver, ResourceConstants.THEME_SETTING)
                ?: return null
        return try {
            JSONObject(value).optString(category).ifEmpty { null }
        } catch (e: JSONException) {
            null
        }
    }

    private fun snapshot(packageName: String?): RestorableSnapshot {
        return RestorableSnapshot(mapOf(KEY_PACKAGE_NAME to (packageName ?: "")))
    }

    companion object {
        private const val KEY_PACKAGE_NAME = "package_name"
    }
}

/*
 * The path data below is copied unchanged from the Material icons in AndroidX Compose's
 * material-icons-extended (androidx/compose/material/icons/automirrored/filled/ShowChart.kt and
 * automirrored/outlined/ShowChart.kt, version 1.7.3):
 *
 * Copyright 2024 The Android Open Source Project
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
 */

package com.derekwinters.vocabulary.ui.icons

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * HOME-001: the bottom bar's icons that material-icons-core lacks, vendored so the app does not
 * depend on the much larger material-icons-extended artifact.
 */
object TabIcons {
    val ShowChartFilled: ImageVector by lazy {
        materialIcon(name = "AutoMirrored.Filled.ShowChart", autoMirror = true) {
            materialPath {
                moveTo(3.5f, 18.49f)
                lineToRelative(6.0f, -6.01f)
                lineToRelative(4.0f, 4.0f)
                lineTo(22.0f, 6.92f)
                lineToRelative(-1.41f, -1.41f)
                lineToRelative(-7.09f, 7.97f)
                lineToRelative(-4.0f, -4.0f)
                lineTo(2.0f, 16.99f)
                close()
            }
        }
    }

    val ShowChartOutlined: ImageVector by lazy {
        materialIcon(name = "AutoMirrored.Outlined.ShowChart", autoMirror = true) {
            materialPath {
                moveTo(3.5f, 18.49f)
                lineToRelative(6.0f, -6.01f)
                lineToRelative(4.0f, 4.0f)
                lineTo(22.0f, 6.92f)
                lineToRelative(-1.41f, -1.41f)
                lineToRelative(-7.09f, 7.97f)
                lineToRelative(-4.0f, -4.0f)
                lineTo(2.0f, 16.99f)
                lineToRelative(1.5f, 1.5f)
                close()
            }
        }
    }
}

/*
 * The path data below is copied unchanged from Google's Material icons (material-design-icons,
 * src/action/thumb_down/materialicons/24px.svg):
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes

/**
 * TAG-001: the thumbs-down icon, which material-icons-core lacks (it has only thumbs up),
 * vendored so the app does not depend on material-icons-extended.
 */
object VoteIcons {
    val ThumbDownFilled: ImageVector by lazy {
        materialIcon(name = "Filled.ThumbDown") {
            addPath(
                pathData = addPathNodes(
                    "M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31" +
                        "l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5" +
                        "c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z",
                ),
                fill = SolidColor(Color.Black),
            )
        }
    }
}

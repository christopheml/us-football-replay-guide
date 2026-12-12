/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Small set of hand-drawn vector icons used across the app, keeping the shared module free of a
 * full material-icons dependency.
 */
internal object AppIcons {

    val Calendar: ImageVector by lazy {
        strokeIcon("Calendar") {
            moveTo(3.5f, 6.5f)
            lineTo(20.5f, 6.5f)
            lineTo(20.5f, 20f)
            lineTo(3.5f, 20f)
            close()
            moveTo(3.5f, 10.5f)
            lineTo(20.5f, 10.5f)
            moveTo(8f, 3.5f)
            lineTo(8f, 7f)
            moveTo(16f, 3.5f)
            lineTo(16f, 7f)
        }
    }

    val Star: ImageVector by lazy {
        filledIcon("Star") {
            moveTo(12f, 2.6f)
            lineTo(14.9f, 9f)
            lineTo(21.8f, 9.8f)
            lineTo(16.6f, 14.4f)
            lineTo(18.1f, 21.3f)
            lineTo(12f, 17.8f)
            lineTo(5.9f, 21.3f)
            lineTo(7.4f, 14.4f)
            lineTo(2.2f, 9.8f)
            lineTo(9.1f, 9f)
            close()
        }
    }

    val Bolt: ImageVector by lazy {
        filledIcon("Bolt") {
            moveTo(13.5f, 2f)
            lineTo(5f, 13.5f)
            lineTo(11.2f, 13.5f)
            lineTo(10.5f, 22f)
            lineTo(19f, 10.5f)
            lineTo(12.8f, 10.5f)
            close()
        }
    }

    val ThumbDown: ImageVector by lazy {
        filledIcon("ThumbDown") {
            moveTo(18f, 4f)
            lineTo(21f, 4f)
            lineTo(21f, 14f)
            lineTo(18f, 14f)
            close()
            moveTo(16f, 4f)
            lineTo(7.2f, 4f)
            curveTo(6.1f, 4f, 5.2f, 4.7f, 4.9f, 5.7f)
            lineTo(3.1f, 11.4f)
            curveTo(2.7f, 12.7f, 3.7f, 14f, 5f, 14f)
            lineTo(10.4f, 14f)
            lineTo(9.5f, 18.6f)
            curveTo(9.3f, 19.6f, 10.1f, 20.5f, 11.1f, 20.5f)
            curveTo(11.7f, 20.5f, 12.2f, 20.2f, 12.6f, 19.7f)
            lineTo(16f, 14.5f)
            close()
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            moveTo(4f, 6.5f)
            lineTo(20f, 6.5f)
            circle(9f, 6.5f, 2.1f)
            moveTo(4f, 12f)
            lineTo(20f, 12f)
            circle(15f, 12f, 2.1f)
            moveTo(4f, 17.5f)
            lineTo(20f, 17.5f)
            circle(10.5f, 17.5f, 2.1f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            moveTo(20f, 12f)
            lineTo(4.5f, 12f)
            moveTo(11f, 5.5f)
            lineTo(4.5f, 12f)
            lineTo(11f, 18.5f)
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            moveTo(19f, 12f)
            arcTo(7f, 7f, 0f, true, true, 16.5f, 6.6f)
            moveTo(19f, 7f)
            lineTo(19f, 12f)
            lineTo(14f, 12f)
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            eyeOutline()
            circle(12f, 12f, 3f)
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            eyeOutline()
            circle(12f, 12f, 3f)
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }

    private fun PathBuilder.eyeOutline() {
        moveTo(2.5f, 12f)
        curveTo(5f, 7.6f, 8.4f, 5.6f, 12f, 5.6f)
        curveTo(15.6f, 5.6f, 19f, 7.6f, 21.5f, 12f)
        curveTo(19f, 16.4f, 15.6f, 18.4f, 12f, 18.4f)
        curveTo(8.4f, 18.4f, 5f, 16.4f, 2.5f, 12f)
        close()
    }

    /** Full circle, built from two half arcs. */
    private fun PathBuilder.circle(centerX: Float, centerY: Float, radius: Float) {
        moveTo(centerX - radius, centerY)
        arcTo(radius, radius, 0f, false, true, centerX + radius, centerY)
        arcTo(radius, radius, 0f, false, true, centerX - radius, centerY)
        close()
    }

    private fun strokeIcon(name: String, pathBuilder: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = pathBuilder,
            )
        }.build()

    private fun filledIcon(name: String, pathBuilder: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathBuilder = pathBuilder)
        }.build()
}

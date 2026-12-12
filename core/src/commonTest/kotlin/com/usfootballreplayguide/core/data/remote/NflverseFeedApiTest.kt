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

package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NflverseFeedApiTest {

    @Test
    fun `builds canonical paths for regular preseason and postseason weeks`() {
        assertEquals(
            "2025/PRE-2.json",
            NflverseFeedApi.weekPath(SeasonWeek(2025, SeasonPhase.PRESEASON, 2)),
        )
        assertEquals(
            "2025/REG-14.json",
            NflverseFeedApi.weekPath(SeasonWeek(2025, SeasonPhase.REGULAR, 14)),
        )
        assertEquals(
            "2025/POST-1.json",
            NflverseFeedApi.weekPath(SeasonWeek(2025, SeasonPhase.POSTSEASON, 1)),
        )
        assertEquals(
            "2025/POST-5.json",
            NflverseFeedApi.weekPath(SeasonWeek(2025, SeasonPhase.POSTSEASON, 5)),
        )
    }

    @Test
    fun `decodes manifest and week payloads from static feed endpoints`() = runTest {
        val seenUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val url = request.url.toString()
            seenUrls += url
            val body = when {
                url.endsWith("/index.json") -> NflverseFeedFixtures.indexJson
                url.endsWith("/2025/REG-3.json") -> NflverseFeedFixtures.week3Json
                else -> error("Unexpected URL: $url")
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(
                    HttpHeaders.ContentType,
                    ContentType.Application.Json.toString(),
                ),
            )
        }
        val api = NflverseFeedApi(
            client = createFeedHttpClient(engine),
            baseUrl = "https://example.github.io/replay/data/",
        )
        api.use {
            val index = it.index()
            assertEquals(SeasonWeek(2025, SeasonPhase.REGULAR, 3), index.currentWeek)
            assertEquals(2025, index.season)

            val weekFeed = it.week(SeasonWeek(2025, SeasonPhase.REGULAR, 3))
            assertEquals(2, weekFeed.games.size)
            assertNotNull(weekFeed.games[0].insights)
            assertNull(weekFeed.games[1].insights)
        }
        assertEquals(
            listOf(
                "https://example.github.io/replay/data/index.json",
                "https://example.github.io/replay/data/2025/REG-3.json",
            ),
            seenUrls,
        )
    }
}

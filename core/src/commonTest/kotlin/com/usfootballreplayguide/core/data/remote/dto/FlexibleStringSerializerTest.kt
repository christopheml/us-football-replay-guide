package com.usfootballreplayguide.core.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class FlexibleStringSerializerTest {

    @Serializable
    private data class Wrapper(
        @Serializable(with = FlexibleStringSerializer::class) val value: String = "",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `decodes strings numbers booleans null and structured json values`() {
        assertEquals("401772510", json.decodeFromString<Wrapper>("""{"value":"401772510"}""").value)
        assertEquals("42", json.decodeFromString<Wrapper>("""{"value":42}""").value)
        assertEquals("3.14", json.decodeFromString<Wrapper>("""{"value":3.14}""").value)
        assertEquals("true", json.decodeFromString<Wrapper>("""{"value":true}""").value)
        assertEquals("false", json.decodeFromString<Wrapper>("""{"value":false}""").value)
        assertEquals("", json.decodeFromString<Wrapper>("""{"value":null}""").value)
        assertEquals(
            """{"type":"national"}""",
            json.decodeFromString<Wrapper>("""{"value":{"type":"national"}}""").value,
        )
        assertEquals(
            """["NBC","Peacock"]""",
            json.decodeFromString<Wrapper>("""{"value":["NBC","Peacock"]}""").value,
        )
    }

    @Test
    fun `encodes and decodes round-trip as a json string`() {
        val original = Wrapper(value = "28")
        val encoded = json.encodeToString(Wrapper.serializer(), original)
        assertEquals("""{"value":"28"}""", encoded)
        assertEquals(original, json.decodeFromString(Wrapper.serializer(), encoded))
    }
}

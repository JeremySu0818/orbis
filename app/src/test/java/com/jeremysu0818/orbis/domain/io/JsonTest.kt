package com.jeremysu0818.orbis.domain.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {

    @Test
    fun writesPrimitives() {
        assertEquals("null", Json.write(null))
        assertEquals("true", Json.write(true))
        assertEquals("42", Json.write(42L))
        assertEquals("-7", Json.write(-7))
        assertEquals("3.14", Json.write(3.14))
        assertEquals("\"hi\"", Json.write("hi"))
    }

    @Test
    fun writesIntegralDoubleAsLong() {
        assertEquals("100", Json.write(100.0))
        assertEquals("100.5", Json.write(100.5))
    }

    @Test
    fun escapesStrings() {
        assertEquals("\"a\\\"b\"", Json.write("a\"b"))
        assertEquals("\"a\\\\b\"", Json.write("a\\b"))
        assertEquals("\"a\\nb\"", Json.write("a\nb"))
        assertEquals("\"a\\tb\"", Json.write("a\tb"))
        assertEquals("\"\\u0001\"", Json.write("\u0001"))
        assertEquals("\"中文日本말\"", Json.write("中文日本말"))
    }

    @Test
    fun writesNestedStructures() {
        val value = linkedMapOf(
            "list" to listOf(1L, "two", null, true),
            "nested" to linkedMapOf("deep" to linkedMapOf("x" to 1.5)),
        )
        assertEquals(
            """{"list":[1,"two",null,true],"nested":{"deep":{"x":1.5}}}""",
            Json.write(value),
        )
    }

    @Test
    fun roundTripNested() {
        val original = linkedMapOf<String, Any?>(
            "s" to "text \"quoted\"\nnewline",
            "i" to 123L,
            "d" to 1.25,
            "b" to false,
            "n" to null,
            "arr" to listOf(1L, listOf(2L, 3L), "four"),
            "obj" to linkedMapOf("k" to "v"),
        )
        val parsed = Json.parseObject(Json.write(original))
        assertEquals(original, parsed)
    }

    @Test
    fun parsesUnicodeEscapes() {
        val parsed = Json.parse("\"\\u4e2d\\u6587\"")
        assertEquals("中文", parsed)
    }

    @Test
    fun parsesIntegersAsLong() {
        assertEquals(9007199254740993L, Json.parse("9007199254740993"))
        assertEquals(1.5, Json.parse("1.5"))
        assertEquals(-3L, Json.parse("-3"))
    }

    @Test
    fun rejectsMalformed() {
        assertThrows(Json.ParseException::class.java) { Json.parse("{") }
        assertThrows(Json.ParseException::class.java) { Json.parse("{\"a\" 1}") }
        assertThrows(Json.ParseException::class.java) { Json.parse("[1,]") }
        assertThrows(Json.ParseException::class.java) { Json.parse("\"unterminated") }
        assertThrows(Json.ParseException::class.java) { Json.parse("tru") }
        assertThrows(Json.ParseException::class.java) { Json.parse("{} extra") }
    }

    @Test
    fun parseObjectRejectsNonObjectRoot() {
        assertThrows(Json.ParseException::class.java) { Json.parseObject("[1,2]") }
    }

    @Test
    fun handlesEmptyContainers() {
        assertEquals("{}", Json.write(emptyMap<String, Any>()))
        assertEquals("[]", Json.write(emptyList<Any>()))
        assertEquals(emptyMap<String, Any?>(), Json.parseObject("{}"))
    }
}

package org.csu.lightcompanion.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** 展示层格式化：分数一位小数、服务端时间转可读 */
class FormatTest {

    @Test
    fun fmt1KeepsOneDecimal() {
        assertEquals("72.4", fmt1(72.44))
        assertEquals("0.0", fmt1(0.0))
        assertEquals("--", fmt1(null))
    }

    @Test
    fun prettyTimeStripsMillisAndT() {
        assertEquals("2026-12-11 23:39", prettyTime("2026-12-11T23:39:15.627"))
        assertEquals("2026-12-11 23:39", prettyTime("2026-12-11 23:39:15"))
        assertEquals("", prettyTime(null))
        assertEquals("", prettyTime("   "))
    }
}
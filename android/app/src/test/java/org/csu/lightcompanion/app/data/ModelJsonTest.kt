package org.csu.lightcompanion.app.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 用后端真实响应形状做反序列化回归：
 * 字段名与 A 端不一致时（例如 safety 响应改名）这里会先报错。
 */
class ModelJsonTest {

    private val gson = Gson()

    @Test
    fun parsesTodayStatusFromBackendShape() {
        val json = """
            {"date":"2026-12-11","totalScore":72.4,"band":"平稳","sleepScore":70.0,
             "activityScore":75.0,"moodScore":68.0,"bodyScore":80.0,"completeness":1.0,
             "baselineVersion":"general","baseline":70.0,
             "factors":[{"dimension":"睡眠恢复","score":70.0,"weight":0.3,"contribution":9.0}],
             "explanation":"睡眠与活动都不错","insufficient":false}
        """.trimIndent()

        val status = gson.fromJson(json, TodayStatus::class.java)
        assertEquals(72.4, status.totalScore ?: 0.0, 0.001)
        assertEquals("平稳", status.band)
        assertEquals(1, status.factors.size)
        assertEquals("睡眠恢复", status.factors[0].dimension)
        assertEquals(0.3, status.factors[0].weight, 0.001)
        assertFalse(status.insufficient)
    }

    @Test
    fun parsesDayTimelineDeviceSummary() {
        val json = """
            {"date":"2026-12-11","checkins":[],"activities":[],"score":null,"suggestionEvents":[],
             "deviceSummary":{"steps":{"value":8100.0,"source":"watch","count":2}},
             "insufficient":null}
        """.trimIndent()

        val day = gson.fromJson(json, DayTimeline::class.java)
        val steps = day.deviceSummary["steps"]
        assertNotNull(steps)
        assertEquals(8100.0, steps!!.value, 0.001)
        assertEquals(2, steps.count)
    }

    @Test
    fun parsesSafetyResultWithRealFieldNames() {
        val json = """{"redFlag":true,"ruleId":"R1","level":"high","message":"请优先求助"}"""
        val result = gson.fromJson(json, SafetyResult::class.java)
        assertEquals(true, result.redFlag)
        assertEquals("R1", result.ruleId)
        assertEquals("high", result.level)
    }
}
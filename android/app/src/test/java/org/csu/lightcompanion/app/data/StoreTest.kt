package org.csu.lightcompanion.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 服务器地址规范化：Retrofit 要求 baseUrl 以 / 结尾，且必须带协议 */
class StoreTest {

    @Test
    fun addsSchemeWhenMissing() {
        assertEquals("http://192.168.1.5:8080/api/", Store.normalize("192.168.1.5:8080/api"))
    }

    @Test
    fun keepsHttpsAndAddsTrailingSlash() {
        assertEquals("https://example.com/api/", Store.normalize("https://example.com/api"))
    }

    @Test
    fun blankFallsBackToDefault() {
        assertEquals(Store.DEFAULT_BASE, Store.normalize("   "))
    }

    @Test
    fun alreadyNormalizedStaysSame() {
        assertEquals("http://10.0.2.2:8080/api/", Store.normalize("http://10.0.2.2:8080/api/"))
    }
}
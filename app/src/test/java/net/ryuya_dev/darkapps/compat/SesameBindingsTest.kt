package net.ryuya_dev.darkapps.compat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SesameBindingsTest {
    @Test
    fun homeUrlAcceptsRelativeAndAbsoluteFormsWithOptionalQueries() {
        for (prefix in listOf("", "https://biz.candyhouse.co")) {
            for (suffix in listOf("", "&fromType=app", "&background=1", "&theme=dark&lang=ja")) {
                val url = "$prefix/?appHome=1$suffix"
                assertTrue(url, SesameBindings.isHomeUrlFragment(url))
            }
        }
    }

    @Test
    fun homeUrlRequiresTheExactOriginPathAndFirstQueryValue() {
        for (url in listOf(
            "http://biz.candyhouse.co/?appHome=1",
            "https://biz.candyhouse.co.example.org/?appHome=1",
            "https://biz.candyhouse.co/other/?appHome=1",
            "/?other=1&appHome=1",
            "/?appHome=0",
            "/?appHome=10",
            "https://biz.candyhouse.co/?appHome=1#other",
        )) {
            assertFalse(url, SesameBindings.isHomeUrlFragment(url))
        }
    }
}

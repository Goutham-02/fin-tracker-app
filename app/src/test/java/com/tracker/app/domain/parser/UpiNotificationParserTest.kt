package com.tracker.app.domain.parser

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpiNotificationParserTest {

    @Test
    fun parsesAtLeast10SamplesPerUpiApp() {
        val stream = javaClass.classLoader!!.getResourceAsStream("upi_notifications.json")
        assertThat(stream).isNotNull()
        val array = JSONArray(stream!!.bufferedReader().use { it.readText() })

        val countsByApp = mutableMapOf<String, Int>()
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val app = item.getString("app")
            countsByApp[app] = (countsByApp[app] ?: 0) + 1

            val pkg = item.getString("pkg")
            val title = item.getString("title")
            val text = item.getString("text")
            val expected = item.getString("expected")

            val parsed = UpiNotificationParser.parse(pkg, title, text)
            if (expected == "IGNORED") {
                assertWithMessage("[$app #$i] '$title | $text' expected IGNORED")
                    .that(parsed).isNull()
            } else {
                assertWithMessage("[$app #$i] '$title | $text' expected PARSED")
                    .that(parsed).isNotNull()
                parsed!!
                assertWithMessage("[$app #$i] type mismatch")
                    .that(parsed.type.name).isEqualTo(item.getString("type"))
                assertWithMessage("[$app #$i] amount mismatch")
                    .that(parsed.amountPaise).isEqualTo(item.getLong("amountPaise"))
                assertWithMessage("[$app #$i] payee '${parsed.payeeName}' mismatch")
                    .that(parsed.payeeName.lowercase())
                    .contains(item.getString("payee").lowercase())
                if (item.has("refNo")) {
                    assertThat(parsed.refNo).isEqualTo(item.getString("refNo"))
                }
            }
        }

        assertThat(countsByApp["gpay"]).isAtLeast(10)
        assertThat(countsByApp["phonepe"]).isAtLeast(10)
        assertThat(countsByApp["bhim"]).isAtLeast(10)
    }

    @Test
    fun ignoresUnsupportedPackage() {
        val parsed = UpiNotificationParser.parse(
            packageName = "com.whatsapp",
            title = "Payment",
            text = "Paid ₹500 to Swiggy"
        )
        assertThat(parsed).isNull()
    }
}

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
class SmsParserTest {

    @Test
    fun parsesAllSampleSmsMessagesFromResource() {
        val stream = javaClass.classLoader!!.getResourceAsStream("sms_samples.json")
        assertThat(stream).isNotNull()
        val jsonText = stream!!.bufferedReader().use { it.readText() }
        val samples = JSONArray(jsonText)
        assertThat(samples.length()).isAtLeast(25)

        val fixedTime = 1764595200000L
        for (i in 0 until samples.length()) {
            val item = samples.getJSONObject(i)
            val name = item.getString("name")
            val sender = item.getString("sender")
            val body = item.getString("body")
            val expectedOutcome = item.getString("expectedOutcome")

            val outcome = SmsParser.parse(sender = sender, body = body, receivedAtMs = fixedTime)

            when (expectedOutcome) {
                "PARSED" -> {
                    assertWithMessage("[$name] expected PARSED but got $outcome")
                        .that(outcome)
                        .isInstanceOf(SmsParseOutcome.Parsed::class.java)
                    val parsed = outcome as SmsParseOutcome.Parsed

                    assertWithMessage("[$name] type mismatch")
                        .that(parsed.type.name)
                        .isEqualTo(item.getString("expectedType"))

                    assertWithMessage("[$name] amountPaise mismatch")
                        .that(parsed.amountPaise)
                        .isEqualTo(item.getLong("expectedAmountPaise"))

                    if (item.has("expectedMerchantContains")) {
                        val expectedSub = item.getString("expectedMerchantContains")
                        assertWithMessage("[$name] merchant '${parsed.merchant}' missing '$expectedSub'")
                            .that(parsed.merchant.lowercase())
                            .contains(expectedSub.lowercase())
                    }
                    if (item.has("expectedLast4")) {
                        assertWithMessage("[$name] last4 mismatch")
                            .that(parsed.accountLast4)
                            .isEqualTo(item.getString("expectedLast4"))
                    }
                    if (item.has("expectedRefNo")) {
                        assertWithMessage("[$name] refNo mismatch")
                            .that(parsed.refNo)
                            .isEqualTo(item.getString("expectedRefNo"))
                    }
                }
                "IGNORED" -> {
                    assertWithMessage("[$name] expected IGNORED but got $outcome")
                        .that(outcome)
                        .isEqualTo(SmsParseOutcome.Ignored)
                }
                "UNPARSED" -> {
                    assertWithMessage("[$name] expected UNPARSED but got $outcome")
                        .that(outcome)
                        .isInstanceOf(SmsParseOutcome.Unparsed::class.java)
                }
                else -> error("Unknown expectedOutcome: $expectedOutcome")
            }
        }
    }

    @Test
    fun supportsCustomUserBankSender() {
        val outcome = SmsParser.parse(
            sender = "VM-MYBANK-S",
            body = "Rs.500.00 debited from A/c XX1122 to Chai Point on 01-12-26.",
            receivedAtMs = 1764595200000L,
            customBankCodes = setOf("MYBANK")
        )
        assertThat(outcome).isInstanceOf(SmsParseOutcome.Parsed::class.java)
        val parsed = outcome as SmsParseOutcome.Parsed
        assertThat(parsed.amountPaise).isEqualTo(50_000L)
        assertThat(parsed.accountLast4).isEqualTo("1122")
    }
}

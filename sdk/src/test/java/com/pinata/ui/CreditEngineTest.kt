package com.pinata.ui

import android.app.Activity
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreditEngineTest {

  private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
  private val creditEngine = PinataCreditEngineView(activity)
  private val webView = creditEngine.getChildAt(0) as WebView

  @Test
  fun `loads the credit engine component with the token, the texts and the error message`() {
    creditEngine.environment = PinataEnvironment.SANDBOX
    creditEngine.userToken = "token"
    creditEngine.errorMessage = "Try again later"
    creditEngine.customization.rentReportingTitle = "Rent history"
    creditEngine.load()

    val page = shadowOf(webView).lastLoadDataWithBaseURL
    assertEquals("https://sandbox.pinata.ai", page.baseUrl)
    assertTrue(page.data.contains("<credit-engine-pinata style=\"display:block;height:100vh\" useFixedHeight=\"false\""))
    assertTrue(page.data.contains(" usertoken=\"token\""))
    assertTrue(page.data.contains(" errorMessage=\"Try again later\""))
    assertTrue(page.data.contains("customization='{&quot;rentReportingTitle&quot;:&quot;Rent history&quot;}'"))
    assertTrue(page.data.contains("</credit-engine-pinata>"))
  }

  @Test
  fun `is not in event mode`() {
    assertFalse(creditEngine.buildCustomization().has("navigationMode"))
  }
}

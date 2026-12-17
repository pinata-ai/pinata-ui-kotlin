package com.pinata.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.webkit.WebResourceRequest
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

  private fun request(url: String, mainFrame: Boolean) = object : WebResourceRequest {
    override fun getUrl() = Uri.parse(url)
    override fun isForMainFrame() = mainFrame
    override fun isRedirect() = false
    override fun hasGesture() = true
    override fun getMethod() = "GET"
    override fun getRequestHeaders() = emptyMap<String, String>()
  }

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

  @Test
  fun `a support link inside the component opens the mail app instead of replacing the component`() {
    val overridden = shadowOf(webView).webViewClient
      .shouldOverrideUrlLoading(webView, request("mailto:support@pinata.ai", mainFrame = false))

    val started = shadowOf(activity).nextStartedActivity
    assertTrue(overridden)
    assertEquals(Intent.ACTION_VIEW, started.action)
    assertEquals("mailto:support@pinata.ai", started.dataString)
  }

  @Test
  fun `pages inside the component keep navigating in place`() {
    val client = shadowOf(webView).webViewClient

    assertFalse(client.shouldOverrideUrlLoading(webView, request("https://cdn.plaid.com/link/v2/stable/link.html", false)))
    assertFalse(client.shouldOverrideUrlLoading(webView, request("about:blank", false)))
    assertNull(shadowOf(activity).nextStartedActivity)
  }

  @Test
  fun `a link that opens a new window goes to the browser and its helper web view is destroyed`() {
    val transport = webView.WebViewTransport()
    val message = Message.obtain(Handler(Looper.getMainLooper())).apply { obj = transport }
    shadowOf(webView).webChromeClient.onCreateWindow(webView, false, true, message)
    val popup = transport.webView

    shadowOf(popup).webViewClient.shouldOverrideUrlLoading(popup, request("https://plaid.com/legal", mainFrame = true))
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals("https://plaid.com/legal", shadowOf(activity).nextStartedActivity.dataString)
    assertTrue(shadowOf(popup).wasDestroyCalled())
  }
}

package com.pinata.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.AttributeSet
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.browser.customtabs.CustomTabsIntent
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Base of every Pinata component view: a WebView around a generated host page with the
 * pinata-ui script and one web component. The host page forwards every `message` from the
 * component's iframes to native (registered once, here), and `window.open` targets
 * (deals, full Pinata account) open in Chrome Custom Tabs.
 *
 * Configure the properties, then call [load]. The component reads them on load only;
 * to change them afterwards, set and call [load] again. Detaching the view from the window
 * keeps it alive, so it can live in a scrolling list. Call [destroy] when the screen is done
 * with it; a destroyed view cannot be loaded again, so create a new instance.
 */
abstract class PinataComponentView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

  protected abstract val componentTag: String
  /** Wallet and Preview get `navigationMode: "events"`; Full Shopping is the destination. */
  protected open val usesEventMode = true

  var environment: PinataEnvironment = PinataEnvironment.PRODUCTION
  var userToken: String? = null
  var companyName: String? = null
  var errorMessage: String? = null
  /** Escape hatch for `customization` keys the SDK does not type yet; typed values win. */
  var extraCustomization: JSONObject = JSONObject()
  var onMarketplaceOpenListener: OnMarketplaceOpenListener? = null
  var onErrorListener: OnPinataErrorListener? = null
  var onDetailsConsumedListener: OnDetailsConsumedListener? = null
  var onContentHeightListener: OnContentHeightListener? = null
  /** Raw passthrough of every message, for events the SDK does not type (RN parity). */
  var onMessageListener: OnPinataMessageListener? = null

  protected val webView = WebView(context)
  private var bridgeSupported = true
  private var destroyed = false

  init {
    context.theme.obtainStyledAttributes(attrs, R.styleable.PinataComponentView, 0, 0).apply {
      getString(R.styleable.PinataComponentView_pinataCompanyName)?.let { companyName = it }
      getString(R.styleable.PinataComponentView_pinataErrorMessage)?.let { errorMessage = it }
      environment = PinataEnvironment.entries[
        getInt(R.styleable.PinataComponentView_pinataEnvironment, environment.ordinal)
      ]
      recycle()
    }
    configureWebView()
    addView(webView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun configureWebView() = with(webView) {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.setSupportMultipleWindows(true)
    webChromeClient = ComponentChromeClient()
    webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame && request.url.scheme !in SYSTEM_SCHEMES) return false
        openExternally(view.context, request.url)
        return true
      }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
      WebViewCompat.addWebMessageListener(this, "PinataBridge", setOf("*")) { _, message, _, _, _ ->
        onBridgeMessage(message.data ?: return@addWebMessageListener)
      }
    } else {
      bridgeSupported = false
    }
  }

  internal fun onBridgeMessage(data: String) {
    onMessageListener?.onMessage(data)
    if (!data.startsWith("{")) return
    val event = try { JSONObject(data) } catch (_: Exception) { return }
    when (event.optString("type")) {
      "pinata-marketplace-open" ->
        onMarketplaceOpenListener?.onMarketplaceOpen(MarketplaceOpenEvent.fromJson(event))
      "pinata-embed-details-consumed" -> onDetailsConsumedListener?.onDetailsConsumed()
      "pinata-content-height" ->
        event.optInt("height").takeIf { it > 0 }?.let { onContentHeightListener?.onContentHeight(it) }
      // `detail` is whatever pinata-ui put in the CustomEvent: a string or an object (kept as JSON).
      "pinata-error" ->
        onErrorListener?.onError(
          event.opt("detail")?.takeIf { it !== JSONObject.NULL }?.toString() ?: "",
        )
    }
  }

  fun load() {
    if (destroyed) {
      onErrorListener?.onError("This view was destroyed; create a new instance.")
      return
    }
    if (!bridgeSupported) {
      onErrorListener?.onError(
        "This device's WebView does not support web message listeners; Pinata events will not reach the app.",
      )
    }
    webView.loadDataWithBaseURL(environment.baseUrl, buildHostPage(), "text/html", "utf-8", null)
  }

  fun destroy() {
    if (destroyed) return
    destroyed = true
    removeView(webView)
    webView.destroy()
  }

  /** The view's typed `customization`, serialized; null when nothing was set. */
  internal abstract fun componentCustomization(): JSONObject?

  internal open fun buildCustomization(): JSONObject =
    buildCustomizationJson(extraCustomization, componentCustomization(), usesEventMode, companyName)

  internal open fun elementAttributes(): String =
    buildElementAttributes(environment, userToken, buildCustomization(), errorMessage)

  private fun buildHostPage(): String =
    buildHostPage(environment.scriptUrl, componentTag, elementAttributes())
}

internal fun buildCustomizationJson(
  extra: JSONObject,
  component: JSONObject?,
  eventMode: Boolean,
  companyName: String?,
): JSONObject {
  val json = JSONObject(extra.toString())
  json.mergeDeep(component)
  if (eventMode) json.put("navigationMode", "events")
  companyName?.let { if (!json.has("companyName")) json.put("companyName", it) }
  return json
}

internal fun buildElementAttributes(
  environment: PinataEnvironment,
  userToken: String?,
  customization: JSONObject,
  errorMessage: String? = null,
): String {
  val attributes = StringBuilder(" useFixedHeight=\"false\"")
  environment.elementEnvironment?.let { attributes.append(" environment=\"$it\"") }
  userToken?.let { attributes.append(" usertoken=\"${escapeAttribute(it)}\"") }
  errorMessage?.let { attributes.append(" errorMessage=\"${escapeAttribute(it)}\"") }
  attributes.append(" customization='${escapeAttribute(customization.toString())}'")
  return attributes.toString()
}

internal fun buildHostPage(scriptUrl: String, componentTag: String, elementAttributes: String): String = """
  <!doctype html>
  <html>
  <head>
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <style>html, body { margin: 0; height: 100%; }</style>
  <script type="module" src="$scriptUrl"></script>
  <script>
    addEventListener("message", e => PinataBridge.postMessage(JSON.stringify(e.data)));
    addEventListener("DOMContentLoaded", () =>
      document.body.firstElementChild.addEventListener("pinata-error", e =>
        PinataBridge.postMessage(JSON.stringify({type: "pinata-error", detail: e.detail instanceof Error ? e.detail.message : e.detail == null ? "" : e.detail}))));
  </script>
  </head>
  <body>
  <$componentTag style="display:block;height:100vh"$elementAttributes></$componentTag>
  </body>
  </html>
""".trimIndent()

internal fun escapeAttribute(value: String) =
  value.replace("&", "&amp;").replace("'", "&#39;").replace("\"", "&quot;")

internal val SYSTEM_SCHEMES = setOf("mailto", "tel", "sms")

internal fun openExternally(context: Context, uri: Uri) {
  if (uri.scheme !in SYSTEM_SCHEMES) return CustomTabsIntent.Builder().build().launchUrl(context, uri)
  try {
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
  } catch (_: ActivityNotFoundException) {
  }
}

private class ComponentChromeClient : WebChromeClient() {

  override fun onShowFileChooser(
    webView: WebView,
    filePathCallback: ValueCallback<Array<Uri>>,
    fileChooserParams: FileChooserParams,
  ): Boolean {
    showFileChooser(webView.context, filePathCallback, fileChooserParams)
    return true
  }

  override fun onCreateWindow(
    view: WebView,
    isDialog: Boolean,
    isUserGesture: Boolean,
    resultMsg: Message,
  ): Boolean {
    val popup = WebView(view.context)
    popup.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        openExternally(view.context, request.url)
        Handler(Looper.getMainLooper()).post { view.destroy() }
        return true
      }
    }
    (resultMsg.obj as WebView.WebViewTransport).webView = popup
    resultMsg.sendToTarget()
    return true
  }
}

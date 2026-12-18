# Credit engine on Android

`PinataCreditEngineView` shows the Piñata credit engine, the `credit-engine-pinata` web component,
as a native Android `View`. This guide has everything needed to add it to an app. The marketplace
components of the SDK are in the [README](README.md).

[Partner API reference](https://www.pinata.ai/partners/api/v1/redoc/)

## What it is

The credit engine shows the renter their rent reporting and, when their account has it, their
credit score. The component decides what to show from the renter's account. A renter who has not
finished the credit onboarding goes through it in the same view, and at the end the view shows
their rent reporting.

- **It needs a `userToken`.** There is no anonymous version: without the token the view stays
  empty.
- **It is self-contained.** The onboarding and the credit view happen inside the view, and it
  sends no navigation events, so there is no other screen to open from your app.

## Installation

Requires Android 7.0 (API 24) or higher and version **0.5.0** or later of the SDK.

Add the Piñata repository in `settings.gradle.kts`. The `exclusiveContent` filter makes Gradle
look up only `ai.pinata` there, and everything else in your usual repositories:

```kotlin
dependencyResolutionManagement {
  repositories {
    google()
    mavenCentral()
    exclusiveContent {
      forRepository { maven { url = uri("https://static.pinata.ai/static/android/maven") } }
      filter { includeGroup("ai.pinata") }
    }
  }
}
```

Then add the dependency to your app module:

```kotlin
dependencies {
  implementation("ai.pinata:pinata-ui:0.5.0")
}
```

There is no permission to add: the SDK already declares `INTERNET`.

## Show the credit engine

Create the view with an `Activity` as its context, set the token and call `load()`. Call
`destroy()` when the screen is finished with it:

```kotlin
import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.pinata.ui.OnPinataErrorListener
import com.pinata.ui.PinataCreditEngineView
import com.pinata.ui.PinataEnvironment

class CreditEngineActivity : Activity() {

  private lateinit var creditEngine: PinataCreditEngineView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    creditEngine = PinataCreditEngineView(this).apply {
      environment = PinataEnvironment.SANDBOX
      userToken = intent.getStringExtra("userToken") // required
      onErrorListener = OnPinataErrorListener { message -> Log.w("Pinata", message) }
    }
    setContentView(creditEngine)
    creditEngine.load()
  }

  override fun onDestroy() {
    creditEngine.destroy()
    super.onDestroy()
  }
}
```

The view is a plain Android `View`: add it to any layout, use it from Java (setters such as
`setUserToken(...)`), or from Jetpack Compose through `AndroidView`, calling `destroy()` in its
`onRelease`.

## Where the userToken comes from

The view takes the same `userToken` as the web component. Get it on your backend through the
Partner API: `auth/retrieve-token/` for the company token, then `auth/retrieve-user-token/` for
the renter. Send only the user token to the app. Your client ID, key and secret must never ship
inside the app.

## Customization

`creditEngine.customization` is a `CreditEngineCustomization`. Every field is optional:

| Field | What it does | Default |
| --- | --- | --- |
| `rentReportingTitle` | Title of the rent reporting section | "Rent reporting" |
| `creditScoreTitle` | Title of the credit score section | "Your credit score" |
| `currentPageUrl` | The screen that shows the component, used in analytics | "not-informed" |

```kotlin
creditEngine.customization.rentReportingTitle = "My rent payments"
creditEngine.customization.creditScoreTitle = "My score"
creditEngine.customization.currentPageUrl = "native-app/credit"
```

An empty text counts as not set, so the default applies. Keys the SDK does not type yet go in
`extraCustomization` (a `JSONObject`); when both set the same key, the typed field wins.

The view also has `errorMessage`: the text the component shows when it fails to load, in place of
its default message.

## Errors

`onErrorListener` is called when the component cannot load, for example with an invalid or expired
token. It receives the reason as a string and runs on the main thread. The component shows its
own error message on screen in that case, or the text you set in `errorMessage`.

## Good to know

- **Environments:** `PRODUCTION` (default) and `SANDBOX` for testing. Use tokens from the same
  environment.
- **Size:** the component fills the view. Give the view a height, or let it fill its parent
  (`MATCH_PARENT` or a layout weight). The onboarding has several steps with forms, so give it a
  screen of its own instead of a small card.
- **Properties are read by `load()`.** To change them later, set them and call `load()` again.
- **Release it with `destroy()`.** Call `destroy()` when the screen is finished with the component
  (for example in `onDestroy` or `onDestroyView`); it releases the `WebView`. A destroyed view
  cannot be loaded again: create a new instance.
- **File uploads:** the onboarding asks the renter for files, such as the lease and a payment
  proof. The view opens the system file picker from the `Activity` that shows it. It needs no
  permission and no manifest entry, but the view must be created with an `Activity` context:
  with any other context the picker does not open.
- **Bank connection:** the credit engine connects the renter's bank with Plaid inside the view.
  A bank that signs in on its own site opens in Chrome Custom Tabs; after the renter finishes
  there and closes it, the component carries on by itself after a short wait.
- **Links:** pages that leave the component open in Chrome Custom Tabs. Email and phone links
  (`mailto:`, `tel:`, `sms:`) open in the device's apps.

## Example app

[pinata-ui-kotlin-example-app](https://github.com/pinata-ai/pinata-ui-kotlin-example-app) is a
complete app built with the SDK. Log in with your sandbox credentials and pick **Credit Engine**
in the menu.

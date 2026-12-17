# pinata-ui-kotlin

Android SDK for the Piñata components: the marketplace and the credit engine. Each component is a
native `View` that renders the Piñata web component in a `WebView` and delivers its events to your
app as typed callbacks. It is the native counterpart of
[pinata-ui-react-native](https://github.com/pinata-ai/pinata-ui-react-native).

[Partner API reference](https://www.pinata.ai/partners/api/v1/redoc/)

## Installation

Requires Android 7.0 (API 24) or higher.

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
  implementation("ai.pinata:pinata-ui:0.4.0")
}
```

## Components

| View | Web component | `userToken` |
| --- | --- | --- |
| `PinataMarketplaceWalletView` | `pinata-marketplace-wallet` | Optional: leave it out for renters who are not on Piñata yet |
| `PinataMarketplacePreviewView` | `pinata-marketplace-preview` | Optional: leave it out for renters who are not on Piñata yet |
| `PinataFullShoppingView` | `pinata-marketplace-full-shopping` | Required: without it the view stays empty |
| `PinataCreditEngineView` | `credit-engine-pinata` | Required: without it the view stays empty |

Wallet and Preview run in event mode: a click that would open the marketplace reaches your app as
a `MarketplaceOpenEvent` instead of navigating. Your app then opens Full Shopping, the complete
marketplace.

The credit engine is self-contained: rent reporting, the credit score and their onboarding all
happen inside the view, and it sends no navigation events to your app.

## Usage

Show the Wallet (the Preview works the same way):

```kotlin
val wallet = PinataMarketplaceWalletView(context).apply {
  environment = PinataEnvironment.SANDBOX
  userToken = token // null for renters who are not on Piñata yet
  customization.companyName = "your-company"
  onMarketplaceOpenListener = OnMarketplaceOpenListener { event ->
    if (event.authenticated) openFullShopping(event) else startOnboarding()
  }
  onErrorListener = OnPinataErrorListener { message -> Log.w("Pinata", message) }
}
container.addView(wallet, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
wallet.load()
```

Open Full Shopping, on the clicked item when the event carries one:

```kotlin
fun openFullShopping(event: MarketplaceOpenEvent) {
  val fullShopping = PinataFullShoppingView(context).apply {
    environment = PinataEnvironment.SANDBOX
    userToken = token // required
    detailsId = event.detailsId // null opens the marketplace home
    detailsType = event.detailsType
  }
  container.removeAllViews()
  container.addView(fullShopping, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
  fullShopping.load()
}
```

To show the Wallet as a card that is as tall as its content (for example as an item of a
scrolling list), start with an estimated height and set the real one from
`onContentHeightListener`:

```kotlin
val density = context.resources.displayMetrics.density
val wallet = PinataMarketplaceWalletView(context).apply {
  environment = PinataEnvironment.SANDBOX
  userToken = token
  onContentHeightListener = OnContentHeightListener { heightDp ->
    layoutParams = layoutParams.apply { height = (heightDp * density).roundToInt() }
  }
}
list.addView(wallet, ViewGroup.LayoutParams(MATCH_PARENT, (350 * density).roundToInt()))
wallet.load()
```

In Jetpack Compose, keep the height in a state and use it in `Modifier.height(heightDp.dp)`.

When `authenticated` is `false`, the renter has no Piñata account yet: create it through your
backend integration (see the Partner API reference) and onboard them, then pass their `userToken`.

Show the credit engine. It decides what the renter sees from their account (rent reporting, the
credit score, or the onboarding when it is still needed):

```kotlin
val creditEngine = PinataCreditEngineView(context).apply {
  environment = PinataEnvironment.SANDBOX
  userToken = token // required
  customization.rentReportingTitle = "Rent reporting"
  onErrorListener = OnPinataErrorListener { message -> Log.w("Pinata", message) }
}
container.addView(creditEngine, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
creditEngine.load()
```

## Events

`MarketplaceOpenEvent` has `source`, `authenticated`, `detailsId`, `detailsType` and `entryPoint`.

| Click | `source` | `detailsId` / `detailsType` | `entryPoint` |
| --- | --- | --- | --- |
| Wallet main button | `wallet` | none | none |
| Preview card | `preview` | the item; `detailsType` is `deal`, `reward` or `giveaway` | none |
| Preview "View all" | `preview` | none | `featured` or `browse_marketplace` |
| "Claim your prize" banner (Wallet or Preview, after the renter wins a giveaway) | `wallet` or `preview` | the giveaway, `giveaway` | `winner_banner` |

Pass `detailsId` and `detailsType` to `PinataFullShoppingView` as they are. Other listeners:

| Listener | Called when |
| --- | --- |
| `onDetailsConsumedListener` (Full Shopping) | The item passed in `detailsId` was opened, or the renter declined the consent screen that comes before it |
| `onContentHeightListener` (Wallet) | The Wallet rendered or its height changed. Receives the height of its content in dp |
| `onErrorListener` | The component reports an error while loading (for example an invalid or expired `userToken`), the device's WebView cannot deliver events to the app, or `load()` is called after `destroy()` |
| `onMessageListener` | Every message the component posts, as a raw JSON string, also the ones that have a typed listener |

All listeners run on the main thread.

## Customization

Each view has a typed `customization` (`WalletCustomization`, `PreviewCustomization`,
`FullShoppingCustomization`, `CreditEngineCustomization`) whose fields map to the web component's
`customization` keys. Only the fields you set are sent; the component applies its defaults to the
rest.

```kotlin
wallet.customization.ctaText = "Browse marketplace"
wallet.customization.colorScheme.primaryColor = "#0055FF"
```

Keys the SDK does not type yet go in `extraCustomization` (a `JSONObject`), also inside nested
objects such as `labels` or `colorScheme`. The two are merged key by key at every level, so a key
added to the web component works without an SDK update. When both set the same key, the typed
field wins.

`CreditEngineCustomization` has `rentReportingTitle` and `creditScoreTitle` (the titles of the two
sections) and `currentPageUrl` (the screen that shows the component, used in analytics).

Every view also has `errorMessage`: the text the component shows when it fails to load, in place
of its default message.

## Good to know

- **Environments:** `PRODUCTION` (default) and `SANDBOX` for testing. Use tokens from the same
  environment.
- **Size:** the component fills the view. Give the view a height, or let it fill its parent
  (`MATCH_PARENT` or a layout weight). The Wallet reports the height of its content through
  `onContentHeightListener`, so you can size it to fit; the Preview and Full Shopping do not.
  With the listener set, a Wallet narrower than about 384dp shows its offer in the narrow layout
  (image on top), which is taller.
- **Properties are read by `load()`.** To change them later, set them and call `load()` again.
- **Release it with `destroy()`.** Call `destroy()` when the screen is finished with the component
  (for example in `onDestroy` or `onDestroyView`); it releases the `WebView`. A destroyed view
  cannot be loaded again: create a new instance.
- **Scrolling lists:** detaching the view from the window keeps it as it was, so it can be an item
  of a `RecyclerView` or a `LazyColumn` and come back without reloading.
- **Links:** pages that leave the component, such as a deal on the merchant's site, open in
  Chrome Custom Tabs. Email and phone links (`mailto:`, `tel:`, `sms:`) open in the device's apps.
- **File uploads:** when the component asks for a file (the credit engine asks for the lease and
  for a payment proof), the view opens the system file picker from the `Activity` that shows it.
  It needs no permission and no manifest entry. Create the view with an `Activity` context.
- **Bank connection:** the credit engine connects the renter's bank with Plaid inside the view.
  A bank that signs in on its own site opens in Chrome Custom Tabs; after the renter finishes
  there and closes it, the component carries on by itself after a short wait.
- **Java:** the API is Java-friendly (setters such as `setUserToken(...)`, lambdas for listeners).
- **Jetpack Compose:** the views are plain Android `View`s; use them through `AndroidView`, and
  call `destroy()` in its `onRelease`.

## Development

The repo has the `sdk` library and two demo apps: `app` (Kotlin: Wallet and Preview open Full
Shopping on the clicked item, plus the credit engine) and `demo-java` (pure Java). Requirements: JDK
17 and the Android SDK with platform 36, or Android Studio.

```bash
./gradlew :app:installDebug -PdemoToken=<user token> -PdemoEnv=SANDBOX
./gradlew :demo-java:installDebug -PdemoToken=<user token> -PdemoEnv=SANDBOX
```

Without `demoToken` the demos run anonymous (Full Shopping and the credit engine won't open). Debug
builds are inspectable from `chrome://inspect`. Releases: see [RELEASE.md](RELEASE.md).

## License

MIT

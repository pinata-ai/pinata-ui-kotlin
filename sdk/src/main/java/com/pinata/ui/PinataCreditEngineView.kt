package com.pinata.ui

import android.content.Context
import android.util.AttributeSet

class PinataCreditEngineView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
) : PinataComponentView(context, attrs) {

  override val componentTag = "credit-engine-pinata"
  override val usesEventMode = false

  var customization: CreditEngineCustomization = CreditEngineCustomization()

  override fun componentCustomization() = customization.toJson()
}

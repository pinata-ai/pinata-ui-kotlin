@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.pinata.ui

import android.app.Activity
import android.app.Fragment
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams

internal class FileChooserFragment : Fragment() {

  internal var chooser: Intent? = null
  internal var callback: ValueCallback<Array<Uri>>? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    retainInstance = true
    val chooser = chooser ?: return deliver(null)
    try {
      startActivityForResult(chooser, 0)
    } catch (_: ActivityNotFoundException) {
      deliver(null)
    }
  }

  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) =
    deliver(data?.takeIf { resultCode == Activity.RESULT_OK }?.let(::selectedUris))

  internal fun deliver(uris: Array<Uri>?) {
    callback?.onReceiveValue(uris)
    callback = null
    fragmentManager?.beginTransaction()?.remove(this)?.commitAllowingStateLoss()
  }
}

internal fun showFileChooser(context: Context, callback: ValueCallback<Array<Uri>>, params: FileChooserParams) {
  val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
    ?: return callback.onReceiveValue(null)
  (activity.fragmentManager.findFragmentByTag(FILE_CHOOSER_TAG) as? FileChooserFragment)?.deliver(null)
  val fragment = FileChooserFragment()
  fragment.chooser = chooserIntent(params.acceptTypes, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
  fragment.callback = callback
  activity.fragmentManager.beginTransaction().add(fragment, FILE_CHOOSER_TAG).commitAllowingStateLoss()
}

internal const val FILE_CHOOSER_TAG = "com.pinata.ui.FILE_CHOOSER"

internal fun chooserIntent(acceptTypes: Array<String>, multiple: Boolean): Intent {
  val mimeTypes = acceptedMimeTypes(acceptTypes)
  return Intent(Intent.ACTION_GET_CONTENT)
    .addCategory(Intent.CATEGORY_OPENABLE)
    .setType(mimeTypes.singleOrNull() ?: "*/*")
    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
    .apply { if (mimeTypes.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes) }
}

internal fun acceptedMimeTypes(acceptTypes: Array<String>): Array<String> =
  acceptTypes
    .flatMap { it.split(",") }
    .map { it.trim().lowercase() }
    .mapNotNull {
      if (it.startsWith(".")) MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1)) else it.ifEmpty { null }
    }
    .distinct()
    .toTypedArray()

internal fun selectedUris(data: Intent): Array<Uri>? =
  data.clipData?.let { clip -> Array(clip.itemCount) { clip.getItemAt(it).uri } } ?: data.data?.let { arrayOf(it) }

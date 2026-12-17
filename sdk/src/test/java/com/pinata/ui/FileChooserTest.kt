@file:Suppress("DEPRECATION")

package com.pinata.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FileChooserTest {

  private val host = Robolectric.buildActivity(Activity::class.java).setup().get()
  private val results = mutableListOf<List<Uri>?>()
  private val callback = ValueCallback<Array<Uri>> { results += it?.toList() }
  private val webAccept = arrayOf(".jpg", ".jpeg", ".png", ".pdf", ".heic", ".heif")

  private fun params(accept: Array<String>, mode: Int = FileChooserParams.MODE_OPEN) = object : FileChooserParams() {
    override fun getMode() = mode
    override fun getAcceptTypes() = accept
    override fun isCaptureEnabled() = false
    override fun getTitle() = null
    override fun getFilenameHint() = null
    override fun createIntent() = Intent()
  }

  private fun openChooser(accept: Array<String> = webAccept, mode: Int = FileChooserParams.MODE_OPEN): FileChooserFragment {
    showFileChooser(host, callback, params(accept, mode))
    shadowOf(Looper.getMainLooper()).idle()
    return host.fragmentManager.findFragmentByTag(FILE_CHOOSER_TAG) as FileChooserFragment
  }

  private fun openChoosers() = host.fragmentManager.run {
    executePendingTransactions()
    listOfNotNull(findFragmentByTag(FILE_CHOOSER_TAG))
  }

  @Before
  fun mimeTypes() {
    shadowOf(MimeTypeMap.getSingleton()).apply {
      addExtensionMimeTypeMapping("jpg", "image/jpeg")
      addExtensionMimeTypeMapping("jpeg", "image/jpeg")
      addExtensionMimeTypeMapping("png", "image/png")
      addExtensionMimeTypeMapping("pdf", "application/pdf")
      addExtensionMimeTypeMapping("heic", "image/heic")
    }
  }

  @Test
  fun `file extensions of the web accept list become mime types`() {
    assertArrayEquals(
      arrayOf("image/jpeg", "image/png", "application/pdf", "image/heic"),
      acceptedMimeTypes(webAccept),
    )
    assertArrayEquals(arrayOf("image/png", "application/pdf"), acceptedMimeTypes(arrayOf(" .PNG , application/pdf")))
    assertEquals(0, acceptedMimeTypes(arrayOf("")).size)
  }

  @Test
  fun `chooser filters by the accepted types`() {
    val several = chooserIntent(webAccept, multiple = false)
    assertEquals(Intent.ACTION_GET_CONTENT, several.action)
    assertTrue(several.hasCategory(Intent.CATEGORY_OPENABLE))
    assertEquals("*/*", several.type)
    assertEquals(4, several.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.size)
    assertFalse(several.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, true))

    val one = chooserIntent(arrayOf(".pdf"), multiple = true)
    assertEquals("application/pdf", one.type)
    assertFalse(one.hasExtra(Intent.EXTRA_MIME_TYPES))
    assertTrue(one.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))

    assertEquals("*/*", chooserIntent(arrayOf(""), multiple = false).type)
  }

  @Test
  fun `the picker opens from the screen that shows the component, so the page can read the file`() {
    val chooser = openChooser()
    val picker = shadowOf(host).nextStartedActivityForResult

    assertEquals(Intent.ACTION_GET_CONTENT, picker.intent.action)
    assertEquals(host, chooser.activity)
  }

  @Test
  fun `the picked file reaches the page`() {
    val file = Uri.parse("content://docs/lease.pdf")
    openChooser().onActivityResult(0, Activity.RESULT_OK, Intent().setData(file))

    assertEquals(listOf<List<Uri>?>(listOf(file)), results)
    assertEquals(0, openChoosers().size)
  }

  @Test
  fun `several picked files reach the page`() {
    val chooser = openChooser(mode = FileChooserParams.MODE_OPEN_MULTIPLE)
    assertTrue(shadowOf(host).nextStartedActivityForResult.intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))

    val first = Uri.parse("content://docs/1.png")
    val second = Uri.parse("content://docs/2.png")
    val clip = ClipData.newRawUri("", first).apply { addItem(ClipData.Item(second)) }
    chooser.onActivityResult(0, Activity.RESULT_OK, Intent().apply { clipData = clip })

    assertEquals(listOf<List<Uri>?>(listOf(first, second)), results)
  }

  @Test
  fun `cancelling answers the page with nothing so the input works again`() {
    openChooser().onActivityResult(0, Activity.RESULT_CANCELED, null)

    assertEquals(listOf<List<Uri>?>(null), results)
    assertEquals(0, openChoosers().size)
  }

  @Test
  fun `a second request cancels the one still open`() {
    val first = openChooser()
    val second = openChooser()
    assertEquals(listOf<List<Uri>?>(null), results)
    assertTrue(first !== second)

    second.onActivityResult(0, Activity.RESULT_CANCELED, null)
    assertEquals(listOf<List<Uri>?>(null, null), results)
    assertEquals(0, openChoosers().size)
  }

  @Test
  fun `no file picker on the device answers the page with nothing`() {
    shadowOf(host.application).checkActivities(true)
    showFileChooser(host, callback, params(webAccept))
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(listOf<List<Uri>?>(null), results)
    assertEquals(0, openChoosers().size)
  }

  @Test
  fun `a view outside an activity answers the page with nothing`() {
    showFileChooser(host.applicationContext, callback, params(webAccept))

    assertEquals(listOf<List<Uri>?>(null), results)
  }

  @Test
  fun `a chooser restored without its request closes itself`() {
      host.fragmentManager.beginTransaction().add(FileChooserFragment(), FILE_CHOOSER_TAG).commit()
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(0, openChoosers().size)
    assertEquals(0, results.size)
  }
}

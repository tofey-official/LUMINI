package com.lumini.ai

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var selectedImage: ByteArray? = null
    private var selectedMime = "image/jpeg"
    private var resultImage: ByteArray? = null
    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var actionButtons: List<Button>
    private lateinit var saveButton: Button
    private lateinit var shareButton: Button
    private lateinit var compareRow: LinearLayout
    private lateinit var originalButton: Button
    private lateinit var resultButton: Button

    private val purple = Color.rgb(175, 55, 255)
    private val backgroundColor = Color.rgb(12, 8, 20)
    private val panel = Color.rgb(28, 20, 41)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(30, 12, 49), backgroundColor, Color.rgb(13, 8, 22)))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }
        setContentView(scroll)

        val brand = TextView(this).apply {
            text = "✦  LUMINI  AI"
            textSize = 27f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            letterSpacing = .05f
        }
        page.addView(brand, match())
        page.addView(label("استوديو الصور الذكي", 15f, Color.rgb(202, 178, 224), Gravity.CENTER),
            margins(match(), top = 5, bottom = 24))

        val welcome = TextView(this).apply {
            text = "خلّي صورك تلمع ✨\nاختَر صورة وابدأ الإبداع"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.RIGHT
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        page.addView(welcome, margins(match(), bottom = 16))

        val imageCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(panel, 22)
        }
        preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackground(rounded(Color.rgb(43, 30, 58), 16))
            setImageDrawable(null)
            contentDescription = "معاينة الصورة"
        }
        imageCard.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230)))
        compareRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        originalButton = Button(this).apply {
            text = "الأصلية"; isAllCaps = false; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(72, 52, 91), 12)
            setOnClickListener { showOriginal() }
        }
        resultButton = Button(this).apply {
            text = "بعد التحسين"; isAllCaps = false; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(110, 42, 164), 12)
            setOnClickListener { showResult() }
        }
        compareRow.addView(originalButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        compareRow.addView(resultButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
        imageCard.addView(compareRow, margins(match(), top = 10))
        val choose = Button(this).apply {
            text = "＋  اختَر صورة من جهازك"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(purple, 15)
            setOnClickListener { openImagePicker() }
        }
        imageCard.addView(choose, margins(match(), top = 12))
        page.addView(imageCard, margins(match(), bottom = 24))

        page.addView(label("اختَر الأداة", 19f, Color.WHITE, Gravity.RIGHT), margins(match(), bottom = 10))
        val modes = listOf(
            "تحسين HD" to "توضيح التفاصيل ورفع جودة الصورة",
            "تحسين فائق" to "تحسين الألوان والتفاصيل المتقدم",
            "ستايل كرتوني" to "حوّل الصورة إلى رسم فني",
            "ستيكر ذكي" to "أنشئ ملصقًا من صورتك"
        )
        actionButtons = modes.mapIndexed { index, (title, detail) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = rounded(panel, 18)
                isEnabled = false
                alpha = .58f
            }
            val icon = TextView(this).apply {
                text = listOf("✧", "✦", "🎨", "☻")[index]
                textSize = 25f
                setTextColor(Color.rgb(217, 143, 255))
                gravity = Gravity.CENTER
            }
            card.addView(icon, LinearLayout.LayoutParams(dp(44), dp(48)))
            val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            textCol.addView(label(title, 16f, Color.WHITE, Gravity.RIGHT), match())
            textCol.addView(label(detail, 12f, Color.rgb(178, 162, 190), Gravity.RIGHT), margins(match(), top = 4))
            card.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val button = Button(this).apply {
                text = "ابدأ"
                textSize = 13f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = rounded(Color.rgb(110, 42, 164), 12)
                isEnabled = false
                setOnClickListener { processImage(index) }
            }
            card.addView(button, LinearLayout.LayoutParams(dp(72), dp(44)))
            page.addView(card, margins(match(), bottom = 10))
            button
        }

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
            progressTintList = android.content.res.ColorStateList.valueOf(purple)
        }
        page.addView(progress, margins(match(), top = 14, bottom = 8))
        status = label("", 14f, Color.rgb(220, 200, 232), Gravity.CENTER)
        page.addView(status, margins(match(), bottom = 12))
        saveButton = Button(this).apply {
            text = "حفظ الصورة"
            isAllCaps = false
            visibility = View.GONE
            setOnClickListener { saveResult() }
        }
        page.addView(saveButton, margins(match(), bottom = 6))
        shareButton = Button(this).apply {
            text = "مشاركة النتيجة"
            isAllCaps = false
            visibility = View.GONE
            setOnClickListener { shareResult() }
        }
        page.addView(shareButton, margins(match()))
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        @Suppress("DEPRECATION") startActivityForResult(intent, PICK_IMAGE)
    }

    @Deprecated("Legacy activity result for broad API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_IMAGE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val bytes = readImage(uri)
            selectedImage = bytes
            selectedMime = contentResolver.getType(uri) ?: "image/jpeg"
            val source = ImageDecoder.createSource(contentResolver, uri)
            val thumbnail = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longestEdge = maxOf(info.size.width, info.size.height)
                val scale = minOf(1f, 1200f / longestEdge.coerceAtLeast(1))
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
            preview.setImageBitmap(thumbnail)
            actionButtons.forEach { it.isEnabled = true; it.alpha = 1f }
            (preview.parent as? View)?.alpha = 1f
            resultImage = null
            compareRow.visibility = View.GONE
            saveButton.visibility = View.GONE
            shareButton.visibility = View.GONE
            status.text = "الصورة جاهزة — اختَر أداة للمتابعة"
        } catch (e: Exception) {
            status.text = e.message ?: "تعذر فتح الصورة"
        }
    }

    private fun processImage(mode: Int) {
        val bytes = selectedImage ?: run { status.text = "اختَر صورة أولًا"; return }
        setBusy(true)
        status.text = "جاري تجهيز الصورة للمعالجة…"
        worker.execute {
            try {
                val output = ReminiClient().process(bytes, selectedMime, mode) ?: error("لم يصل ملف نتيجة من الخدمة")
                runOnUiThread {
                    resultImage = output
                    preview.setImageBitmap(BitmapFactory.decodeByteArray(output, 0, output.size))
                    compareRow.visibility = View.VISIBLE
                    status.text = "اكتملت المعالجة بنجاح ✨"
                    saveButton.visibility = View.VISIBLE
                    shareButton.visibility = View.VISIBLE
                    setBusy(false)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "تعذرت المعالجة: ${e.message ?: "خطأ اتصال"}"
                    setBusy(false)
                }
            }
        }
    }

    private fun showOriginal() {
        val bytes = selectedImage ?: return
        preview.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        originalButton.background = rounded(purple, 12)
        resultButton.background = rounded(Color.rgb(72, 52, 91), 12)
    }

    private fun showResult() {
        val bytes = resultImage ?: return
        preview.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        resultButton.background = rounded(purple, 12)
        originalButton.background = rounded(Color.rgb(72, 52, 91), 12)
    }

    private fun readImage(uri: Uri): ByteArray {
        val input = contentResolver.openInputStream(uri) ?: error("تعذر فتح الصورة المختارة")
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_IMAGE_BYTES) error("حجم الصورة أكبر من 20MB؛ اختَر صورة أصغر")
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
    }

    private fun setBusy(busy: Boolean) {
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        actionButtons.forEach { it.isEnabled = !busy && selectedImage != null }
    }

    private fun saveResult() {
        val bytes = resultImage ?: return
        try {
            val mime = outputMime(bytes)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "LUMINI_${System.currentTimeMillis()}.${if (mime == "image/png") "png" else "jpg"}")
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LUMINI")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("تعذر إنشاء ملف الحفظ")
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("تعذر كتابة الصورة")
            status.text = "انحفظت الصورة داخل Pictures/LUMINI"
        } catch (e: Exception) { status.text = e.message ?: "فشل حفظ الصورة" }
    }

    private fun shareResult() {
        val bytes = resultImage ?: return
        try {
            val mime = outputMime(bytes)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "LUMINI_share.${if (mime == "image/png") "png" else "jpg"}")
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LUMINI")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("تعذر تجهيز المشاركة")
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            val share = Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            startActivity(Intent.createChooser(share, "مشاركة الصورة"))
        } catch (e: Exception) { status.text = e.message ?: "تعذرت المشاركة" }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun margins(params: LinearLayout.LayoutParams, top: Int = 0, bottom: Int = 0) = params.apply { topMargin = dp(top); bottomMargin = dp(bottom) }
    private fun label(textValue: String, size: Float, color: Int, gravityValue: Int) = TextView(this).apply {
        text = textValue; textSize = size; setTextColor(color); gravity = gravityValue
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun outputMime(bytes: ByteArray): String =
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4e.toByte() && bytes[3] == 0x47.toByte()) "image/png" else "image/jpeg"

    override fun onDestroy() { super.onDestroy(); worker.shutdownNow() }

    companion object {
        private const val PICK_IMAGE = 201
        private const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
    }
}

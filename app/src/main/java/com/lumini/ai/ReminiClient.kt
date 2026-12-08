package com.lumini.ai

import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/** Port of the image task flow from the supplied PHP client.
 * The service endpoints are undocumented and can change without notice.
 */
internal class ReminiClient {
    private var identityToken: String? = null
    private var standardEnhanceConfig: JSONObject? = null
    private val androidId = UUID.randomUUID().toString().replace("-", "").take(16)
    private val backendId = UUID.randomUUID().toString()
    private val device = DEVICES.random()

    fun process(image: ByteArray, mime: String, mode: Int): ByteArray {
        if (identityToken == null) authenticate()
        return when (mode) {
            0, 1 -> enhance(image, mime, mode == 1)
            2 -> stylize(image, mime)
            3 -> sticker(image, mime)
            else -> error("وضع معالجة غير معروف")
        }
    }

    private fun authenticate() {
        val headers = baseHeaders().apply {
            put("first-install-timestamp", "${System.currentTimeMillis() / 1000}E9")
            put("backup-persistent-id", "${androidId}_com.bigwinepot.nwdn.international")
            put("non-backup-persistent-id", backendId)
            put("environment", "Production")
            put("settings-response-version", "v2")
            put("is-app-running-in-background", "false")
            put("is-old-user", "true")
            put("app-set-id", UUID.randomUUID().toString())
        }
        val result = JSONObject(request("GET", "$ORACLE/setup", headers))
        val settings = result.optJSONObject("settings")
        identityToken = settings?.optJSONObject("__identity__")?.optString("token")
            ?.takeIf { !it.isNullOrBlank() } ?: error("لم تنجح مصادقة خدمة الصور")
        standardEnhanceConfig = settings?.let(::findStandardEnhanceConfig)
        request("GET", "$API/users/@me", headers())
    }

    private fun enhance(image: ByteArray, mime: String, multi: Boolean): ByteArray {
        val feature = if (multi) JSONObject(MULTI_TOOL) else {
            val aiConfig = standardEnhanceConfig ?: error("ما وصل إعداد نموذج تحسين صالح من Remini لهذا الجهاز")
            JSONObject().put("type", "enhance").put("pipelines", JSONArray().put(JSONObject(aiConfig.toString())))
        }
        val body = JSONObject()
            .put("image_content_type", mime)
            .put("image_md5", md5Base64(image))
            .put("image_size", image.size)
            .put("feature", feature)
        if (multi) {
            val dimensions = imageDimensions(image)
            body.put("image_resolution_width", dimensions.first)
                .put("image_resolution_height", dimensions.second)
        } else {
            body.put("metadata", JSONObject().put("size", image.size))
                .put("options", JSONObject().put("high_quality_output", false).put("save_input", true))
        }
        val task = createV1Task(body, image)
        return download(pollTask("$API/tasks/${task.first}", 180))
    }

    private fun stylize(image: ByteArray, mime: String): ByteArray {
        val body = JSONObject()
            .put("image_content_type", mime)
            .put("image_md5", md5Base64(image))
            .put("image_size", image.size)
            .put("feature", JSONObject().put("type", "stylization-v2").put("id", "toon"))
        val task = createV1Task(body, image)
        return download(pollTask("$API/tasks/${task.first}", 180))
    }

    private fun sticker(image: ByteArray, mime: String): ByteArray {
        val headers = headers("content-type" to "application/json; charset=UTF-8")
        val init = JSONObject(request("POST", "$API2/ai-sticker/input-photos", headers,
            JSONObject().put("input_photos", JSONArray().put(JSONObject().put("content_type", mime).put("md5", md5Base64(image))))))
        val first = init.optJSONArray("input_photos")?.optJSONObject(0) ?: error("رد خدمة الملصقات غير مكتمل")
        upload(first.getString("upload_uri"), first.optJSONObject("upload_headers") ?: JSONObject(), image)
        val task = JSONObject(request("POST", "$API2/ai-sticker/tasks", headers,
            JSONObject().put("input_photo_group_id", init.getString("input_photo_group_id"))
                .put("preset_ids", JSONArray().put("ai_sticker_geemoji"))))
        val taskId = task.optString("task_id").takeIf { it.isNotBlank() } ?: error("لم يتم إنشاء مهمة الملصق")
        val resultUrl = pollSticker(taskId)
        return download(resultUrl)
    }

    private fun createV1Task(body: JSONObject, image: ByteArray): Pair<String, String> {
        val response = JSONObject(request("POST", "$API/tasks", headers("content-type" to "application/json; charset=UTF-8"), body))
        val taskId = response.optString("task_id").takeIf { it.isNotBlank() } ?: error("تعذر بدء معالجة الصورة")
        val uploadUrl = response.optString("upload_url").takeIf { it.isNotBlank() } ?: error("الخدمة لم ترسل رابط رفع الصورة")
        val uploadHeaders = response.optJSONObject("upload_headers") ?: error("الخدمة لم ترسل ترويسات رفع الصورة")
        upload(uploadUrl, uploadHeaders, image)
        request("POST", "$API/tasks/$taskId/process", headers("content-length" to "0"), "")
        return taskId to uploadUrl
    }

    private fun pollTask(endpoint: String, maxSeconds: Int): String {
        val deadline = System.currentTimeMillis() + maxSeconds * 1000L
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(3000)
            val data = JSONObject(request("GET", endpoint, headers()))
            when (data.optString("status")) {
                "completed" -> return data.optJSONObject("result")?.optJSONArray("outputs")?.optJSONObject(0)
                    ?.optString("url")?.takeIf { !it.isNullOrBlank() } ?: error("اكتملت المعالجة بدون صورة ناتجة")
                "failed", "error" -> error("فشلت معالجة الصورة")
            }
        }
        error("انتهت مهلة المعالجة؛ حاول مرة أخرى")
    }

    private fun pollSticker(taskId: String): String {
        val deadline = System.currentTimeMillis() + 240_000L
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(4000)
            val data = JSONObject(request("GET", "$API2/ai-sticker/tasks/$taskId", headers()))
            when (data.optString("status")) {
                "completed" -> {
                    val item = data.optJSONArray("results")?.optJSONObject(0) ?: error("اكتملت المهمة بدون نتيجة")
                    return item.optString("uri").takeIf { it.isNotBlank() } ?: item.optString("url")
                        .takeIf { it.isNotBlank() } ?: error("رابط الملصق غير موجود")
                }
                "failed", "error" -> error("فشلت مهمة إنشاء الملصق")
            }
        }
        error("انتهت مهلة إنشاء الملصق")
    }

    private fun upload(uri: String, uploadHeaders: JSONObject, bytes: ByteArray) {
        val url = URL(uri)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 30_000
            readTimeout = 180_000
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            for (key in uploadHeaders.keys()) setRequestProperty(key, uploadHeaders.getString(key))
        }
        try {
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            if (status !in 200..299) error("فشل رفع الصورة (HTTP $status)")
        } finally { connection.disconnect() }
    }

    private fun download(uri: String): ByteArray {
        val connection = (URL(uri).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 180_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (connection.responseCode !in 200..299) error("فشل تنزيل الصورة الناتجة (HTTP ${connection.responseCode})")
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_OUTPUT_BYTES) error("حجم النتيجة أكبر من الحد المسموح")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally { connection.disconnect() }
    }

    private fun request(method: String, endpoint: String, requestHeaders: Map<String, String>, body: JSONObject? = null): String =
        request(method, endpoint, requestHeaders, body?.toString())

    private fun request(method: String, endpoint: String, requestHeaders: Map<String, String>, body: String?): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 60_000
            requestHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) { doOutput = true; setFixedLengthStreamingMode(body.toByteArray(Charsets.UTF_8).size) }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val details = runCatching { JSONObject(response) }.getOrNull()
                if (details?.optString("error_code") == "tasks.invalid_ai_model") {
                    error("Remini رفض نموذج التحسين لهذا الجهاز. أعد فتح التطبيق ليحمّل إعدادًا حديثًا.")
                }
                error("رفضت خدمة الصور الطلب (HTTP $code): ${details?.optString("error_description")?.takeIf { it.isNotBlank() } ?: "راجع الاتصال وحاول مرة أخرى"}")
            }
            return response
        } finally { connection.disconnect() }
    }

    private fun headers(vararg extra: Pair<String, String>): Map<String, String> = baseHeaders().apply {
        identityToken?.let { put("identity-token", it) }
        extra.forEach { put(it.first, it.second) }
    }

    private fun baseHeaders() = linkedMapOf(
        "bsp-id" to "com.bigwinepot.nwdn.international.android",
        "build-number" to "202526404",
        "build-version" to "3.7.1477",
        "country" to "US",
        "device-manufacturer" to device[0],
        "device-model" to device[1],
        "device-type" to device[2],
        "language" to "en",
        "locale" to "en_US",
        "os-version" to device[3],
        "platform" to "Android",
        "timezone" to "America/New_York",
        "android-id" to androidId,
        "aaid" to UUID.randomUUID().toString(),
        "user-agent" to USER_AGENT
    )

    private fun md5Base64(bytes: ByteArray): String = android.util.Base64.encodeToString(
        MessageDigest.getInstance("MD5").digest(bytes), android.util.Base64.NO_WRAP)

    private fun imageDimensions(bytes: ByteArray): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return (options.outWidth.takeIf { it > 0 } ?: 1080) to (options.outHeight.takeIf { it > 0 } ?: 1080)
    }

    private fun findStandardEnhanceConfig(settings: JSONObject): JSONObject? {
        val presets = settings.optJSONArray("enhance_standard_presets") ?: return null
        for (index in 0 until presets.length()) {
            val config = presets.optJSONObject(index)?.optJSONObject("ai_config") ?: continue
            val aiModel = config.optString("ai_model").takeIf { it.isNotBlank() } ?: continue
            if (aiModel.isNotBlank()) return config
        }
        return null
    }

    companion object {
        private const val ORACLE = "https://api.remini.ai/v1/mobile/oracle"
        private const val API = "https://a.android.api.remini.ai/v1/mobile"
        private const val API2 = "https://a.android.api.remini.ai/v2/mobile"
        private const val USER_AGENT = "okhttp/4.12.0"
        private const val MAX_OUTPUT_BYTES = 40 * 1024 * 1024
        private val DEVICES = listOf(
            listOf("Samsung", "SM-G998B", "6.8", "33"),
            listOf("Google", "Pixel 7 Pro", "6.7", "33"),
            listOf("Xiaomi", "2201116SG", "6.67", "32"),
            listOf("OPPO", "CPH2211", "6.5", "31"),
            listOf("INFINIX", "Infinix X669", "6.6", "31")
        )
        private val MULTI_TOOL = """{"type":"multi-tool","pipelines":[{"bokeh":{"aperture_radius":"0.30","apply_front_bokeh":"false","group_picture":"true","highlights":"0.25","rescale_kernel_for_small_images":"true","vivid":"0.75"},"color_enhance":{"model":"prism-blend"},"auto_balance":{"auto_contrast":{"contrast_intensity_coefficient":"1.5"}},"background_enhance":{"model":"shiba-strong-tensorrt","remove_color_shift":"true"},"face_lifting":{"model":"pinko_bigger_dataset-style"},"dodge_burn":{"intensity":0.5,"model":"dodge_burn_residuals_big"},"clip_extractor":{},"face_enhance":{"model":"recommender_entire_dataset","pre_blur":"0.6"},"jpeg_quality":"80","interpolation":"bicubic","max_output_resolution":"3480","enlarge_small_images_to":"2048","smart_subject_selection":"true","smart_subject_selection_factor":"1.5"}]}"""
    }
}

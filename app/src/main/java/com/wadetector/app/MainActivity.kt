package com.wadetector.app

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.ConnectionSpec
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var scanJob: Job? = null

    private lateinit var webView: WebView
    private lateinit var inputPhones: EditText
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var btnCopyReady: Button
    private lateinit var btnCopyAll: Button
    private lateinit var btnConfig: Button
    private lateinit var statusText: TextView
    private lateinit var resultContainer: LinearLayout

    private var engineReady = false
    private val pendingBuilds = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val pendingParses = ConcurrentHashMap<String, CompletableDeferred<String>>()

    private val readyNumbers = mutableListOf<String>()
    private val fullLogs = mutableListOf<String>()

    private val devicePool = listOf(
        "iPhone_15_Pro",
        "iPhone_15_Pro_Max",
        "iPhone_16_Pro",
        "iPhone_16",
        "iPhone_14_Pro"
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupUi()
        setupHiddenEngine()
    }

    override fun onDestroy() {
        scanJob?.cancel()
        scope.cancel()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Int = 8): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun makeButton(label: String, fillHex: String, textHex: String, strokeHex: String): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(textHex))
            background = roundedBg(fillHex, strokeHex, 6)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minHeight = dp(38)
            minimumHeight = dp(38)
        }
    }

    private fun setupUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D10"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }

        val titleView = TextView(this).apply {
            text = "◈ METADETECT ENGINE"
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(Color.parseColor("#F2F4F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        btnConfig = makeButton("⚙ VERSI", "#161B22", "#D0D5DD", "#2B323F").apply {
            setOnClickListener { showConfigDialog() }
        }

        headerRow.addView(titleView)
        headerRow.addView(btnConfig)
        root.addView(headerRow)

        inputPhones = EditText(this).apply {
            hint = "Masukkan nomor (satu per baris)\nContoh:\n081234567890\n+628987654321"
            setHintTextColor(Color.parseColor("#667085"))
            setTextColor(Color.parseColor("#F2F4F7"))
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = roundedBg("#12161C", "#262D3A", 8)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(125)
            )
        }
        root.addView(inputPhones)

        val btnRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(6))
        }

        btnStart = makeButton("◈ MULAI CEK", "#E4E7EC", "#0B0D10", "#E4E7EC").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { startBatchCheck() }
        }

        btnStop = makeButton("⊘ STOP", "#1A1316", "#F97066", "#592522").apply {
            isEnabled = false
            alpha = 0.5f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener { stopBatchCheck() }
        }

        btnRow1.addView(btnStart)
        btnRow1.addView(btnStop)
        root.addView(btnRow1)

        val btnRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }

        btnCopyReady = makeButton("✧ SALIN READY (0)", "#161B22", "#32D583", "#234936").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                copyTextToClipboard("Ready Numbers", readyNumbers.joinToString("\n"))
            }
        }

        btnCopyAll = makeButton("✧ SALIN LAPORAN", "#161B22", "#D0D5DD", "#2B323F").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                copyTextToClipboard("MetaDetect Report", fullLogs.joinToString("\n"))
            }
        }

        btnRow2.addView(btnCopyReady)
        btnRow2.addView(btnCopyAll)
        root.addView(btnRow2)

        statusText = TextView(this).apply {
            text = "◐ MEMUAT ENGINE..."
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#98A2B3"))
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(statusText)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(resultContainer)
        root.addView(scrollView)

        setContentView(root)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupHiddenEngine() {
        webView = WebView(this).apply {
            visibility = View.GONE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            addJavascriptInterface(JsBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    engineReady = true
                    applySavedConfig()
                    val ver = getSavedVersion()
                    statusText.text = "◈ ENGINE SIAP • V$ver"
                }
            }
            loadUrl("file:///android_asset/wa_engine.html")
        }
    }

    private fun getSavedVersion(): String {
        return getSharedPreferences("wa_cfg", Context.MODE_PRIVATE)
            .getString("version", "2.26.49.77") ?: "2.26.49.77"
    }

    private fun getSavedIosVersion(): String {
        return getSharedPreferences("wa_cfg", Context.MODE_PRIVATE)
            .getString("iosVersion", "18.2") ?: "18.2"
    }

    private fun applySavedConfig() {
        val cfg = JSONObject().apply {
            put("version", getSavedVersion())
            put("iosVersion", getSavedIosVersion())
        }
        val escaped = JSONObject.quote(cfg.toString())
        webView.evaluateJavascript("window.setEngineConfig($escaped);", null)
    }

    private fun showConfigDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }

        val verInput = EditText(this).apply {
            hint = "Versi WA (contoh: 2.26.49.77)"
            setText(getSavedVersion())
            typeface = Typeface.MONOSPACE
        }

        val iosInput = EditText(this).apply {
            hint = "Versi iOS (contoh: 18.2)"
            setText(getSavedIosVersion())
            typeface = Typeface.MONOSPACE
        }

        box.addView(verInput)
        box.addView(iosInput)

        AlertDialog.Builder(this)
            .setTitle("Konfigurasi Klien WA")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val newVer = verInput.text.toString().trim().ifEmpty { "2.26.49.77" }
                val newIos = iosInput.text.toString().trim().ifEmpty { "18.2" }
                getSharedPreferences("wa_cfg", Context.MODE_PRIVATE).edit()
                    .putString("version", newVer)
                    .putString("iosVersion", newIos)
                    .apply()
                applySavedConfig()
                statusText.text = "◈ ENGINE SIAP • V$newVer"
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun startBatchCheck() {
        if (!engineReady) {
            Toast.makeText(this, "Engine belum siap", Toast.LENGTH_SHORT).show()
            return
        }

        val numbers = inputPhones.text.toString()
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (numbers.isEmpty()) {
            statusText.text = "⊘ MASUKKAN MINIMAL 1 NOMOR"
            return
        }

        resultContainer.removeAllViews()
        readyNumbers.clear()
        fullLogs.clear()
        updateReadyCounter()

        btnStart.isEnabled = false
        btnStart.alpha = 0.5f
        btnStop.isEnabled = true
        btnStop.alpha = 1f

        scanJob = scope.launch {
            for (i in numbers.indices) {
                if (!isActive) break
                val raw = numbers[i]
                statusText.text = "◐ MEMERIKSA ${i + 1}/${numbers.size} • $raw"
                val result = checkSingleNumber(raw)
                renderResultCard(raw, result)

                if (i < numbers.lastIndex && isActive) {
                    delay(Random.nextLong(450, 950))
                }
            }
            statusText.text = "◈ SELESAI • ${fullLogs.size}/${numbers.size} DIPROSES"
            btnStart.isEnabled = true
            btnStart.alpha = 1f
            btnStop.isEnabled = false
            btnStop.alpha = 0.5f
        }
    }

    private fun stopBatchCheck() {
        scanJob?.cancel()
        statusText.text = "⊘ DIHENTIKAN PENGGUNA"
        btnStart.isEnabled = true
        btnStart.alpha = 1f
        btnStop.isEnabled = false
        btnStop.alpha = 0.5f
    }

    private suspend fun checkSingleNumber(rawPhone: String): JSONObject {
        return try {
            val rotatedDevice = devicePool.random()
            val optsJson = JSONObject().apply {
                put("device", rotatedDevice)
                put("version", getSavedVersion())
            }
            val payloadStr = buildPayloadViaBridge(rawPhone, optsJson.toString())
            val payload = JSONObject(payloadStr)
            if (!payload.optBoolean("success", false)) {
                return JSONObject().apply {
                    put("success", false)
                    put("phone", rawPhone)
                    put("state", "INVALID_INPUT")
                    put("description", payload.optString("error", "Format nomor tidak valid"))
                }
            }

            val userAgent = payload.getString("userAgent")
            val phoneInfo = payload.getJSONObject("phoneInfo")
            val lg = phoneInfo.optString("lg", "id")
            val iso = phoneInfo.optString("iso", "ID")
            val acceptLang = "$lg-$iso,$lg;q=0.9,en;q=0.8"

            val existObj = payload.getJSONObject("exist")
            val existRaw = withContext(Dispatchers.IO) {
                postWA(existObj.getString("url"), existObj.getString("body"), userAgent, acceptLang)
            }

            val codeRaw = if (shouldProbeCodeEndpoint(existRaw)) {
                delay(Random.nextLong(180, 380))
                val codeObj = payload.getJSONObject("code")
                withContext(Dispatchers.IO) {
                    postWA(codeObj.getString("url"), codeObj.getString("body"), userAgent, acceptLang)
                }
            } else {
                existRaw
            }

            val parsedStr = parseResponseViaBridge(phoneInfo.toString(), existRaw, codeRaw)
            JSONObject(parsedStr)
        } catch (e: Exception) {
            JSONObject().apply {
                put("success", false)
                put("phone", rawPhone)
                put("state", "ERROR")
                put("description", e.message ?: "Gagal memproses")
            }
        }
    }

    private fun shouldProbeCodeEndpoint(existRaw: String): Boolean {
        return try {
            val obj = JSONObject(existRaw)
            val status = obj.optString("status", "")
            val reason = obj.optString("reason", "")
            val smsWait = obj.optInt("sms_wait", 0)
            val sendSmsWait = obj.optInt("send_sms_wait", 0)
            val hasCustomBlock = obj.has("custom_block_screen") && !obj.isNull("custom_block_screen")
            val skipReasons = setOf(
                "blocked",
                "old_version",
                "bad_token",
                "bad_format",
                "bad_param",
                "too_short",
                "too_long",
                "no_routes"
            )
            status != "error" &&
                status != "banned" &&
                !skipReasons.contains(reason) &&
                !hasCustomBlock &&
                smsWait <= 0 &&
                sendSmsWait <= 0
        } catch (_: Exception) {
            false
        }
    }

    private fun postWA(url: String, bodyStr: String, userAgent: String, acceptLang: String): String {
        return try {
            val mediaType = "application/x-www-form-urlencoded".toMediaType()
            val req = Request.Builder()
                .url(url)
                .post(bodyStr.toRequestBody(mediaType))
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Accept-Language", acceptLang)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                resp.body?.string() ?: """{"status":"error","error_type":"EMPTY_BODY","reason":"empty_response"}"""
            }
        } catch (e: Exception) {
            JSONObject().apply {
                put("status", "error")
                put("error_type", "NETWORK_ERROR")
                put("reason", e.message ?: "connection_failed")
            }.toString()
        }
    }

    private suspend fun buildPayloadViaBridge(phone: String, optionsJson: String): String {
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingBuilds[id] = deferred

        val js = "window.runDualBuild(${JSONObject.quote(id)}, ${JSONObject.quote(phone)}, ${JSONObject.quote(optionsJson)});"
        webView.evaluateJavascript(js, null)

        return try {
            withTimeout(10_000L) { deferred.await() }
        } finally {
            pendingBuilds.remove(id)
        }
    }

    private suspend fun parseResponseViaBridge(phoneInfoStr: String, existStr: String, codeStr: String): String {
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingParses[id] = deferred

        val js = "window.runDualParse(${JSONObject.quote(id)}, ${JSONObject.quote(phoneInfoStr)}, ${JSONObject.quote(existStr)}, ${JSONObject.quote(codeStr)});"
        webView.evaluateJavascript(js, null)

        return try {
            withTimeout(10_000L) { deferred.await() }
        } finally {
            pendingParses.remove(id)
        }
    }

    private fun renderResultCard(rawInput: String, data: JSONObject) {
        val phone = data.optString("phone", rawInput)
        val state = data.optString("state", "UNKNOWN")
        val desc = data.optString("description", "")
        val country = data.optString("country", "-")
        val cdFmt = data.optString("cooldownFormatted", "0s")
        val cdSec = data.optInt("cooldownSeconds", 0)
        val email = data.optString("maskedEmail", "")
        val isReady = data.optBoolean("isReady", false)
        val isCooldown = data.optBoolean("isCooldown", false)

        val badgeColor = when {
            isReady -> "#32D583"
            isCooldown -> "#FDB022"
            else -> "#F97066"
        }

        val symbol = when {
            isReady -> "◈"
            isCooldown -> "◐"
            else -> "⊘"
        }

        if (isReady) {
            readyNumbers.add(phone)
            updateReadyCounter()
        }

        val metaParts = mutableListOf<String>()
        if (country.isNotEmpty() && country != "-") metaParts.add(country)
        if (cdSec > 0) metaParts.add("CD $cdFmt")
        if (email.isNotEmpty()) metaParts.add(email)

        val metaLine = if (metaParts.isNotEmpty()) metaParts.joinToString(" · ") else ""

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#12161C", "#262D3A", 8)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badge = TextView(this).apply {
            text = "$symbol $state"
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(badgeColor))
            setTypeface(typeface, Typeface.BOLD)
        }

        val phoneView = TextView(this).apply {
            text = phone
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#F2F4F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            }
        }

        topRow.addView(badge)
        topRow.addView(phoneView)
        card.addView(topRow)

        if (desc.isNotEmpty()) {
            val descView = TextView(this).apply {
                text = desc
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(Color.parseColor("#98A2B3"))
                setPadding(0, dp(4), 0, 0)
            }
            card.addView(descView)
        }

        if (metaLine.isNotEmpty()) {
            val metaView = TextView(this).apply {
                text = metaLine
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(Color.parseColor("#667085"))
                setPadding(0, dp(2), 0, 0)
            }
            card.addView(metaView)
        }

        resultContainer.addView(card)

        val logLine = buildString {
            append("$symbol $phone | $state")
            if (desc.isNotEmpty()) append(" | $desc")
            if (metaLine.isNotEmpty()) append(" | $metaLine")
        }
        fullLogs.add(logLine)
    }

    private fun updateReadyCounter() {
        btnCopyReady.text = "✧ SALIN READY (${readyNumbers.size})"
    }

    private fun copyTextToClipboard(label: String, text: String) {
        if (text.isBlank()) {
            Toast.makeText(this, "Tidak ada data untuk disalin", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, "Disalin: $label", Toast.LENGTH_SHORT).show()
    }

    inner class JsBridge {
        @JavascriptInterface
        fun onDualPayloadReady(id: String, resultJson: String) {
            pendingBuilds[id]?.complete(resultJson)
        }

        @JavascriptInterface
        fun onResultReady(id: String, resultJson: String) {
            pendingParses[id]?.complete(resultJson)
        }

        @JavascriptInterface
        fun onError(id: String, message: String) {
            val err = JSONObject().apply {
                put("success", false)
                put("error", message)
            }.toString()
            pendingBuilds[id]?.complete(err)
            pendingParses[id]?.complete(err)
        }
    }
}

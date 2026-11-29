package com.example.isolation

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.MutableContextWrapper
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class BrowserControlState(
    val id: ProfileId,
    val currentUrl: String = IsolationTestHtml.TEST_PAGE_URL,
    val pageTitle: String = "",
    val boundProfileName: String? = null,
    val profileCreatedOk: Boolean? = null,
    val profileError: String? = null,
    val lastHttpError: String? = null,
    val lastNetworkError: String? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isLoading: Boolean = false,
    val rendererCrashedCount: Int = 0,
    val rendererNeedsManualRecovery: Boolean = false
)

/**
 * Selects hardware-accelerated WebView rendering on real physical Android phones for smooth
 * scrolling and lower memory overhead, while falling back to software layers on emulators
 * where headless GPU/rendernode drivers can crash WebView renderers.
 */
object WebViewRenderPolicy {
    fun shouldUseSoftwareLayer(
        fingerprint: String,
        hardware: String,
        model: String,
        product: String,
        brand: String,
        manufacturer: String
    ): Boolean {
        val fp = fingerprint.lowercase()
        val hw = hardware.lowercase()
        val mdl = model.lowercase()
        val prod = product.lowercase()
        val br = brand.lowercase()
        val mfr = manufacturer.lowercase()

        return fp.startsWith("generic") ||
            fp.contains("emulator") ||
            fp.contains("test-keys") && (hw.contains("ranchu") || hw.contains("goldfish") || hw.contains("cutf")) ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cutf") ||
            hw.contains("vbox86") ||
            mdl.contains("emulator") ||
            mdl.contains("android sdk built for") ||
            mdl.contains("cuttlefish") ||
            prod.contains("sdk_gphone") ||
            prod.contains("emulator") ||
            prod.contains("vbox86p") ||
            prod.contains("aosp_cf_") ||
            (br.startsWith("generic") && mfr.contains("genymotion"))
    }

    fun isEmulatorEnvironment(): Boolean = shouldUseSoftwareLayer(
        fingerprint = Build.FINGERPRINT.orEmpty(),
        hardware = Build.HARDWARE.orEmpty(),
        model = Build.MODEL.orEmpty(),
        product = Build.PRODUCT.orEmpty(),
        brand = Build.BRAND.orEmpty(),
        manufacturer = Build.MANUFACTURER.orEmpty()
    )
}

enum class WebFileChooserKind {
    PHOTO_PICKER_IMAGES,
    PHOTO_PICKER_VISUAL_MEDIA,
    DOCUMENT_PICKER
}

data class WebFileChooserRequest(
    val profileId: ProfileId,
    val kind: WebFileChooserKind,
    val allowMultiple: Boolean,
    val mimeTypes: List<String>
)

/**
 * Maps HTML <input type="file" accept="..."> attributes to zero-permission Android system pickers:
 * Android Photo Picker for image/video-only inputs, and Storage Access Framework (OpenDocument)
 * for PDFs, code, text, or mixed file types.
 */
object WebFileChooserPolicy {
    fun resolveRequest(
        profileId: ProfileId,
        rawAcceptTypes: Array<String>?,
        allowMultiple: Boolean
    ): WebFileChooserRequest {
        val tokens = rawAcceptTypes
            ?.flatMap { it.split(",") }
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        if (tokens.isEmpty() || tokens.any { it == "*/*" }) {
            return WebFileChooserRequest(
                profileId = profileId,
                kind = WebFileChooserKind.DOCUMENT_PICKER,
                allowMultiple = allowMultiple,
                mimeTypes = listOf("*/*")
            )
        }

        val imageExts = setOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".heic", ".heif", ".bmp")
        val videoExts = setOf(".mp4", ".mov", ".webm", ".mkv", ".avi")

        val allImagesOnly = tokens.all { it.startsWith("image/") || it in imageExts }
        if (allImagesOnly) {
            return WebFileChooserRequest(
                profileId = profileId,
                kind = WebFileChooserKind.PHOTO_PICKER_IMAGES,
                allowMultiple = allowMultiple,
                mimeTypes = listOf("image/*")
            )
        }

        val allVisualMedia = tokens.all {
            it.startsWith("image/") || it.startsWith("video/") || it in imageExts || it in videoExts
        }
        if (allVisualMedia) {
            return WebFileChooserRequest(
                profileId = profileId,
                kind = WebFileChooserKind.PHOTO_PICKER_VISUAL_MEDIA,
                allowMultiple = allowMultiple,
                mimeTypes = listOf("image/*", "video/*")
            )
        }

        // For mixed/document inputs (e.g. ChatGPT/Claude PDFs + code + images), allow any document MIME
        val normalizedMimes = tokens.mapNotNull { token ->
            when {
                token.contains("/") -> token
                token == ".pdf" -> "application/pdf"
                token == ".txt" || token == ".md" -> "text/plain"
                token == ".csv" -> "text/csv"
                token == ".json" -> "application/json"
                token in imageExts -> "image/*"
                else -> null
            }
        }.distinct()

        // If any unrecognized extension (like .kt/.py/.docx) was requested, broaden to */* so user isn't blocked
        val hasUnknownExtension = tokens.any { it.startsWith(".") && it !in setOf(".pdf", ".txt", ".md", ".csv", ".json") && it !in imageExts }
        val finalMimes = if (normalizedMimes.isEmpty() || hasUnknownExtension) listOf("*/*") else normalizedMimes

        return WebFileChooserRequest(
            profileId = profileId,
            kind = WebFileChooserKind.DOCUMENT_PICKER,
            allowMultiple = allowMultiple,
            mimeTypes = finalMimes
        )
    }
}

/**
 * Manages two independent Android WebViews bound to Profile A and Profile B via documented
 * AndroidX WebKit Multi-Profile APIs (ProfileStore + WebViewCompat.setProfile).
 * Never silently falls back to shared WebViews claiming isolation.
 * Never spoofs User-Agent or bypasses security/OAuth policies.
 */
class IsolationWebViewController(
    private val appContext: Context,
    private val onControllerLog: (String) -> Unit = {},
    private val onPageDiagnosticEvent: (ProfileId, String, String, String?) -> Unit = { _, _, _, _ -> },
    private val onRendererGone: (ProfileId, Boolean) -> Unit = { _, _ -> },
    private val onPageUrlVisited: (ProfileId, String) -> Unit = { _, _ -> }
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViews = mutableMapOf<ProfileId, WebView>()
    private val contextWrappers = mutableMapOf<ProfileId, MutableContextWrapper>()
    private val rendererRecoveryCounts = mutableMapOf<ProfileId, Int>()
    private val pendingRecoveryUrls = mutableMapOf<ProfileId, String>()
    private val activePopupCleanups = mutableListOf<Pair<WebView, Runnable>>()
    private var pendingFileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserHandler: ((WebFileChooserRequest) -> Unit)? = null
    private var downloadHandler: ((WebDownloadRequest) -> Unit)? = null
    private val pendingBlobRequests = ConcurrentHashMap<String, PendingBlobRequest>()

    private data class PendingBlobRequest(
        val profileId: ProfileId,
        val expiresAtMs: Long,
        val timeoutRunnable: Runnable,
        val onResult: (Result<ParsedDataPayload>) -> Unit
    )

    private inner class BlobDownloadJsBridge(private val profileId: ProfileId) {
        @JavascriptInterface
        fun onBlobResult(nonce: String?, dataUrl: String?, error: String?) {
            val key = nonce?.takeIf { it.isNotBlank() } ?: return
            val pending = pendingBlobRequests.remove(key) ?: return
            mainHandler.removeCallbacks(pending.timeoutRunnable)
            if (pending.profileId != profileId || System.currentTimeMillis() > pending.expiresAtMs) {
                return
            }
            if (!error.isNullOrBlank()) {
                pending.onResult(Result.failure(IllegalStateException(error)))
                return
            }
            val parsed = WebDownloadPolicy.parseDataUrl(dataUrl.orEmpty())
            if (parsed != null) {
                pending.onResult(Result.success(parsed))
            } else {
                pending.onResult(Result.failure(IllegalStateException("Could not decode downloaded file")))
            }
        }
    }

    private val assetLoader = WebViewAssetLoader.Builder()
        .setDomain("appassets.androidplatform.net")
        .addPathHandler("/isolation/") { path ->
            if (path.endsWith("favicon.ico")) {
                WebResourceResponse(
                    "image/x-icon",
                    null,
                    204,
                    "No Content",
                    emptyMap(),
                    ByteArrayInputStream(ByteArray(0))
                )
            } else {
                val bytes = IsolationTestHtml.HTML.toByteArray(Charsets.UTF_8)
                WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    200,
                    "OK",
                    mapOf("Cache-Control" to "no-store"),
                    ByteArrayInputStream(bytes)
                )
            }
        }
        .addPathHandler("/launchpad/") { path ->
            val html = if (path.contains("browser2")) {
                IsolationTestHtml.launchpadHtml("Browser 2", "profile_B", "#2DD4BF")
            } else {
                IsolationTestHtml.launchpadHtml("Browser 1", "profile_A", "#4F9CF9")
            }
            WebResourceResponse(
                "text/html",
                "UTF-8",
                200,
                "OK",
                mapOf("Cache-Control" to "no-store"),
                ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
            )
        }
        .build()

    private val _browserStates = MutableStateFlow(
        mapOf(
            ProfileId.PROFILE_A to BrowserControlState(
                id = ProfileId.PROFILE_A,
                currentUrl = IsolationTestHtml.LAUNCHPAD_URL_A
            ),
            ProfileId.PROFILE_B to BrowserControlState(
                id = ProfileId.PROFILE_B,
                currentUrl = IsolationTestHtml.LAUNCHPAD_URL_B
            )
        )
    )
    val browserStates: StateFlow<Map<ProfileId, BrowserControlState>> = _browserStates.asStateFlow()

    private val _recreationGenerations = MutableStateFlow(
        mapOf(
            ProfileId.PROFILE_A to 0,
            ProfileId.PROFILE_B to 0
        )
    )
    val recreationGenerations: StateFlow<Map<ProfileId, Int>> = _recreationGenerations.asStateFlow()

    private fun isMultiProfileSupported(): Boolean =
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)

    fun inspectEnvironment(): EnvironmentInfo {
        val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(appContext) }.getOrNull()
        val pkgName = pkg?.packageName ?: "Unknown"
        val pkgVersion = pkg?.versionName ?: "Unknown"
        var probeError: String? = null
        val supported = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.onFailure { err ->
            probeError = err.message ?: err.javaClass.simpleName
        }.getOrDefault(false)

        val reason = when {
            probeError != null ->
                "Unable to inspect System WebView provider ($pkgName $pkgVersion): $probeError. Update Android System WebView from Google Play."
            !supported ->
                "WebViewFeature.isFeatureSupported(MULTI_PROFILE) returned FALSE for $pkgName ($pkgVersion). " +
                    "AndroidX WebKit Multi-Profile requires an Android System WebView provider based on Chromium 122+. " +
                    "Isolation tests cannot pass without Multi-Profile support."
            else -> null
        }

        return EnvironmentInfo(
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            webViewPackage = pkgName,
            webViewVersion = pkgVersion,
            androidxWebKitVersion = BuildConfig.ANDROIDX_WEBKIT_VERSION,
            multiProfileAvailable = supported,
            unavailableReason = reason
        )
    }

    fun attachWebView(id: ProfileId, hostContext: Context): WebView {
        val wrapper = contextWrappers.getOrPut(id) { MutableContextWrapper(appContext) }
        wrapper.baseContext = hostContext
        val webView = getOrCreateWebView(id)
        (webView.parent as? ViewGroup)?.removeView(webView)
        return webView
    }

    fun detachWebView(id: ProfileId) {
        contextWrappers[id]?.baseContext = appContext
        webViews[id]?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
        }
    }

    fun getOrCreateWebView(id: ProfileId): WebView {
        return webViews.getOrPut(id) { buildWebView(id) }
    }

    fun hasWebView(id: ProfileId): Boolean = webViews.containsKey(id)

    fun setFileChooserHandler(handler: ((WebFileChooserRequest) -> Unit)?) {
        fileChooserHandler = handler
        if (handler == null) {
            cancelPendingFileChooser()
        }
    }

    fun submitFileChooserResult(uris: Array<Uri>?) {
        val cb = pendingFileChooserCallback ?: return
        pendingFileChooserCallback = null
        runCatching { cb.onReceiveValue(uris) }
    }

    private fun cancelPendingFileChooser() {
        val cb = pendingFileChooserCallback ?: return
        pendingFileChooserCallback = null
        runCatching { cb.onReceiveValue(null) }
    }

    fun setDownloadHandler(handler: ((WebDownloadRequest) -> Unit)?) {
        downloadHandler = handler
        if (handler == null) {
            clearPendingBlobRequests()
        }
    }

    /**
     * Reads cookies strictly from the originating isolated profile for an HTTPS URL.
     * Never reads cross-profile cookies or cookies for non-HTTPS destinations.
     */
    fun getProfileCookieForHttpsUrl(id: ProfileId, url: String): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        if (!isMultiProfileSupported()) return null
        return runCatching {
            ProfileStore.getInstance()
                .getOrCreateProfile(id.profileName)
                .cookieManager
                .getCookie(url)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Fetches an in-memory blob: URL inside its owning WebView using a single-use random nonce
     * so page scripts cannot trigger unsolicited native callbacks.
     */
    fun fetchBlobInWebView(
        id: ProfileId,
        blobUrl: String,
        onResult: (Result<ParsedDataPayload>) -> Unit
    ) {
        if (!blobUrl.startsWith("blob:", ignoreCase = true)) {
            onResult(Result.failure(IllegalArgumentException("Invalid blob URL")))
            return
        }
        val wv = webViews[id]
        if (wv == null) {
            onResult(Result.failure(IllegalStateException("Browser pane is not active")))
            return
        }
        val nonce = UUID.randomUUID().toString()
        val timeoutRunnable = Runnable {
            val expired = pendingBlobRequests.remove(nonce)
            expired?.onResult(Result.failure(IllegalStateException("Blob download timed out")))
        }
        pendingBlobRequests[nonce] = PendingBlobRequest(
            profileId = id,
            expiresAtMs = System.currentTimeMillis() + BLOB_FETCH_TIMEOUT_MS,
            timeoutRunnable = timeoutRunnable,
            onResult = onResult
        )
        mainHandler.postDelayed(timeoutRunnable, BLOB_FETCH_TIMEOUT_MS)

        val quotedNonce = JSONObject.quote(nonce)
        val quotedUrl = JSONObject.quote(blobUrl)
        val script = """
            (function() {
              var nonce = $quotedNonce;
              var targetUrl = $quotedUrl;
              var maxBytes = ${WebDownloadPolicy.MAX_INLINE_DOWNLOAD_BYTES};
              var bridge = window.$BLOB_BRIDGE_NAME;
              if (!bridge) return;
              fetch(targetUrl)
                .then(function(resp) {
                  if (!resp.ok) throw new Error("HTTP " + resp.status);
                  return resp.blob();
                })
                .then(function(blob) {
                  if (blob.size > maxBytes) {
                    throw new Error("File exceeds 25 MB limit");
                  }
                  return new Promise(function(resolve, reject) {
                    var reader = new FileReader();
                    reader.onloadend = function() { resolve(reader.result); };
                    reader.onerror = function() { reject(new Error("Could not read file data")); };
                    reader.readAsDataURL(blob);
                  });
                })
                .then(function(dataUrl) {
                  bridge.onBlobResult(nonce, String(dataUrl || ""), "");
                })
                .catch(function(err) {
                  bridge.onBlobResult(nonce, "", String(err && err.message ? err.message : err));
                });
            })();
        """.trimIndent()

        mainHandler.post {
            runCatching { wv.evaluateJavascript(script, null) }.onFailure { err ->
                val removed = pendingBlobRequests.remove(nonce)
                mainHandler.removeCallbacks(timeoutRunnable)
                removed?.onResult(Result.failure(err))
            }
        }
    }

    private fun clearPendingBlobRequests() {
        val entries = pendingBlobRequests.values.toList()
        pendingBlobRequests.clear()
        entries.forEach { mainHandler.removeCallbacks(it.timeoutRunnable) }
    }

    @Volatile
    private var webViewFocusedHandler: ((ProfileId) -> Unit)? = null

    fun setOnWebViewFocusedHandler(handler: ((ProfileId) -> Unit)?) {
        webViewFocusedHandler = handler
    }

    fun hasWebViewFocus(): Boolean {
        return webViews.values.any { wv -> runCatching { wv.hasFocus() }.getOrDefault(false) }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun buildWebView(id: ProfileId): WebView {
        val wrapper = contextWrappers.getOrPut(id) { MutableContextWrapper(appContext) }
        val useSoftwareLayer = WebViewRenderPolicy.isEmulatorEnvironment()
        val webView = WebView(wrapper).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Use hardware rendering on physical phones; keep software fallback on emulators.
            setLayerType(if (useSoftwareLayer) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE, null)
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    webViewFocusedHandler?.invoke(id)
                }
            }
            setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN) {
                    webViewFocusedHandler?.invoke(id)
                }
                false
            }
        }

        // Assign documented AndroidX WebKit Multi-Profile BEFORE loading any URL
        if (isMultiProfileSupported()) {
            val assignResult = runCatching {
                val store = ProfileStore.getInstance()
                val profile = store.getOrCreateProfile(id.profileName)
                WebViewCompat.setProfile(webView, id.profileName)
                val verifiedProfile = WebViewCompat.getProfile(webView)
                profile.cookieManager.setAcceptCookie(true)
                profile.cookieManager.setAcceptThirdPartyCookies(webView, true)
                verifiedProfile.name
            }
            assignResult.onSuccess { actualName ->
                val matched = actualName == id.profileName
                updateState(id) {
                    it.copy(
                        boundProfileName = actualName,
                        profileCreatedOk = matched,
                        profileError = if (matched) null else "Expected '${id.profileName}', got '$actualName'"
                    )
                }
            }.onFailure { err ->
                updateState(id) {
                    it.copy(
                        boundProfileName = null,
                        profileCreatedOk = false,
                        profileError = err.message ?: err.javaClass.simpleName
                    )
                }
            }
        } else {
            // Do NOT pretend shared WebView is isolated
            updateState(id) {
                it.copy(
                    boundProfileName = null,
                    profileCreatedOk = false,
                    profileError = "MULTI_PROFILE UNAVAILABLE on installed System WebView"
                )
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
            setNeedInitialFocus(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                offscreenPreRaster = false
            }
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            // Strictly stock Android WebView User-Agent — NEVER spoof User-Agent
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                updateState(id) { it.copy(pageTitle = title.orEmpty()) }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val callback = filePathCallback ?: return false
                val handler = fileChooserHandler
                if (handler == null) {
                    runCatching { callback.onReceiveValue(null) }
                    return false
                }
                // Cancel any prior unresolved callback so WebView never permanently locks <input type="file">
                cancelPendingFileChooser()
                pendingFileChooserCallback = callback
                val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                val request = WebFileChooserPolicy.resolveRequest(
                    profileId = id,
                    rawAcceptTypes = fileChooserParams?.acceptTypes,
                    allowMultiple = allowMultiple
                )
                onControllerLog("File upload requested in [${id.profileName}]: ${request.kind} (multi=$allowMultiple)")
                try {
                    handler(request)
                    return true
                } catch (e: Exception) {
                    onControllerLog("File picker launch failed: ${e.message}")
                    cancelPendingFileChooser()
                    return false
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val parentWebView = view ?: return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popupBridge = WebView(parentWebView.context).apply {
                    setLayerType(if (useSoftwareLayer) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE, null)
                }
                // Keep popup bridge isolated inside the same Multi-Profile as its parent pane
                if (isMultiProfileSupported()) {
                    runCatching {
                        val profile = ProfileStore.getInstance().getOrCreateProfile(id.profileName)
                        WebViewCompat.setProfile(popupBridge, id.profileName)
                        profile.cookieManager.setAcceptCookie(true)
                        profile.cookieManager.setAcceptThirdPartyCookies(popupBridge, true)
                    }
                }
                popupBridge.settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                var destroyed = false
                lateinit var cleanupRunnable: Runnable
                fun destroyPopupSafely() {
                    if (destroyed) return
                    destroyed = true
                    mainHandler.removeCallbacks(cleanupRunnable)
                    activePopupCleanups.removeAll { it.first === popupBridge }
                    popupBridge.webViewClient = WebViewClient()
                    runCatching { popupBridge.destroy() }
                }
                fun redirectPopupToParent(target: String?) {
                    if (!target.isNullOrBlank() && target.startsWith("https://", ignoreCase = true)) {
                        onControllerLog("Popup redirected inside [${id.profileName}]: $target")
                        parentWebView.loadUrl(target)
                    }
                    destroyPopupSafely()
                }
                cleanupRunnable = Runnable {
                    onControllerLog("Popup timeout cleanup inside [${id.profileName}]")
                    destroyPopupSafely()
                }
                activePopupCleanups.add(popupBridge to cleanupRunnable)
                mainHandler.postDelayed(cleanupRunnable, POPUP_CLEANUP_TIMEOUT_MS)

                popupBridge.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        popupView: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val target = request?.url?.toString().orEmpty()
                        if (target.isBlank() || target.equals("about:blank", ignoreCase = true)) {
                            // Keep two-step JS popups alive until they navigate to https:// (bounded by timeout)
                            return false
                        }
                        redirectPopupToParent(target)
                        return true
                    }

                    override fun onPageStarted(
                        popupView: WebView?,
                        url: String?,
                        favicon: android.graphics.Bitmap?
                    ) {
                        if (!url.isNullOrBlank() && url.startsWith("https://", ignoreCase = true)) {
                            redirectPopupToParent(url)
                        }
                    }
                }
                transport.webView = popupBridge
                resultMsg.sendToTarget()
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val uri = request?.url ?: return null
                if (uri.host == "appassets.androidplatform.net" && uri.path == "/favicon.ico") {
                    return WebResourceResponse(
                        "image/x-icon",
                        null,
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return assetLoader.shouldInterceptRequest(uri)
                    ?: super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val scheme = request?.url?.scheme?.lowercase().orEmpty()
                return scheme != "https" && scheme != "about"
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                updateState(id) {
                    it.copy(
                        currentUrl = url.orEmpty(),
                        isLoading = true,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finishedUrl = url.orEmpty()
                val title = view?.title.orEmpty()
                if (finishedUrl.startsWith("https://") && !finishedUrl.contains("appassets.androidplatform.net")) {
                    rendererRecoveryCounts[id] = 0
                }
                updateState(id) {
                    it.copy(
                        currentUrl = finishedUrl,
                        pageTitle = title,
                        isLoading = false,
                        rendererNeedsManualRecovery = false,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true
                    )
                }
                if (finishedUrl.startsWith("https://") && !finishedUrl.contains("appassets.androidplatform.net")) {
                    onPageUrlVisited(id, finishedUrl)
                    onPageDiagnosticEvent(id, finishedUrl, title, null)
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                val isMain = request?.isForMainFrame == true
                val code = errorResponse?.statusCode ?: return
                val reqUrl = request?.url?.toString().orEmpty()
                if (isMain || (code == 403 && reqUrl.contains("google"))) {
                    val msg = "HTTP $code (${errorResponse.reasonPhrase.orEmpty()}) at $reqUrl"
                    updateState(id) { it.copy(lastHttpError = msg) }
                    onControllerLog("HTTP ERROR [${id.profileName}]: $msg")
                    onPageDiagnosticEvent(id, reqUrl, view?.title.orEmpty(), msg)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString().orEmpty()
                    val code = error?.errorCode ?: -1
                    val reqUrl = request.url?.toString().orEmpty()
                    val msg = "Network error $code ($desc) at $reqUrl"
                    updateState(id) { it.copy(lastNetworkError = msg, isLoading = false) }
                    onControllerLog("NET ERROR [${id.profileName}]: $msg")
                    onPageDiagnosticEvent(id, reqUrl, view?.title.orEmpty(), msg)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    false
                }
                val priority = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.rendererPriorityAtExit() ?: -1
                } else {
                    -1
                }
                val lastUrl = _browserStates.value[id]?.currentUrl.orEmpty()
                if (lastUrl.startsWith("https://")) {
                    pendingRecoveryUrls[id] = lastUrl
                }
                onControllerLog(
                    "RENDERER GONE [${id.profileName}]: didCrash=$didCrash, priority=$priority, lastUrl=$lastUrl"
                )
                if (webViews[id] === view) {
                    webViews.remove(id)
                }
                view?.let { deadView ->
                    (deadView.parent as? ViewGroup)?.removeView(deadView)
                    deadView.webViewClient = WebViewClient()
                    runCatching { deadView.destroy() }
                }
                val attempts = rendererRecoveryCounts[id] ?: 0
                val autoRecovering = attempts < MAX_AUTO_RENDERER_RECOVERIES
                if (autoRecovering) {
                    rendererRecoveryCounts[id] = attempts + 1
                    updateState(id) {
                        it.copy(
                            isLoading = false,
                            rendererCrashedCount = attempts + 1,
                            rendererNeedsManualRecovery = false
                        )
                    }
                    _recreationGenerations.update { map ->
                        map + (id to ((map[id] ?: 0) + 1))
                    }
                } else {
                    updateState(id) {
                        it.copy(
                            isLoading = false,
                            rendererCrashedCount = attempts + 1,
                            rendererNeedsManualRecovery = true
                        )
                    }
                }
                onRendererGone(id, autoRecovering)
                // Always return true so Chromium does not crash the host app process
                return true
            }
        }

        webView.addJavascriptInterface(BlobDownloadJsBridge(id), BLOB_BRIDGE_NAME)
        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            val rawUrl = url.orEmpty().trim()
            val kind = WebDownloadPolicy.classifyScheme(rawUrl)
            val normMime = WebDownloadPolicy.normalizeMimeType(mimetype)
            val fileName = WebDownloadPolicy.resolveFileName(rawUrl, contentDisposition, normMime)
            onControllerLog("Download requested in [${id.profileName}]: $kind -> $fileName ($normMime)")
            downloadHandler?.invoke(
                WebDownloadRequest(
                    profileId = id,
                    url = rawUrl,
                    userAgent = userAgent.orEmpty(),
                    contentDisposition = contentDisposition,
                    mimeType = normMime,
                    fileName = fileName,
                    kind = kind
                )
            )
        }

        return webView
    }

    fun consumeInitialOrRecoveryUrl(id: ProfileId, fallbackUrl: String): String {
        return pendingRecoveryUrls.remove(id)?.takeIf { it.startsWith("https://") } ?: fallbackUrl
    }

    fun manualRecoverRenderer(id: ProfileId) {
        val lastUrl = _browserStates.value[id]?.currentUrl.orEmpty()
        if (lastUrl.startsWith("https://")) {
            pendingRecoveryUrls[id] = lastUrl
        }
        rendererRecoveryCounts[id] = 0
        updateState(id) {
            it.copy(
                rendererNeedsManualRecovery = false,
                lastHttpError = null,
                lastNetworkError = null
            )
        }
        _recreationGenerations.update { map ->
            map + (id to ((map[id] ?: 0) + 1))
        }
    }

    fun clearPageError(id: ProfileId) {
        updateState(id) { it.copy(lastHttpError = null, lastNetworkError = null) }
    }

    fun flushAllProfileCookiesSync() {
        if (!isMultiProfileSupported()) return
        ProfileId.entries.forEach { id ->
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(id.profileName).cookieManager.flush()
            }
        }
    }

    fun onHostPause(keepActiveForTasker: Boolean) {
        flushAllProfileCookiesSync()
        if (!keepActiveForTasker) {
            webViews.values.forEach { wv ->
                runCatching { wv.onPause() }
            }
        }
    }

    fun onHostResume() {
        webViews.values.forEach { wv ->
            runCatching { wv.onResume() }
        }
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        flushAllProfileCookiesSync()
        val isPressure = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        if (isPressure) {
            onControllerLog("Memory trim level=$level — clearing RAM WebView cache (preserving disk/sessions)")
            webViews.values.forEach { wv ->
                runCatching { wv.clearCache(false) }
            }
        }
    }

    fun loadTestPage(id: ProfileId) {
        updateState(id) { it.copy(lastHttpError = null, lastNetworkError = null) }
        getOrCreateWebView(id).loadUrl(IsolationTestHtml.TEST_PAGE_URL)
    }

    fun loadUrl(id: ProfileId, url: String) {
        if (!url.startsWith("https://")) return
        updateState(id) { it.copy(lastHttpError = null, lastNetworkError = null) }
        onControllerLog("Loading [${id.profileName}]: $url")
        getOrCreateWebView(id).loadUrl(url)
    }

    suspend fun inspectAuthPage(id: ProfileId): AuthPageProbe {
        val script = """
            (function() {
              try {
                var text = (document.body && document.body.innerText) ? document.body.innerText.slice(0, 500) : "";
                var hasEmail = !!document.querySelector("input[type='email'], input[name='email'], input[name='identifier'], input[autocomplete='username']");
                var hasPass = !!document.querySelector("input[type='password']");
                var hasComposer = !!document.querySelector("textarea, div[contenteditable='true'][role='textbox'], rich-textarea, #prompt-textarea");
                var ckParts = (document.cookie || "").split(";").filter(function(s){ return s.trim().length > 0; });
                return JSON.stringify({
                  url: window.location.href || "",
                  host: window.location.host || "",
                  title: document.title || "",
                  userAgent: navigator.userAgent || "",
                  jsCookieCount: ckParts.length,
                  hasEmailOrPassword: hasEmail || hasPass,
                  hasChatComposer: hasComposer,
                  snippet: text.replace(/\s+/g, " ").trim()
                });
              } catch (e) {
                return JSON.stringify({ probeError: String(e) });
              }
            })();
        """.trimIndent()

        val raw = evaluateJs(id, script, timeoutMs = 4000L)
            ?: return AuthPageProbe(profileId = id, probeError = "WebView JS probe timed out or unavailable")

        val parsed = runCatching { JSONObject(raw) }.getOrElse { err ->
            return AuthPageProbe(profileId = id, probeError = "Probe parse error: ${err.message}")
        }
        if (parsed.has("probeError")) {
            return AuthPageProbe(profileId = id, probeError = parsed.optString("probeError"))
        }

        val url = parsed.optString("url", "")
        val title = parsed.optString("title", "")
        val snippet = parsed.optString("snippet", "")
        val jsCookieCount = parsed.optInt("jsCookieCount", 0)

        // Count cookies in the profile's native CookieManager (count only — NEVER read/log secret values)
        val nativeCookieCount = if (isMultiProfileSupported() && url.startsWith("https://")) {
            withContext(Dispatchers.Main) {
                runCatching {
                    val rawCookieHeader = ProfileStore.getInstance()
                        .getOrCreateProfile(id.profileName)
                        .cookieManager
                        .getCookie(url)
                    rawCookieHeader?.split(";")?.count { it.trim().isNotEmpty() } ?: 0
                }.getOrDefault(0)
            }
        } else {
            0
        }

        return AuthPageProbe(
            profileId = id,
            url = url,
            host = parsed.optString("host", ""),
            title = title,
            userAgent = parsed.optString("userAgent", ""),
            cookieCount = maxOf(jsCookieCount, nativeCookieCount),
            hasDisallowedUserAgent = AuthBlockerDetector.detectDisallowedUserAgent(url, title, snippet),
            hasBotChallenge = AuthBlockerDetector.detectBotChallenge(title, snippet),
            hasEmailOrPasswordForm = parsed.optBoolean("hasEmailOrPassword", false),
            hasChatComposer = parsed.optBoolean("hasChatComposer", false),
            snippet = snippet.take(180)
        )
    }

    suspend fun probeDom(id: ProfileId): DomProbeSnapshot {
        val raw = evaluateJs(id, DomAutomationScripts.probeDomJs(), timeoutMs = 4000L)
            ?: return DomProbeSnapshot(profileId = id, probeError = "DOM probe timed out or WebView unavailable")
        val json = runCatching { JSONObject(raw) }.getOrElse { err ->
            return DomProbeSnapshot(profileId = id, probeError = "DOM JSON parse error: ${err.message}")
        }
        if (json.has("probeError")) {
            return DomProbeSnapshot(profileId = id, probeError = json.optString("probeError"))
        }
        val url = json.optString("url", "")
        val latest = json.optString("latestResponseText", "")
        val latestTail = json.optString("latestResponseTail", "")
        val latestLength = json.optInt("latestResponseLength", latest.length)
        return DomProbeSnapshot(
            profileId = id,
            url = url,
            adapter = DomSiteAdapter.fromUrl(url),
            inputDetected = json.optBoolean("inputDetected", false),
            inputSelectorUsed = json.optString("inputSelectorUsed", ""),
            inputCurrentLength = json.optInt("inputCurrentLength", 0),
            sendButtonDetected = json.optBoolean("sendButtonDetected", false),
            sendButtonEnabled = json.optBoolean("sendButtonEnabled", false),
            stopButtonVisible = json.optBoolean("stopButtonVisible", false),
            messageCount = json.optInt("messageCount", 0),
            latestResponseText = latest,
            latestResponseTail = latestTail,
            latestResponseLength = latestLength,
            latestResponseHash = ResponseStabilityEvaluator.normalizeHash(
                text = latest,
                fullLength = latestLength,
                tail = latestTail
            )
        )
    }

    suspend fun insertChatText(id: ProfileId, text: String): DomActionResult {
        val raw = evaluateJs(id, DomAutomationScripts.insertTextJs(text), timeoutMs = 4000L)
            ?: return DomActionResult(false, "Insert JS timed out or WebView unavailable")
        return parseDomAction(raw)
    }

    suspend fun sendChatMessage(id: ProfileId): DomActionResult {
        val raw = evaluateJs(id, DomAutomationScripts.clickSendJs(), timeoutMs = 4000L)
            ?: return DomActionResult(false, "Send JS timed out or WebView unavailable")
        return parseDomAction(raw)
    }

    private fun parseDomAction(raw: String): DomActionResult {
        return runCatching {
            val json = JSONObject(raw)
            DomActionResult(
                ok = json.optBoolean("ok", false),
                detail = json.optString("detail", raw)
            )
        }.getOrElse { err ->
            DomActionResult(false, "Action parse error: ${err.message}")
        }
    }

    fun goBack(id: ProfileId) {
        webViews[id]?.takeIf { it.canGoBack() }?.goBack()
    }

    fun goForward(id: ProfileId) {
        webViews[id]?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reload(id: ProfileId) {
        webViews[id]?.reload()
    }

    /**
     * Destroys both WebView instances completely and triggers Compose to recreate brand-new
     * WebViews bound to Profile A and Profile B (for Test H — Persistence).
     */
    suspend fun destroyAndRecreateBothWebViews() {
        val oldViews = mutableListOf<WebView>()
        withContext(Dispatchers.Main) {
            ProfileId.entries.forEach { id ->
                webViews.remove(id)?.let { oldWv ->
                    oldWv.webViewClient = WebViewClient()
                    oldWv.stopLoading()
                    oldViews.add(oldWv)
                }
            }
            _recreationGenerations.update { map ->
                mapOf(
                    ProfileId.PROFILE_A to ((map[ProfileId.PROFILE_A] ?: 0) + 1),
                    ProfileId.PROFILE_B to ((map[ProfileId.PROFILE_B] ?: 0) + 1)
                )
            }
        }
        // Let Compose detach the old AndroidViews before destroying their native WebContents
        delay(200L)
        withContext(Dispatchers.Main) {
            oldViews.forEach { oldWv ->
                (oldWv.parent as? ViewGroup)?.removeView(oldWv)
                runCatching { oldWv.destroy() }
            }
        }
        // Wait for Compose key(recreationGeneration) to mount and attach both brand-new WebViews
        val deadline = System.currentTimeMillis() + 4000L
        while (System.currentTimeMillis() < deadline) {
            val bothCreated = withContext(Dispatchers.Main) {
                webViews.containsKey(ProfileId.PROFILE_A) && webViews.containsKey(ProfileId.PROFILE_B)
            }
            if (bothCreated) break
            delay(100L)
        }
        delay(250L)
    }

    suspend fun flushProfileCookies(id: ProfileId) {
        if (!isMultiProfileSupported()) return
        withContext(Dispatchers.Main) {
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(id.profileName).cookieManager.flush()
            }
        }
    }

    /**
     * Clears ONLY the specified profile's cookies and WebStorage (localStorage + IndexedDB).
     * Navigates the cleared WebView to about:blank first so the renderer releases any open
     * IndexedDB/localStorage handles before deleteAllData() runs.
     * Returns pair(succeeded, detailMessage).
     */
    suspend fun clearProfileOnly(id: ProfileId): Pair<Boolean, String> {
        if (!isMultiProfileSupported()) {
            return false to "MULTI_PROFILE unavailable — refusing to clear global shared storage"
        }

        withContext(Dispatchers.Main) {
            webViews[id]?.loadUrl("about:blank")
        }
        delay(150L)

        return withContext(Dispatchers.Main) {
            runCatching {
                val profile = ProfileStore.getInstance().getOrCreateProfile(id.profileName)
                profile.webStorage.deleteAllData()
                webViews[id]?.clearHistory()
                suspendCancellableCoroutine { cont ->
                    profile.cookieManager.removeAllCookies {
                        profile.cookieManager.flush()
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
                true to "Cleared cookies & webStorage for '${id.profileName}' only"
            }.getOrElse { err ->
                false to "Error clearing '${id.profileName}': ${err.message}"
            }
        }
    }

    suspend fun awaitPageReady(id: ProfileId, timeoutMs: Long = 6000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val res = evaluateJs(id, IsolationTestHtml.isReadyJs(), timeoutMs = 1500L)
            if (res == "READY") return true
            delay(200L)
        }
        return false
    }

    suspend fun evaluateJs(id: ProfileId, script: String, timeoutMs: Long = 4000L): String? {
        return withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                val wv = webViews[id] ?: return@withContext null
                suspendCancellableCoroutine { cont ->
                    wv.evaluateJavascript(script) { raw ->
                        if (cont.isActive) {
                            cont.resume(unquoteJs(raw))
                        }
                    }
                }
            }
        }
    }

    suspend fun writeCookie(id: ProfileId, key: String, value: String): Boolean {
        val res = evaluateJs(id, IsolationTestHtml.setCookieJs(key, value))
        flushProfileCookies(id)
        return res == "OK"
    }

    suspend fun writeLocalStorage(id: ProfileId, key: String, value: String): Boolean {
        val res = evaluateJs(id, IsolationTestHtml.setLocalStorageJs(key, value))
        return res == "OK"
    }

    suspend fun writeIndexedDb(id: ProfileId, key: String, value: String): Boolean {
        val started = evaluateJs(id, IsolationTestHtml.writeIdbJs(key, value))
        if (started != "STARTED") return false
        // Wait for async IndexedDB transaction completion + refresh read
        val deadline = System.currentTimeMillis() + 4000L
        while (System.currentTimeMillis() < deadline) {
            delay(200L)
            val snap = readSnapshotNow(id)
            if (snap.idbOpDone && snap.idbReadDone) {
                return snap.idbError.isEmpty()
            }
        }
        return false
    }

    suspend fun readFullSnapshot(id: ProfileId): BrowserStorageSnapshot {
        val triggered = evaluateJs(id, IsolationTestHtml.triggerIdbReadJs())
        if (triggered != "STARTED") {
            return BrowserStorageSnapshot(probeError = "Test page not ready in ${id.label}")
        }
        val deadline = System.currentTimeMillis() + 3500L
        var latest = BrowserStorageSnapshot(probeError = "Timed out waiting for IndexedDB read")
        while (System.currentTimeMillis() < deadline) {
            delay(180L)
            latest = readSnapshotNow(id)
            if (latest.probeError == null && latest.idbReadDone) {
                return latest
            }
        }
        return latest
    }

    private suspend fun readSnapshotNow(id: ProfileId): BrowserStorageSnapshot {
        val raw = evaluateJs(id, IsolationTestHtml.readSnapshotJs())
            ?: return BrowserStorageSnapshot(probeError = "WebView evaluateJavascript returned null/timeout")
        return runCatching {
            val json = JSONObject(raw)
            if (json.has("probeError")) {
                BrowserStorageSnapshot(probeError = json.optString("probeError"))
            } else {
                BrowserStorageSnapshot(
                    rawCookie = json.optString("rawCookie", ""),
                    cookieA = json.optString("cookieA", ""),
                    cookieB = json.optString("cookieB", ""),
                    lsA = json.optString("lsA", ""),
                    lsB = json.optString("lsB", ""),
                    idbA = json.optString("idbA", ""),
                    idbB = json.optString("idbB", ""),
                    idbError = json.optString("idbError", ""),
                    idbOpDone = json.optBoolean("idbOpDone", false),
                    idbReadDone = json.optBoolean("idbReadDone", false)
                )
            }
        }.getOrElse { err ->
            BrowserStorageSnapshot(probeError = "JSON parse error: ${err.message}")
        }
    }

    private fun unquoteJs(raw: String?): String? {
        if (raw == null || raw == "null") return null
        return runCatching {
            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").getString("v")
            } else {
                raw
            }
        }.getOrDefault(raw)
    }

    private fun updateState(id: ProfileId, transform: (BrowserControlState) -> BrowserControlState) {
        _browserStates.update { map ->
            val current = map[id] ?: BrowserControlState(id)
            map + (id to transform(current))
        }
    }

    fun destroyAll() {
        cancelPendingFileChooser()
        fileChooserHandler = null
        downloadHandler = null
        clearPendingBlobRequests()
        flushAllProfileCookiesSync()
        activePopupCleanups.toList().forEach { (popup, runnable) ->
            mainHandler.removeCallbacks(runnable)
            popup.webViewClient = WebViewClient()
            runCatching { popup.destroy() }
        }
        activePopupCleanups.clear()
        ProfileId.entries.forEach { id ->
            webViews.remove(id)?.let { wv ->
                runCatching { wv.removeJavascriptInterface(BLOB_BRIDGE_NAME) }
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            contextWrappers.remove(id)
        }
    }

    companion object {
        private const val MAX_AUTO_RENDERER_RECOVERIES = 3
        private const val POPUP_CLEANUP_TIMEOUT_MS = 15_000L
        private const val BLOB_FETCH_TIMEOUT_MS = 20_000L
        private const val BLOB_BRIDGE_NAME = "__dualBridgeBlobBridge"
    }
}

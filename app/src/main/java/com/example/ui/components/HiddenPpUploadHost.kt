package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.core.ProfilePicturePool
import com.example.ui.state.BackgroundPpTask
import kotlinx.coroutines.delay

private const val HIDDEN_PP_PROFILE_URL = "https://mbasic.facebook.com/profile_picture"

private class HiddenPpJsBridge(
    private val webView: WebView,
    private val onPpStage: (stage: String, detail: String) -> Unit,
    private val onNativeTapRequested: (stage: String, detail: String, normX: Float, normY: Float) -> Unit,
    private val onNativeSwipeRequested: (detail: String, normX: Float, startNormY: Float, endNormY: Float) -> Unit
) {
    @JavascriptInterface
    fun reportPpStage(stage: String, detail: String) {
        webView.post { onPpStage(stage, detail) }
    }

    @JavascriptInterface
    fun requestNativeTap(stage: String, detail: String, normX: Float, normY: Float) {
        webView.post { onNativeTapRequested(stage, detail, normX, normY) }
    }

    @JavascriptInterface
    fun requestNativeSwipeDown(detail: String, normX: Float, startNormY: Float, endNormY: Float) {
        webView.post { onNativeSwipeRequested(detail, normX, startNormY, endNormY) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenPpUploadHost(
    task: BackgroundPpTask,
    onMarkPpDone: (cUser: String, photoPath: String?) -> Unit,
    onUpdateStatusMessage: (cUser: String, message: String) -> Unit,
    onMessage: (String) -> Unit,
    onFinished: (nonce: Long) -> Unit
) {
    key(task.nonce, task.record.cUser) {
        val context = LocalContext.current
        val record = task.record
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var desktopScriptHandler by remember { mutableStateOf<ScriptHandler?>(null) }
        var autoPpState by remember {
            mutableStateOf(
                AutoPpUploadState(
                    category = task.category,
                    phase = AutoPpPhase.LOADING_PHOTO,
                    statusText = "Picking ${task.category.label} photo..."
                )
            )
        }
        val latestAutoPpState by rememberUpdatedState(autoPpState)
        var lastNativeTapAtMs by remember { mutableLongStateOf(0L) }
        var lastNativeSwipeAtMs by remember { mutableLongStateOf(0L) }
        var lastTapStage by remember { mutableStateOf("") }
        var currentPageUrl by remember { mutableStateOf(HIDDEN_PP_PROFILE_URL) }
        var completionNotified by remember { mutableStateOf(false) }
        var cookiesReady by remember { mutableStateOf(false) }

        fun finishWithMessage(statusMsg: String, snackMsg: String) {
            if (completionNotified) return
            completionNotified = true
            onUpdateStatusMessage(record.cUser, statusMsg)
            onMessage(snackMsg)
            onFinished(task.nonce)
        }

        fun handlePpStage(stage: String, detail: String) {
            val st = latestAutoPpState
            if (st.phase == AutoPpPhase.DONE || st.phase == AutoPpPhase.ERROR) return
            val wv = webViewRef
            val now = System.currentTimeMillis()

            when (stage) {
                "profile_trigger_clicked" -> {
                    if (st.fileInjectedAtMs > 0L || st.saveClickedAtMs > 0L) return
                    autoPpState = st.copy(
                        statusText = detail,
                        profileTriggerAttempts = st.profileTriggerAttempts + 1
                    )
                    onUpdateStatusMessage(record.cUser, "PP: $detail")
                }
                "wizard_step_clicked" -> {
                    if (st.fileInjectedAtMs > 0L || st.saveClickedAtMs > 0L) return
                    autoPpState = st.copy(statusText = detail)
                    onUpdateStatusMessage(record.cUser, "PP: $detail")
                }
                "menu_option_clicked" -> {
                    if (st.fileInjectedAtMs > 0L || st.saveClickedAtMs > 0L) return
                    autoPpState = st.copy(
                        statusText = detail,
                        menuOptionClicked = true
                    )
                    onUpdateStatusMessage(record.cUser, "PP: $detail")
                }
                "file_injected" -> {
                    autoPpState = st.copy(
                        phase = AutoPpPhase.UPLOADING_PHOTO,
                        statusText = detail,
                        fileInjectedAtMs = if (st.fileInjectedAtMs > 0L) st.fileInjectedAtMs else now,
                        submissionCount = maxOf(st.submissionCount, 1)
                    )
                    onUpdateStatusMessage(record.cUser, "PP: $detail")
                }
                "save_clicked" -> {
                    autoPpState = st.copy(
                        phase = AutoPpPhase.UPLOADING_PHOTO,
                        statusText = detail,
                        saveClickedAtMs = now,
                        submissionCount = st.submissionCount + 1
                    )
                    onUpdateStatusMessage(record.cUser, "PP: $detail")
                }
                "upload_done" -> {
                    if (completionNotified) return
                    completionNotified = true
                    autoPpState = st.copy(
                        phase = AutoPpPhase.DONE,
                        statusText = "Profile Uploaded"
                    )
                    onMarkPpDone(record.cUser, st.photo?.file?.absolutePath)
                    onUpdateStatusMessage(record.cUser, "Profile Uploaded")
                    onMessage("Profile Uploaded (${st.category.label})")
                    runCatching { desktopScriptHandler?.remove() }
                    desktopScriptHandler = null
                    if (wv != null && !isWebViewDestroyed(wv)) {
                        removeDesktopModeFromPpWebView(wv)
                        wv.postDelayed({
                            if (!isWebViewDestroyed(wv)) {
                                wv.loadUrl("https://m.facebook.com/profile.php")
                            }
                        }, 400L)
                    }
                }
                "pp_problem", "checkpoint_error" -> {
                    val msg = "please menual pp and 2fa this account has problem \uD83E\uDD72"
                    autoPpState = st.copy(phase = AutoPpPhase.ERROR, statusText = msg)
                    finishWithMessage(msg, msg)
                }
                "pp_not_available" -> {
                    val msg = "this account 2fa not available"
                    autoPpState = st.copy(phase = AutoPpPhase.ERROR, statusText = msg)
                    finishWithMessage(msg, msg)
                }
            }
        }

        fun handleNativeTap(stage: String, detail: String, normX: Float, normY: Float) {
            val st = latestAutoPpState
            if (st.phase == AutoPpPhase.DONE || st.phase == AutoPpPhase.ERROR) return
            if ((stage == "profile_trigger_clicked" || stage == "menu_option_clicked" || stage == "wizard_step_clicked") &&
                (st.fileInjectedAtMs > 0L || st.saveClickedAtMs > 0L)
            ) return
            val wv = webViewRef ?: return
            if (isWebViewDestroyed(wv)) return

            val now = System.currentTimeMillis()
            val cooldown = if (stage == lastTapStage) 1800L else 650L
            if (now - lastNativeTapAtMs < cooldown) return

            lastNativeTapAtMs = now
            lastTapStage = stage
            dispatchWebViewTap(wv, normX, normY)
            handlePpStage(stage, detail)
        }

        fun handleNativeSwipeDown(detail: String, normX: Float, startNormY: Float, endNormY: Float) {
            val st = latestAutoPpState
            if (st.phase == AutoPpPhase.DONE || st.phase == AutoPpPhase.ERROR) return
            val wv = webViewRef ?: return
            if (isWebViewDestroyed(wv)) return

            val now = System.currentTimeMillis()
            if (now - lastNativeSwipeAtMs < 1100L) return
            lastNativeSwipeAtMs = now
            if (detail.isNotBlank() && st.saveClickedAtMs <= 0L) {
                autoPpState = st.copy(statusText = detail)
                onUpdateStatusMessage(record.cUser, "PP: $detail")
            }
            dispatchWebViewSwipe(wv, normX, startNormY, endNormY)
        }

        // Prepare photo from category pool and start driving hidden WebView
        LaunchedEffect(task.nonce) {
            onUpdateStatusMessage(record.cUser, "PP: Loading ${task.category.label} photo...")
            val prepared = runCatching {
                ProfilePicturePool.acquirePhoto(context, task.category)
            }.getOrNull()

            if (prepared == null) {
                val msg = "Could not prepare ${task.category.label} photo"
                autoPpState = autoPpState.copy(phase = AutoPpPhase.ERROR, statusText = msg)
                finishWithMessage(msg, msg)
                return@LaunchedEffect
            }

            val nextState = autoPpState.copy(
                photo = prepared,
                phase = AutoPpPhase.SELECTING_ON_PROFILE,
                statusText = "Opening Desktop Facebook profile...",
                startedAtMs = System.currentTimeMillis()
            )
            autoPpState = nextState
            onUpdateStatusMessage(record.cUser, "PP: Opening Desktop profile...")

            val wv = webViewRef
            if (cookiesReady && wv != null && !isWebViewDestroyed(wv)) {
                val cur = wv.url.orEmpty()
                if (!cur.contains("facebook.com") || cur.contains("checkpoint")) {
                    wv.loadUrl(HIDDEN_PP_PROFILE_URL)
                } else {
                    wv.evaluateJavascript(
                        buildPpAutoUploadJs(prepared, nextState, System.currentTimeMillis()),
                        null
                    )
                }
            }
        }

        // Automation loop + graceful teardown delay after upload_done
        LaunchedEffect(autoPpState.photo?.file?.absolutePath, autoPpState.phase) {
            val st = autoPpState
            if (st.phase == AutoPpPhase.DONE) {
                delay(2200L)
                onFinished(task.nonce)
                return@LaunchedEffect
            }
            if (st.phase != AutoPpPhase.SELECTING_ON_PROFILE && st.phase != AutoPpPhase.UPLOADING_PHOTO) {
                return@LaunchedEffect
            }
            while (true) {
                val current = latestAutoPpState
                if (current.phase != AutoPpPhase.SELECTING_ON_PROFILE && current.phase != AutoPpPhase.UPLOADING_PHOTO) {
                    break
                }
                val photo = current.photo ?: break
                val now = System.currentTimeMillis()
                val elapsedMs = now - current.startedAtMs
                val wv = webViewRef

                if (elapsedMs >= 75_000L) {
                    val shortLoc = runCatching {
                        Uri.parse(currentPageUrl).let { "${it.host.orEmpty()}${it.path.orEmpty()}" }
                    }.getOrDefault("")
                    val stageHint = current.statusText.ifBlank { current.phase.name }
                    val timeoutMsg = if (shortLoc.isNotBlank()) {
                        "pp failed: timed out ($stageHint @ $shortLoc)"
                    } else {
                        "pp failed: timed out ($stageHint)"
                    }
                    autoPpState = current.copy(phase = AutoPpPhase.ERROR, statusText = timeoutMsg)
                    finishWithMessage(timeoutMsg, timeoutMsg)
                    break
                } else if (wv != null && !isWebViewDestroyed(wv)) {
                    wv.resumeTimers()
                    wv.evaluateJavascript(buildPpAutoUploadJs(photo, current, now), null)
                }
                delay(500L)
            }
        }

        DisposableEffect(task.nonce) {
            onDispose {
                runCatching { desktopScriptHandler?.remove() }
                desktopScriptHandler = null
                destroyWebViewSafely(webViewRef)
                webViewRef = null
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.01f)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        isSoundEffectsEnabled = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        val wv = AutomatedWebView(ctx) { true }.apply {
                            setBackgroundColor(android.graphics.Color.WHITE)
                            isSoundEffectsEnabled = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            setLayerType(View.LAYER_TYPE_NONE, null)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                runCatching {
                                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                }
                            }
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            visibility = View.VISIBLE
                            onResume()
                            resumeTimers()
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                allowFileAccess = false
                                allowContentAccess = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                javaScriptCanOpenWindowsAutomatically = true
                                userAgentString = PP_DESKTOP_CHROME_UA
                                cacheMode = WebSettings.LOAD_DEFAULT
                            }
                            desktopScriptHandler = applyDesktopModeToPpWebView(this)
                            var cm = CookieManager.getInstance()
                            if (runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)) {
                                runCatching {
                                    WebViewCompat.setProfile(this, "rc_account_tool_pp")
                                    cm = WebViewCompat.getProfile(this).cookieManager
                                }
                            }
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            cm.removeAllCookies {
                                injectAccountCookies(cm, record.cookie)
                                post {
                                    cookiesReady = true
                                    loadUrl(HIDDEN_PP_PROFILE_URL)
                                }
                            }
                            addJavascriptInterface(
                                HiddenPpJsBridge(
                                    webView = this,
                                    onPpStage = { stage, detail -> handlePpStage(stage, detail) },
                                    onNativeTapRequested = { stage, detail, normX, normY ->
                                        handleNativeTap(stage, detail, normX, normY)
                                    },
                                    onNativeSwipeRequested = { detail, normX, startNormY, endNormY ->
                                        handleNativeSwipeDown(detail, normX, startNormY, endNormY)
                                    }
                                ),
                                "RchubAccountToolBridge"
                            )
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    val autoSt = latestAutoPpState
                                    val autoPhoto = autoSt.photo
                                    if (
                                        autoPhoto != null &&
                                        (autoSt.phase == AutoPpPhase.SELECTING_ON_PROFILE || autoSt.phase == AutoPpPhase.UPLOADING_PHOTO)
                                    ) {
                                        val contentUri = runCatching {
                                            FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                autoPhoto.file
                                            )
                                        }.getOrElse { Uri.fromFile(autoPhoto.file) }
                                        filePathCallback?.onReceiveValue(arrayOf(contentUri))
                                        handlePpStage("file_injected", "Photo attached — waiting for Save step...")
                                        return true
                                    }
                                    filePathCallback?.onReceiveValue(null)
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                @SuppressLint("NewApi")
                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    destroyWebViewSafely(view)
                                    if (webViewRef === view) {
                                        webViewRef = null
                                    }
                                    finishWithMessage("PP renderer restarted — tap PP to retry", "PP upload interrupted")
                                    return true
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (!url.isNullOrBlank()) {
                                        currentPageUrl = url
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    if (!url.isNullOrBlank()) {
                                        currentPageUrl = url
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentPageUrl = url
                                    }
                                    if (view == null || isWebViewDestroyed(view)) return
                                    val st = latestAutoPpState
                                    val photo = st.photo
                                    if (
                                        photo != null &&
                                        (st.phase == AutoPpPhase.SELECTING_ON_PROFILE || st.phase == AutoPpPhase.UPLOADING_PHOTO)
                                    ) {
                                        view.evaluateJavascript(
                                            buildPpAutoUploadJs(photo, st, System.currentTimeMillis()),
                                            null
                                        )
                                    }
                                }
                            }
                        }
                        webViewRef = wv
                        addView(wv)
                    }
                }
            )
        }
    }
}

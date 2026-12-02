package com.example.ui.components

import android.graphics.BitmapFactory
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Face3
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.example.core.PpCategory
import com.example.core.PreparedPpPhoto

internal enum class AutoPpPhase {
    LOADING_PHOTO,
    SELECTING_ON_PROFILE,
    UPLOADING_PHOTO,
    DONE,
    ERROR
}

internal data class AutoPpUploadState(
    val category: PpCategory,
    val photo: PreparedPpPhoto? = null,
    val phase: AutoPpPhase = AutoPpPhase.LOADING_PHOTO,
    val statusText: String = "",
    val startedAtMs: Long = System.currentTimeMillis(),
    val fileInjectedAtMs: Long = 0L,
    val saveClickedAtMs: Long = 0L,
    val profileTriggerAttempts: Int = 0,
    val menuOptionClicked: Boolean = false,
    val submissionCount: Int = 0
)

internal const val PP_DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.122 Safari/537.36"

internal fun applyDesktopModeToPpWebView(webView: WebView): ScriptHandler? {
    runCatching {
        webView.settings.userAgentString = PP_DESKTOP_CHROME_UA
    }
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val brands = listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Google Chrome")
                    .setMajorVersion("126")
                    .setFullVersion("126.0.6478.122")
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Chromium")
                    .setMajorVersion("126")
                    .setFullVersion("126.0.6478.122")
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Not/A)Brand")
                    .setMajorVersion("8")
                    .setFullVersion("8.0.0.0")
                    .build()
            )
            val metadata = UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion("126.0.6478.122")
                .setPlatform("Windows")
                .setPlatformVersion("10.0.0")
                .setArchitecture("x86")
                .setModel("")
                .setMobile(false)
                .setBitness(64)
                .build()
            WebSettingsCompat.setUserAgentMetadata(webView.settings, metadata)
        }
    }
    return runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val desktopSpoofJs = """
                (function() {
                    try {
                        Object.defineProperty(navigator, 'platform', { get: function() { return 'Win32'; }, configurable: true });
                        Object.defineProperty(navigator, 'maxTouchPoints', { get: function() { return 0; }, configurable: true });
                        Object.defineProperty(navigator, 'vendor', { get: function() { return 'Google Inc.'; }, configurable: true });
                        var brands = [
                            { brand: 'Google Chrome', version: '126' },
                            { brand: 'Chromium', version: '126' },
                            { brand: 'Not/A)Brand', version: '8' }
                        ];
                        var uaData = {
                            brands: brands,
                            mobile: false,
                            platform: 'Windows',
                            getHighEntropyValues: function() {
                                return Promise.resolve({
                                    architecture: 'x86',
                                    bitness: '64',
                                    brands: brands,
                                    fullVersionList: [
                                        { brand: 'Google Chrome', version: '126.0.6478.122' },
                                        { brand: 'Chromium', version: '126.0.6478.122' },
                                        { brand: 'Not/A)Brand', version: '8.0.0.0' }
                                    ],
                                    mobile: false,
                                    model: '',
                                    platform: 'Windows',
                                    platformVersion: '10.0.0',
                                    uaFullVersion: '126.0.6478.122'
                                });
                            },
                            toJSON: function() {
                                return { brands: brands, mobile: false, platform: 'Windows' };
                            }
                        };
                        Object.defineProperty(navigator, 'userAgentData', { get: function() { return uaData; }, configurable: true });
                    } catch (e) {}
                })();
            """.trimIndent()
            WebViewCompat.addDocumentStartJavaScript(webView, desktopSpoofJs, setOf("*"))
        } else {
            null
        }
    }.getOrNull()
}

internal const val PP_MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36"

internal fun removeDesktopModeFromPpWebView(webView: WebView) {
    runCatching {
        webView.settings.userAgentString = PP_MOBILE_CHROME_UA
    }
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val brands = listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Google Chrome")
                    .setMajorVersion("126")
                    .setFullVersion("126.0.6478.122")
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Chromium")
                    .setMajorVersion("126")
                    .setFullVersion("126.0.6478.122")
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Not/A)Brand")
                    .setMajorVersion("8")
                    .setFullVersion("8.0.0.0")
                    .build()
            )
            val metadata = UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion("126.0.6478.122")
                .setPlatform("Android")
                .setPlatformVersion("14.0.0")
                .setArchitecture("arm64-v8a")
                .setModel("Pixel 8")
                .setMobile(true)
                .setBitness(64)
                .build()
            WebSettingsCompat.setUserAgentMetadata(webView.settings, metadata)
        }
    }
    runCatching {
        val resetJs = """
            (function() {
                try {
                    delete window.navigator.platform;
                    delete window.navigator.maxTouchPoints;
                    delete window.navigator.userAgentData;
                } catch(e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(resetJs, null)
    }
}

@Composable
internal fun PpAutoCategoryBar(
    uploadState: AutoPpUploadState?,
    onSelectCategory: (PpCategory) -> Unit
) {
    val isBusy = uploadState != null && (
        uploadState.phase == AutoPpPhase.LOADING_PHOTO ||
            uploadState.phase == AutoPpPhase.SELECTING_ON_PROFILE ||
            uploadState.phase == AutoPpPhase.UPLOADING_PHOTO
        )

    var showCategoryPopup by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto Upload PP (1,000 Photos / Category)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = { showCategoryPopup = true },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("open_pp_category_popup")
                ) {
                    Text("Select PP Category", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            if (showCategoryPopup) {
                Popup(
                    alignment = Alignment.Center,
                    onDismissRequest = { showCategoryPopup = false }
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .padding(16.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Choose Profile Picture Category",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PpCategoryButton(
                                    category = PpCategory.MALE,
                                    icon = Icons.Filled.Face,
                                    accentColor = Color(0xFF2563EB),
                                    isSelected = uploadState?.category == PpCategory.MALE,
                                    enabled = true,
                                    testTag = "popup_pp_male",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        showCategoryPopup = false
                                        onSelectCategory(PpCategory.MALE)
                                    }
                                )
                                PpCategoryButton(
                                    category = PpCategory.FEMALE,
                                    icon = Icons.Filled.Face3,
                                    accentColor = Color(0xFFDB2777),
                                    isSelected = uploadState?.category == PpCategory.FEMALE,
                                    enabled = true,
                                    testTag = "popup_pp_female",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        showCategoryPopup = false
                                        onSelectCategory(PpCategory.FEMALE)
                                    }
                                )
                                PpCategoryButton(
                                    category = PpCategory.NATURE,
                                    icon = Icons.Filled.Landscape,
                                    accentColor = Color(0xFF059669),
                                    isSelected = uploadState?.category == PpCategory.NATURE,
                                    enabled = true,
                                    testTag = "popup_pp_nature",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        showCategoryPopup = false
                                        onSelectCategory(PpCategory.NATURE)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (uploadState != null) {
                PpAutoUploadStatusStrip(uploadState = uploadState)
            }
        }
    }
}

@Composable
private fun PpCategoryButton(
    category: PpCategory,
    icon: ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 9.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isSelected) accentColor else accentColor.copy(alpha = 0.88f),
            contentColor = Color.White,
            disabledContainerColor = accentColor.copy(alpha = if (isSelected) 0.72f else 0.40f),
            disabledContentColor = Color.White.copy(alpha = 0.9f)
        ),
        modifier = modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PpAutoUploadStatusStrip(uploadState: AutoPpUploadState) {
    val previewBitmap = remember(uploadState.photo?.file?.absolutePath) {
        uploadState.photo?.file?.let { file ->
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        }
    }

    val containerColor = when (uploadState.phase) {
        AutoPpPhase.DONE -> Color(0xFF10B981).copy(alpha = 0.14f)
        AutoPpPhase.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = "${uploadState.category.label} preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                )
            } else {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                val photoInfo = uploadState.photo
                Text(
                    text = if (photoInfo != null) {
                        "${uploadState.category.label} #${photoInfo.slotNumber}/${photoInfo.totalPoolSize} • ${photoInfo.sourceLabel}"
                    } else {
                        "Preparing ${uploadState.category.label} photo..."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = uploadState.statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when (uploadState.phase) {
                AutoPpPhase.DONE -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Uploaded",
                    tint = Color(0xFF059669),
                    modifier = Modifier.size(20.dp)
                )
                AutoPpPhase.ERROR -> Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Upload Error",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                else -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        }
    }
}

internal fun buildPpAutoUploadJs(
    photo: PreparedPpPhoto,
    state: AutoPpUploadState,
    nowMs: Long
): String {
    val slotKey = "${photo.category.name}_${photo.slotNumber}"
    val escapedBase64 = photo.base64Jpeg
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")
    val elapsedSinceFile = if (state.fileInjectedAtMs > 0L) (nowMs - state.fileInjectedAtMs) else -1L
    val elapsedSinceSave = if (state.saveClickedAtMs > 0L) (nowMs - state.saveClickedAtMs) else -1L
    val hasFile = state.fileInjectedAtMs > 0L
    val hasSaved = state.saveClickedAtMs > 0L
    val menuClicked = state.menuOptionClicked
    val attempts = state.profileTriggerAttempts
    val runId = state.startedAtMs

    return """
        (function() {
            try {
                var bridge = window.RchubAccountToolBridge;
                if (!bridge) return;
                if (document.readyState === 'loading') return;

                if (window._rcPpRunId !== $runId) {
                    window._rcPpRunId = $runId;
                    window._rcPpStartTime = Date.now();
                    window._rcMbasicRedirected = false;
                    window._rcWasMbasicPp = false;
                    window._rcMenuClickedAt = 0;
                    window._rcScrolledTopForRun = false;
                }

                var href = (window.location && window.location.href) ? window.location.href : '';
                var lowerHref = href.toLowerCase();
                var vw = window.innerWidth || document.documentElement.clientWidth || 360;
                var vh = window.innerHeight || document.documentElement.clientHeight || 640;

                if (lowerHref.indexOf('checkpoint') !== -1) {
                    if (lowerHref.indexOf('/checkpoint/block') !== -1 || lowerHref.indexOf('/checkpoint/disabled') !== -1) {
                        bridge.reportPpStage('checkpoint_error', 'please menual pp and 2fa this account has problem 🥲');
                        return;
                    }
                    if (!window._rcCpStartTime) window._rcCpStartTime = Date.now();
                    if (Date.now() - window._rcCpStartTime > 3000) {
                        bridge.reportPpStage('checkpoint_error', 'please menual pp and 2fa this account has problem 🥲');
                        return;
                    }
                }

                if (lowerHref.indexOf('/login') !== -1 || lowerHref.indexOf('/r.php') !== -1) {
                    if (!window._rcLoginStartTime) window._rcLoginStartTime = Date.now();
                    if (Date.now() - window._rcLoginStartTime > 2500) {
                        bridge.reportPpStage('pp_problem', 'please menual pp and 2fa this account has problem 🥲');
                        return;
                    }
                    return;
                }

                if (!lowerHref || lowerHref === 'about:blank' || lowerHref.indexOf('facebook.com') === -1) {
                    return;
                }

                var isMbasic = lowerHref.indexOf('mbasic.facebook.com') !== -1;
                var isMbasicPpPage = isMbasic && (
                    lowerHref.indexOf('profile_picture') !== -1 ||
                    lowerHref.indexOf('pic_upload') !== -1 ||
                    lowerHref.indexOf('edit_profile_picture') !== -1
                );
                if (isMbasicPpPage) {
                    window._rcWasMbasicPp = true;
                }

                var isNonProfileRoute = /^https?:\/\/(www|m|web|mbasic)\.facebook\.com\/(home\.php|login(\.php)?|r\.php|reg\/?|checkpoint|recover|friends|watch|reel|groups|marketplace|notifications|messages|settings|privacy|bookmarks|search|stories|saved|pages|events|gaming|help)(\/|\?|$)/i.test(lowerHref);
                var isProfilePage = !isNonProfileRoute && (
                    lowerHref.indexOf('profile.php') !== -1 ||
                    /^https?:\/\/(www|m|web|mbasic)\.facebook\.com\/[a-z0-9.\-_]+\/?(\?.*)?$/i.test(lowerHref)
                );

                if (!isMbasic && !isProfilePage && !${if (hasFile) "true" else "false"} && !${if (hasSaved) "true" else "false"}) {
                    if (!window._rcPpStartTime) window._rcPpStartTime = Date.now();
                    if (Date.now() - window._rcPpStartTime > 2200 && !window._rcMbasicRedirected) {
                        window._rcMbasicRedirected = true;
                        window.location.href = 'https://www.facebook.com/profile.php';
                        return;
                    }
                }

                var bodyTextFull = ((document.body && document.body.innerText) || '');
                if (/enter the confirmation code|confirm your account|sent via sms|we sent you a code|confirmation code|কোড নিশ্চিত করুন|নিশ্চিতকরণ কোড/i.test(bodyTextFull)) {
                    if (/whatsapp|হোয়াটসঅ্যাপ|limit|লিমিট|unavailable|not available/i.test(bodyTextFull)) {
                        bridge.reportPpStage('pp_not_available', 'this account 2fa not available');
                        return;
                    }
                    bridge.reportPpStage('pp_problem', 'please menual pp and 2fa this account has problem 🥲');
                    return;
                }

                function isRendered(el) {
                    if (!el || !el.getBoundingClientRect) return false;
                    var rect = el.getBoundingClientRect();
                    if (rect.width < 6 || rect.height < 6) return false;
                    var st = window.getComputedStyle(el);
                    if (!st || st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') <= 0.05) {
                        return false;
                    }
                    return true;
                }

                function isVisible(el) {
                    if (!isRendered(el)) return false;
                    var rect = el.getBoundingClientRect();
                    if (rect.bottom <= 0 || rect.top >= vh || rect.right <= 0 || rect.left >= vw) return false;
                    return true;
                }

                function isDisabled(el) {
                    if (!el) return true;
                    if (el.disabled) return true;
                    var ad = el.getAttribute && el.getAttribute('aria-disabled');
                    return ad === 'true';
                }

                function getRectCenter(el) {
                    var r = el.getBoundingClientRect();
                    return {
                        x: (r.left + r.width * 0.5) / vw,
                        y: (r.top + r.height * 0.5) / vh,
                        rect: r
                    };
                }

                function findUnoccludedPoint(el) {
                    if (!el || !el.getBoundingClientRect) return null;
                    var r = el.getBoundingClientRect();
                    if (r.width < 4 || r.height < 4) return null;
                    var probes = [
                        [0.5, 0.5],
                        [0.25, 0.5],
                        [0.75, 0.5],
                        [0.5, 0.28],
                        [0.5, 0.72]
                    ];
                    for (var i = 0; i < probes.length; i++) {
                        var px = Math.max(2, Math.min(vw - 2, r.left + r.width * probes[i][0]));
                        var py = Math.max(2, Math.min(vh - 2, r.top + r.height * probes[i][1]));
                        if (px < r.left || px > r.right || py < r.top || py > r.bottom) continue;
                        var hit = document.elementFromPoint(px, py);
                        if (hit && (hit === el || el.contains(hit) || hit.contains(el))) {
                            return { x: px / vw, y: py / vh };
                        }
                    }
                    return null;
                }

                function strongJsClick(el) {
                    if (!el) return;
                    try { el.focus(); } catch (e) {}
                    var r = el.getBoundingClientRect();
                    var cx = Math.max(1, Math.min(vw - 1, r.left + r.width * 0.5));
                    var cy = Math.max(1, Math.min(vh - 1, r.top + r.height * 0.5));
                    var opts = { bubbles: true, cancelable: true, view: window, clientX: cx, clientY: cy };
                    try {
                        el.dispatchEvent(new PointerEvent('pointerdown', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, opts)));
                    } catch (e) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', opts)); } catch (e) {}
                    try {
                        el.dispatchEvent(new PointerEvent('pointerup', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, opts)));
                    } catch (e) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', opts)); } catch (e) {}
                    try { el.click(); } catch (e) {}
                    try { el.dispatchEvent(new MouseEvent('click', opts)); } catch (e) {}
                }

                function getElLabel(el) {
                    return (
                        (el.getAttribute && (el.getAttribute('aria-label') || el.getAttribute('alt') || el.getAttribute('title'))) || ''
                    ) + ' ' + ((el.innerText || el.value || '') + '');
                }

                function getInteractiveElements(root) {
                    var scope = root || document;
                    return scope.querySelectorAll('button, input[type="submit"], a, [role="button"], [role="menuitem"], [role="link"], [tabindex="0"]');
                }

                function getActivePpDialogs() {
                    var allDialogs = document.querySelectorAll('[role="dialog"], [aria-modal="true"]');
                    var active = [];
                    for (var d = 0; d < allDialogs.length; d++) {
                        var dlg = allDialogs[d];
                        if (!isRendered(dlg)) continue;
                        var dlgText = ((dlg.innerText || '') + ' ' + (dlg.getAttribute('aria-label') || '')).toLowerCase();
                        if (/(profile picture|upload photo|choose photo|update profile|save|crop|drag to reposition|description|make temporary|frame|discard)/i.test(dlgText)) {
                            active.push(dlg);
                        }
                    }
                    return active;
                }

                function makeDataTransfer() {
                    var b64 = '$escapedBase64';
                    var bin = atob(b64);
                    var len = bin.length;
                    var bytes = new Uint8Array(len);
                    for (var i = 0; i < len; i++) bytes[i] = bin.charCodeAt(i);
                    var file = new File([bytes], 'profile_pic.jpg', { type: 'image/jpeg' });
                    var dt = new DataTransfer();
                    dt.items.add(file);
                    return dt;
                }

                // 0. If mbasic upload form was actually submitted and redirected back to profile/home, mark done
                if (${if (hasFile && hasSaved) "true" else "false"} && window._rcWasMbasicPp && !isMbasicPpPage && ${elapsedSinceSave} >= 1000 &&
                    (lowerHref.indexOf('profile.php') !== -1 || lowerHref.indexOf('home.php') !== -1 || lowerHref.indexOf('photo.php') !== -1) &&
                    lowerHref.indexOf('login') === -1 && lowerHref.indexOf('checkpoint') === -1
                ) {
                    bridge.reportPpStage('upload_done', 'Profile Uploaded');
                    return;
                }

                var activeDialogs = getActivePpDialogs();
                var hasActivePpDialog = activeDialogs.length > 0;

                // 1. After photo is selected, look for Save / Use / Done / Set as profile picture button
                if (${if (hasFile) "true" else "false"}) {
                    var bodyLower = ((document.body && document.body.innerText) || '').toLowerCase();

                    if (${if (hasSaved) "true" else "false"} && ${elapsedSinceSave} >= 1000 &&
                        /(profile picture has been updated|updated your profile picture|your profile picture was saved|saved your profile picture|প্রোফাইল ছবি আপডেট করা হয়েছে)/i.test(bodyLower)
                    ) {
                        bridge.reportPpStage('upload_done', 'Profile Uploaded');
                        return;
                    }

                    if (${if (hasSaved) "true" else "false"} && ${elapsedSinceSave} >= 2000 && !hasActivePpDialog &&
                        /(add a cover photo|where do you live|current city|hometown|you're all set|view profile)/i.test(bodyLower)
                    ) {
                        bridge.reportPpStage('upload_done', 'Profile Uploaded');
                        return;
                    }

                    var saveRegex = /^(save|save changes|use|use photo|use this photo|set as profile picture|make profile picture|done|update|upload|confirm|apply|next|continue|সেভ|সংরক্ষণ|সংরক্ষণ করুন|সেভ করুন|আপলোড)$/i;
                    var saveReject = /cancel|discard|close|back|saved|skip|get started|edit|crop|temporary|make temporary|add frame|turn on|protect|privacy/i;

                    function extractCandidateText(el) {
                        var aria = (el.getAttribute && (el.getAttribute('aria-label') || el.getAttribute('title'))) || '';
                        var inner = (el.innerText || el.value || el.textContent || '') + '';
                        var chosen = (aria.trim() && saveRegex.test(aria.trim())) ? aria : (inner.trim() || aria);
                        return chosen.trim();
                    }

                    function findSaveTarget(scopeRoot) {
                        var candidates = scopeRoot.querySelectorAll('button, input[type="submit"], a, [role="button"], [role="menuitem"], [role="link"], [tabindex="0"], [data-sigil], [aria-label]');
                        for (var i = 0; i < candidates.length; i++) {
                            var el = candidates[i];
                            if (!isRendered(el) || isDisabled(el)) continue;
                            if (el.closest && el.closest('h1, h2, h3, h4, [role="heading"]')) continue;
                            var txt = extractCandidateText(el);
                            if (!txt || txt.length > 40) continue;
                            if (saveReject.test(txt)) continue;
                            if (saveRegex.test(txt)) {
                                return el;
                            }
                        }
                        // Fallback for Msite/Bloks/React buttons rendered as plain div/span without role="button"
                        var leafNodes = scopeRoot.querySelectorAll('div, span');
                        var bestLeaf = null;
                        var bestArea = 999999999;
                        for (var j = 0; j < leafNodes.length; j++) {
                            var lf = leafNodes[j];
                            if (!isRendered(lf) || isDisabled(lf)) continue;
                            if (lf.closest && lf.closest('h1, h2, h3, h4, [role="heading"]')) continue;
                            var ltxt = ((lf.innerText || lf.textContent || '') + '').trim();
                            if (!ltxt || ltxt.length > 40) continue;
                            if (saveReject.test(ltxt)) continue;
                            if (saveRegex.test(ltxt)) {
                                var lr = lf.getBoundingClientRect();
                                if (lr.width < 24 || lr.height < 16 || lr.width > vw || lr.height > 90) continue;
                                var area = lr.width * lr.height;
                                if (area < bestArea) {
                                    bestArea = area;
                                    bestLeaf = lf;
                                }
                            }
                        }
                        if (bestLeaf) {
                            var cur = bestLeaf;
                            for (var up = 0; up < 3 && cur && cur.parentElement; up++) {
                                var par = cur.parentElement;
                                var pr = par.getBoundingClientRect();
                                var ptxt = ((par.innerText || par.textContent || '') + '').trim();
                                if (pr.width <= vw * 0.96 && pr.height <= 84 && ptxt.length <= 40 && saveRegex.test(ptxt)) {
                                    cur = par;
                                } else {
                                    break;
                                }
                            }
                            return cur;
                        }
                        return null;
                    }

                    function getDialogSwipeNormX(targetEl) {
                        if (activeDialogs.length > 0) {
                            var dr = activeDialogs[activeDialogs.length - 1].getBoundingClientRect();
                            if (dr.width > 80) {
                                var insideRightX = dr.right - Math.min(28, dr.width * 0.08);
                                return Math.max(0.12, Math.min(0.90, insideRightX / vw));
                            }
                        }
                        if (targetEl && targetEl.getBoundingClientRect) {
                            var tr = targetEl.getBoundingClientRect();
                            if (tr.width > 10) {
                                return Math.max(0.12, Math.min(0.90, (tr.left + tr.width * 0.5) / vw));
                            }
                        }
                        return 0.86;
                    }

                    function scrollTargetIntoView(el) {
                        try { el.scrollIntoView({ block: 'center', inline: 'center' }); } catch (e) {}
                        try {
                            var p = el.parentElement;
                            while (p) {
                                if (p.scrollHeight > p.clientHeight + 4) {
                                    var pr = p.getBoundingClientRect();
                                    var er = el.getBoundingClientRect();
                                    if (p === document.body || p === document.documentElement) {
                                        if (er.bottom > vh - 12 || er.top < 12) {
                                            window.scrollBy(0, er.top - vh * 0.55);
                                        }
                                    } else {
                                        p.scrollTop += (er.top - pr.top) - (pr.height * 0.5) + (er.height * 0.5);
                                    }
                                }
                                p = p.parentElement;
                            }
                            var er2 = el.getBoundingClientRect();
                            if (er2.bottom > vh - 10 || er2.top < 10) {
                                window.scrollBy(0, er2.top - vh * 0.55);
                            }
                        } catch (e) {}
                    }

                    function scrollDialogAreaDown(targetEl) {
                        try { window.scrollBy(0, 280); } catch (e) {}
                        for (var sd = activeDialogs.length - 1; sd >= 0; sd--) {
                            var dlg = activeDialogs[sd];
                            var wrappers = [dlg, dlg.parentElement, dlg.parentElement && dlg.parentElement.parentElement];
                            for (var wi = 0; wi < wrappers.length; wi++) {
                                var wEl = wrappers[wi];
                                if (wEl && wEl.scrollHeight > wEl.clientHeight + 12) {
                                    wEl.scrollTop += 280;
                                }
                            }
                            var scContainers = dlg.querySelectorAll('div');
                            for (var sci = 0; sci < scContainers.length; sci++) {
                                var scEl = scContainers[sci];
                                if (scEl.scrollHeight > scEl.clientHeight + 12) {
                                    scEl.scrollTop += 280;
                                }
                            }
                        }
                        if (bridge.requestNativeSwipeDown) {
                            bridge.requestNativeSwipeDown('Scrolling to Save button...', getDialogSwipeNormX(targetEl), 0.78, 0.24);
                        }
                    }

                    var saveTarget = null;
                    for (var adIdx = activeDialogs.length - 1; adIdx >= 0; adIdx--) {
                        saveTarget = findSaveTarget(activeDialogs[adIdx]);
                        if (saveTarget) break;
                    }
                    if (!saveTarget) {
                        saveTarget = findSaveTarget(document);
                    }

                    // Wait briefly after file attach for React crop/preview modal, and avoid double-clicking Save while POST is in flight
                    var waitBeforeInitialSave = (!isMbasic && !${if (hasSaved) "true" else "false"} && ${elapsedSinceFile} >= 0 && ${elapsedSinceFile} < 550);
                    var waitBeforeResave = (${if (hasSaved) "true" else "false"} && ${elapsedSinceSave} >= 0 && ${elapsedSinceSave} < (isMbasic ? 5000 : 4000));

                    if (saveTarget && !waitBeforeInitialSave && !waitBeforeResave) {
                        if (isMbasic) {
                            bridge.reportPpStage('save_clicked', 'Submitting photo...');
                            try { saveTarget.click(); } catch (e) {}
                        } else {
                            var srCheck = saveTarget.getBoundingClientRect();
                            var fullyInView = isVisible(saveTarget) && srCheck.top >= 8 && srCheck.bottom <= vh - 8 && srCheck.left >= 4 && srCheck.right <= vw - 4;
                            if (!fullyInView) {
                                window._rcSaveScrollTries = (window._rcSaveScrollTries || 0) + 1;
                                scrollTargetIntoView(saveTarget);
                                if (bridge.requestNativeSwipeDown && srCheck.bottom > vh - 8) {
                                    bridge.requestNativeSwipeDown('Scrolling to Save button...', getDialogSwipeNormX(saveTarget), 0.78, 0.24);
                                }
                                if (window._rcSaveScrollTries >= 4) {
                                    bridge.reportPpStage('save_clicked', 'Saving profile picture...');
                                    strongJsClick(saveTarget);
                                    var innerSpan = saveTarget.querySelector && saveTarget.querySelector('span');
                                    if (innerSpan) strongJsClick(innerSpan);
                                    window._rcSaveScrollTries = 0;
                                }
                            } else {
                                window._rcSaveScrollTries = 0;
                                var savePt = findUnoccludedPoint(saveTarget);
                                if (${if (hasSaved) "true" else "false"} || !savePt) {
                                    strongJsClick(saveTarget);
                                    var innerBtnSpan = saveTarget.querySelector && saveTarget.querySelector('span');
                                    if (innerBtnSpan) strongJsClick(innerBtnSpan);
                                }
                                if (savePt) {
                                    bridge.requestNativeTap('save_clicked', 'Saving profile picture...', savePt.x, savePt.y);
                                } else {
                                    bridge.reportPpStage('save_clicked', 'Saving profile picture...');
                                }
                            }
                        }
                        return;
                    }

                    if (!saveTarget && !${if (hasSaved) "true" else "false"} && ${elapsedSinceFile} >= 900) {
                        scrollDialogAreaDown(null);
                    }

                    var activeProgress = !!document.querySelector('[role="dialog"] [role="progressbar"], [aria-busy="true"]');
                    var stillUploading = activeProgress || /uploading your|saving your|processing your|please wait/.test(bodyLower);
                    var hasVisibleInput = false;
                    var fileInputsNow = document.querySelectorAll('input[type="file"]');
                    for (var fi = 0; fi < fileInputsNow.length; fi++) {
                        if (isVisible(fileInputsNow[fi])) { hasVisibleInput = true; break; }
                    }
                    if (${if (hasSaved) "true" else "false"} && ${elapsedSinceSave} >= 4000 && !stillUploading && !hasVisibleInput && !saveTarget && !hasActivePpDialog) {
                        bridge.reportPpStage('upload_done', 'Profile Uploaded');
                        return;
                    }
                    return;
                }

                // 2. Attach file via DataTransfer ONLY on mbasic upload form OR inside an open Profile Picture modal
                var readyForFallbackInject = isMbasic || (
                    hasActivePpDialog &&
                    (!${if (menuClicked) "true" else "false"} || (window._rcMenuClickedAt > 0 && Date.now() - window._rcMenuClickedAt > 1200))
                );
                if (!${if (hasFile) "true" else "false"} && readyForFallbackInject) {
                    var scopedInputs = [];
                    if (isMbasic) {
                        scopedInputs = document.querySelectorAll('input[type="file"]');
                    } else {
                        for (var di = activeDialogs.length - 1; di >= 0; di--) {
                            var dlgInputs = activeDialogs[di].querySelectorAll('input[type="file"]');
                            for (var dgi = 0; dgi < dlgInputs.length; dgi++) {
                                scopedInputs.push(dlgInputs[dgi]);
                            }
                        }
                        if (scopedInputs.length === 0 && ${if (menuClicked) "true" else "false"}) {
                            var allInputs = document.querySelectorAll('input[type="file"]');
                            for (var ai = allInputs.length - 1; ai >= 0; ai--) {
                                var acc = (allInputs[ai].getAttribute('accept') || '').toLowerCase();
                                if (acc.indexOf('video') === -1) {
                                    scopedInputs.push(allInputs[ai]);
                                }
                            }
                        }
                    }
                    for (var fIdx = 0; fIdx < scopedInputs.length; fIdx++) {
                        var input = scopedInputs[fIdx];
                        if (input.dataset.rcSlot !== '$slotKey') {
                            var dt = makeDataTransfer();
                            try {
                                var filesDesc = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'files');
                                if (filesDesc && filesDesc.set) {
                                    filesDesc.set.call(input, dt.files);
                                } else {
                                    input.files = dt.files;
                                }
                            } catch (e) {
                                input.files = dt.files;
                            }
                            input.dataset.rcSlot = '$slotKey';
                            input.dispatchEvent(new Event('input', { bubbles: true }));
                            input.dispatchEvent(new Event('change', { bubbles: true }));
                            if (isMbasic) {
                                window._rcWasMbasicPp = true;
                            }
                            bridge.reportPpStage('file_injected', 'Photo attached — checking Save step...');
                            var form = input.form || input.closest('form');
                            if (form && isMbasic) {
                                var sub = form.querySelector('input[type="submit"], button[type="submit"], button:not([type])');
                                bridge.reportPpStage('save_clicked', 'Submitting photo...');
                                if (sub) {
                                    setTimeout(function() {
                                        try { sub.click(); } catch (e) { try { form.submit(); } catch (e2) {} }
                                    }, 200);
                                } else {
                                    setTimeout(function() { try { form.submit(); } catch (e) {} }, 250);
                                }
                            }
                            return;
                        }
                    }
                }

                // 3. Look for Profile Picture sheet/menu/wizard upload option (NEVER cover/story/avatar/headings)
                var uploadPriorityRegex = /(upload.*photo|upload.*picture|choose from library|choose from gallery|select photo|take or select photo|ছবি আপলোড)/i;
                var menuRegex = /(upload.*photo|upload.*picture|select profile picture|choose profile picture|choose new profile picture|update profile picture|edit profile picture|add profile picture|add a profile picture|add picture|add photo|choose from library|choose from gallery|choose photo|select photo|take or select photo|change profile picture|new profile picture|প্রোফাইল ছবি|ছবি আপলোড)/i;
                var menuReject = /(view profile|see profile|guard|create avatar|add frame|cover|story|skip)/i;
                var headingTitleReject = /^(choose profile picture|update profile picture|select profile picture|edit profile picture)$/i;

                function findMenuOption(scopeRoot) {
                    var els = scopeRoot.querySelectorAll('button, input[type="submit"], a, label, [role="button"], [role="menuitem"], [role="link"], [tabindex="0"], [data-sigil]');
                    var priorityEl = null;
                    var priorityArea = 999999999;
                    var bestEl = null;
                    var bestArea = 999999999;
                    var maxArea = vw * vh * 0.35;

                    for (var m = 0; m < els.length; m++) {
                        var mel = els[m];
                        if (!isRendered(mel) || isDisabled(mel)) continue;
                        var roleAttr = (mel.getAttribute && mel.getAttribute('role')) || '';
                        if (/^(dialog|menu|listbox|heading)$/i.test(roleAttr)) continue;
                        if (mel.closest && mel.closest('h1, h2, h3, h4, [role="heading"]')) continue;
                        var mText = getElLabel(mel).trim();
                        if (!mText || mText.length > 70) continue;
                        if (menuReject.test(mText)) continue;
                        if (hasActivePpDialog && headingTitleReject.test(mText)) continue;
                        var mr = mel.getBoundingClientRect();
                        var area = mr.width * mr.height;
                        if (area <= 350 || area >= maxArea) continue;

                        if (uploadPriorityRegex.test(mText) && area < priorityArea) {
                            priorityArea = area;
                            priorityEl = mel;
                        } else if (menuRegex.test(mText) && area < bestArea) {
                            bestArea = area;
                            bestEl = mel;
                        }
                    }
                    if (priorityEl || bestEl) return priorityEl || bestEl;

                    // Fallback for Msite/Bloks buttons rendered as div/span without role="button" (excluding headings)
                    var leafMenuNodes = scopeRoot.querySelectorAll('div, span');
                    for (var lm = 0; lm < leafMenuNodes.length; lm++) {
                        var lmel = leafMenuNodes[lm];
                        if (!isRendered(lmel) || isDisabled(lmel)) continue;
                        if (lmel.closest && lmel.closest('h1, h2, h3, h4, [role="heading"]')) continue;
                        var lText = ((lmel.innerText || '') + '').trim();
                        if (!lText || lText.length > 70) continue;
                        if (menuReject.test(lText) || headingTitleReject.test(lText)) continue;
                        var lmr = lmel.getBoundingClientRect();
                        var larea = lmr.width * lmr.height;
                        if (larea <= 350 || larea >= maxArea) continue;
                        if (uploadPriorityRegex.test(lText) && larea < priorityArea) {
                            priorityArea = larea;
                            priorityEl = lmel;
                        } else if (menuRegex.test(lText) && larea < bestArea) {
                            var lcs = window.getComputedStyle(lmel);
                            if (lcs && lcs.cursor === 'pointer') {
                                bestArea = larea;
                                bestEl = lmel;
                            }
                        }
                    }
                    return priorityEl || bestEl;
                }

                var bestMenuEl = null;
                for (var md = activeDialogs.length - 1; md >= 0; md--) {
                    bestMenuEl = findMenuOption(activeDialogs[md]);
                    if (bestMenuEl) break;
                }
                if (!bestMenuEl) {
                    var openMenus = document.querySelectorAll('[role="menu"], [role="listbox"]');
                    for (var om = openMenus.length - 1; om >= 0; om--) {
                        if (isRendered(openMenus[om])) {
                            bestMenuEl = findMenuOption(openMenus[om]);
                            if (bestMenuEl) break;
                        }
                    }
                }
                if (!bestMenuEl && !hasActivePpDialog) {
                    bestMenuEl = findMenuOption(document);
                }

                if (bestMenuEl) {
                    if (!isVisible(bestMenuEl)) {
                        try { bestMenuEl.scrollIntoView({ block: 'center', inline: 'center' }); } catch (e) {}
                        return;
                    }
                    var mcPt = findUnoccludedPoint(bestMenuEl) || getRectCenter(bestMenuEl);
                    window._rcMenuClickedAt = Date.now();
                    if (${if (menuClicked) "true" else "false"}) {
                        strongJsClick(bestMenuEl);
                    }
                    bridge.requestNativeTap('menu_option_clicked', 'Selecting upload photo option...', mcPt.x, mcPt.y);
                    return;
                }

                var allEls = getInteractiveElements(document);

                // 3.5 Handle Facebook "Set up your profile" / "Keep setting up your profile" prompt
                var bodyTxt = ((document.body && document.body.innerText) || '');
                if (/keep setting up your profile|set up your profile|add a cover photo|where do you live|current city|hometown|workplace|add.*bio/i.test(bodyTxt)) {
                    for (var d = 0; d < allEls.length; d++) {
                        var del = allEls[d];
                        if (!isVisible(del)) continue;
                        var dt = ((del.innerText || del.value || del.getAttribute('aria-label') || '') + '').trim();
                        if (/^(discard|leave|leave page|exit|skip|not now|yes)$/i.test(dt)) {
                            var dc = getRectCenter(del);
                            bridge.requestNativeTap('wizard_step_clicked', 'Dismissing profile setup...', dc.x, dc.y);
                            return;
                        }
                    }

                    var closeBtn = null;
                    var bestCloseScore = 999999;
                    var closeCandidates = document.querySelectorAll('button, a, [role="button"], [tabindex="0"], [aria-label], [title]');
                    for (var c = 0; c < closeCandidates.length; c++) {
                        var cel = closeCandidates[c];
                        if (!isVisible(cel)) continue;
                        var cr = cel.getBoundingClientRect();
                        if (cr.top > 180 || cr.width > 120 || cr.height > 120) continue;
                        var cLabel = ((cel.getAttribute('aria-label') || cel.getAttribute('title') || cel.innerText || cel.value || '') + '').trim();
                        if (/view|menu|search|refresh|reload|help/i.test(cLabel)) continue;
                        if (/^(close|dismiss|cancel|x|✕|✖|×)$/i.test(cLabel) || /close|dismiss/i.test(cLabel)) {
                            var score = cr.left + cr.top;
                            if (score < bestCloseScore) {
                                bestCloseScore = score;
                                closeBtn = cel;
                            }
                        }
                    }

                    if (!closeBtn) {
                        var topLeftScore = 999999;
                        for (var tl = 0; tl < closeCandidates.length; tl++) {
                            var tlel = closeCandidates[tl];
                            if (!isVisible(tlel)) continue;
                            var tlr = tlel.getBoundingClientRect();
                            if (tlr.top < 0 || tlr.top > 160 || tlr.left > vw * 0.25) continue;
                            if (tlr.width < 16 || tlr.width > 96 || tlr.height < 16 || tlr.height > 96) continue;
                            var tTxt = ((tlel.innerText || tlel.getAttribute('aria-label') || '') + '').trim();
                            if (tTxt.length > 12) continue;
                            if (tlel.querySelector('svg, i, path, img') || /^[x✕✖×]?$/i.test(tTxt)) {
                                var tlScore = tlr.left + tlr.top;
                                if (tlScore < topLeftScore) {
                                    topLeftScore = tlScore;
                                    closeBtn = tlel;
                                }
                            }
                        }
                    }

                    if (closeBtn) {
                        var xc = getRectCenter(closeBtn);
                        bridge.requestNativeTap('wizard_step_clicked', 'Closing profile setup prompt...', xc.x, xc.y);
                        return;
                    }
                }

                // 3.6 Edit Profile page: "Profile picture" row with nearby "Add" or "Edit" button
                if (/edit profile/i.test(bodyTxt) && /profile picture/i.test(bodyTxt)) {
                    var headings = document.querySelectorAll('h1, h2, h3, span, div');
                    var ppHeadingRect = null;
                    for (var h = 0; h < headings.length; h++) {
                        var hel = headings[h];
                        if (!isVisible(hel)) continue;
                        var ht = (hel.innerText || '').trim();
                        if (/^profile picture$/i.test(ht)) {
                            ppHeadingRect = hel.getBoundingClientRect();
                            break;
                        }
                    }
                    if (ppHeadingRect) {
                        var rowBtn = null;
                        var bestDist = 95;
                        for (var b = 0; b < allEls.length; b++) {
                            var bel = allEls[b];
                            if (!isVisible(bel)) continue;
                            var bt = ((bel.innerText || bel.getAttribute('aria-label') || '') + '').trim();
                            if (/^(add|edit|change)$/i.test(bt)) {
                                var br = bel.getBoundingClientRect();
                                var dy = Math.abs(br.top - ppHeadingRect.top);
                                if (dy < bestDist) {
                                    bestDist = dy;
                                    rowBtn = bel;
                                }
                            }
                        }
                        if (rowBtn) {
                            var rbc = getRectCenter(rowBtn);
                            bridge.requestNativeTap('menu_option_clicked', 'Opening Profile Picture editor...', rbc.x, rbc.y);
                            return;
                        }
                    }
                }

                // 4. On main profile.php (mobile or Desktop): scroll to top if needed, then tap Profile Picture camera badge or avatar circle
                if (!hasActivePpDialog && window.scrollY > 120 && !window._rcScrolledTopForRun) {
                    window._rcScrolledTopForRun = true;
                    window.scrollTo(0, 0);
                    return;
                }

                var profileTrigger = null;
                var ppLabelRegex = /(profile\s*pic|profile\s*photo|update\s*profile\s*pic|change\s*profile|add\s*profile|edit\s*profile\s*pic|your\s*profile|প্রোফাইল)/i;
                var ppLabelReject = /(cover|story|edit profile$|guard|view|menu|search|back|notification|account)/i;
                for (var p = 0; p < allEls.length; p++) {
                    var pel = allEls[p];
                    if (!isVisible(pel)) continue;
                    var plabel = getElLabel(pel).trim();
                    if (!plabel || plabel.length > 65) continue;
                    if (ppLabelReject.test(plabel)) continue;
                    if (ppLabelRegex.test(plabel)) {
                        var pr = pel.getBoundingClientRect();
                        var pcx = pr.left + pr.width * 0.5;
                        if (pr.top >= 40 && pr.bottom <= vh * 0.85 && pcx >= vw * 0.05 && pcx <= vw * 0.85) {
                            profileTrigger = pel;
                            break;
                        }
                    }
                }

                if (profileTrigger && ${attempts} >= 1) {
                    // On retry attempts, prefer cycling to cameraBadge/avatarCircle/editProfileBtn instead of repeating same trigger
                    profileTrigger = null;
                }

                if (!profileTrigger) {
                    var headerBottomY = vh * 0.82;
                    var editProfileBtn = null;
                    for (var e = 0; e < allEls.length; e++) {
                        var eel = allEls[e];
                        if (!isVisible(eel)) continue;
                        var et = ((eel.innerText || eel.getAttribute('aria-label') || '') + '').trim();
                        if (/^edit profile$/i.test(et)) {
                            editProfileBtn = eel;
                            headerBottomY = Math.max(eel.getBoundingClientRect().top, vh * 0.45);
                            break;
                        }
                    }

                    var cameraBadge = null;
                    var avatarCircle = null;
                    var scanList = document.querySelectorAll('[role="button"], button, a, [tabindex="0"], [aria-label]');
                    for (var s = 0; s < scanList.length; s++) {
                        var sel = scanList[s];
                        if (!isVisible(sel)) continue;
                        var sr = sel.getBoundingClientRect();
                        if (sr.top < 46 || sr.bottom > headerBottomY + 24) continue;
                        var scx = sr.left + sr.width * 0.5;
                        var slabel = getElLabel(sel);
                        if (/cover|story|menu|search|messenger|notification/i.test(slabel)) continue;

                        if (sr.width >= 24 && sr.width <= 68 && sr.height >= 24 && sr.height <= 68 &&
                            Math.abs(sr.width - sr.height) <= 18 && scx >= vw * 0.12 && scx <= vw * 0.74) {
                            if (sel.querySelector('svg, img, i') || (sel.getAttribute && sel.getAttribute('aria-label'))) {
                                cameraBadge = sel;
                            }
                        }

                        if (sr.width >= 84 && sr.width <= 240 && sr.height >= 84 && sr.height <= 240 &&
                            Math.abs(sr.width - sr.height) <= 28 && scx >= vw * 0.08 && scx <= vw * 0.68) {
                            avatarCircle = sel;
                        }
                    }

                    if (${attempts} === 0 && cameraBadge) {
                        profileTrigger = cameraBadge;
                    } else if (${attempts} === 1 && avatarCircle) {
                        profileTrigger = avatarCircle;
                    } else if (${attempts} >= 2 && editProfileBtn) {
                        profileTrigger = editProfileBtn;
                    } else {
                        profileTrigger = cameraBadge || avatarCircle || editProfileBtn;
                    }
                }

                if (profileTrigger) {
                    var ptc = findUnoccludedPoint(profileTrigger) || getRectCenter(profileTrigger);
                    if (${attempts} % 2 === 1) {
                        strongJsClick(profileTrigger);
                        bridge.reportPpStage('profile_trigger_clicked', 'Opening profile picture options...');
                    } else {
                        bridge.requestNativeTap('profile_trigger_clicked', 'Opening profile picture options...', ptc.x, ptc.y);
                    }
                }
            } catch (e) {}
        })();
    """.trimIndent()
}

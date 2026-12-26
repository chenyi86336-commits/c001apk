package com.zailinn.c001apk.wear

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

/** Lazily initialized GeckoRuntime singleton (zero RAM/startup overhead until captcha is needed). */
private object WearGeckoRuntime {
    @Volatile
    private var instance: GeckoRuntime? = null

    fun get(context: Context): GeckoRuntime = instance ?: synchronized(this) {
        instance ?: GeckoRuntime.create(context.applicationContext).also { instance = it }
    }
}

private const val CAPTCHA_EXTENSION_URI = "resource://android/assets/captcha_extension/"
private const val CAPTCHA_EXTENSION_ID = "c001apk-wear-captcha@zailinn.local"
private const val CAPTCHA_ORIGIN_URL = "https://www.coolapk.com/"
private const val STATUS_PREFIX = "CW_STATE:"

private fun handleCaptchaReturn(
    rawUrl: String,
    pending: WearCaptchaCoordinator.Pending,
    onStatus: (state: String, msg: String) -> Unit,
): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    if (uri.scheme != "c001apk-wear" || uri.host != "captcha") return false
    val challengeId = uri.getQueryParameter("cid")
    val validate = uri.getQueryParameter("validate")
    if (pending.isCompleted) {
        onStatus("done", "验证通过，正在返回…")
        return true
    }
    val accepted = challengeId == pending.challenge.captchaId && pending.acceptValidate(validate)
    if (accepted) {
        onStatus("done", "验证通过，正在返回…")
    } else {
        onStatus("error", "验证信息无效，请重试")
    }
    return true
}

/**
 * Full-bleed GeckoView CAPTCHA overlay tailored for round Wear OS displays.
 * Fixes the Firefox/GeckoView XrayWrapper bug by using page_captcha.js in the page world
 * and receives proofs over both official WebExtension MessageDelegate and URL-scheme fallback.
 */
@Composable
fun WearCaptchaOverlay(
    pending: WearCaptchaCoordinator.Pending,
    container: WearContainer,
    initialMode: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val runtime = remember(context) { runCatching { WearGeckoRuntime.get(context) }.getOrNull() }

    var mode by remember(pending) { mutableStateOf(if (initialMode == "popup") "popup" else "embed") }
    var retry by remember(pending) { mutableIntStateOf(0) }
    var statusState by remember(pending) { mutableStateOf("loading") }
    var statusText by remember(pending) { mutableStateOf("正在启动验证引擎…") }
    var session by remember(pending) { mutableStateOf<GeckoSession?>(null) }

    val challengeId = pending.challenge.captchaId

    BackHandler { pending.cancel() }

    LaunchedEffect(runtime, retry, mode, challengeId) {
        session?.let { runCatching { it.close() } }
        session = null
        if (runtime == null) {
            statusState = "error"
            statusText = "内置验证引擎启动失败，请重试"
            return@LaunchedEffect
        }
        val attempt = retry
        statusState = "loading"
        statusText = "正在安装验证码扩展…"
        try {
            runtime.webExtensionController
                .ensureBuiltIn(CAPTCHA_EXTENSION_URI, CAPTCHA_EXTENSION_ID)
                .accept(
                    { extension ->
                        mainHandler.post {
                            if (retry != attempt) return@post
                            if (extension == null) {
                                statusState = "error"
                                statusText = "验证码扩展为空，请重试"
                                return@post
                            }
                            runCatching {
                                val created = GeckoSession()
                                created.settings.allowJavascript = true
                                // Critical: GeckoView tracking protection can block Yidun scripts.
                                created.settings.useTrackingProtection = false
                                created.settings.userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                                created.settings.viewportMode = GeckoSessionSettings.VIEWPORT_MODE_MOBILE

                                val messageDelegate = object : WebExtension.MessageDelegate {
                                    override fun onMessage(
                                        nativeApp: String,
                                        message: Any,
                                        sender: WebExtension.MessageSender,
                                    ): GeckoResult<Any>? {
                                        val obj = message as? JSONObject ?: return null
                                        val type = obj.optString("type")
                                        mainHandler.post {
                                            if (retry != attempt) return@post
                                            when (type) {
                                                "status" -> {
                                                    val st = obj.optString("state", "loading")
                                                    val msg = obj.optString("msg", "")
                                                    if (msg.isNotBlank()) {
                                                        statusState = st
                                                        statusText = msg
                                                    }
                                                }
                                                "verified" -> {
                                                    val cid = obj.optString("cid")
                                                    val validate = obj.optString("validate")
                                                    val ok = cid == challengeId && pending.acceptValidate(validate)
                                                    if (ok) {
                                                        statusState = "done"
                                                        statusText = "验证通过，正在返回…"
                                                    } else {
                                                        statusState = "error"
                                                        statusText = "验证结果无效，请重试"
                                                    }
                                                }
                                            }
                                        }
                                        return null
                                    }
                                }

                                created.navigationDelegate = object : GeckoSession.NavigationDelegate {
                                    override fun onLoadRequest(
                                        s: GeckoSession,
                                        request: GeckoSession.NavigationDelegate.LoadRequest,
                                    ): GeckoResult<AllowOrDeny>? {
                                        val url = request.uri.orEmpty()
                                        if (handleCaptchaReturn(url, pending) { st, msg ->
                                                statusState = st
                                                statusText = msg
                                            }
                                        ) {
                                            return GeckoResult.deny()
                                        }
                                        val scheme = runCatching { Uri.parse(url).scheme }.getOrNull()?.lowercase()
                                        return if (scheme == "https" || scheme == "http") null else GeckoResult.deny()
                                    }
                                }
                                created.contentDelegate = object : GeckoSession.ContentDelegate {
                                    override fun onTitleChange(s: GeckoSession, title: String?) {
                                        val raw = title.orEmpty()
                                        if (raw.startsWith(STATUS_PREFIX)) {
                                            val rest = raw.removePrefix(STATUS_PREFIX)
                                            val st = rest.substringBefore(':', "loading")
                                            val msg = rest.substringAfter(':', "").ifBlank { "正在验证…" }
                                            mainHandler.post {
                                                if (retry == attempt) {
                                                    statusState = st
                                                    statusText = msg
                                                }
                                            }
                                        }
                                    }
                                }
                                created.progressDelegate = object : GeckoSession.ProgressDelegate {
                                    override fun onPageStop(s: GeckoSession, success: Boolean) {
                                        mainHandler.post {
                                            if (retry == attempt && !success && statusState == "loading") {
                                                statusState = "error"
                                                statusText = "页面加载失败，请检查网络"
                                            }
                                        }
                                    }
                                }
                                created.open(runtime)
                                // Register native messaging delegate BEFORE loading the page.
                                created.webExtensionController.setMessageDelegate(extension, messageDelegate, "browser")
                                statusText = "正在打开酷安验证页…"
                                val target = "$CAPTCHA_ORIGIN_URL?c001apk_wear_captcha=${Uri.encode(challengeId)}&c001apk_wear_mode=$mode"
                                created.loadUri(target)
                                session = created
                            }.onFailure { err ->
                                statusState = "error"
                                statusText = "启动失败：${err.message ?: "未知错误"}"
                            }
                        }
                    },
                    { error ->
                        mainHandler.post {
                            if (retry == attempt) {
                                statusState = "error"
                                statusText = "扩展加载失败：${error?.message ?: "请重试"}"
                            }
                        }
                    },
                )
        } catch (error: Exception) {
            statusState = "error"
            statusText = "引擎异常：${error.message ?: "请重试"}"
        }
    }

    DisposableEffect(session) {
        onDispose { session?.let { runCatching { it.close() } } }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val activeSession = session
        if (activeSession != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    GeckoView(viewContext).apply {
                        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                        setSession(activeSession)
                        coverUntilFirstPaint(android.graphics.Color.BLACK)
                    }
                },
                update = { view ->
                    if (view.session !== activeSession) {
                        view.setSession(activeSession)
                    }
                },
                onRelease = { view -> runCatching { view.releaseSession() } },
            )
        }

        // Keep status pill visible whenever loading/warn/error/done; hide only once puzzle is ready.
        AnimatedVisibility(
            visible = activeSession == null || statusState != "ready",
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (statusState == "warn") Alignment.BottomCenter else Alignment.Center)
                .padding(bottom = if (statusState == "warn") 48.dp else 0.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xE0141816))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (statusState == "loading" || statusState == "done") {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (statusState) {
                            "error" -> MaterialTheme.colorScheme.error
                            "warn" -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Minimal top-curve floating controls: mode switch + close.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptchaPillButton(
                label = if (mode == "embed") "嵌入" else "弹窗",
                icon = Icons.Rounded.SwapHoriz,
                onClick = {
                    val next = if (mode == "embed") "popup" else "embed"
                    mode = next
                    retry++
                    scope.launch { container.updateSettings { it.copy(captchaMode = next) } }
                },
            )
            CaptchaIconCircle(
                icon = Icons.Rounded.Close,
                contentDescription = "取消验证",
                tint = MaterialTheme.colorScheme.onSurface,
                container = Color(0xCC2A1B1E),
                onClick = { pending.cancel() },
            )
        }

        // Minimal bottom-curve floating refresh icon button.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptchaIconCircle(
                icon = Icons.Rounded.Refresh,
                contentDescription = "重新加载",
                tint = MaterialTheme.colorScheme.primary,
                container = Color(0xCC121A16),
                onClick = { retry++ },
            )
        }
    }
}

@Composable
private fun CaptchaIconCircle(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CaptchaPillButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xCC18201C))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

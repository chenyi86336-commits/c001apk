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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError

/** Lazily initialized GeckoRuntime singleton (zero RAM/startup overhead until needed). */
internal object WearGeckoRuntime {
    @Volatile
    private var instance: GeckoRuntime? = null

    fun get(context: Context): GeckoRuntime = instance ?: synchronized(this) {
        instance ?: run {
            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .consoleOutput(true)
                .build()
            GeckoRuntime.create(context.applicationContext, runtimeSettings).also { instance = it }
        }
    }
}

private const val CAPTCHA_EXTENSION_URI = "resource://android/assets/captcha_extension/"
private const val CAPTCHA_EXTENSION_ID = "c001apk-wear-captcha@zailinn.local"
private const val CAPTCHA_ORIGIN_URL = "https://www.coolapk.com/"
private const val STATUS_PREFIX = "CW_STATE:"

private fun describeLoadError(error: WebRequestError): String = when (error.code) {
    WebRequestError.ERROR_OFFLINE -> "手表当前无网络连接"
    WebRequestError.ERROR_UNKNOWN_HOST -> "域名解析失败，请检查 Wi-Fi/蓝牙代理"
    WebRequestError.ERROR_NET_TIMEOUT -> "连接超时，请点击刷新或切换模式"
    WebRequestError.ERROR_CONNECTION_REFUSED -> "连接被拒绝，请检查网络"
    WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT -> "SSL 证书校验失败，请检查手表时间"
    WebRequestError.ERROR_CONTENT_CRASHED -> "验证引擎进程崩溃，请点底部刷新"
    else -> "页面加载失败 (code ${error.code})"
}

/**
 * Self-contained HTML matching upstream CaptchaDialog.kt: loads NetEase Yidun directly from
 * `cstaticdun.126.net` inside GeckoView WITHOUT needing `www.coolapk.com` (which sits behind
 * TencentEdgeOne WAF and frequently returns 567 or hangs on Wear OS).
 */
private fun directCaptchaHtml(captchaId: String, mode: String): String {
    val safeId = captchaId.replace(Regex("[^A-Za-z0-9_-]"), "")
    val safeMode = if (mode == "popup") "popup" else "embed"
    return """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=320, minimum-scale=0.4, maximum-scale=2.5, user-scalable=yes">
<title>CW_STATE:loading:正在连接易盾组件…</title>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; width: 100%; min-height: 100%;
    background: #000; color: #e6efe9;
    font-family: system-ui, -apple-system, "Noto Sans CJK SC", sans-serif;
    overflow-x: auto; overflow-y: auto;
  }
  .stage {
    width: 100%; min-height: 100vh;
    display: flex; flex-direction: column;
    align-items: center; justify-content: center;
    padding: 46px 12px 46px; gap: 10px;
  }
  #status {
    margin: 0; font-size: 13px; line-height: 1.35;
    color: #9bb5a6; text-align: center; max-width: 268px;
  }
  #status[data-state="error"] { color: #ff8a8a; }
  #status[data-state="warn"] { color: #ffd166; }
  #status[data-state="ready"] { display: none; }
  #captcha {
    width: 268px; min-height: 160px;
    display: flex; align-items: center; justify-content: center; overflow: visible;
  }
  .yidun_popup, .yidun--light, .yidun--dark, .yidun {
    max-width: 268px !important; margin: 0 auto !important;
  }
  #return {
    display: none; align-items: center; justify-content: center;
    min-height: 44px; padding: 10px 22px; border-radius: 999px;
    background: #4be396; color: #002112; font-size: 14px; font-weight: 700; text-decoration: none;
  }
</style>
</head>
<body>
<div class="stage">
  <p id="status" data-state="loading">正在下载易盾验证组件…</p>
  <div id="captcha" aria-label="易盾安全验证"></div>
  <a id="return" href="#">验证成功，点击返回</a>
</div>
<script>
(function(){
  var cid = "$safeId";
  var mode = "$safeMode";
  var statusEl = document.getElementById("status");
  var returnEl = document.getElementById("return");
  var done = false;
  function report(state, msg){
    statusEl.textContent = msg;
    statusEl.dataset.state = state;
    try { document.title = "CW_STATE:" + state + ":" + msg; } catch(e){}
  }
  var timer = setTimeout(function(){
    if (!done) report("error", "易盾加载超时，可点顶部切换「酷安」或底部刷新");
  }, 18000);
  function start(){
    if (typeof window.initNECaptcha !== "function") {
      clearTimeout(timer);
      report("error", "未检测到易盾接口，请刷新或切换「酷安」模式");
      return;
    }
    report("loading", "正在初始化易盾验证…");
    try {
      window.initNECaptcha({
        captchaId: cid,
        element: "#captcha",
        protocol: "https",
        mode: mode,
        apiVersion: 2,
        width: "268px",
        lang: "zh-CN",
        onReady: function(){
          clearTimeout(timer);
          report("ready", "请完成验证");
        },
        onVerify: function(err, data){
          if (!err && data && data.validate) {
            done = true;
            clearTimeout(timer);
            var cb = "c001apk-wear://captcha?cid=" + encodeURIComponent(cid) + "&validate=" + encodeURIComponent(String(data.validate));
            returnEl.href = cb;
            returnEl.style.display = "inline-flex";
            report("done", "验证通过，正在返回…");
            window.location.href = cb;
          } else {
            report("warn", "验证未通过，请重试");
          }
        }
      }, function(){
        clearTimeout(timer);
        report("ready", "请完成验证");
      }, function(err){
        clearTimeout(timer);
        var d = (err && (err.message || err.msg)) || "可点顶部切换「酷安」模式重试";
        report("error", "初始化失败：" + d);
      });
    } catch(e) {
      clearTimeout(timer);
      report("error", "初始化异常：" + ((e && e.message) || "请重试"));
    }
  }
  var s = document.createElement("script");
  s.src = "https://cstaticdun.126.net/load.min.js?t=" + Date.now();
  s.async = true;
  s.onerror = function(){
    clearTimeout(timer);
    report("error", "无法访问易盾服务器，请检查手表网络");
  };
  s.onload = start;
  document.head.appendChild(s);
})();
</script>
</body>
</html>"""
}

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
 * Defaults to direct `data:` mode (zero `www.coolapk.com` WAF hang), with a 1-tap toggle to
 * `origin` mode (`https://www.coolapk.com/` + built-in WebExtension) and `embed`/`popup` modes.
 */
@Composable
fun WearCaptchaOverlay(
    pending: WearCaptchaCoordinator.Pending,
    container: WearContainer,
    initialMode: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val runtime = remember(context) { runCatching { WearGeckoRuntime.get(context) }.getOrNull() }

    var engine by remember(pending) { mutableStateOf(if (settings.captchaEngine == "origin") "origin" else "direct") }
    var mode by remember(pending) { mutableStateOf(if (initialMode == "popup") "popup" else "embed") }
    var retry by remember(pending) { mutableIntStateOf(0) }
    var statusState by remember(pending) { mutableStateOf("loading") }
    var statusText by remember(pending) { mutableStateOf("正在启动验证引擎…") }
    var session by remember(pending) { mutableStateOf<GeckoSession?>(null) }

    val challengeId = pending.challenge.captchaId

    BackHandler { pending.cancel() }

    // Hard Kotlin watchdog so the UI can NEVER hang silently on any loading string.
    LaunchedEffect(retry, mode, engine, challengeId) {
        delay(25_000)
        if (statusState == "loading") {
            statusState = "error"
            statusText = if (engine == "origin") {
                "酷安验证页响应超时，请点顶部切到「直连」重试"
            } else {
                "加载超时，请点顶部切到「酷安」或底部刷新"
            }
        }
    }

    LaunchedEffect(runtime, retry, mode, engine, challengeId) {
        session?.let { runCatching { it.close() } }
        session = null
        if (runtime == null) {
            statusState = "error"
            statusText = "内置验证引擎启动失败，请重试"
            return@LaunchedEffect
        }
        val attempt = retry

        fun buildSession(ext: WebExtension?): GeckoSession {
            val created = GeckoSession()
            created.settings.allowJavascript = true
            created.settings.useTrackingProtection = false
            created.settings.userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            created.settings.viewportMode = GeckoSessionSettings.VIEWPORT_MODE_MOBILE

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
                    return if (scheme == "https" || scheme == "http" || scheme == "data" || scheme == "about") null else GeckoResult.deny()
                }

                override fun onLoadError(
                    s: GeckoSession,
                    uri: String?,
                    error: WebRequestError,
                ): GeckoResult<String>? {
                    mainHandler.post {
                        if (retry == attempt && !pending.isCompleted) {
                            statusState = "error"
                            statusText = describeLoadError(error)
                        }
                    }
                    return null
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

                override fun onCrash(s: GeckoSession) {
                    mainHandler.post {
                        if (retry == attempt) {
                            statusState = "error"
                            statusText = "验证引擎崩溃，请点底部刷新"
                        }
                    }
                }

                override fun onKill(s: GeckoSession) {
                    mainHandler.post {
                        if (retry == attempt) {
                            statusState = "error"
                            statusText = "系统回收了验证进程，请点底部刷新"
                        }
                    }
                }
            }

            created.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(s: GeckoSession, url: String) {
                    mainHandler.post {
                        if (retry == attempt && statusState == "loading") {
                            statusText = if (engine == "direct") "正在加载易盾组件…" else "正在连接酷安验证页…"
                        }
                    }
                }

                override fun onProgressChange(s: GeckoSession, progress: Int) {
                    mainHandler.post {
                        if (retry == attempt && statusState == "loading" && progress in 1..99) {
                            statusText = (if (engine == "direct") "正在加载易盾组件 " else "正在打开酷安验证页 ") + "$progress%"
                        }
                    }
                }

                override fun onPageStop(s: GeckoSession, success: Boolean) {
                    mainHandler.post {
                        if (retry == attempt && !success && statusState == "loading") {
                            statusState = "error"
                            statusText = "页面加载失败，请检查网络或切换模式"
                        }
                    }
                }
            }

            created.open(runtime)
            if (ext != null) {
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
                                    if (pending.isCompleted) {
                                        statusState = "done"
                                        statusText = "验证通过，正在返回…"
                                    } else if (cid == challengeId && pending.acceptValidate(validate)) {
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
                created.webExtensionController.setMessageDelegate(ext, messageDelegate, "browser")
            }
            return created
        }

        try {
            if (engine == "direct") {
                statusState = "loading"
                statusText = "正在启动直连验证…"
                val created = buildSession(ext = null)
                session = created
                val html = directCaptchaHtml(challengeId, mode)
                created.load(
                    GeckoSession.Loader()
                        .data(html, "text/html")
                        .flags(GeckoSession.LOAD_FLAGS_FORCE_ALLOW_DATA_URI or GeckoSession.LOAD_FLAGS_BYPASS_CACHE),
                )
            } else {
                statusState = "loading"
                statusText = "正在更新酷安验证扩展…"
                val controller = runtime.webExtensionController
                val extResult = if (container.installedExtVersion != BuildConfig.VERSION_CODE) {
                    controller.installBuiltIn(CAPTCHA_EXTENSION_URI).also {
                        container.markExtInstalled(BuildConfig.VERSION_CODE)
                    }
                } else {
                    controller.ensureBuiltIn(CAPTCHA_EXTENSION_URI, CAPTCHA_EXTENSION_ID)
                }
                extResult.accept(
                    { extension ->
                        mainHandler.post {
                            if (retry != attempt) return@post
                            if (extension == null) {
                                statusState = "error"
                                statusText = "验证码扩展为空，请切回「直连」"
                                return@post
                            }
                            runCatching {
                                val created = buildSession(ext = extension)
                                session = created
                                statusText = "正在打开酷安验证页…"
                                val target = "$CAPTCHA_ORIGIN_URL?c001apk_wear_captcha=${Uri.encode(challengeId)}&c001apk_wear_mode=$mode"
                                created.load(
                                    GeckoSession.Loader()
                                        .uri(target)
                                        .flags(GeckoSession.LOAD_FLAGS_BYPASS_CACHE),
                                )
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
                                statusText = "扩展加载失败：${error?.message ?: "请切回「直连」"}"
                            }
                        }
                    },
                )
            }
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
                        // SurfaceView avoids TextureView compositor stalls on Galaxy Watch 7 Exynos W1000.
                        setViewBackend(GeckoView.BACKEND_SURFACE_VIEW)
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
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xE8141816))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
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
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (statusState == "error") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CaptchaPillButton(label = "重试", icon = Icons.Rounded.Refresh) { retry++ }
                            CaptchaPillButton(
                                label = if (engine == "direct") "改用酷安源" else "改用直连",
                                icon = Icons.Rounded.Public,
                            ) {
                                val next = if (engine == "direct") "origin" else "direct"
                                engine = next
                                retry++
                                scope.launch { container.updateSettings { it.copy(captchaEngine = next) } }
                            }
                        }
                    }
                }
            }
        }

        // Top floating controls: engine switch (直连/酷安), mode switch (嵌入/弹窗), close.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptchaPillButton(
                label = if (engine == "direct") "直连" else "酷安",
                icon = Icons.Rounded.Public,
                onClick = {
                    val next = if (engine == "direct") "origin" else "direct"
                    engine = next
                    retry++
                    scope.launch { container.updateSettings { it.copy(captchaEngine = next) } }
                },
            )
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

        // Bottom floating refresh button.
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
            .size(32.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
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
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

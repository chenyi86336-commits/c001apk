package com.zailinn.c001apk.wear

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import coil3.SingletonImageLoader
import com.zailinn.c001apk.core.net.ApiFailure
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup

private val wearLoginJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Composable
fun WearAccountsScreen(
    container: WearContainer,
    onOpenLogin: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by container.accounts.collectAsState()
    val active by container.activeAccount.collectAsState()

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel("账号管理") }
        items(items = accounts, key = { "acc_${it.uid}" }) { acc ->
            val selected = acc.uid == active?.uid
            WearCard(
                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainer,
                onClick = { scope.launch { container.switchAccount(acc.uid); container.toast("已切换到 ${acc.displayName}") } },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WearAvatar(acc.avatar, size = 28.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("UID ${acc.uid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除账号",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp).clickable {
                            scope.launch { container.removeAccount(acc.uid) }
                        },
                    )
                }
            }
        }
        active?.let { acc ->
            item {
                WearPillChip("复制当前 Cookie（勿分享）", selected = false) {
                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("coolapk_cookie", acc.credentials().toCookie()))
                    container.toast("已复制 Cookie，等同账号密码请勿分享")
                }
            }
        }
        item {
            FilledTonalButton(onClick = onOpenLogin, modifier = Modifier.fillMaxWidth().height(38.dp)) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("添加 / 登录账号", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (active != null) {
            item {
                Button(
                    onClick = { scope.launch { container.logout(); container.toast("已退出登录") } },
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    label = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("退出当前账号")
                        }
                    },
                )
            }
        }
    }
}

/** Pure Core-API password login + Cookie import login (zero system WebView usage). */
@Composable
fun WearLoginScreen(container: WearContainer, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) } // 0=Cookie, 1=Password
    var cookieText by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var captchaCode by remember { mutableStateOf("") }
    var requestHash by remember { mutableStateOf<String?>(null) }
    var captchaBytes by remember { mutableStateOf<ByteArray?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun loadCaptcha() {
        runCatching {
            val res = container.repository.loginPage("/auth/showCaptchaImage?${System.currentTimeMillis()}", image = true)
            captchaBytes = res.bytes
        }.onFailure {
            status = "验证码加载失败"
        }
    }

    LaunchedEffect(mode) {
        if (mode == 1 && requestHash == null) {
            runCatching {
                val p1 = container.repository.loginPage("/auth/login?type=mobile")
                p1.cookies.firstOrNull { it.startsWith("SESSID=") }?.let {
                    container.session.loginSession = it.substringBefore(';')
                }
                val p2 = container.repository.loginPage("/auth/loginByCoolApk")
                p2.cookies.firstOrNull { it.startsWith("SESSID=") }?.let {
                    container.session.loginSession = it.substringBefore(';')
                }
                requestHash = Jsoup.parse(p2.text).body().attr("data-request-hash").takeIf { it.isNotBlank() }
                if (requestHash == null) status = "缺少登录参数，可改用 Cookie 登录"
            }.onFailure {
                status = "登录页获取失败：${ApiFailure.from(it).message}"
            }
        }
    }

    WearListScaffold(topPadding = 30.dp) {
        item { WearSectionLabel("登录酷安") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WearPillChip("Cookie 登录", selected = mode == 0) { mode = 0; status = "" }
                WearPillChip("密码登录", selected = mode == 1) { mode = 1; status = "" }
            }
        }
        if (mode == 0) {
            item {
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "粘贴含 uid、username、token 的 Cookie（可在手机版设置里导出）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        WearInputField(cookieText, { cookieText = it }, "uid=...; username=...; token=...", maxLines = 3)
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        status = "正在校验…"
                        scope.launch {
                            val err = container.loginWithCookie(cookieText)
                            busy = false
                            if (err == null) {
                                container.toast("登录成功")
                                onDone()
                            } else {
                                status = err
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    label = { Text(if (busy) "验证中…" else "验证并登录", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        } else {
            item {
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearInputField(username, { username = it }, "手机号 / 邮箱 / 用户名")
                        WearInputField(password, { password = it }, "密码", secret = true)
                        if (captchaBytes != null) {
                            val bmp = remember(captchaBytes) {
                                captchaBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                            }
                            if (bmp != null) {
                                Image(
                                    bmp,
                                    "验证码",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(44.dp).clickable { scope.launch { loadCaptcha() } },
                                )
                            }
                            WearInputField(captchaCode, { captchaCode = it }, "图形验证码")
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val hash = requestHash
                        if (busy) return@Button
                        if (hash.isNullOrBlank()) { status = "登录参数未就绪"; return@Button }
                        if (username.isBlank() || password.isBlank()) { status = "请输入账号和密码"; return@Button }
                        busy = true
                        status = "正在登录…"
                        scope.launch {
                            try {
                                val res = container.repository.login(hash, username.trim(), password, captchaCode.trim())
                                val body = wearLoginJson
                                    .parseToJsonElement(res.text) as? JsonObject ?: throw ApiFailure.invalidResponse
                                val code = (body["status"] as? JsonPrimitive)?.content?.toIntOrNull()
                                val msg = (body["message"] as? JsonPrimitive)?.content.orEmpty()
                                if (code == 1) {
                                    fun cookie(name: String) = res.cookies.lastOrNull { it.contains("$name=") }
                                        ?.substringBefore(';')?.substringAfter("$name=")?.trim()
                                    val uid = cookie("uid")
                                    val uname = cookie("username")
                                    val tok = cookie("token")
                                    if (!uid.isNullOrBlank() && !uname.isNullOrBlank() && !tok.isNullOrBlank()) {
                                        container.saveLogin(uid, uname, tok)
                                        container.toast("登录成功")
                                        onDone()
                                    } else {
                                        status = "响应缺少登录 Cookie"
                                    }
                                } else {
                                    status = msg.ifBlank { "登录失败" }
                                    val marker = (body["messageStatus"] as? JsonPrimitive)?.content
                                    if (msg.contains("图形验证码") || (captchaBytes != null && msg.contains("密码错误"))) {
                                        loadCaptcha()
                                    } else if (marker == "err_request_captcha_v2" || msg.contains("人机")) {
                                        status = "该账号登录触发人机验证，建议使用 Cookie 导入登录"
                                    }
                                }
                            } catch (e: Exception) {
                                status = ApiFailure.from(e).message
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    label = { Text(if (busy) "登录中…" else "登录", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
        if (status.isNotBlank()) {
            item {
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun WearInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    secret: Boolean = false,
    maxLines: Int = 1,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = maxLines == 1,
        maxLines = maxLines,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            inner()
        },
    )
}

@Composable
fun WearDeviceIdentityScreen(container: WearContainer) {
    val scope = rememberCoroutineScope()
    val protocol by container.protocol.collectAsState()
    val useDevice by container.useDeviceProfile.collectAsState()
    val rejected by container.deviceRejected.collectAsState()
    var szlmInput by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }

    WearListScaffold(topPadding = 30.dp) {
        item { WearSectionLabel("设备标识与协议") }
        if (rejected) {
            item {
                WearErrorCard("服务端拒绝了当前数盟 ID（-419），请清除或重新导入") {
                    scope.launch { container.clearSzlmId() }
                }
            }
        }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("协议版本：${protocol.versionName} (${protocol.versionCode})", style = MaterialTheme.typography.labelSmall)
                    Text("模拟机型：${protocol.brand} ${protocol.model}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "数盟 ID：${if (protocol.szlmId.isNotEmpty()) "已导入（已隐藏）" else "未设置"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (protocol.szlmId.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("导入数盟 ID 可降低评论人机验证频率", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WearInputField(szlmInput, { szlmInput = it }, "粘贴 ShuzlmID 或完整诊断文本", secret = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearPillChip("保存", selected = true) {
                            scope.launch {
                                val err = container.importSzlmId(szlmInput)
                                if (err == null) {
                                    szlmInput = ""
                                    notice = "数盟 ID 已保存并生效"
                                } else notice = err
                            }
                        }
                        if (protocol.szlmId.isNotEmpty()) {
                            WearPillChip("清除", selected = false) {
                                scope.launch { container.clearSzlmId(); notice = "已清除数盟 ID" }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                WearPillChip("本机参数", selected = useDevice) { scope.launch { container.useLocalDeviceProfile() } }
                WearPillChip("随机手机", selected = !useDevice) { scope.launch { container.regenerateProtocolDevice() } }
            }
        }
        if (notice.isNotBlank()) {
            item { Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
fun WearSettingsScreen(
    container: WearContainer,
    onOpenDeviceIdentity: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val sessidPresent by container.sessidPresent.collectAsState()

    WearListScaffold(topPadding = 30.dp) {
        item { WearSectionLabel("外观与适配") }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text("主题色", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        wearAccents.forEachIndexed { idx, p ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (settings.accentIndex == idx) p.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { scope.launch { container.updateSettings { it.copy(accentIndex = idx) } } }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(p.primary))
                                Text(p.name, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("字体大小", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("紧凑" to 0.90f, "标准" to 1.00f, "大字" to 1.12f).forEach { (label, scale) ->
                            WearPillChip(label, selected = kotlin.math.abs(settings.fontScale - scale) < 0.02f) {
                                scope.launch { container.updateSettings { it.copy(fontScale = scale) } }
                            }
                        }
                    }
                }
            }
        }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("圆屏边距", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearPillChip("紧凑", selected = settings.roundPaddingLevel == 0) {
                            scope.launch { container.updateSettings { it.copy(roundPaddingLevel = 0) } }
                        }
                        WearPillChip("舒适", selected = settings.roundPaddingLevel == 1) {
                            scope.launch { container.updateSettings { it.copy(roundPaddingLevel = 1) } }
                        }
                    }
                }
            }
        }
        item {
            SwitchButton(
                checked = settings.loadImages,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(loadImages = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("列表显示图片", style = MaterialTheme.typography.bodySmall) },
            )
        }

        item { WearSectionLabel("评论与人机验证") }
        item {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            if (sessidPresent) "已保存验证会话（SESSID）" else "当前无持久验证会话",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text("默认验证方式：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearPillChip("嵌入（推荐）", selected = settings.captchaMode == "embed") {
                            scope.launch { container.updateSettings { it.copy(captchaMode = "embed") } }
                        }
                        WearPillChip("弹窗", selected = settings.captchaMode == "popup") {
                            scope.launch { container.updateSettings { it.copy(captchaMode = "popup") } }
                        }
                    }
                    FilledTonalButton(
                        onClick = { scope.launch { container.resetCaptchaSession() } },
                        modifier = Modifier.fillMaxWidth().height(34.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重置验证会话", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        item { WearNavRow("设备标识与数盟 ID", Icons.Rounded.Fingerprint, onClick = onOpenDeviceIdentity) }
        item {
            WearNavRow("清理图片缓存", Icons.Rounded.Storage) {
                runCatching {
                    val loader = SingletonImageLoader.get(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                container.toast("已清理缓存")
            }
        }
        item {
            WearCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Column {
                        Text("c001apk 手表版 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("基于 Core 2.2.1 · Wear M3 Expressive · ARMv7 GeckoView", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            WearNavRow("独立手表安全模式", Icons.Rounded.Security, subtitle = "零系统 WebView 依赖 · 纯 HTTPS", onClick = {})
        }
    }
}

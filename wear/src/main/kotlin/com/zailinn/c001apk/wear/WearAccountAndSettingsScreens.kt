package com.zailinn.c001apk.wear

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import coil3.SingletonImageLoader
import com.zailinn.c001apk.core.net.ApiFailure
import com.zailinn.c001apk.core.protocol.Constants
import com.zailinn.c001apk.core.protocol.ProtocolParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val wearLoginJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun formatCacheSize(context: Context): String {
    val bytes = runCatching { context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    return when {
        bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "%.2f MB".format(bytes / (1L shl 20).toDouble())
        else -> "%.1f KB".format(bytes / 1024.0)
    }
}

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
        item(key = "acc-head") { WearSectionLabel("账号管理 (${accounts.size})") }
        itemsIndexed(items = accounts, key = { idx, it -> "acc_${idx}_${it.uid}" }) { _, acc ->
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
            item(key = "acc-cookie") {
                WearPillChip("导出当前 Cookie（勿分享）", selected = false, icon = Icons.Rounded.ContentCopy) {
                    copyToClipboard(context, "coolapk_cookie", acc.credentials().toCookie())
                    container.toast("已复制 Cookie，等同账号密码请勿分享")
                }
            }
        }
        item(key = "acc-add") {
            FilledTonalButton(onClick = onOpenLogin, modifier = Modifier.fillMaxWidth().height(38.dp)) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("添加 / 登录账号", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (active != null) {
            item(key = "acc-logout") {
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

/** Pure Core-API password login + Cookie import login matching upstream LoginScreen.kt. */
@Composable
fun WearLoginScreen(container: WearContainer, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(0) } // 0=Cookie, 1=Password
    var cookieText by remember { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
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
            status = "图形验证码加载失败"
        }
    }

    LaunchedEffect(mode) {
        if (mode == 1 && requestHash == null) {
            status = "正在获取登录参数…"
            container.session.loginSession = ""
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
                status = if (requestHash == null) "登录页面缺少验证参数，可改用 Cookie 登录" else ""
            }.onFailure {
                status = "登录页获取失败：${ApiFailure.from(it).message}"
            }
        }
    }

    WearListScaffold(topPadding = 34.dp) {
        item(key = "lg-title") { WearSectionLabel("登录酷安") }
        item(key = "lg-modes") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WearPillChip("Cookie 登录", selected = mode == 0) { mode = 0; status = "" }
                WearPillChip("密码登录", selected = mode == 1) { mode = 1; status = "" }
            }
        }
        if (mode == 0) {
            item(key = "lg-cookie-card") {
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "粘贴含 uid、username 和 token 的 Cookie（可在手机版设置 → 导出 Cookie 复制）。Cookie 等同密码，勿使用他人提供的值。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        WearInputField(
                            value = cookieText,
                            onValueChange = { cookieText = it },
                            placeholder = "uid=...; username=...; token=...",
                            secret = !showSecret,
                            maxLines = 4,
                            trailingIcon = {
                                Icon(
                                    if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示或隐藏",
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(16.dp).clickable { showSecret = !showSecret },
                                )
                            },
                        )
                    }
                }
            }
            item(key = "lg-cookie-btn") {
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        status = "正在校验 Cookie…"
                        scope.launch {
                            val err = container.loginWithCookie(cookieText)
                            busy = false
                            if (err == null) {
                                container.toast("已使用 Cookie 登录")
                                onDone()
                            } else {
                                status = err
                            }
                        }
                    },
                    enabled = !busy && cookieText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    label = { Text(if (busy) "验证中…" else "验证并登录", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        } else {
            item(key = "lg-pw-card") {
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearInputField(username, { username = it }, "账号（手机号/邮箱/用户名）")
                        WearInputField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = "密码",
                            secret = !showSecret,
                            trailingIcon = {
                                Icon(
                                    if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示密码",
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(16.dp).clickable { showSecret = !showSecret },
                                )
                            },
                        )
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
                            WearInputField(
                                captchaCode,
                                { captchaCode = it.filter(Char::isLetterOrDigit).take(4) },
                                "4位图形验证码（点图刷新）",
                            )
                        }
                    }
                }
            }
            item(key = "lg-pw-btn") {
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
                                val body = wearLoginJson.parseToJsonElement(res.text) as? JsonObject ?: throw ApiFailure.invalidResponse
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
                                    val marker = (body["messageStatus"] as? JsonPrimitive)?.content
                                    when {
                                        msg in setOf("图形验证码不能为空", "图形验证码错误") ||
                                            (captchaBytes != null && msg == "密码错误") -> {
                                            status = msg
                                            loadCaptcha()
                                        }
                                        marker == "err_request_captcha_v2" || msg.contains("人机") -> {
                                            status = "账号登录触发网页人机验证，请切到「Cookie 登录」粘贴手机端导出的 Cookie"
                                        }
                                        else -> status = msg.ifBlank { "登录失败" }
                                    }
                                }
                            } catch (e: Exception) {
                                status = ApiFailure.from(e).message
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy && requestHash != null,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    label = { Text(if (busy) "登录中…" else "登录", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
        if (status.isNotBlank()) {
            item(key = "lg-status") {
                WearCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, borderColor = null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = maxLines == 1,
            maxLines = maxLines,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false) else KeyboardOptions.Default,
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                inner()
            },
        )
        trailingIcon?.invoke()
    }
}

@Composable
fun WearDeviceIdentityScreen(container: WearContainer) {
    val scope = rememberCoroutineScope()
    val protocol by container.protocol.collectAsState()
    val useDevice by container.useDeviceProfile.collectAsState()
    val rejected by container.deviceRejected.collectAsState()
    var szlmInput by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel("设备标识与数盟 ID") }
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
                    Text("当前机型：${protocol.brand} ${protocol.model}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** Matches upstream ParamsScreen: view/edit protocol versions, device profile, UA, and X-App-Device. */
@Composable
fun WearProtocolParamsScreen(container: WearContainer) {
    val scope = rememberCoroutineScope()
    val protocol by container.protocol.collectAsState()
    val useDevice by container.useDeviceProfile.collectAsState()
    val hasSzlm = protocol.szlmId.isNotEmpty()
    var editing by remember { mutableStateOf<Triple<String, String, (String) -> ProtocolParams>?>(null) }
    var draft by remember { mutableStateOf("") }
    var showDeviceEncoded by remember { mutableStateOf(false) }

    val fields = listOf(
        Triple("制造商", protocol.manufacturer) { v: String -> protocol.copy(manufacturer = v).withDevice() },
        Triple("品牌", protocol.brand) { v: String -> protocol.copy(brand = v).withDevice() },
        Triple("型号", protocol.model) { v: String -> protocol.copy(model = v).withDevice() },
        Triple("构建号", protocol.buildNumber) { v: String -> protocol.copy(buildNumber = v).withDevice() },
        Triple("SDK 版本", protocol.sdkInt) { v: String -> protocol.copy(sdkInt = v).withDevice() },
        Triple("Android 版本", protocol.androidVersion) { v: String -> protocol.copy(androidVersion = v).withDevice() },
        Triple("客户端版本", protocol.versionName) { v: String -> protocol.copy(versionName = v) },
        Triple("API 版本", protocol.apiVersion) { v: String -> protocol.copy(apiVersion = v) },
        Triple("版本号", protocol.versionCode) { v: String -> protocol.copy(versionCode = v) },
    )

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel("协议参数") }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                WearPillChip("使用本机", selected = useDevice) { scope.launch { container.useLocalDeviceProfile() } }
                WearPillChip("随机生成", selected = !useDevice) { scope.launch { container.regenerateProtocolDevice() } }
            }
        }
        editing?.let { (label, _, updater) ->
            item(key = "pp-edit") {
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("编辑：$label", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        WearInputField(draft, { draft = it }, label)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WearPillChip("保存", selected = true) {
                                val clean = draft.trim()
                                if (clean.isNotEmpty()) {
                                    scope.launch {
                                        val isDev = label in setOf("制造商", "品牌", "型号", "构建号", "SDK 版本", "Android 版本")
                                        container.updateProtocol({ updater(clean) }, markGenerated = isDev)
                                        if (isDev && hasSzlm) container.toast("修改机型可能影响已导入数盟 ID")
                                    }
                                }
                                editing = null
                            }
                            WearPillChip("取消", selected = false) { editing = null }
                        }
                    }
                }
            }
        }
        itemsIndexed(items = fields, key = { idx, f -> "pf_${idx}_${f.first}" }) { _, f ->
            WearCard(onClick = { editing = f; draft = f.second }) {
                Column {
                    Text(f.first, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(f.second.ifBlank { "未设置" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            WearCard {
                Column {
                    Text("User-Agent", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(protocol.userAgent, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            WearCard(onClick = { showDeviceEncoded = !showDeviceEncoded }) {
                Column {
                    Text("X-App-Device", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (showDeviceEncoded) protocol.xAppDevice else "已隐藏，点击查看",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Matches upstream CaptchaLogScreen: view, copy, and clear recent captcha triggers. */
@Composable
fun WearCaptchaLogScreen(container: WearContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val logs by container.captchaLogs.collectAsState()
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel("人机验证记录 (${logs.size})") }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                WearPillChip("复制记录", selected = false, icon = Icons.Rounded.ContentCopy) {
                    val report = logs.asReversed().joinToString("\n") {
                        "${fmt.format(Date(it.time))} [${it.outcome}] ${it.path} (${it.rpm}/min)"
                    }.ifBlank { "无记录" }
                    copyToClipboard(context, "c001apk_captcha_log", report)
                    container.toast("已复制验证记录")
                }
                if (logs.isNotEmpty()) {
                    WearPillChip("清空", selected = false, icon = Icons.Rounded.DeleteOutline) {
                        scope.launch { container.clearCaptchaLogs() }
                    }
                }
            }
        }
        if (logs.isEmpty()) {
            item { WearEmptyCard("还没有触发过人机验证") }
        } else {
            itemsIndexed(items = logs.asReversed(), key = { idx, it -> "cl_${idx}_${it.time}" }) { _, entry ->
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${entry.outcome} · ${entry.rpm}/min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(entry.path, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(fmt.format(Date(entry.time)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

/** Full upstream-parity Settings screen tailored for round Wear OS displays. */
@Composable
fun WearSettingsScreen(
    container: WearContainer,
    onOpenAccounts: () -> Unit = {},
    onOpenLocalList: (String) -> Unit = {},
    onOpenDeviceIdentity: () -> Unit,
    onOpenProtocolParams: () -> Unit = {},
    onOpenCaptchaLog: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val accounts by container.accounts.collectAsState()
    val active by container.activeAccount.collectAsState()
    val sessidPresent by container.sessidPresent.collectAsState()
    val blockedUids by container.blockedUids.collectAsState()
    val blockedTopics by container.blockedTopics.collectAsState()
    val captchaLogs by container.captchaLogs.collectAsState()
    var cacheText by remember { mutableStateOf(formatCacheSize(context)) }
    var editingTabs by remember { mutableStateOf(false) }

    val shownTabs = remember(settings.homeTabs) { WearHomeTab.visible(settings.homeTabs) }

    WearListScaffold(topPadding = 34.dp) {
        item(key = "s-acc-head") { WearSectionLabel("账号") }
        item(key = "s-acc") {
            WearNavRow("账号管理", Icons.Rounded.ManageAccounts, subtitle = "已保存 ${accounts.size} 个账号", onClick = onOpenAccounts)
        }
        active?.let { acc ->
            item(key = "s-exp-ck") {
                WearNavRow("导出 Cookie", Icons.Rounded.ContentCopy, subtitle = "用于在其他设备登录，勿分享") {
                    copyToClipboard(context, "coolapk_cookie", acc.credentials().toCookie())
                    container.toast("已复制当前账号 Cookie")
                }
            }
        }

        item(key = "s-app-head") { WearSectionLabel("外观与字号") }
        item(key = "s-accent") {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text("主题色（纯黑 AMOLED）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
        item(key = "s-font") {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("字体大小 · ${"%.2f".format(settings.fontScale)}x", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        WearCircleAction(Icons.Rounded.Remove, "缩小", size = 30.dp) {
                            scope.launch { container.updateSettings { it.copy(fontScale = (it.fontScale - 0.05f).coerceIn(0.8f, 1.5f)) } }
                        }
                        WearPillChip("重置 1.0x", selected = kotlin.math.abs(settings.fontScale - 1f) < 0.02f) {
                            scope.launch { container.updateSettings { it.copy(fontScale = 1.0f) } }
                        }
                        WearCircleAction(Icons.Rounded.Add, "放大", size = 30.dp) {
                            scope.launch { container.updateSettings { it.copy(fontScale = (it.fontScale + 0.05f).coerceIn(0.8f, 1.5f)) } }
                        }
                    }
                }
            }
        }
        item(key = "s-weight") {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("字体粗细", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("标准" to 0, "中等" to 1, "加粗" to 2).forEach { (label, level) ->
                            WearPillChip(label, selected = settings.fontWeightLevel == level) {
                                scope.launch { container.updateSettings { it.copy(fontWeightLevel = level) } }
                            }
                        }
                    }
                }
            }
        }
        item(key = "s-pad") {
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
        item(key = "s-emoji") {
            SwitchButton(
                checked = settings.showEmoji,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(showEmoji = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("显示酷安表情", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-img") {
            SwitchButton(
                checked = settings.loadImages,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(loadImages = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("列表显示图片", style = MaterialTheme.typography.bodySmall) },
            )
        }

        item(key = "s-int-head") { WearSectionLabel("交互与首页") }
        item(key = "s-haptic") {
            SwitchButton(
                checked = settings.hapticFeedback,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(hapticFeedback = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("震动反馈", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-ret-ref") {
            SwitchButton(
                checked = settings.refreshOnReturn,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(refreshOnReturn = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("返回首页自动刷新", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-start-tab") {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("默认打开标签", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shownTabs.forEach { tab ->
                            WearPillChip(tab.label, selected = settings.startTab == tab.name) {
                                scope.launch { container.updateSettings { it.copy(startTab = tab.name) } }
                            }
                        }
                    }
                }
            }
        }
        item(key = "s-edit-tabs") {
            WearNavRow("首页标签管理", Icons.Rounded.Tune, subtitle = shownTabs.joinToString("、") { it.label }) {
                editingTabs = !editingTabs
            }
        }
        if (editingTabs) {
            item(key = "s-tabs-editor") {
                val allOrder = (shownTabs + WearHomeTab.entries.filter { it !in shownTabs })
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        allOrder.forEachIndexed { idx, tab ->
                            val enabled = tab in shownTabs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                WearPillChip(tab.label, selected = enabled, modifier = Modifier.weight(1f)) {
                                    val next = if (enabled) {
                                        if (shownTabs.size > 1) shownTabs - tab else shownTabs
                                    } else shownTabs + tab
                                    scope.launch { container.updateSettings { it.copy(homeTabs = next.map { t -> t.name }) } }
                                }
                                if (enabled && idx > 0) {
                                    Icon(Icons.Rounded.ArrowUpward, "上移", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp).clickable {
                                        val m = shownTabs.toMutableList()
                                        val cur = m.indexOf(tab)
                                        if (cur > 0) {
                                            m.removeAt(cur)
                                            m.add(cur - 1, tab)
                                            scope.launch { container.updateSettings { it.copy(homeTabs = m.map { t -> t.name }) } }
                                        }
                                    })
                                }
                                if (enabled && idx < shownTabs.lastIndex) {
                                    Icon(Icons.Rounded.ArrowDownward, "下移", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp).clickable {
                                        val m = shownTabs.toMutableList()
                                        val cur = m.indexOf(tab)
                                        if (cur in 0 until m.lastIndex) {
                                            m.removeAt(cur)
                                            m.add(cur + 1, tab)
                                            scope.launch { container.updateSettings { it.copy(homeTabs = m.map { t -> t.name }) } }
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
        if (active != null) {
            item(key = "s-secret-follow") {
                SwitchButton(
                    checked = settings.secretFollow,
                    onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(secretFollow = on) } } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("悄悄关注", style = MaterialTheme.typography.bodySmall) },
                )
            }
        }
        item(key = "s-local-follow") {
            WearNavRow(if (active != null) "管理悄悄关注" else "管理本地关注", Icons.Rounded.ManageAccounts) {
                onOpenLocalList("follow")
            }
        }

        item(key = "s-flt-head") { WearSectionLabel("内容过滤") }
        item(key = "s-flt-fold") {
            SwitchButton(
                checked = settings.filterFold,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(filterFold = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("折叠过滤内容", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-flt-strict") {
            SwitchButton(
                checked = settings.filterStrict,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(filterStrict = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("严格过滤模式", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-block") {
            WearNavRow("屏蔽名单", Icons.Rounded.Block, subtitle = "用户 ${blockedUids.size} · 话题 ${blockedTopics.size}") {
                onOpenLocalList("block")
            }
        }

        item(key = "s-prv-head") { WearSectionLabel("隐私与存储") }
        item(key = "s-rec-hist") {
            SwitchButton(
                checked = settings.recordHistory,
                onCheckedChange = { on -> scope.launch { container.updateSettings { it.copy(recordHistory = on) } } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("记录浏览历史", style = MaterialTheme.typography.bodySmall) },
            )
        }
        item(key = "s-hist") {
            WearNavRow("浏览历史", Icons.Rounded.History) { onOpenLocalList("history") }
        }
        item(key = "s-cache") {
            WearNavRow("清理缓存", Icons.Rounded.Storage, subtitle = cacheText) {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        runCatching {
                            val loader = SingletonImageLoader.get(context)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                    }
                    cacheText = formatCacheSize(context)
                    container.toast("已清理缓存")
                }
            }
        }

        item(key = "s-cap-head") { WearSectionLabel("协议与人机验证") }
        item(key = "s-cap-card") {
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            if (sessidPresent) "已保存验证会话（SESSID）" else "当前无持久验证会话",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text("验证通道：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearPillChip("直连（推荐）", selected = settings.captchaEngine == "direct", icon = Icons.Rounded.Public) {
                            scope.launch { container.updateSettings { it.copy(captchaEngine = "direct") } }
                        }
                        WearPillChip("酷安源", selected = settings.captchaEngine == "origin") {
                            scope.launch { container.updateSettings { it.copy(captchaEngine = "origin") } }
                        }
                    }
                    Text("验证样式：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearPillChip("嵌入", selected = settings.captchaMode == "embed") {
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
        item(key = "s-did") { WearNavRow("导入官方设备标识", Icons.Rounded.Fingerprint, subtitle = "数盟 ID (SZLM ID)", onClick = onOpenDeviceIdentity) }
        item(key = "s-pp") { WearNavRow("协议参数", Icons.Rounded.Tune, subtitle = "机型、版本、UA 与设备编码", onClick = onOpenProtocolParams) }
        item(key = "s-cl") { WearNavRow("人机验证记录", Icons.Rounded.Security, subtitle = "${captchaLogs.size} 条记录", onClick = onOpenCaptchaLog) }

        item(key = "s-about-head") { WearSectionLabel("关于") }
        item(key = "s-about") {
            WearCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("c001apk 手表版 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("独立 Wear OS · ARMv7 GeckoView · 零系统 WebView", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("协议 ${Constants.VERSION_NAME} · GNU AGPL v3", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text("上游：ZaiLinn/c001apk · c001apk-flutter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

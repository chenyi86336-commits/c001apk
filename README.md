<div align="center">

<img src="docs/media/banner.png" alt="c001apk — 让酷安，轻一点。" width="100%">

# c001apk · Wear OS 手表版

**基于上游 [ZaiLinn/c001apk](https://github.com/ZaiLinn/c001apk) 的独立 Wear OS / Galaxy Watch 7（32 位 `armeabi-v7a`）酷安客户端**

[![Wear OS CI](https://github.com/chenyi86336-commits/c001apk/actions/workflows/wear-os.yml/badge.svg?branch=main)](https://github.com/chenyi86336-commits/c001apk/actions/workflows/wear-os.yml)
[![Android CI](https://github.com/chenyi86336-commits/c001apk/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/chenyi86336-commits/c001apk/actions/workflows/android.yml)
![Wear OS](https://img.shields.io/badge/Wear_OS-3.0%2B_(ARMv7)-4BE396?style=flat-square&logo=wearos&logoColor=white)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-607D8B?style=flat-square)](LICENSE)

[下载手表版 APK（Actions）](https://github.com/chenyi86336-commits/c001apk/actions/workflows/wear-os.yml) · [上游 Releases](https://github.com/ZaiLinn/c001apk/releases/latest) · [更新日志](CHANGELOG.md) · [反馈问题](https://github.com/chenyi86336-commits/c001apk/issues)

</div>

## 简介

本仓库基于上游 [c001apk](https://github.com/ZaiLinn/c001apk)（Kotlin + Jetpack Compose + Material 3 Expressive，溯源 [c001apk-flutter](https://github.com/bggRGjQaUbCoE/c001apk-flutter)）同步维护，并新增原生 **`:wear` 独立手表版模块**，专为 **Samsung Galaxy Watch 7 / Wear OS 圆屏设备（32 位 `armeabi-v7a`，无系统 WebView）** 打造：

- **独立运行 & 内置 GeckoView 引擎**：零 `android.webkit.*` 系统 WebView 依赖，支持在手表上独立完成易盾人机验证（默认**直连模式**绕过酷安网页 WAF 卡死，也可一键切换**酷安源 / 嵌入 / 弹窗**）。
- **Wear OS Material 3 Expressive 界面**：纯黑 AMOLED 圆屏适配、旋钮/表圈滚动、返回时保留列表数据与精准滚动位置（不再重刷丢帖）。
- **完整对齐上游功能**：首页动态 / 热门 / 话题 / 数码 / 酷图（含精选/热门/最新）/ 已安装应用更新、完整搜索（综合/数码/动态/话题/用户/应用/游戏 + 排序与类型筛选）、帖子详情 / 全部评论解锁 / 楼中楼、发帖与回复、私信 / 通知 / 云端收藏夹 / 本地收藏与历史 / 关注与黑名单、完整设置与协议参数 / 数盟 ID / 人机验证记录。
- **固定签名覆盖安装**：`:wear` 默认使用仓库内专用的社区 CI 签名密钥 `wear/wear-release.jks`（SHA-256 见构建日志，与上游手机版签名独立），从 `v1.1.0` 起后续版本均可直接覆盖安装无需卸载；私有构建也可通过 GitHub Secrets（`WEAR_KEYSTORE_BASE64`、`WEAR_KEYSTORE_PASSWORD`、`WEAR_KEY_ALIAS`、`WEAR_KEY_PASSWORD`）覆盖。
  > 提示：若此前安装过早期 `v1.0.x`（临时 debug 签名），首次升级到 `v1.1.0` 需卸载一次，之后即可永久覆盖升级。

---

## 原版（Android 手机端）功能

**浏览**
- 首页动态、热门、话题、数码、酷图，以及已安装应用的酷安更新
- 动态、文章、评论与楼中楼，用户空间、话题、产品与应用详情，酷安活动页
- 动态、文章与评论支持 Markdown（标题、加粗、斜体、链接、列表、引用）
- 评论区被要求人机验证时先显示热门评论，验证一次即可查看完整评论与楼中楼，通过的验证在重启后保留
- 游客也能打开动态：网页版不公开的动态使用列表中的内容显示
- 动态、应用、用户与话题搜索
- 大图查看、缩放与保存

**账号**
- 账号密码登录与网页登录，支持人机验证；也可以粘贴 Cookie 登录（先验证再保存），并导出账号的 Cookie
- 多账号保存与一键切换，也可以游客模式浏览
- 点赞、回复、发布图文动态，通知直达对应内容
- 私信：发送文字、表情、图片和动态，会话置顶与删除
- 本地关注与悄悄关注，名单只存在本机；关注页按用户、话题、数码、应用分类切换
- 云端收藏：收藏动态到账号的收藏夹，新建、编辑与删除收藏夹；也可以只收藏到本机

**个性化**
- 动态取色或固定配色、深色模式、字体大小与粗细
- 从官方酷安导入数盟 ID，减少人机验证（设置 → 协议与设备）；失效或被拒时会提示并可一键清除
- 首页标签可隐藏和拖动排序（长按首页任意标签即可编辑），可选择打开应用时默认显示的标签
- 浏览历史、本地收藏，可选返回首页时自动刷新

**内容过滤**
- 在 设置 → 内容过滤 中统一管理用户黑名单、屏蔽的话题和过滤分类
- 命中过滤分类的内容默认折叠成一行（点击即可展开），关闭“折叠”后直接隐藏；“最近隐藏”可查看被隐藏的内容和原因
- 内置晒对象、相亲恋爱、性压抑/擦边、两性对立四类，关键词、话题、用户、句式、例外词和语义例句都可以编辑，也可以新建分类
- 可选的 **严格模式**：额外匹配更宽泛的词，拦得更多，也更容易误伤
- 可选的 **语义屏蔽**：按需下载约 34 MB 的中文语义模型，按意思判断换了说法的帖子
  - 全部在本机运行，内容不会上传；不用时可以删除

## 安装

1. 打开 [最新版本](https://github.com/ZaiLinn/c001apk/releases/latest)。
2. 按设备架构下载对应的安装包并安装：

   | 安装包 | 适用设备 |
   | --- | --- |
   | `c001apk-<版本>-android-arm64-v8a.apk` | 绝大多数近年的手机和平板 |
   | `c001apk-<版本>-android-armeabi-v7a.apk` | 较旧的 32 位手机 |
   | `c001apk-<版本>-android-x86_64.apk` | 64 位模拟器、x86 平板 |
   | `c001apk-<版本>-android-x86.apk` | 32 位模拟器 |
   | `c001apk-<版本>-android-universal.apk` | 所有设备；不确定架构时选它 |

支持 Android 7.0 及以上的所有设备。应用会自动检查新版本，可在 设置 → 存储与更新 中关闭。

## 风险提示

> [!IMPORTANT]
> 这是非官方客户端，请在了解以下风险后使用。

- **接口非官方、随时可能失效**：本应用调用酷安未公开的接口，并模拟官方客户端的版本号与请求签名。酷安一旦更改签名算法、接口或风控策略，相关功能会立即失效，需要等待应用更新跟进。签名所模拟的版本号也会随官方版本变化。
- **账号可能被限制**：频繁请求或被酷安识别为非官方客户端，可能触发风控，导致人机验证、功能受限，甚至影响账号。请合理使用，自行承担风险。
- **部分内容受服务端限制**：评论列表、楼中楼等接口常被要求人机验证。应用默认显示不需要验证的热门评论（楼中楼显示自带的预览回复），并在界面中说明；点击“验证后查看全部”完成一次验证后即可加载完整列表，之后翻页与排序复用同一会话。服务端仍可能重新拦截，完成验证不保证解除其他限制。

## 自行构建

```bash
./gradlew :app:assembleDebug
```

需要 JDK 21 和 Android SDK 37。测试、签名与发版流程见 [开发指南](docs/DEVELOPMENT.md)。

## 反馈与贡献

欢迎提交 [Issue](https://github.com/ZaiLinn/c001apk/issues) 或 Pull Request。反馈问题请附上应用版本、
Android 版本和复现步骤，不要附带密码、Cookie、Token 或私信内容。

## 致谢与许可

- 源自 [bggRGjQaUbCoE/c001apk-flutter](https://github.com/bggRGjQaUbCoE/c001apk-flutter)
- 协议调研参考 [daimiaopeng/coolapk-desktop](https://github.com/daimiaopeng/coolapk-desktop)
- 导入官方设备标识（数盟 ID）的方法来自 [TG-Twilight/c001apk](https://github.com/TG-Twilight/c001apk)

本项目采用 [GNU AGPL v3](LICENSE) 许可，第三方来源见 [第三方声明](docs/THIRD_PARTY_NOTICES.md)。
本项目与酷安官方无隶属关系，酷安名称、商标及服务内容归相应权利人所有。

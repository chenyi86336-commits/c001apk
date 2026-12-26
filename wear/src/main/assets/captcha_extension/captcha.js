(() => {
  try {
    const currentUrl = new URL(window.location.href);
    const captchaId = currentUrl.searchParams.get("c001apk_wear_captcha");
    if (!captchaId || window.top !== window) return;

    const requestedMode = currentUrl.searchParams.get("c001apk_wear_mode");
    const mode = requestedMode === "float" || requestedMode === "popup" ? requestedMode : "embed";

    const sendToNative = (payload) => {
      try {
        if (typeof browser !== "undefined" && browser.runtime && typeof browser.runtime.sendNativeMessage === "function") {
          browser.runtime.sendNativeMessage("browser", payload).catch(() => {});
        }
      } catch (_) {}
    };

    const setTitleStatus = (state, msg) => {
      try {
        document.title = "CW_STATE:" + state + ":" + msg;
      } catch (_) {}
    };

    const pageScriptUrl = browser.runtime.getURL("page_captcha.js");

    // Cleanly replace the loaded Coolapk homepage DOM while keeping the trusted HTTPS origin.
    const html = `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=320, minimum-scale=0.4, maximum-scale=2.5, user-scalable=yes">
<title>CW_STATE:loading:正在注入验证组件…</title>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    min-height: 100%;
    background: #000000;
    color: #e6efe9;
    font-family: system-ui, -apple-system, "Noto Sans CJK SC", sans-serif;
    overflow-x: auto;
    overflow-y: auto;
  }
  .stage {
    width: 100%;
    min-height: 100vh;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: 46px 16px 46px;
    gap: 10px;
  }
  #status {
    margin: 0;
    font-size: 13px;
    line-height: 1.35;
    color: #9bb5a6;
    text-align: center;
    max-width: 268px;
  }
  #status[data-state="error"] { color: #ff8a8a; }
  #status[data-state="warn"] { color: #ffd166; }
  #status[data-state="ready"] { display: none; }
  #captcha {
    width: 268px;
    min-height: 160px;
    display: flex;
    align-items: center;
    justify-content: center;
    overflow: visible;
  }
  .yidun_popup, .yidun--light, .yidun--dark, .yidun {
    max-width: 268px !important;
    margin: 0 auto !important;
  }
  #return {
    display: none;
    align-items: center;
    justify-content: center;
    min-height: 44px;
    padding: 10px 22px;
    border-radius: 999px;
    background: #4be396;
    color: #002112;
    font-size: 14px;
    font-weight: 700;
    text-decoration: none;
  }
</style>
</head>
<body>
  <div class="stage">
    <p id="status" data-state="loading">正在加载易盾组件…</p>
    <div id="captcha" aria-label="易盾安全验证"></div>
    <a id="return" href="#">验证成功，返回酷安</a>
  </div>
</body>
</html>`;

    document.open();
    document.write(html);
    document.close();

    // Listen AFTER document.close() so document.open() cannot clear window listeners.
    // Bridges messages from page_captcha.js (real page JS world, avoiding XrayWrapper isolation).
    window.addEventListener("message", (event) => {
      if (event.origin !== currentUrl.origin || !event.data || event.data.source !== "c001apk_wear") return;
      const msg = event.data;
      if (msg.type === "status") {
        setTitleStatus(String(msg.state || "loading"), String(msg.msg || ""));
        sendToNative({ type: "status", state: String(msg.state || "loading"), msg: String(msg.msg || "") });
      } else if (msg.type === "verified") {
        const cid = String(msg.cid || captchaId);
        const validate = String(msg.validate || "");
        setTitleStatus("done", "验证通过，正在返回…");
        sendToNative({ type: "verified", cid, validate });
      }
    });

    setTitleStatus("loading", "正在连接易盾服务…");
    sendToNative({ type: "status", state: "loading", msg: "正在连接易盾服务…" });

    const captchaEl = document.getElementById("captcha");
    if (captchaEl) {
      captchaEl.dataset.captchaId = captchaId;
      captchaEl.dataset.mode = mode;
    }

    // Inject page_captcha.js into the page world so it shares window with load.min.js.
    const bootstrap = document.createElement("script");
    bootstrap.src = pageScriptUrl;
    bootstrap.async = false;
    bootstrap.onerror = () => {
      setTitleStatus("error", "验证脚本注入失败");
      sendToNative({ type: "status", state: "error", msg: "验证脚本注入失败" });
    };
    (document.head || document.documentElement).appendChild(bootstrap);
  } catch (err) {
    try {
      document.title = "CW_STATE:error:扩展异常";
    } catch (_) {}
  }
})();

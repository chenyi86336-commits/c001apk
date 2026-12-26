(() => {
  try {
    const currentUrl = new URL(window.location.href);
    const captchaId = currentUrl.searchParams.get("c001apk_wear_captcha");
    if (!captchaId || window.top !== window) return;

    const requestedMode = currentUrl.searchParams.get("c001apk_wear_mode");
    const mode = requestedMode === "float" || requestedMode === "popup" ? requestedMode : "embed";

    // Stop the underlying homepage immediately so heavy assets/scripts do not race
    // with document replacement or drain watch battery/memory.
    try { window.stop(); } catch (_) {}

    const report = (state, msg) => {
      try {
        document.title = "CW_STATE:" + state + ":" + msg;
      } catch (_) {}
      const statusNode = document.getElementById("status");
      if (statusNode) {
        statusNode.textContent = msg;
        statusNode.dataset.state = state;
      }
    };

    // Viewport width=320 lets GeckoView scale the standard Yidun widget smoothly onto
    // a ~210-230dp round watch screen while keeping touch drag coordinates 1:1 accurate.
    const page = `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=320, initial-scale=1, minimum-scale=0.5, maximum-scale=2.5, user-scalable=yes">
<title>CW_STATE:loading:正在加载验证组件…</title>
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
    padding: 58px 20px 68px;
    gap: 10px;
  }
  #status {
    margin: 0;
    font-size: 13px;
    line-height: 1.35;
    color: #9bb5a6;
    text-align: center;
    max-width: 260px;
  }
  #status[data-state="error"] { color: #ff8a8a; }
  #status[data-state="ready"] { display: none; }
  #captcha {
    width: 268px;
    min-height: 150px;
    display: flex;
    align-items: center;
    justify-content: center;
    overflow: visible;
  }
  /* Keep Yidun popups/tooltips inside the centered safe area of a round watch face. */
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
    background: #3dd68c;
    color: #032616;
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
    document.write(page);
    document.close();

    const returnNode = document.getElementById("return");
    const timeout = window.setTimeout(
      () => report("error", "组件加载超时，请点底部刷新"),
      30000,
    );

    const sdk = document.createElement("script");
    sdk.src = "https://cstaticdun.126.net/load.min.js?t=" + Date.now();
    sdk.async = true;
    sdk.onerror = () => {
      window.clearTimeout(timeout);
      report("error", "脚本加载失败，请检查网络");
    };
    sdk.onload = () => {
      const init = window.initNECaptcha;
      if (typeof init !== "function") {
        window.clearTimeout(timeout);
        report("error", "验证组件不可用，请重试");
        return;
      }
      try {
        init(
          {
            captchaId,
            element: "#captcha",
            protocol: "https",
            mode,
            apiVersion: 2,
            width: "268px",
            lang: "zh-CN",
            onReady: () => {
              window.clearTimeout(timeout);
              report("ready", "请完成验证");
            },
            onVerify: (err, data) => {
              if (!err && data && data.validate) {
                window.clearTimeout(timeout);
                const callbackUrl =
                  "c001apk-wear://captcha?cid=" +
                  encodeURIComponent(captchaId) +
                  "&validate=" +
                  encodeURIComponent(data.validate);
                if (returnNode) {
                  returnNode.href = callbackUrl;
                  returnNode.style.display = "inline-flex";
                }
                report("done", "验证通过，正在返回…");
                // Auto-submit back to the waiting CoolapkClient request immediately.
                window.setTimeout(() => {
                  window.location.href = callbackUrl;
                }, 120);
              } else {
                report("warn", "未通过，请重试");
              }
            },
          },
          () => {
            window.clearTimeout(timeout);
            report("ready", "请完成验证");
          },
          (error) => {
            window.clearTimeout(timeout);
            const detail = (error && (error.message || error.msg)) || "请点击刷新重试";
            report("error", "初始化失败：" + detail);
          },
        );
      } catch (error) {
        window.clearTimeout(timeout);
        report("error", "异常：" + ((error && error.message) || "请重试"));
      }
    };
    document.head.appendChild(sdk);
  } catch (err) {
    try {
      document.title = "CW_STATE:error:启动异常";
    } catch (_) {}
  }
})();

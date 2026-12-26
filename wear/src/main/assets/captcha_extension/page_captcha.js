(() => {
  const statusNode = document.getElementById("status");
  const returnNode = document.getElementById("return");
  const captchaNode = document.getElementById("captcha");
  const captchaId = captchaNode ? captchaNode.dataset.captchaId || "" : "";
  const mode = captchaNode ? captchaNode.dataset.mode || "embed" : "embed";

  const post = (payload) => {
    try {
      window.postMessage(Object.assign({ source: "c001apk_wear" }, payload), "*");
    } catch (_) {}
  };

  const report = (state, msg) => {
    if (statusNode) {
      statusNode.textContent = msg;
      statusNode.dataset.state = state;
    }
    post({ type: "status", state, msg });
  };

  if (!captchaId) {
    report("error", "缺少验证码参数");
    return;
  }

  let finished = false;
  const timeout = window.setTimeout(() => {
    if (!finished) report("error", "加载超时，请点底部刷新重试");
  }, 30000);

  const launchCaptcha = () => {
    const init = window.initNECaptcha;
    if (typeof init !== "function") {
      window.clearTimeout(timeout);
      report("error", "未检测到易盾接口，请刷新重试");
      return;
    }
    try {
      report("loading", "正在初始化易盾验证…");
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
              finished = true;
              window.clearTimeout(timeout);
              const validate = String(data.validate);
              const callbackUrl =
                "c001apk-wear://captcha?cid=" +
                encodeURIComponent(captchaId) +
                "&validate=" +
                encodeURIComponent(validate);
              if (returnNode) {
                returnNode.href = callbackUrl;
                returnNode.style.display = "inline-flex";
              }
              report("done", "验证通过，正在返回…");
              // Primary channel: native messaging via captcha.js content script.
              post({ type: "verified", cid: captchaId, validate });
              // Secondary fallback: custom URL scheme intercepted by NavigationDelegate.
              window.setTimeout(() => {
                window.location.href = callbackUrl;
              }, 220);
            } else {
              report("warn", "验证未通过，请重试");
            }
          },
        },
        () => {
          window.clearTimeout(timeout);
          report("ready", "请完成验证");
        },
        (error) => {
          window.clearTimeout(timeout);
          const detail = (error && (error.message || error.msg)) || "请检查网络并刷新";
          report("error", "初始化失败：" + detail);
        },
      );
    } catch (error) {
      window.clearTimeout(timeout);
      report("error", "初始化异常：" + ((error && error.message) || "请重试"));
    }
  };

  if (typeof window.initNECaptcha === "function") {
    launchCaptcha();
    return;
  }

  const sdk = document.createElement("script");
  sdk.src = "https://cstaticdun.126.net/load.min.js?t=" + Date.now();
  sdk.async = true;
  sdk.onerror = () => {
    window.clearTimeout(timeout);
    report("error", "易盾脚本加载失败，请检查网络");
  };
  sdk.onload = () => {
    launchCaptcha();
  };
  (document.head || document.documentElement).appendChild(sdk);
})();

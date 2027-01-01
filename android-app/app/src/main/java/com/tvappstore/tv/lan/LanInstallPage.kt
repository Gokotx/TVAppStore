package com.tvappstore.tv.lan

import com.tvappstore.tv.ui.i18n.AppStrings
import org.json.JSONObject

/** Self-contained mobile page served over the TV's local HTTP server. */
object LanInstallPage {
    fun render(strings: AppStrings, languageCode: String): String {
        val labels = JSONObject().apply {
            put("pageTitle", strings.scanInstallTitle)
            put("pageSubtitle", strings.scanInstallSubtitle)
            put("connected", strings.scanInstallH5Connected)
            put("waiting", strings.scanInstallWaiting)
            put("receiving", strings.scanInstallReceiving)
            put("downloading", strings.scanInstallDownloading)
            put("verifying", strings.scanInstallVerifying)
            put("installing", strings.scanInstallInstalling)
            put("success", strings.scanInstallSuccess)
            put("failed", strings.scanInstallFailed)
            put("cancelled", strings.scanInstallCancelled)
            put("cancel", strings.scanInstallCancel)
            put("chooseTitle", strings.scanInstallH5ChooseTitle)
            put("chooseHint", strings.scanInstallH5ChooseHint)
            put("chooseButton", strings.scanInstallH5ChooseButton)
            put("urlTitle", strings.scanInstallH5UrlTitle)
            put("urlHint", strings.scanInstallH5UrlHint)
            put("urlPlaceholder", strings.scanInstallH5UrlPlaceholder)
            put("urlButton", strings.scanInstallH5UrlButton)
            put("sending", strings.scanInstallH5Sending)
            put("securityNote", strings.scanInstallH5SecurityNote)
            put("pickFileError", strings.scanInstallH5PickFileError)
            put("invalidUrl", strings.scanInstallH5InvalidUrl)
            put("networkError", strings.scanInstallH5NetworkError)
            put("uploadFailed", strings.scanInstallH5UploadFailed)
        }.toString()
        val lang = if (languageCode.lowercase().startsWith("zh")) "zh-CN" else "en"
        return """
<!DOCTYPE html>
<html lang="$lang">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="color-scheme" content="dark">
<title>TVAppStore</title>
<style>
*{box-sizing:border-box}
[hidden]{display:none!important}
html,body{margin:0;min-height:100%;background:#000;color:#f5f5f7;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;-webkit-font-smoothing:antialiased}
body{background:radial-gradient(900px 480px at 50% 0%,rgba(10,132,255,.24),rgba(10,132,255,.05) 52%,transparent 75%),#050507;padding:calc(18px + env(safe-area-inset-top)) 16px calc(26px + env(safe-area-inset-bottom))}
.wrap{max-width:560px;margin:0 auto}
.top{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:22px}
.brand{display:flex;align-items:center;gap:10px}
.logo{width:38px;height:38px;border-radius:11px;background:linear-gradient(145deg,#0a84ff,#64d2ff);display:flex;align-items:center;justify-content:center;box-shadow:0 8px 24px rgba(10,132,255,.38)}
.logo svg{width:21px;height:21px;display:block}
.brand-name{font-size:16px;font-weight:700;letter-spacing:-.2px}
.brand-sub{font-size:10px;color:#8e8e93;font-weight:600;letter-spacing:1.4px;margin-top:1px}
.conn{display:flex;align-items:center;gap:6px;padding:6px 11px;border-radius:999px;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.12);font-size:11px;font-weight:600;color:#d1d1d6;white-space:nowrap}
.conn .dot{width:7px;height:7px;border-radius:50%;background:#30d158;box-shadow:0 0 10px rgba(48,209,88,.8)}
.conn.offline .dot{background:#ff9f0a;box-shadow:none}
.hero{text-align:center;margin-bottom:18px}
.hero h1{margin:0;font-size:27px;line-height:1.16;font-weight:700;letter-spacing:-.7px}
.hero p{margin:8px auto 0;max-width:390px;color:#a1a1a6;font-size:13px;line-height:1.5}
.card{background:rgba(28,30,38,.62);border:1px solid rgba(255,255,255,.11);border-radius:20px;box-shadow:0 18px 50px rgba(0,0,0,.38);backdrop-filter:blur(22px);-webkit-backdrop-filter:blur(22px)}
.status{padding:16px 16px 15px;margin-bottom:14px}
.status-head{display:flex;align-items:center;justify-content:space-between;gap:10px}
.status-label{font-size:11px;font-weight:700;letter-spacing:1.1px;color:#8e8e93;text-transform:uppercase}
.status-title{font-size:17px;font-weight:650;margin-top:4px;letter-spacing:-.2px}
.status.success .status-title{color:#30d158}
.status.failed .status-title{color:#ff6961}
.status.cancelled .status-title{color:#a1a1a6}
.cancel-btn{appearance:none;border:1px solid rgba(255,255,255,.16);background:rgba(255,255,255,.08);color:#f5f5f7;border-radius:999px;padding:7px 13px;font-size:12px;font-weight:600;cursor:pointer}
.cancel-btn:active{transform:scale(.97)}
.cancel-btn[hidden]{display:none}
.status-detail{font-size:12px;color:#a1a1a6;line-height:1.5;margin-top:7px;word-break:break-word}
.status-app{font-size:12px;color:#d1d1d6;margin-top:6px;word-break:break-word}
.track{height:8px;border-radius:999px;background:rgba(255,255,255,.14);overflow:hidden;margin-top:13px;position:relative}
.track[hidden]{display:none}
.fill{height:100%;width:0%;border-radius:999px;background:linear-gradient(90deg,#0a84ff,#64d2ff);transition:width .22s ease}
.track.indeterminate .fill{position:absolute;width:36%;animation:slide 1.25s linear infinite;transition:none}
@keyframes slide{from{left:-38%}to{left:104%}}
.status-meta{display:flex;justify-content:space-between;gap:10px;font-size:11px;color:#8e8e93;margin-top:7px;font-variant-numeric:tabular-nums}
.grid{display:grid;gap:14px}
.panel{padding:17px 16px 16px}
.panel h2{margin:0;font-size:15px;font-weight:650;letter-spacing:-.1px}
.panel p{margin:6px 0 13px;color:#8e8e93;font-size:12px;line-height:1.5}
.btn{appearance:none;border:1px solid rgba(255,255,255,.14);border-radius:999px;background:rgba(255,255,255,.09);color:#f5f5f7;font-size:14px;font-weight:650;padding:12px 17px;width:100%;cursor:pointer;text-align:center;display:block;transition:transform .12s ease,opacity .12s ease,background .12s ease}
.btn.primary{background:linear-gradient(180deg,rgba(10,132,255,.92),rgba(0,102,204,.92));border-color:rgba(100,210,255,.42);box-shadow:0 10px 26px rgba(10,132,255,.25)}
.btn:active{transform:scale(.985)}
.btn.disabled,.btn[disabled]{opacity:.42;pointer-events:none}
.file-input{position:absolute;width:1px;height:1px;opacity:0;overflow:hidden;clip:rect(0 0 0 0);white-space:nowrap}
.url-row{display:flex;flex-direction:column;gap:9px}
.url-input{width:100%;min-width:0;border:1px solid rgba(255,255,255,.14);background:rgba(0,0,0,.35);color:#f5f5f7;border-radius:13px;padding:12px 13px;font-size:15px;outline:none;-webkit-appearance:none}
.url-input:focus{border-color:rgba(100,210,255,.65);box-shadow:0 0 0 3px rgba(10,132,255,.18)}
.url-input::placeholder{color:#636366}
.url-input:disabled{opacity:.5}
.error{margin-top:12px;border-radius:14px;padding:11px 13px;background:rgba(255,69,58,.14);border:1px solid rgba(255,69,58,.3);color:#ff9b94;font-size:12px;line-height:1.5;word-break:break-word}
.error[hidden]{display:none}
.note{margin:15px 4px 0;color:#8e8e93;font-size:11px;line-height:1.55;text-align:center}
.foot{margin-top:10px;color:#636366;font-size:10px;text-align:center;letter-spacing:.3px}
@media (min-width:520px){body{padding-top:34px}.panel{padding:20px 20px 19px}.url-row{flex-direction:row}.url-row .url-input{flex:1}.url-row .btn{width:auto;white-space:nowrap;padding-left:20px;padding-right:20px}}
</style>
</head>
<body>
<div class="wrap">
  <header class="top">
    <div class="brand">
      <div class="logo" aria-hidden="true"><svg viewBox="0 0 24 24" fill="none"><path d="M4 6.5A2.5 2.5 0 0 1 6.5 4h11A2.5 2.5 0 0 1 20 6.5v7A2.5 2.5 0 0 1 17.5 16h-11A2.5 2.5 0 0 1 4 13.5v-7Z" stroke="#fff" stroke-width="1.8"/><path d="M8.5 20h7M12 16v4" stroke="#fff" stroke-width="1.8" stroke-linecap="round"/><path d="m10 8.2 4.2 1.9-4.2 1.9V8.2Z" fill="#fff"/></svg></div>
      <div><div class="brand-name">TVAppStore</div><div class="brand-sub">SCAN TO INSTALL</div></div>
    </div>
    <div id="conn" class="conn"><span class="dot"></span><span id="connText"></span></div>
  </header>

  <section class="hero">
    <h1 id="pageTitle"></h1>
    <p id="pageSubtitle"></p>
  </section>

  <section id="statusCard" class="card status" aria-live="polite">
    <div class="status-head">
      <div>
        <div class="status-label" id="statusLabel"></div>
        <div class="status-title" id="statusTitle"></div>
      </div>
      <button id="cancelBtn" class="cancel-btn" type="button" hidden></button>
    </div>
    <div id="statusApp" class="status-app" hidden></div>
    <div id="statusDetail" class="status-detail" hidden></div>
    <div id="track" class="track" hidden><div id="fill" class="fill"></div></div>
    <div id="statusMeta" class="status-meta" hidden><span id="bytesText"></span><span id="percentText"></span></div>
  </section>

  <div class="grid">
    <section class="card panel">
      <h2 id="chooseTitle"></h2>
      <p id="chooseHint"></p>
      <input id="fileInput" class="file-input" type="file" accept=".apk,application/vnd.android.package-archive">
      <label id="chooseButton" class="btn primary" for="fileInput"></label>
    </section>
    <section class="card panel">
      <h2 id="urlTitle"></h2>
      <p id="urlHint"></p>
      <form id="urlForm" novalidate>
        <div class="url-row">
          <input id="urlInput" class="url-input" type="url" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false">
          <button id="urlButton" class="btn" type="submit"></button>
        </div>
      </form>
    </section>
  </div>

  <div id="error" class="error" role="alert" hidden></div>
  <p class="note" id="securityNote"></p>
  <p class="foot">TVAppStore · Local Network</p>
</div>
<script>
(function(){
  "use strict";
  var L = $labels;
  var byId = function(id){ return document.getElementById(id); };
  var st = { phase: "IDLE", busy: false, canCancel: false, progress: null, receivedBytes: 0, totalBytes: null, fileName: null, appLabel: null, packageName: null, versionName: null, installPhase: null, message: "" };
  var localBusy = false;
  var xhr = null;
  var pollTimer = null;
  var errorText = "";
  var networkError = false;

  function setText(id, text){ var el = byId(id); if (el) el.textContent = text || ""; }
  function showError(text){ errorText = text || ""; renderError(); }
  function renderError(){
    var el = byId("error");
    var msg = errorText || (networkError ? L.networkError : "");
    if (!msg) { el.hidden = true; el.textContent = ""; return; }
    el.hidden = false;
    el.textContent = msg;
  }
  function formatBytes(n){
    if (n == null || isNaN(n) || n < 0) return "0 B";
    if (n < 1024) return Math.round(n) + " B";
    if (n < 1024 * 1024) return (n / 1024).toFixed(n < 10240 ? 1 : 0) + " KB";
    if (n < 1024 * 1024 * 1024) return (n / (1024 * 1024)).toFixed(n < 10 * 1024 * 1024 ? 2 : 1) + " MB";
    return (n / (1024 * 1024 * 1024)).toFixed(2) + " GB";
  }
  function phaseTitle(phase){
    switch (phase) {
      case "IDLE": return L.waiting;
      case "RECEIVING": return L.receiving;
      case "DOWNLOADING": return L.downloading;
      case "VERIFYING": return L.verifying;
      case "INSTALLING": return L.installing;
      case "SUCCESS": return L.success;
      case "FAILED": return L.failed;
      case "CANCELLED": return L.cancelled;
      default: return L.waiting;
    }
  }
  function detailText(s){
    if (s.phase === "FAILED") return s.message || "";
    if (s.phase === "INSTALLING") return s.message || "";
    if (s.phase === "SUCCESS") return s.appLabel || s.fileName || "";
    if (s.phase === "CANCELLED") return s.message || "";
    if (s.phase === "IDLE") return "";
    return "";
  }
  function render(){
    byId("statusCard").className = "card status" + (st.phase === "SUCCESS" ? " success" : (st.phase === "FAILED" ? " failed" : (st.phase === "CANCELLED" ? " cancelled" : "")));
    setText("statusTitle", localBusy ? L.sending : phaseTitle(st.phase));
    var detail = localBusy ? "" : detailText(st);
    var detailEl = byId("statusDetail");
    detailEl.hidden = !detail;
    detailEl.textContent = detail || "";

    var app = [];
    if (st.appLabel) app.push(st.appLabel + (st.versionName ? " · v" + st.versionName : ""));
    if (st.fileName) app.push(st.fileName);
    if (st.packageName) app.push(st.packageName);
    var appEl = byId("statusApp");
    appEl.hidden = app.length === 0;
    appEl.textContent = app.join(" · ");

    var progress = null;
    if (localBusy) progress = st._localProgress == null ? 0 : st._localProgress;
    else progress = st.progress;
    var busy = localBusy || st.busy;
    var indeterminate = busy && progress == null && !localBusy;
    var track = byId("track");
    track.hidden = !(busy || st.phase === "SUCCESS");
    track.className = "track" + (indeterminate ? " indeterminate" : "");
    var pct = null;
    if (st.phase === "SUCCESS" && !localBusy) pct = 1;
    else if (progress != null) pct = Math.max(0, Math.min(1, progress));
    byId("fill").style.width = pct == null ? "36%" : (pct * 100).toFixed(1) + "%";

    var meta = byId("statusMeta");
    var showMeta = (busy || st.phase === "SUCCESS") && pct != null && !indeterminate;
    meta.hidden = !showMeta;
    if (showMeta) {
      var received = localBusy ? (st._localReceived || 0) : (st.receivedBytes || 0);
      var total = localBusy ? (st._localTotal || null) : st.totalBytes;
      if (st.phase === "SUCCESS") {
        byId("bytesText").textContent = st.appLabel || st.fileName || L.success;
        byId("percentText").textContent = "100%";
      } else if (total && total > 0) {
        byId("bytesText").textContent = formatBytes(received) + " / " + formatBytes(total);
        byId("percentText").textContent = Math.round(pct * 100) + "%";
      } else {
        byId("bytesText").textContent = formatBytes(received);
        byId("percentText").textContent = Math.round(pct * 100) + "%";
      }
    }
    var cancelBtn = byId("cancelBtn");
    cancelBtn.hidden = !(st.canCancel && st.busy);
    cancelBtn.textContent = L.cancel;

    var disabled = busy;
    byId("fileInput").disabled = disabled;
    byId("urlInput").disabled = disabled;
    byId("urlButton").disabled = disabled;
    byId("chooseButton").className = "btn primary" + (disabled ? " disabled" : "");
    byId("urlButton").className = "btn" + (disabled ? " disabled" : "");
    renderError();
  }
  function applyState(s){
    if (!s || typeof s !== "object") return;
    if (s.phase) st.phase = s.phase;
    st.busy = !!s.busy;
    st.canCancel = !!s.canCancel;
    st.progress = (typeof s.progress === "number") ? s.progress : null;
    st.receivedBytes = Number(s.receivedBytes || 0);
    st.totalBytes = (typeof s.totalBytes === "number") ? s.totalBytes : null;
    st.fileName = s.fileName || null;
    st.appLabel = s.appLabel || null;
    st.packageName = s.packageName || null;
    st.versionName = s.versionName || null;
    st.installPhase = s.installPhase || null;
    st.message = s.message || "";
    if (s.phase === "FAILED" && s.message && !localBusy) errorText = "";
    render();
  }
  function refreshStatus(){
    fetch("api/status", {cache: "no-store"}).then(function(r){
      if (!r.ok) throw new Error("status");
      return r.json();
    }).then(function(data){
      networkError = false;
      setConnected(true);
      if (!localBusy) applyState(data);
      else renderError();
    }).catch(function(){
      networkError = true;
      setConnected(false);
      renderError();
    });
  }
  function setConnected(ok){
    byId("conn").className = "conn" + (ok ? "" : " offline");
    setText("connText", ok ? L.connected : L.networkError);
  }
  function postCancel(){
    if (xhr) { try { xhr.abort(); } catch(e){} xhr = null; }
    localBusy = false;
    fetch("api/cancel", {method: "POST", headers: {"X-TVAppStore-Lan": "1"}}).then(function(r){ return r.json(); }).then(function(data){
      showError("");
      applyState(data);
    }).catch(function(){
      showError(L.networkError);
    });
  }
  function startUpload(file){
    if (!file) return;
    if (!file.name.toLowerCase().endsWith(".apk")) {
      showError(L.pickFileError);
      byId("fileInput").value = "";
      return;
    }
    showError("");
    localBusy = true;
    st._localProgress = 0;
    st._localReceived = 0;
    st._localTotal = file.size || null;
    render();
    var x = new XMLHttpRequest();
    xhr = x;
    x.open("POST", "api/upload?name=" + encodeURIComponent(file.name), true);
    x.setRequestHeader("X-TVAppStore-Lan", "1");
    x.setRequestHeader("Content-Type", "application/vnd.android.package-archive");
    x.upload.onprogress = function(e){
      if (e.lengthComputable && e.total > 0) {
        st._localProgress = e.loaded / e.total;
        st._localReceived = e.loaded;
        st._localTotal = e.total;
        render();
      }
    };
    x.onload = function(){
      var data = null;
      try { data = JSON.parse(x.responseText); } catch (e) {}
      xhr = null;
      localBusy = false;
      if (x.status >= 200 && x.status < 300 && data) {
        showError("");
        applyState(data);
      } else if (data) {
        applyState(data);
        if (x.status !== 409) showError(data.message || L.uploadFailed);
        else showError(data.message || L.networkError);
      } else {
        showError(L.uploadFailed);
        render();
      }
      byId("fileInput").value = "";
      refreshStatus();
    };
    x.onerror = function(){
      xhr = null;
      localBusy = false;
      showError(L.networkError);
      render();
      refreshStatus();
    };
    x.onabort = function(){
      xhr = null;
      localBusy = false;
      render();
    };
    x.send(file);
  }
  function sendUrl(ev){
    if (ev) ev.preventDefault();
    var input = byId("urlInput");
    var raw = (input.value || "").trim();
    var ok = false;
    try {
      var u = new URL(raw);
      if ((u.protocol === "http:" || u.protocol === "https:") &&
          u.username === "" && u.password === "" &&
          u.pathname.toLowerCase().endsWith(".apk")) ok = true;
    } catch (e) {}
    if (!ok) { showError(L.invalidUrl); return; }
    showError("");
    fetch("api/url", {
      method: "POST",
      headers: {"Content-Type": "application/json", "X-TVAppStore-Lan": "1"},
      body: JSON.stringify({url: raw})
    }).then(function(r){
      return r.json().catch(function(){ return null; }).then(function(data){ return {ok: r.ok, status: r.status, data: data}; });
    }).then(function(res){
      if (res.data) {
        applyState(res.data);
        if (!res.ok) showError(res.data.message || L.invalidUrl);
      } else if (!res.ok) {
        showError(L.networkError);
      } else {
        refreshStatus();
      }
    }).catch(function(){
      showError(L.networkError);
    });
  }

  function init(){
    setText("pageTitle", L.pageTitle);
    setText("pageSubtitle", L.pageSubtitle);
    setText("statusLabel", "TVAppStore");
    setText("connText", L.connected);
    setText("cancelBtn", L.cancel);
    setText("chooseTitle", L.chooseTitle);
    setText("chooseHint", L.chooseHint);
    setText("chooseButton", L.chooseButton);
    setText("urlTitle", L.urlTitle);
    setText("urlHint", L.urlHint);
    byId("urlInput").placeholder = L.urlPlaceholder;
    setText("urlButton", L.urlButton);
    setText("securityNote", L.securityNote);
    byId("fileInput").addEventListener("change", function(e){
      var file = e.target.files && e.target.files[0];
      startUpload(file);
    });
    byId("urlForm").addEventListener("submit", sendUrl);
    byId("cancelBtn").addEventListener("click", postCancel);
    document.addEventListener("visibilitychange", function(){
      if (!document.hidden) refreshStatus();
    });
    refreshStatus();
    pollTimer = setInterval(refreshStatus, 850);
    render();
  }
  init();
})();
</script>
</body>
</html>
        """.trimIndent()
    }
}

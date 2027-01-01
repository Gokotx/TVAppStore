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
            put("inProgress", strings.scanInstallInProgress)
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
            put("resolving", strings.scanInstallH5Resolving)
            put("candidatesTitle", strings.scanInstallH5CandidatesTitle)
            put("candidatesHint", strings.scanInstallH5CandidatesHint)
            put("confirm", strings.scanInstallH5Confirm)
            put("pushing", strings.scanInstallH5Pushing)
            put("ok", strings.scanInstallH5Ok)
            put("resolvingHint", strings.scanInstallH5ResolvingHint)
            put("noCandidates", strings.scanInstallH5NoCandidates)
            put("resolveFailed", strings.scanInstallH5ResolveFailed)
            put("resolveTimeout", strings.scanInstallH5ResolveTimeout)
            put("platformTv", strings.scanInstallH5PlatformTv)
            put("platformAndroid", strings.scanInstallH5PlatformAndroid)
            put("platformUnknown", strings.scanInstallH5PlatformUnknown)
            put("verified", strings.scanInstallH5Verified)
            put("unverified", strings.scanInstallH5Unverified)
        }.toString()
        val lang = if (languageCode.lowercase().startsWith("zh")) "zh-CN" else "en"
        return """
<!DOCTYPE html>
<html lang="$lang">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,minimum-scale=1,maximum-scale=1,user-scalable=no,viewport-fit=cover">
<meta name="color-scheme" content="dark">
<meta name="theme-color" content="#050507">
<title>TVAppStore</title>
<style>
*{box-sizing:border-box}
[hidden]{display:none!important}
html{height:100%;width:100%;max-width:100%;background:#050507;overflow-x:hidden;touch-action:pan-y;-webkit-text-size-adjust:100%}
body{margin:0;width:100%;max-width:100%;min-height:100vh;min-height:100dvh;background:#050507;color:#f5f5f7;font-family:-apple-system,BlinkMacSystemFont,"SF Pro Text","Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;-webkit-font-smoothing:antialiased;padding:calc(18px + env(safe-area-inset-top)) 16px calc(26px + env(safe-area-inset-bottom));overflow-x:hidden;overscroll-behavior-y:none;touch-action:pan-y;-webkit-text-size-adjust:100%}
html.modal-open,html.modal-open body{overflow:hidden}
.bg{position:fixed;inset:0;width:100%;height:100%;z-index:-1;pointer-events:none;background:radial-gradient(115% 62% at 50% -8%,#102b4a 0%,#0b2138 22%,rgba(10,132,255,.18) 42%,rgba(10,132,255,.07) 60%,rgba(5,5,7,0) 82%),linear-gradient(180deg,#080d15 0%,#06080d 38%,#050507 70%,#06070a 100%),#050507}
.bg::after{content:"";position:absolute;inset:0;background-image:url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='160' height='160'%3E%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='2' stitchTiles='stitch'/%3E%3CfeColorMatrix type='saturate' values='0'/%3E%3C/filter%3E%3Crect width='100%25' height='100%25' filter='url(%23n)' opacity='.5'/%3E%3C/svg%3E");background-size:160px 160px;opacity:.055;mix-blend-mode:soft-light}
.wrap{width:100%;max-width:560px;min-width:0;margin:0 auto}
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
.card{min-width:0;max-width:100%;background:rgba(28,30,38,.62);border:1px solid rgba(255,255,255,.11);border-radius:20px;box-shadow:0 18px 50px rgba(0,0,0,.38);backdrop-filter:blur(22px);-webkit-backdrop-filter:blur(22px)}
.sheet-status{display:flex;flex-direction:column;min-height:0;flex:0 1 auto;padding:2px 2px 0;animation:viewIn .24s cubic-bezier(.22,1,.36,1)}
.sheet-status .status-head{display:flex;align-items:flex-start;justify-content:space-between;gap:12px}
.status-label{font-size:10.5px;font-weight:700;letter-spacing:1.2px;color:#8e8e93;text-transform:uppercase}
.status-title{font-size:19px;line-height:1.28;font-weight:700;margin-top:5px;letter-spacing:-.3px;overflow-wrap:anywhere;word-break:break-word}
.sheet-status.success .status-title{color:#30d158}
.sheet-status.failed .status-title{color:#ff6961}
.sheet-status.cancelled .status-title{color:#a1a1a6}
.cancel-btn{appearance:none;border:1px solid rgba(255,255,255,.16);background:rgba(255,255,255,.08);color:#f5f5f7;border-radius:999px;padding:7px 13px;font-size:12px;font-weight:600;cursor:pointer}
.cancel-btn:active{transform:scale(.97)}
.cancel-btn[hidden]{display:none}
.status-detail{font-size:13px;color:#a1a1a6;line-height:1.5;margin-top:7px;overflow-wrap:anywhere;word-break:break-word}
.status-app{font-size:12.5px;color:#d1d1d6;margin-top:6px;overflow-wrap:anywhere;word-break:break-word}
.status-icon{flex:none;width:42px;height:42px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:21px;font-weight:700;line-height:1}
.status-head-text{flex:1;min-width:0}
.status-icon.success{background:rgba(48,209,88,.16);border:1px solid rgba(48,209,88,.34);color:#30d158}
.status-icon.failed{background:rgba(255,69,58,.16);border:1px solid rgba(255,69,58,.36);color:#ff6961}
.status-icon.cancelled{background:rgba(142,142,147,.18);border:1px solid rgba(142,142,147,.32);color:#c7c7cc}
.track{height:8px;border-radius:999px;background:rgba(255,255,255,.14);overflow:hidden;margin-top:14px;position:relative}
.track[hidden]{display:none}
.fill{height:100%;width:0%;border-radius:999px;background:linear-gradient(90deg,#0a84ff,#64d2ff);transition:width .22s ease}
.status-meta{display:flex;justify-content:space-between;gap:10px;font-size:11px;color:#8e8e93;margin-top:7px;font-variant-numeric:tabular-nums}
.grid{display:grid;gap:14px;min-width:0}
.panel{padding:17px 16px 16px;min-width:0}
.panel h2{margin:0;font-size:15px;font-weight:650;letter-spacing:-.1px;overflow-wrap:anywhere}
.panel p{margin:6px 0 13px;color:#8e8e93;font-size:12px;line-height:1.5;overflow-wrap:anywhere}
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
.alert-view{display:flex;flex-direction:column;align-items:center;text-align:center;padding:6px 2px 0;animation:viewIn .24s cubic-bezier(.22,1,.36,1)}
.alert-icon{width:48px;height:48px;border-radius:50%;background:rgba(255,69,58,.16);border:1px solid rgba(255,69,58,.35);color:#ff9b94;display:flex;align-items:center;justify-content:center;font-size:23px;font-weight:700;margin-bottom:12px}
.alert-msg{font-size:14px;line-height:1.45;color:#f5f5f7;font-weight:550;overflow-wrap:anywhere;word-break:break-word}
.alert-view .btn{margin-top:18px;max-width:200px}
.toast{position:fixed;left:50%;top:calc(10px + env(safe-area-inset-top));transform:translateX(-50%);width:min(560px,calc(100% - 24px));z-index:100;padding:11px 14px;border-radius:14px;background:rgba(64,20,18,.95);border:1px solid rgba(255,105,97,.55);color:#ffd7d4;font-size:12.5px;font-weight:600;line-height:1.45;text-align:center;box-shadow:0 12px 34px rgba(0,0,0,.5);backdrop-filter:blur(16px);-webkit-backdrop-filter:blur(16px);word-break:break-word}
.btn.ghost{background:rgba(255,255,255,.07);border-color:rgba(255,255,255,.1);color:#d1d1d6}
.modal-backdrop{position:fixed;inset:0;z-index:90;display:flex;align-items:flex-end;justify-content:center;box-sizing:border-box;overflow:hidden;background:rgba(0,0,0,.54);backdrop-filter:blur(16px) saturate(140%);-webkit-backdrop-filter:blur(16px) saturate(140%);animation:fadeIn .2s ease}
.sheet{width:100%;max-width:560px;box-sizing:border-box;max-height:86vh;max-height:86dvh;min-height:0;margin:0 auto;display:flex;flex-direction:column;overflow:hidden;background:rgba(28,30,38,.9);border:1px solid rgba(255,255,255,.14);border-bottom:none;border-radius:26px 26px 0 0;box-shadow:0 -22px 60px rgba(0,0,0,.55);backdrop-filter:blur(30px) saturate(160%);-webkit-backdrop-filter:blur(30px) saturate(160%);padding:10px 16px calc(16px + env(safe-area-inset-bottom));animation:sheetUp .34s cubic-bezier(.22,1,.36,1)}
.sheet-grabber{width:38px;height:5px;border-radius:999px;background:rgba(255,255,255,.22);margin:2px auto 12px;flex:none}
.sheet-body{display:flex;flex-direction:column;min-height:0;flex:1}
.sheet-panel{display:flex;flex-direction:column;min-height:0;flex:1 1 auto}
.sheet-head{display:flex;align-items:flex-start;justify-content:space-between;gap:10px;margin-bottom:10px;flex:none}
.sheet-title{font-size:18px;font-weight:700;letter-spacing:-.3px;line-height:1.25;overflow-wrap:anywhere}
.sheet-sub{margin-top:4px;font-size:12px;color:#a1a1a6;line-height:1.45;overflow-wrap:anywhere}
.modal-loading{display:flex;flex-direction:column;align-items:center;text-align:center;padding:22px 8px 8px}
.modal-loading .sheet-title{font-size:16px}
.modal-loading .sheet-sub{margin:6px 0 18px}
.modal-loading .btn{max-width:240px}
.spinner{width:34px;height:34px;border-radius:50%;border:3px solid rgba(255,255,255,.16);border-top-color:#64d2ff;animation:spin .8s linear infinite;margin-bottom:15px}
.modal-error-icon{width:46px;height:46px;border-radius:50%;background:rgba(255,69,58,.16);border:1px solid rgba(255,69,58,.35);color:#ff9b94;display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:700;margin-bottom:12px}
.candidates{display:flex;flex-direction:column;gap:8px;margin:4px 0 12px;overflow-y:auto;overscroll-behavior:contain;-webkit-overflow-scrolling:touch;min-height:0;flex:1 1 auto;padding:1px 1px 2px}
.cand{appearance:none;width:100%;min-width:0;display:flex;align-items:flex-start;gap:10px;text-align:left;border:1px solid rgba(255,255,255,.12);background:rgba(255,255,255,.055);color:#f5f5f7;border-radius:15px;padding:12px;cursor:pointer;font:inherit;transition:border-color .15s ease,background .15s ease,transform .12s ease;-webkit-tap-highlight-color:transparent}
.cand:active{transform:scale(.985)}
.cand.selected{border-color:rgba(100,210,255,.75);background:rgba(10,132,255,.17);box-shadow:0 0 0 2px rgba(10,132,255,.18)}
.cand .radio{flex:none;width:20px;height:20px;border-radius:50%;border:1.5px solid rgba(255,255,255,.35);margin-top:1px;position:relative;transition:border-color .15s ease,background .15s ease}
.cand.selected .radio{border-color:#64d2ff;background:rgba(100,210,255,.14)}
.cand.selected .radio::after{content:"";position:absolute;inset:4px;border-radius:50%;background:#64d2ff}
.cand-body{min-width:0;flex:1;display:block}
.cand-title{display:block;font-size:14px;font-weight:650;line-height:1.35;overflow-wrap:anywhere;word-break:break-word}
.cand-meta{display:flex;flex-wrap:wrap;gap:5px;margin-top:6px;min-width:0}
.chip{font-size:10.5px;font-weight:650;padding:3px 7px;border-radius:999px;background:rgba(255,255,255,.09);color:#d1d1d6;border:1px solid rgba(255,255,255,.09);max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.chip.tv{background:rgba(48,209,88,.16);border-color:rgba(48,209,88,.35);color:#7ee787}
.chip.android{background:rgba(10,132,255,.18);border-color:rgba(64,210,255,.35);color:#8fd3ff}
.chip.ok{background:rgba(48,209,88,.12);border-color:rgba(48,209,88,.25);color:#8fe3a1}
.chip.warn{background:rgba(255,159,10,.12);border-color:rgba(255,159,10,.25);color:#ffc56b}
.cand-sub{display:block;margin-top:5px;font-size:10.5px;color:#8e8e93;line-height:1.4;overflow-wrap:anywhere;word-break:break-word}
.sheet-actions{display:flex;flex-direction:column;gap:8px;flex:none;padding-top:2px}
.sheet-status .sheet-actions{margin-top:18px}
.note{margin:15px 4px 0;color:#8e8e93;font-size:11px;line-height:1.55;text-align:center;overflow-wrap:anywhere}
.foot{margin-top:10px;color:#636366;font-size:10px;text-align:center;letter-spacing:.3px}
@keyframes fadeIn{from{opacity:0}to{opacity:1}}
@keyframes sheetUp{from{transform:translateY(26px) scale(.985);opacity:0}to{transform:translateY(0) scale(1);opacity:1}}
@keyframes sheetPop{from{transform:translateY(16px) scale(.96);opacity:0}to{transform:translateY(0) scale(1);opacity:1}}
@keyframes spin{to{transform:rotate(360deg)}}
@keyframes viewIn{from{opacity:0;transform:translateY(4px)}to{opacity:1;transform:translateY(0)}}
.modal-backdrop.alert-mode{align-items:center;padding:20px}
.modal-backdrop.alert-mode .sheet{max-width:330px;border-radius:24px;border-bottom:1px solid rgba(255,255,255,.14);padding:22px 20px calc(18px + env(safe-area-inset-bottom));animation:sheetPop .26s cubic-bezier(.22,1,.36,1)}
.modal-backdrop.alert-mode .sheet-grabber{display:none}
@media (min-width:600px) and (min-height:640px){.modal-backdrop{align-items:center;padding:24px}.sheet{border-radius:26px;border-bottom:1px solid rgba(255,255,255,.14);padding-bottom:18px;max-height:78vh;max-height:78dvh;animation:sheetPop .3s cubic-bezier(.22,1,.36,1)}}
@media (prefers-reduced-motion:reduce){*{animation-duration:.01ms!important;animation-iteration-count:1!important;transition-duration:.01ms!important}}
@media (min-width:520px){body{padding-top:34px}.panel{padding:20px 20px 19px}.url-row{flex-direction:row}.url-row .url-input{flex:1}.url-row .btn{width:auto;white-space:nowrap;padding-left:20px;padding-right:20px}}
</style>
</head>
<body>
<div class="bg" aria-hidden="true"></div>
<div id="topToast" class="toast" role="alert" hidden></div>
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

  <div class="grid">
    <section class="card panel">
      <h2 id="chooseTitle"></h2>
      <p id="chooseHint"></p>
      <input id="fileInput" class="file-input" type="file" accept="application/vnd.android.package-archive,.apk,application/octet-stream,application/zip,application/x-zip-compressed">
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

  <p class="note" id="securityNote"></p>
  <p class="foot">TVAppStore · Local Network</p>
</div>

<div id="modalBackdrop" class="modal-backdrop" hidden>
  <div class="sheet" role="dialog" aria-modal="true" aria-labelledby="sheetTitle">
    <div class="sheet-grabber" aria-hidden="true"></div>
    <div class="sheet-body">
      <div id="statusView" class="sheet-status" hidden>
        <div class="status-head">
          <div id="statusIcon" class="status-icon" aria-hidden="true" hidden></div>
          <div class="status-head-text">
            <div class="status-label" id="statusLabel"></div>
            <div class="status-title" id="statusTitle"></div>
          </div>
          <button id="cancelBtn" class="cancel-btn" type="button" hidden></button>
        </div>
        <div id="statusApp" class="status-app" hidden></div>
        <div id="statusDetail" class="status-detail" hidden></div>
        <div id="track" class="track" hidden><div id="fill" class="fill"></div></div>
        <div id="statusMeta" class="status-meta" hidden><span id="bytesText"></span><span id="percentText"></span></div>
        <div class="sheet-actions">
          <button id="statusOkBtn" class="btn primary" type="button"></button>
        </div>
      </div>
      <div id="loadingView" class="modal-loading" hidden>
        <div class="spinner" aria-hidden="true"></div>
        <div id="loadingTitle" class="sheet-title"></div>
        <div id="loadingHint" class="sheet-sub"></div>
        <button id="resolveCancelBtn" class="btn ghost" type="button"></button>
      </div>
      <div id="candidatesView" class="sheet-panel" hidden>
        <div class="sheet-head">
          <div>
            <div id="sheetTitle" class="sheet-title"></div>
            <div id="sheetSub" class="sheet-sub"></div>
          </div>
        </div>
        <div id="candidateList" class="candidates" role="radiogroup"></div>
        <div class="sheet-actions">
          <button id="confirmBtn" class="btn primary" type="button"></button>
          <button id="sheetCancelBtn" class="btn ghost" type="button"></button>
        </div>
      </div>
      <div id="errorView" class="modal-loading" hidden>
        <div class="modal-error-icon" aria-hidden="true">!</div>
        <div id="errorTitle" class="sheet-title"></div>
        <div id="errorMsg" class="sheet-sub"></div>
        <button id="errorOkBtn" class="btn primary" type="button"></button>
      </div>
      <div id="alertView" class="alert-view" hidden>
        <div class="alert-icon" aria-hidden="true">!</div>
        <div id="error" class="alert-msg" role="alert"></div>
        <button id="alertOkBtn" class="btn primary" type="button"></button>
      </div>
    </div>
  </div>
</div>
<script>
(function(){
  "use strict";
  // Fixed, non-zoomable page: only vertical scrolling is allowed. Blocks pinch-zoom,
  // double-tap zoom and iOS gesture zoom while keeping normal one-finger scrolling.
  document.addEventListener("gesturestart", function(e){ e.preventDefault(); }, {passive: false});
  document.addEventListener("gesturechange", function(e){ e.preventDefault(); }, {passive: false});
  document.addEventListener("gestureend", function(e){ e.preventDefault(); }, {passive: false});
  document.addEventListener("dblclick", function(e){ e.preventDefault(); }, {passive: false});
  document.addEventListener("touchmove", function(e){
    if (e.touches && e.touches.length > 1) e.preventDefault();
  }, {passive: false});
  var L = $labels;
  var byId = function(id){ return document.getElementById(id); };
  var st = { phase: "IDLE", busy: false, canCancel: false, progress: null, receivedBytes: 0, totalBytes: null, fileName: null, appLabel: null, packageName: null, versionName: null, installPhase: null, errorCode: null, message: "" };
  var localBusy = false;
  var dismissedStatus = "";
  var xhr = null;
  var pollTimer = null;
  var errorText = "";
  var networkError = false;
  var resolving = false;
  var resolveAbort = null;
  var resolveState = "none";
  var resolveError = "";
  var resolvedSourceUrl = "";
  var candidates = [];
  var selectedIndex = -1;
  var listDirty = false;
  var installSending = false;

  function setText(id, text){
    var el = byId(id); if (!el) return;
    var v = text || "";
    if (el.textContent !== v) el.textContent = v;
  }
  function setShown(el, show){
    if (!el) return;
    var hide = !show;
    if (el.hidden !== hide) el.hidden = hide;
  }
  function isBusyPhase(p){ return p === "RECEIVING" || p === "DOWNLOADING" || p === "VERIFYING" || p === "INSTALLING"; }
  function isTerminalPhase(p){ return p === "SUCCESS" || p === "FAILED" || p === "CANCELLED"; }
  function statusSig(){
    return [st.phase || "", st.fileName || "", st.packageName || "", st.versionName || "", st.errorCode || "", st.message || ""].join("|");
  }
  function statusModalVisible(){
    if (localBusy) return true;
    if (!st.phase || st.phase === "IDLE") return false;
    if (isTerminalPhase(st.phase) && dismissedStatus === statusSig()) return false;
    return true;
  }
  function dismissStatus(){
    if (isTerminalPhase(st.phase)) dismissedStatus = statusSig();
    render();
  }
  function showError(text){ errorText = text || ""; render(); }
  function renderError(){
    var el = byId("error");
    if (!el) return;
    var t = errorText || "";
    if (el.textContent !== t) el.textContent = t;
  }
  function renderNetworkToast(){
    var el = byId("topToast");
    if (!networkError) { el.hidden = true; el.textContent = ""; return; }
    el.hidden = false;
    el.textContent = L.networkError;
  }
  function setConnected(ok){
    byId("conn").className = "conn" + (ok ? "" : " offline");
    setText("connText", ok ? L.connected : L.networkError);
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
    if (s.phase === "SUCCESS") return "";
    if (s.phase === "CANCELLED") return s.message || "";
    return "";
  }
  function closeResolve(){
    if (resolveAbort) { try { resolveAbort.abort(); } catch(e){} resolveAbort = null; }
    resolving = false;
    installSending = false;
    resolveState = "none";
    resolveError = "";
    resolvedSourceUrl = "";
    candidates = [];
    selectedIndex = -1;
    listDirty = true;
    render();
  }
  function renderModal(){
    var resolveMode = resolveState !== "none";
    var alertMode = !resolveMode && errorText !== "";
    var statusMode = !resolveMode && !alertMode && statusModalVisible();
    var open = resolveMode || alertMode || statusMode;
    var backdrop = byId("modalBackdrop");
    setShown(backdrop, open);
    document.documentElement.classList.toggle("modal-open", open);
    backdrop.classList.toggle("alert-mode", alertMode);
    setShown(byId("loadingView"), resolveMode && resolveState === "loading");
    setShown(byId("candidatesView"), resolveMode && resolveState === "ready");
    setShown(byId("errorView"), resolveMode && resolveState === "error");
    setShown(byId("statusView"), statusMode);
    setShown(byId("alertView"), alertMode);
    if (!open) return;
    if (alertMode) {
      setText("alertOkBtn", L.ok);
      renderError();
      return;
    }
    if (statusMode) {
      var terminal = !localBusy && isTerminalPhase(st.phase);
      setShown(byId("statusOkBtn"), terminal);
      setText("statusOkBtn", L.ok);
      return;
    }
    var loading = resolveState === "loading";
    var ready = resolveState === "ready";
    var failed = resolveState === "error";
    if (loading) {
      setText("loadingTitle", L.resolving);
      setText("loadingHint", L.resolvingHint);
      setText("resolveCancelBtn", L.cancel);
      return;
    }
    if (failed) {
      setText("errorTitle", L.resolveFailed);
      setText("errorMsg", resolveError || L.resolveFailed);
      setText("errorOkBtn", L.ok);
      return;
    }
    if (ready) {
      setText("sheetTitle", L.candidatesTitle);
      setText("sheetSub", L.candidatesHint);
      var list = byId("candidateList");
      if (listDirty) {
        listDirty = false;
        list.textContent = "";
        for (var i = 0; i < candidates.length; i++) {
          list.appendChild(buildCandidate(candidates[i], i));
        }
      }
      var confirmBtn = byId("confirmBtn");
      var blocked = selectedIndex < 0 || installSending || resolving;
      confirmBtn.disabled = blocked;
      confirmBtn.className = "btn primary" + (blocked ? " disabled" : "");
      setText("confirmBtn", installSending ? L.pushing : L.confirm);
      setText("sheetCancelBtn", L.cancel);
    }
  }
  function platformLabel(p){
    if (p === "TV") return L.platformTv;
    if (p === "ANDROID") return L.platformAndroid;
    return L.platformUnknown;
  }
  function platformClass(p){
    if (p === "TV") return "chip tv";
    if (p === "ANDROID") return "chip android";
    return "chip";
  }
  function buildCandidate(c, index){
    var btn = document.createElement("button");
    btn.type = "button";
    btn.className = "cand" + (index === selectedIndex ? " selected" : "");
    btn.setAttribute("role", "radio");
    btn.setAttribute("aria-checked", index === selectedIndex ? "true" : "false");
    var radio = document.createElement("span");
    radio.className = "radio";
    btn.appendChild(radio);
    var body = document.createElement("span");
    body.className = "cand-body";
    var title = document.createElement("span");
    title.className = "cand-title";
    title.style.display = "block";
    title.textContent = c.title || c.fileName || hostText(c.url) || L.platformUnknown;
    body.appendChild(title);
    var meta = document.createElement("span");
    meta.className = "cand-meta";
    var pc = document.createElement("span");
    pc.className = platformClass(c.platform);
    pc.textContent = platformLabel(c.platform);
    meta.appendChild(pc);
    if (c.version) {
      var ver = document.createElement("span");
      ver.className = "chip";
      ver.textContent = c.version;
      meta.appendChild(ver);
    }
    var vf = document.createElement("span");
    vf.className = "chip " + (c.verified ? "ok" : "warn");
    vf.textContent = c.verified ? L.verified : L.unverified;
    meta.appendChild(vf);
    body.appendChild(meta);
    var subText = hostText(c.url);
    if (c.fileName && c.fileName !== title.textContent) subText = c.fileName + (subText ? " · " + subText : "");
    if (subText) {
      var sub = document.createElement("span");
      sub.className = "cand-sub";
      sub.style.display = "block";
      sub.textContent = subText;
      body.appendChild(sub);
    }
    btn.appendChild(body);
    btn.addEventListener("click", function(){
      if (resolving || installSending) return;
      selectedIndex = index;
      var all = byId("candidateList").children;
      for (var j = 0; j < all.length; j++) {
        all[j].className = "cand" + (j === index ? " selected" : "");
        all[j].setAttribute("aria-checked", j === index ? "true" : "false");
      }
      renderModal();
    });
    return btn;
  }
  function hostText(raw){
    try { var u = new URL(raw); return u.host; } catch (e) { return ""; }
  }
  function render(){
    var statusView = byId("statusView");
    var phaseClass = st.phase === "SUCCESS" ? " success" : (st.phase === "FAILED" ? " failed" : (st.phase === "CANCELLED" ? " cancelled" : ""));
    var nextStatusClass = "sheet-status" + phaseClass;
    if (statusView.className !== nextStatusClass) statusView.className = nextStatusClass;

    var busyPhase = isBusyPhase(st.phase);
    var rawVersion = st.versionName ? String(st.versionName).replace(/^[vV]/, "") : "";
    var identity = st.appLabel ? (st.appLabel + (rawVersion ? " v" + rawVersion : "")) : "";
    var showIdentity = busyPhase && !localBusy && identity !== "";
    setText("statusTitle", localBusy ? L.sending : (showIdentity ? identity + " " + L.inProgress : phaseTitle(st.phase)));
    var detail = localBusy ? "" : detailText(st);
    if (showIdentity) detail = st.phase === "INSTALLING" ? (st.message || L.installing) : phaseTitle(st.phase);
    var detailEl = byId("statusDetail");
    setShown(detailEl, !!detail);
    if (detailEl.textContent !== (detail || "")) detailEl.textContent = detail || "";

    var terminal = !localBusy && isTerminalPhase(st.phase);
    var icon = byId("statusIcon");
    setShown(icon, terminal);
    if (terminal) {
      var iconClass = "status-icon" + (st.phase === "SUCCESS" ? " success" : (st.phase === "FAILED" ? " failed" : " cancelled"));
      var glyph = st.phase === "SUCCESS" ? "\u2713" : (st.phase === "FAILED" ? "!" : "\u2013");
      if (icon.className !== iconClass) icon.className = iconClass;
      if (icon.textContent !== glyph) icon.textContent = glyph;
    }

    var app = [];
    if (!showIdentity) {
      if (st.appLabel) app.push(st.appLabel + (rawVersion ? " · v" + rawVersion : ""));
      if (st.fileName) app.push(st.fileName);
      if (st.packageName) app.push(st.packageName);
    }
    var appEl = byId("statusApp");
    setShown(appEl, app.length > 0);
    var appText = app.join(" · ");
    if (appEl.textContent !== appText) appEl.textContent = appText;

    var progress = null;
    if (localBusy) progress = st._localProgress == null ? 0 : st._localProgress;
    else progress = st.progress;
    var busy = localBusy || resolving || st.busy;
    var indeterminate = busy && progress == null && !localBusy;
    var showTrack = busy || st.phase === "SUCCESS";
    var track = byId("track");
    setShown(track, showTrack);
    var pct = null;
    if (st.phase === "SUCCESS" && !localBusy) pct = 1;
    else if (progress != null) pct = Math.max(0, Math.min(1, progress));
    var fill = byId("fill");
    var fillWidth = pct == null ? "0%" : (pct * 100).toFixed(1) + "%";
    if (pct == null && !indeterminate && busy) fillWidth = "0%";
    if (fill.style.width !== fillWidth) fill.style.width = fillWidth;

    var meta = byId("statusMeta");
    var showMeta = (busy || st.phase === "SUCCESS") && pct != null;
    setShown(meta, showMeta);
    if (showMeta) {
      var received = localBusy ? (st._localReceived || 0) : (st.receivedBytes || 0);
      var total = localBusy ? (st._localTotal || null) : st.totalBytes;
      if (st.phase === "SUCCESS") {
        var doneBytes = total && total > 0 ? total : received;
        setText("bytesText", doneBytes > 0 ? formatBytes(doneBytes) : "");
        setText("percentText", "100%");
      } else if (total && total > 0) {
        setText("bytesText", formatBytes(received) + " / " + formatBytes(total));
        setText("percentText", Math.round(pct * 100) + "%");
      } else {
        setText("bytesText", formatBytes(received));
        setText("percentText", Math.round(pct * 100) + "%");
      }
    }
    var cancelBtn = byId("cancelBtn");
    setShown(cancelBtn, !!(st.canCancel && st.busy && !localBusy));
    setText("cancelBtn", L.cancel);

    var disabled = busy || installSending;
    byId("fileInput").disabled = disabled;
    byId("urlInput").disabled = disabled;
    byId("urlButton").disabled = disabled;
    var chooseClass = "btn primary" + (disabled ? " disabled" : "");
    if (byId("chooseButton").className !== chooseClass) byId("chooseButton").className = chooseClass;
    var urlClass = "btn" + (disabled ? " disabled" : "");
    if (byId("urlButton").className !== urlClass) byId("urlButton").className = urlClass;
    renderError();
    renderNetworkToast();
    renderModal();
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
    st.errorCode = s.errorCode || null;
    st.message = s.message || "";
    if (!s.phase || s.phase === "IDLE" || isBusyPhase(s.phase)) dismissedStatus = "";
    if (s.phase === "FAILED" && s.message && !localBusy) errorText = "";
    if (s.busy && !localBusy && resolveState !== "none") {
      if (resolveAbort) { try { resolveAbort.abort(); } catch(e){} resolveAbort = null; }
      resolving = false;
      installSending = false;
      resolvedSourceUrl = "";
      candidates = [];
      selectedIndex = -1;
      resolveState = "none";
      resolveError = "";
      listDirty = true;
    }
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
      else render();
    }).catch(function(){
      networkError = true;
      setConnected(false);
      renderNetworkToast();
    });
  }
  function postCancel(){
    if (xhr) { try { xhr.abort(); } catch(e){} xhr = null; }
    localBusy = false;
    fetch("api/cancel", {method: "POST", headers: {"X-TVAppStore-Lan": "1"}}).then(function(r){ return r.json(); }).then(function(data){
      showError("");
      applyState(data);
    }).catch(function(){
      networkError = true;
      setConnected(false);
      renderNetworkToast();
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
    if (resolveState !== "none") closeResolve();
    dismissedStatus = "";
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
        if (data.phase === "FAILED") dismissedStatus = statusSig();
        showError(data.message || L.uploadFailed);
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
      networkError = true;
      setConnected(false);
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
  function postJson(path, payload, signal){
    return fetch(path, {
      method: "POST",
      headers: {"Content-Type": "application/json", "X-TVAppStore-Lan": "1"},
      body: JSON.stringify(payload),
      signal: signal
    }).then(function(r){
      return r.json().catch(function(){ return null; }).then(function(data){ return {ok: r.ok, status: r.status, data: data}; });
    });
  }
  function resolvePage(url){
    dismissedStatus = "";
    resolving = true;
    resolveState = "loading";
    resolveError = "";
    candidates = [];
    selectedIndex = -1;
    listDirty = true;
    errorText = "";
    render();
    var controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    resolveAbort = controller;
    var timedOut = false;
    var timer = null;
    if (controller) {
      timer = setTimeout(function(){ timedOut = true; try { controller.abort(); } catch (e) {} }, 17000);
    }
    postJson("api/resolve", {url: url}, controller ? controller.signal : undefined).then(function(res){
      if (timer) clearTimeout(timer);
      if (resolveAbort !== controller) return;
      resolveAbort = null;
      resolving = false;
      var data = res.data;
      if (res.ok && data && data.candidates && data.candidates.length > 0) {
        resolvedSourceUrl = url;
        candidates = data.candidates;
        selectedIndex = 0;
        resolveState = "ready";
        listDirty = true;
        errorText = "";
      } else {
        resolveState = "error";
        var msg = L.resolveFailed;
        if (res.status === 504 || (data && data.errorCode === "RESOLVE_TIMEOUT")) msg = L.resolveTimeout;
        else if (res.status === 404 || (data && data.errorCode === "NO_APK_FOUND")) msg = L.noCandidates;
        else if (res.status === 409) msg = (data && data.message) || L.resolveFailed;
        else if (data && data.errorCode === "FORBIDDEN_HOST" && L.resolveFailed) msg = data.message || L.resolveFailed;
        resolveError = msg;
      }
      render();
    }).catch(function(err){
      if (timer) clearTimeout(timer);
      if (resolveAbort !== controller) return;
      resolveAbort = null;
      resolving = false;
      if (timedOut) {
        resolveState = "error";
        resolveError = L.resolveTimeout;
      } else {
        resolveState = "none";
        candidates = [];
        selectedIndex = -1;
        listDirty = true;
        networkError = true;
        setConnected(false);
      }
      render();
      refreshStatus();
    });
  }
  function confirmInstall(){
    if (installSending || resolving || selectedIndex < 0 || selectedIndex >= candidates.length) return;
    var chosen = candidates[selectedIndex];
    if (!chosen || !chosen.url) return;
    installSending = true;
    dismissedStatus = "";
    showError("");
    render();
    postJson("api/install", {url: chosen.url, title: chosen.title || null, version: chosen.version || null, sourceUrl: resolvedSourceUrl || null}).then(function(res){
      installSending = false;
      if (res.ok && res.data) {
        resolveState = "none";
        resolveError = "";
        resolvedSourceUrl = "";
        candidates = [];
        selectedIndex = -1;
        listDirty = true;
        errorText = "";
        applyState(res.data);
      } else {
        var msg = (res.data && res.data.message) || L.uploadFailed;
        resolveState = "error";
        resolveError = msg;
        if (res.data) applyState(res.data);
        render();
      }
      refreshStatus();
    }).catch(function(){
      installSending = false;
      resolveState = "none";
      resolveError = "";
      resolvedSourceUrl = "";
      candidates = [];
      selectedIndex = -1;
      listDirty = true;
      networkError = true;
      setConnected(false);
      render();
      refreshStatus();
    });
  }
  function sendUrl(ev){
    if (ev) ev.preventDefault();
    if (resolving || localBusy || installSending) return;
    var input = byId("urlInput");
    var raw = (input.value || "").trim();
    var ok = false;
    var directApk = false;
    try {
      var u = new URL(raw);
      if ((u.protocol === "http:" || u.protocol === "https:") &&
          u.username === "" && u.password === "" && u.hostname !== "") {
        ok = true;
        directApk = u.pathname.toLowerCase().endsWith(".apk");
      }
    } catch (e) {}
    if (!ok) { showError(L.invalidUrl); return; }
    showError("");
    if (directApk) {
      if (resolveState !== "none") closeResolve();
      dismissedStatus = "";
      resolvedSourceUrl = "";
      postJson("api/url", {url: raw}).then(function(res){
        if (res.data) {
          applyState(res.data);
          if (!res.ok) showError(res.data.message || L.invalidUrl);
        } else if (!res.ok) {
          networkError = true;
          setConnected(false);
          render();
        } else {
          refreshStatus();
        }
      }).catch(function(){
        networkError = true;
        setConnected(false);
        render();
        refreshStatus();
      });
    } else {
      resolvePage(raw);
    }
  }

  function dismissTopModal(){
    if (resolveState !== "none") {
      if (!installSending) closeResolve();
      return true;
    }
    if (errorText) { showError(""); return true; }
    if (!localBusy && statusModalVisible() && isTerminalPhase(st.phase)) { dismissStatus(); return true; }
    return false;
  }

  function init(){
    setText("pageTitle", L.pageTitle);
    setText("pageSubtitle", L.pageSubtitle);
    setText("statusLabel", "TVAppStore");
    setText("statusOkBtn", L.ok);
    setText("alertOkBtn", L.ok);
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
    byId("statusOkBtn").addEventListener("click", dismissStatus);
    byId("alertOkBtn").addEventListener("click", function(){ showError(""); });
    byId("confirmBtn").addEventListener("click", confirmInstall);
    byId("resolveCancelBtn").addEventListener("click", closeResolve);
    byId("sheetCancelBtn").addEventListener("click", closeResolve);
    byId("errorOkBtn").addEventListener("click", closeResolve);
    byId("modalBackdrop").addEventListener("click", function(e){
      if (e.target === byId("modalBackdrop")) dismissTopModal();
    });
    document.addEventListener("keydown", function(e){
      if (e.key === "Escape" && !installSending) dismissTopModal();
    });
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

package com.alqercity.wirelessreceive.server

import com.alqercity.wirelessreceive.data.ThemeMode
import com.alqercity.wirelessreceive.util.Formatters

/**
 * Generates the self-contained, zero-dependency offline upload & download web page.
 * Matches the Android app's active accent color and light/dark/system theme mode.
 * - Upload to phone: raw XMLHttpRequest bodies (no multipart), one file per request,
 *   URL-encoded filename in the URL, drag & drop, progress bars, cancel, and retry.
 * - Download from phone: PIN-protected list of files shared in the app's Send tab,
 *   streamed straight from the phone via opaque IDs.
 */
object WebPortalHtml {

    fun build(
        accentColorArgb: Int,
        themeMode: ThemeMode,
        trusted: Boolean,
        askBeforeAccepting: Boolean,
        lockoutRemainingMs: Long
    ): String {
        val accentHex = Formatters.toHexColor(accentColorArgb)
        val onAccentHex = Formatters.contrastTextHex(accentColorArgb)
        val themeAttr = when (themeMode) {
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK -> "dark"
            ThemeMode.SYSTEM -> "system"
        }

        return """<!DOCTYPE html>
<html lang="en" data-theme="$themeAttr">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>Receive &amp; Send by Qercity</title>
<style>
  :root {
    --accent: $accentHex;
    --on-accent: $onAccentHex;
    --bg: #F1EDE6;
    --card: #FAF8F4;
    --card-alt: #E9E4DA;
    --text: #1A1916;
    --muted: #636058;
    --border: #E6E1D6;
    --hi: rgba(255, 255, 255, 0.9);
    --sh: rgba(182, 173, 155, 0.45);
    --danger: #C62828;
    --danger-bg: #FCE6E4;
    --success: #1D7A36;
    --success-bg: #E1F3E5;
    --warn-bg: #FFF4CC;
    --warn-text: #5D4000;
    --raised-shadow: 10px 14px 26px var(--sh), -6px -6px 16px var(--hi), inset 2px 2px 4px var(--hi), inset -2px -2px 5px rgba(170,160,140,0.22);
    --raised-sm: 6px 8px 16px var(--sh), -4px -4px 10px var(--hi), inset 1.5px 1.5px 3px var(--hi), inset -1.5px -1.5px 3px rgba(170,160,140,0.20);
    --well-shadow: inset 4px 4px 9px rgba(165,156,138,0.42), inset -4px -4px 9px var(--hi);
  }
  html[data-theme="dark"] {
    --bg: #181815;
    --card: #252420;
    --card-alt: #1E1D19;
    --text: #F5F3EC;
    --muted: #A8A498;
    --border: #33312B;
    --hi: rgba(68, 65, 56, 0.48);
    --sh: rgba(5, 5, 4, 0.72);
    --danger: #EF5A56;
    --danger-bg: #361B1A;
    --success: #69C474;
    --success-bg: #192D1C;
    --warn-bg: #302711;
    --warn-text: #FFD659;
    --raised-shadow: 10px 14px 26px var(--sh), -4px -4px 12px var(--hi), inset 1.5px 1.5px 3px rgba(255,255,255,0.08), inset -2px -2px 5px rgba(0,0,0,0.45);
    --raised-sm: 6px 8px 16px var(--sh), -3px -3px 8px var(--hi), inset 1px 1px 2px rgba(255,255,255,0.07), inset -1.5px -1.5px 3px rgba(0,0,0,0.42);
    --well-shadow: inset 4px 4px 10px rgba(0,0,0,0.58), inset -3px -3px 8px rgba(72,69,60,0.32);
  }
  @media (prefers-color-scheme: dark) {
    html[data-theme="system"] {
      --bg: #181815;
      --card: #252420;
      --card-alt: #1E1D19;
      --text: #F5F3EC;
      --muted: #A8A498;
      --border: #33312B;
      --hi: rgba(68, 65, 56, 0.48);
      --sh: rgba(5, 5, 4, 0.72);
      --danger: #EF5A56;
      --danger-bg: #361B1A;
      --success: #69C474;
      --success-bg: #192D1C;
      --warn-bg: #302711;
      --warn-text: #FFD659;
      --raised-shadow: 10px 14px 26px var(--sh), -4px -4px 12px var(--hi), inset 1.5px 1.5px 3px rgba(255,255,255,0.08), inset -2px -2px 5px rgba(0,0,0,0.45);
      --raised-sm: 6px 8px 16px var(--sh), -3px -3px 8px var(--hi), inset 1px 1px 2px rgba(255,255,255,0.07), inset -1.5px -1.5px 3px rgba(0,0,0,0.42);
      --well-shadow: inset 4px 4px 10px rgba(0,0,0,0.58), inset -3px -3px 8px rgba(72,69,60,0.32);
    }
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
    background: var(--bg);
    color: var(--text);
    min-height: 100vh;
    display: flex;
    flex-direction: column;
    align-items: center;
    padding: 22px 16px 40px;
    line-height: 1.45;
  }
  .shell {
    width: 100%;
    max-width: 640px;
    display: flex;
    flex-direction: column;
    gap: 18px;
  }
  .header {
    display: flex;
    align-items: center;
    gap: 14px;
    padding: 4px 2px;
  }
  .brand-mark {
    width: 48px;
    height: 48px;
    border-radius: 18px;
    background: var(--accent);
    color: var(--on-accent);
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    box-shadow: 0 8px 18px rgba(0,0,0,0.14), inset 2px 2px 4px rgba(255,255,255,0.55), inset -2px -3px 5px rgba(0,0,0,0.16);
  }
  .header h1 {
    font-size: 21px;
    font-weight: 700;
    letter-spacing: -0.02em;
  }
  .header p {
    font-size: 13px;
    color: var(--muted);
  }
  .warning-banner {
    display: flex;
    align-items: center;
    gap: 10px;
    background: var(--warn-bg);
    color: var(--warn-text);
    border-radius: 20px;
    padding: 13px 16px;
    font-size: 13px;
    font-weight: 600;
    box-shadow: var(--raised-sm);
  }
  .card {
    background: var(--card);
    border-radius: 26px;
    padding: 22px;
    box-shadow: var(--raised-shadow);
  }
  .tabs {
    display: flex;
    gap: 6px;
    padding: 7px;
    border-radius: 24px;
    background: var(--card);
    box-shadow: var(--raised-shadow);
  }
  .tab-btn {
    flex: 1;
    min-height: 46px;
    border: none;
    border-radius: 18px;
    background: transparent;
    color: var(--muted);
    font-size: 14px;
    font-weight: 700;
    cursor: pointer;
    transition: background 0.18s ease, color 0.18s ease, box-shadow 0.18s ease;
  }
  .tab-btn.active {
    background: var(--accent);
    color: var(--on-accent);
    box-shadow: 0 6px 14px rgba(0,0,0,0.16), inset 2px 2px 4px rgba(255,255,255,0.55), inset -2px -3px 5px rgba(0,0,0,0.14);
  }
  .pin-card {
    display: flex;
    flex-direction: column;
    gap: 14px;
    text-align: center;
  }
  .pin-card h2 { font-size: 18px; font-weight: 700; }
  .pin-card p { font-size: 14px; color: var(--muted); }
  .pin-input {
    width: 100%;
    max-width: 240px;
    margin: 4px auto 0;
    padding: 15px 16px;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 28px;
    font-weight: 700;
    letter-spacing: 0.32em;
    text-align: center;
    border-radius: 20px;
    border: none;
    background: var(--card-alt);
    color: var(--text);
    box-shadow: var(--well-shadow);
    outline: none;
  }
  .pin-input:focus { box-shadow: var(--well-shadow), 0 0 0 2.5px var(--accent); }
  .btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
    min-height: 50px;
    padding: 0 24px;
    border-radius: 18px;
    border: none;
    background: var(--accent);
    color: var(--on-accent);
    font-size: 15px;
    font-weight: 700;
    cursor: pointer;
    text-decoration: none;
    box-shadow: 0 8px 18px rgba(0,0,0,0.14), inset 2px 2px 4px rgba(255,255,255,0.55), inset -2px -3px 5px rgba(0,0,0,0.15);
    transition: transform 0.14s ease, opacity 0.14s ease;
  }
  .btn:hover { opacity: 0.94; transform: translateY(-1px); }
  .btn:active { transform: scale(0.97); }
  .btn:disabled { opacity: 0.45; cursor: not-allowed; }
  .btn-secondary {
    background: var(--card);
    color: var(--text);
    font-weight: 600;
    min-height: 40px;
    padding: 0 14px;
    border-radius: 14px;
    font-size: 13px;
    box-shadow: var(--raised-sm);
  }
  .btn-download {
    min-height: 42px;
    padding: 0 16px;
    border-radius: 14px;
    font-size: 13px;
    flex-shrink: 0;
  }
  .btn-danger {
    background: var(--danger-bg);
    color: var(--danger);
    min-height: 36px;
    padding: 0 12px;
    border-radius: 12px;
    font-size: 13px;
    font-weight: 600;
    border: none;
    cursor: pointer;
    box-shadow: var(--raised-sm);
  }
  .error-box {
    background: var(--danger-bg);
    color: var(--danger);
    border-radius: 16px;
    padding: 11px 14px;
    font-size: 13px;
    font-weight: 600;
    box-shadow: var(--well-shadow);
  }
  .dropzone {
    border: none;
    background: var(--card-alt);
    border-radius: 22px;
    padding: 36px 20px;
    text-align: center;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
    cursor: pointer;
    box-shadow: var(--well-shadow);
    transition: box-shadow 0.16s ease, transform 0.16s ease;
  }
  .dropzone.dragover {
    box-shadow: var(--well-shadow), 0 0 0 3px var(--accent);
    transform: scale(0.99);
  }
  .drop-icon {
    width: 56px;
    height: 56px;
    border-radius: 20px;
    background: var(--accent);
    color: var(--on-accent);
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow: 0 8px 18px rgba(0,0,0,0.14), inset 2px 2px 4px rgba(255,255,255,0.55), inset -2px -3px 5px rgba(0,0,0,0.15);
  }
  .dropzone h2 { font-size: 17px; font-weight: 700; }
  .dropzone p { font-size: 13px; color: var(--muted); }
  .queue-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 10px;
  }
  .queue-header h3 { font-size: 15px; font-weight: 700; }
  .queue-list {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }
  .file-item {
    background: var(--card);
    border: none;
    border-radius: 20px;
    padding: 14px 16px;
    display: flex;
    flex-direction: column;
    gap: 10px;
    box-shadow: var(--raised-sm);
  }
  .file-top {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }
  .file-name {
    font-size: 14px;
    font-weight: 700;
    word-break: break-all;
  }
  .file-meta {
    font-size: 12px;
    color: var(--muted);
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  }
  .progress-track {
    width: 100%;
    height: 10px;
    border-radius: 99px;
    background: var(--card-alt);
    box-shadow: var(--well-shadow);
    overflow: hidden;
  }
  .progress-fill {
    height: 100%;
    width: 0%;
    background: var(--accent);
    border-radius: 99px;
    box-shadow: inset 1px 1px 2px rgba(255,255,255,0.45), inset -1px -1px 2px rgba(0,0,0,0.16);
    transition: width 0.12s linear;
  }
  .progress-fill.done { background: var(--success); }
  .progress-fill.err { background: var(--danger); }
  .file-bottom {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    font-size: 12px;
    color: var(--muted);
  }
  .status-ok { color: var(--success); font-weight: 700; }
  .status-err { color: var(--danger); font-weight: 600; }
  .empty-state {
    background: var(--card-alt);
    border: none;
    border-radius: 20px;
    padding: 30px 18px;
    text-align: center;
    color: var(--muted);
    font-size: 14px;
    box-shadow: var(--well-shadow);
  }
  .hidden { display: none !important; }
  .approval-banner {
    background: var(--card);
    border: none;
    border-radius: 20px;
    padding: 15px 16px;
    font-size: 14px;
    font-weight: 600;
    text-align: center;
    box-shadow: var(--raised-sm), 0 0 0 2px var(--accent);
  }
  footer {
    margin-top: auto;
    padding-top: 16px;
    text-align: center;
    font-size: 12px;
    color: var(--muted);
  }
</style>
</head>
<body>
<div class="shell">
  <header class="header">
    <div class="brand-mark" aria-hidden="true">
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
        <path d="M5 9a10 10 0 0 1 14 0"/>
        <path d="M8.5 12.5a5 5 0 0 1 7 0"/>
        <path d="M12 13v7"/>
        <path d="m9 17 3 3 3-3"/>
      </svg>
    </div>
    <div>
      <h1>Receive &amp; Send</h1>
      <p>by Qercity &bull; Direct local Wi-Fi transfer</p>
    </div>
  </header>

  <div class="warning-banner" role="alert">
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" style="flex-shrink:0">
      <path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z"/>
      <path d="M12 9v4"/>
      <path d="M12 17h.01"/>
    </svg>
    <span>Not encrypted. Use only on a trusted network.</span>
  </div>

  <section id="pinSection" class="card pin-card ${if (trusted) "hidden" else ""}">
    <h2>Enter the 6-digit PIN</h2>
    <p>Check the phone screen for the PIN. This browser will stay trusted until removed in Settings.</p>
    <input id="pinInput" class="pin-input" type="text" inputmode="numeric" maxlength="6" autocomplete="one-time-code" placeholder="000000" aria-label="6-digit PIN" />
    <div id="pinError" class="error-box hidden"></div>
    <button id="pinSubmit" class="btn" type="button">Unlock browser</button>
  </section>

  <div id="portalSection" class="${if (trusted) "" else "hidden"}" style="display:flex;flex-direction:column;gap:14px;">
    <div class="tabs" role="tablist">
      <button id="tabUpload" class="tab-btn active" type="button" role="tab" aria-selected="true">Upload to phone</button>
      <button id="tabDownload" class="tab-btn" type="button" role="tab" aria-selected="false">Download from phone</button>
    </div>

    <section id="uploadPanel" class="card">
      <div id="dropzone" class="dropzone" tabindex="0" role="button" aria-label="Drop files here or click to choose files">
        <div class="drop-icon" aria-hidden="true">
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 16V4"/>
            <path d="m7 9 5-5 5 5"/>
            <path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"/>
          </svg>
        </div>
        <h2>Drop files here to send</h2>
        <p>Choose one or many files. Large files over 4 GB stream straight to storage.</p>
        <button id="chooseBtn" class="btn" type="button">Choose files</button>
        <input id="fileInput" type="file" multiple class="hidden" />
      </div>

      <div id="approvalBanner" class="approval-banner hidden" style="margin-top:14px;">
        Waiting for approval on the phone before sending files…
      </div>

      <div id="queueContainer" class="hidden" style="margin-top:18px;">
        <div class="queue-header">
          <h3>Files</h3>
          <button id="clearDoneBtn" class="btn btn-secondary" type="button">Clear finished</button>
        </div>
        <div id="queueList" class="queue-list"></div>
      </div>
    </section>

    <section id="downloadPanel" class="card hidden">
      <div class="queue-header">
        <h3>Available from phone</h3>
        <button id="refreshOutgoingBtn" class="btn btn-secondary" type="button">Refresh</button>
      </div>
      <div id="outgoingList" class="queue-list"></div>
      <div id="outgoingEmpty" class="empty-state hidden">
        No files are shared from the phone yet. Open the <strong>Send</strong> tab on the phone and tap <strong>Add files</strong>.
      </div>
    </section>
  </div>

  <footer>Offline local network transfer &bull; Version 1</footer>
</div>

<script>
(function() {
  var state = {
    trusted: ${if (trusted) "true" else "false"},
    askBeforeAccepting: ${if (askBeforeAccepting) "true" else "false"},
    lockoutMs: $lockoutRemainingMs,
    queue: [],
    uploading: false,
    nextId: 1,
    activeTab: 'upload'
  };

  var pinSection = document.getElementById('pinSection');
  var portalSection = document.getElementById('portalSection');
  var tabUpload = document.getElementById('tabUpload');
  var tabDownload = document.getElementById('tabDownload');
  var uploadPanel = document.getElementById('uploadPanel');
  var downloadPanel = document.getElementById('downloadPanel');
  var outgoingList = document.getElementById('outgoingList');
  var outgoingEmpty = document.getElementById('outgoingEmpty');
  var refreshOutgoingBtn = document.getElementById('refreshOutgoingBtn');
  var pinInput = document.getElementById('pinInput');
  var pinSubmit = document.getElementById('pinSubmit');
  var pinError = document.getElementById('pinError');
  var dropzone = document.getElementById('dropzone');
  var chooseBtn = document.getElementById('chooseBtn');
  var fileInput = document.getElementById('fileInput');
  var queueContainer = document.getElementById('queueContainer');
  var queueList = document.getElementById('queueList');
  var clearDoneBtn = document.getElementById('clearDoneBtn');
  var approvalBanner = document.getElementById('approvalBanner');
  var lockoutTimer = null;

  function formatBytes(bytes) {
    if (!bytes || bytes < 0) return '0 B';
    if (bytes < 1024) return bytes + ' B';
    var units = ['KB','MB','GB','TB'];
    var v = bytes;
    var i = -1;
    do { v /= 1024; i++; } while (v >= 1024 && i < units.length - 1);
    return (v >= 100 ? v.toFixed(0) : v >= 10 ? v.toFixed(1) : v.toFixed(2)) + ' ' + units[i];
  }

  function formatCountdown(ms) {
    var s = Math.max(0, Math.ceil(ms / 1000));
    var m = Math.floor(s / 60);
    var r = s % 60;
    return m + ':' + (r < 10 ? '0' : '') + r;
  }

  function applyTheme(t) {
    if (!t) return;
    if (t.accent) document.documentElement.style.setProperty('--accent', t.accent);
    if (t.onAccent) document.documentElement.style.setProperty('--on-accent', t.onAccent);
    if (t.themeMode) document.documentElement.setAttribute('data-theme', t.themeMode);
  }

  function showPinError(msg) {
    if (!msg) {
      pinError.classList.add('hidden');
      pinError.textContent = '';
    } else {
      pinError.textContent = msg;
      pinError.classList.remove('hidden');
    }
  }

  function startLockoutCountdown(ms) {
    state.lockoutMs = ms;
    if (lockoutTimer) clearInterval(lockoutTimer);
    function tick() {
      if (state.lockoutMs <= 0) {
        clearInterval(lockoutTimer);
        lockoutTimer = null;
        pinSubmit.disabled = false;
        pinInput.disabled = false;
        showPinError('');
        return;
      }
      pinSubmit.disabled = true;
      pinInput.disabled = true;
      showPinError('Too many wrong PINs. Wait ' + formatCountdown(state.lockoutMs) + ' or create a new PIN on the phone.');
      state.lockoutMs -= 1000;
    }
    tick();
    lockoutTimer = setInterval(tick, 1000);
  }

  function switchTab(name) {
    state.activeTab = name;
    var isUpload = name === 'upload';
    tabUpload.classList.toggle('active', isUpload);
    tabDownload.classList.toggle('active', !isUpload);
    tabUpload.setAttribute('aria-selected', isUpload ? 'true' : 'false');
    tabDownload.setAttribute('aria-selected', isUpload ? 'false' : 'true');
    uploadPanel.classList.toggle('hidden', !isUpload);
    downloadPanel.classList.toggle('hidden', isUpload);
    if (!isUpload && state.trusted) {
      loadOutgoingFiles();
    }
  }

  tabUpload.addEventListener('click', function() { switchTab('upload'); });
  tabDownload.addEventListener('click', function() { switchTab('download'); });
  refreshOutgoingBtn.addEventListener('click', loadOutgoingFiles);

  function setTrusted(val) {
    state.trusted = val;
    if (val) {
      pinSection.classList.add('hidden');
      portalSection.classList.remove('hidden');
      showPinError('');
      if (state.activeTab === 'download') loadOutgoingFiles();
    } else {
      portalSection.classList.add('hidden');
      pinSection.classList.remove('hidden');
    }
  }

  function loadOutgoingFiles() {
    var xhr = new XMLHttpRequest();
    xhr.open('GET', '/api/outgoing', true);
    xhr.onload = function() {
      if (xhr.status === 403) {
        setTrusted(false);
        return;
      }
      if (xhr.status !== 200) return;
      var data = {};
      try { data = JSON.parse(xhr.responseText || '{}'); } catch (e) {}
      var files = data.files || [];
      outgoingList.innerHTML = '';
      if (!files.length) {
        outgoingEmpty.classList.remove('hidden');
        return;
      }
      outgoingEmpty.classList.add('hidden');
      files.forEach(function(f) {
        var row = document.createElement('div');
        row.className = 'file-item';

        var top = document.createElement('div');
        top.className = 'file-top';

        var info = document.createElement('div');
        var nameEl = document.createElement('div');
        nameEl.className = 'file-name';
        nameEl.textContent = f.name || 'file';
        var metaEl = document.createElement('div');
        metaEl.className = 'file-meta';
        metaEl.textContent = formatBytes(f.sizeBytes || 0);
        info.appendChild(nameEl);
        info.appendChild(metaEl);

        var dl = document.createElement('a');
        dl.className = 'btn btn-download';
        dl.href = '/download?id=' + encodeURIComponent(f.id || '');
        dl.setAttribute('download', f.name || 'file');
        dl.textContent = 'Download';

        top.appendChild(info);
        top.appendChild(dl);
        row.appendChild(top);
        outgoingList.appendChild(row);
      });
    };
    xhr.send();
  }

  if (state.lockoutMs > 0) {
    startLockoutCountdown(state.lockoutMs);
  }

  function refreshThemeAndStatus() {
    var xhr = new XMLHttpRequest();
    xhr.open('GET', '/api/status', true);
    xhr.onload = function() {
      if (xhr.status === 200) {
        try {
          var data = JSON.parse(xhr.responseText);
          applyTheme(data.theme);
          state.askBeforeAccepting = !!data.askBeforeAccepting;
          setTrusted(!!data.trusted);
          if (!data.trusted && data.lockoutRemainingMs > 0) {
            startLockoutCountdown(data.lockoutRemainingMs);
          } else if (data.trusted && state.activeTab === 'download') {
            loadOutgoingFiles();
          }
        } catch (e) {}
      }
    };
    xhr.send();
  }

  window.addEventListener('focus', refreshThemeAndStatus);

  pinInput.addEventListener('input', function() {
    pinInput.value = pinInput.value.replace(/\D/g, '').slice(0, 6);
  });

  pinInput.addEventListener('keydown', function(e) {
    if (e.key === 'Enter') submitPin();
  });

  pinSubmit.addEventListener('click', submitPin);

  function submitPin() {
    var pin = pinInput.value.trim();
    if (pin.length !== 6) {
      showPinError('Please enter all 6 digits.');
      return;
    }
    pinSubmit.disabled = true;
    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/pin', true);
    xhr.setRequestHeader('Content-Type', 'application/json');
    xhr.onload = function() {
      pinSubmit.disabled = false;
      var data = {};
      try { data = JSON.parse(xhr.responseText || '{}'); } catch (e) {}
      if (xhr.status === 200 && data.trusted) {
        pinInput.value = '';
        setTrusted(true);
      } else if (xhr.status === 429) {
        startLockoutCountdown(data.lockoutRemainingMs || 300000);
      } else {
        showPinError(data.error || 'That PIN did not match.');
      }
    };
    xhr.onerror = function() {
      pinSubmit.disabled = false;
      showPinError('Could not reach the phone. Check that you are on the same Wi-Fi.');
    };
    xhr.send(JSON.stringify({ pin: pin }));
  }

  chooseBtn.addEventListener('click', function(e) {
    e.stopPropagation();
    fileInput.click();
  });
  dropzone.addEventListener('click', function() {
    fileInput.click();
  });
  dropzone.addEventListener('keydown', function(e) {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      fileInput.click();
    }
  });

  ['dragenter','dragover'].forEach(function(evt) {
    dropzone.addEventListener(evt, function(e) {
      e.preventDefault();
      e.stopPropagation();
      dropzone.classList.add('dragover');
    });
  });
  ['dragleave','drop'].forEach(function(evt) {
    dropzone.addEventListener(evt, function(e) {
      e.preventDefault();
      e.stopPropagation();
      dropzone.classList.remove('dragover');
    });
  });
  dropzone.addEventListener('drop', function(e) {
    if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length) {
      enqueueFiles(e.dataTransfer.files);
    }
  });
  fileInput.addEventListener('change', function() {
    if (fileInput.files && fileInput.files.length) {
      enqueueFiles(fileInput.files);
      fileInput.value = '';
    }
  });

  clearDoneBtn.addEventListener('click', function() {
    state.queue = state.queue.filter(function(item) {
      return item.status !== 'done';
    });
    renderQueue();
  });

  function enqueueFiles(fileList) {
    var files = Array.prototype.slice.call(fileList);
    if (!files.length) return;
    var batchId = 'b_' + Date.now() + '_' + Math.random().toString(16).slice(2, 8);
    var totalBytes = 0;
    var items = files.map(function(f) {
      totalBytes += f.size;
      return {
        id: state.nextId++,
        file: f,
        batchId: batchId,
        batchApproved: !state.askBeforeAccepting,
        batchChecked: !state.askBeforeAccepting,
        status: 'queued',
        loaded: 0,
        speed: 0,
        error: '',
        savedName: '',
        xhr: null
      };
    });
    state.queue = state.queue.concat(items);
    renderQueue();

    if (state.askBeforeAccepting) {
      requestBatchApproval(batchId, files.length, totalBytes, items);
    } else {
      processNext();
    }
  }

  function requestBatchApproval(batchId, fileCount, totalBytes, items) {
    approvalBanner.classList.remove('hidden');
    approvalBanner.textContent = 'Waiting for approval on the phone for ' + fileCount + ' file(s)…';
    items.forEach(function(it) { it.status = 'waiting'; });
    renderQueue();

    var xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/request-batch', true);
    xhr.setRequestHeader('Content-Type', 'application/json');
    xhr.onload = function() {
      if (xhr.status === 403) {
        approvalBanner.classList.add('hidden');
        setTrusted(false);
        return;
      }
      var data = {};
      try { data = JSON.parse(xhr.responseText || '{}'); } catch (e) {}
      if (data.status === 'approved') {
        approvalBanner.classList.add('hidden');
        items.forEach(function(it) {
          it.batchApproved = true;
          it.batchChecked = true;
          if (it.status === 'waiting') it.status = 'queued';
        });
        renderQueue();
        processNext();
      } else if (data.status === 'declined') {
        approvalBanner.classList.add('hidden');
        items.forEach(function(it) {
          it.batchApproved = false;
          it.batchChecked = true;
          it.status = 'error';
          it.error = 'Declined on the phone.';
        });
        renderQueue();
      } else {
        pollBatch(batchId, items);
      }
    };
    xhr.onerror = function() {
      approvalBanner.classList.add('hidden');
      items.forEach(function(it) {
        it.status = 'error';
        it.error = 'Lost connection while asking the phone.';
      });
      renderQueue();
    };
    xhr.send(JSON.stringify({ batchId: batchId, fileCount: fileCount, totalBytes: totalBytes }));
  }

  function pollBatch(batchId, items) {
    setTimeout(function() {
      var xhr = new XMLHttpRequest();
      xhr.open('GET', '/api/batch-status?id=' + encodeURIComponent(batchId), true);
      xhr.onload = function() {
        var data = {};
        try { data = JSON.parse(xhr.responseText || '{}'); } catch (e) {}
        if (data.status === 'approved') {
          approvalBanner.classList.add('hidden');
          items.forEach(function(it) {
            it.batchApproved = true;
            it.batchChecked = true;
            if (it.status === 'waiting') it.status = 'queued';
          });
          renderQueue();
          processNext();
        } else if (data.status === 'declined') {
          approvalBanner.classList.add('hidden');
          items.forEach(function(it) {
            it.batchApproved = false;
            it.batchChecked = true;
            it.status = 'error';
            it.error = 'Declined on the phone.';
          });
          renderQueue();
        } else {
          pollBatch(batchId, items);
        }
      };
      xhr.onerror = function() {
        approvalBanner.classList.add('hidden');
        items.forEach(function(it) {
          it.status = 'error';
          it.error = 'Connection lost while waiting for approval.';
        });
        renderQueue();
      };
      xhr.send();
    }, 900);
  }

  function processNext() {
    if (state.uploading) return;
    var next = state.queue.find(function(it) { return it.status === 'queued' && it.batchApproved; });
    if (!next) return;
    uploadItem(next);
  }

  function uploadItem(item) {
    state.uploading = true;
    item.status = 'uploading';
    item.loaded = 0;
    item.speed = 0;
    item.error = '';
    renderQueue();

    var startedAt = Date.now();
    var lastTime = startedAt;
    var lastLoaded = 0;

    var url = '/upload?name=' + encodeURIComponent(item.file.name) +
      '&size=' + encodeURIComponent(item.file.size) +
      '&batch=' + encodeURIComponent(item.batchId);

    var xhr = new XMLHttpRequest();
    item.xhr = xhr;
    xhr.open('POST', url, true);
    xhr.setRequestHeader('Content-Type', 'application/octet-stream');

    xhr.upload.onprogress = function(e) {
      if (!e.lengthComputable) return;
      item.loaded = e.loaded;
      var now = Date.now();
      var dt = (now - lastTime) / 1000;
      if (dt >= 0.25) {
        item.speed = Math.max(0, (e.loaded - lastLoaded) / dt);
        lastLoaded = e.loaded;
        lastTime = now;
      }
      renderItemProgress(item);
    };

    xhr.onload = function() {
      item.xhr = null;
      state.uploading = false;
      var data = {};
      try { data = JSON.parse(xhr.responseText || '{}'); } catch (e) {}
      if (xhr.status === 200) {
        item.status = 'done';
        item.loaded = item.file.size;
        item.savedName = data.savedName || item.file.name;
      } else if (xhr.status === 403) {
        item.status = 'error';
        item.error = data.error || 'This browser is no longer trusted. Enter the PIN again.';
        setTrusted(false);
      } else {
        item.status = 'error';
        item.error = data.error || 'Upload failed (' + xhr.status + ').';
      }
      renderQueue();
      processNext();
    };

    xhr.onerror = function() {
      item.xhr = null;
      state.uploading = false;
      item.status = 'error';
      item.error = 'Network connection dropped before finishing.';
      renderQueue();
      processNext();
    };

    xhr.onabort = function() {
      item.xhr = null;
      state.uploading = false;
      item.status = 'canceled';
      item.error = 'Canceled.';
      renderQueue();
      processNext();
    };

    xhr.send(item.file);
  }

  function renderItemProgress(item) {
    var fill = document.getElementById('fill_' + item.id);
    var statusEl = document.getElementById('status_' + item.id);
    if (!fill || !statusEl) return;
    var pct = item.file.size > 0 ? Math.min(100, (item.loaded / item.file.size) * 100) : 0;
    fill.style.width = pct.toFixed(1) + '%';
    var speedText = item.speed > 0 ? ' • ' + formatBytes(item.speed) + '/s' : '';
    statusEl.textContent = formatBytes(item.loaded) + ' / ' + formatBytes(item.file.size) + ' (' + pct.toFixed(0) + '%)' + speedText;
  }

  function renderQueue() {
    if (!state.queue.length) {
      queueContainer.classList.add('hidden');
      queueList.innerHTML = '';
      return;
    }
    queueContainer.classList.remove('hidden');
    queueList.innerHTML = '';

    state.queue.forEach(function(item) {
      var row = document.createElement('div');
      row.className = 'file-item';

      var top = document.createElement('div');
      top.className = 'file-top';

      var info = document.createElement('div');
      var nameEl = document.createElement('div');
      nameEl.className = 'file-name';
      nameEl.textContent = item.savedName || item.file.name;
      var metaEl = document.createElement('div');
      metaEl.className = 'file-meta';
      metaEl.textContent = formatBytes(item.file.size);
      info.appendChild(nameEl);
      info.appendChild(metaEl);

      var actions = document.createElement('div');
      if (item.status === 'uploading' || item.status === 'queued') {
        var cancelBtn = document.createElement('button');
        cancelBtn.type = 'button';
        cancelBtn.className = 'btn-danger';
        cancelBtn.textContent = 'Cancel';
        cancelBtn.addEventListener('click', function() {
          if (item.xhr) {
            item.xhr.abort();
          } else {
            item.status = 'canceled';
            item.error = 'Canceled.';
            renderQueue();
          }
        });
        actions.appendChild(cancelBtn);
      } else if (item.status === 'error' || item.status === 'canceled') {
        var retryBtn = document.createElement('button');
        retryBtn.type = 'button';
        retryBtn.className = 'btn btn-secondary';
        retryBtn.textContent = 'Retry';
        retryBtn.addEventListener('click', function() {
          if (!item.batchApproved && state.askBeforeAccepting) {
            var bId = 'b_' + Date.now() + '_' + Math.random().toString(16).slice(2, 6);
            item.batchId = bId;
            requestBatchApproval(bId, 1, item.file.size, [item]);
          } else {
            item.batchApproved = true;
            item.status = 'queued';
            item.error = '';
            renderQueue();
            processNext();
          }
        });
        actions.appendChild(retryBtn);
      }

      top.appendChild(info);
      top.appendChild(actions);

      var track = document.createElement('div');
      track.className = 'progress-track';
      var fill = document.createElement('div');
      fill.id = 'fill_' + item.id;
      fill.className = 'progress-fill' +
        (item.status === 'done' ? ' done' : (item.status === 'error' || item.status === 'canceled') ? ' err' : '');
      var pct = item.file.size > 0 ? Math.min(100, (item.loaded / item.file.size) * 100) : (item.status === 'done' ? 100 : 0);
      fill.style.width = pct.toFixed(1) + '%';
      track.appendChild(fill);

      var bottom = document.createElement('div');
      bottom.className = 'file-bottom';
      var statusEl = document.createElement('span');
      statusEl.id = 'status_' + item.id;
      if (item.status === 'done') {
        statusEl.className = 'status-ok';
        statusEl.textContent = 'Saved to phone';
      } else if (item.status === 'error' || item.status === 'canceled') {
        statusEl.className = 'status-err';
        statusEl.textContent = item.error || 'Failed.';
      } else if (item.status === 'waiting') {
        statusEl.textContent = 'Waiting for phone approval…';
      } else if (item.status === 'queued') {
        statusEl.textContent = 'Queued…';
      } else {
        var spd = item.speed > 0 ? ' • ' + formatBytes(item.speed) + '/s' : '';
        statusEl.textContent = formatBytes(item.loaded) + ' / ' + formatBytes(item.file.size) + ' (' + pct.toFixed(0) + '%)' + spd;
      }
      bottom.appendChild(statusEl);

      row.appendChild(top);
      row.appendChild(track);
      row.appendChild(bottom);
      queueList.appendChild(row);
    });
  }
})();
</script>
</body>
</html>"""
    }
}

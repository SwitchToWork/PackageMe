/* PackageMe — UI. Plain JavaScript, no framework, no build step.
   Talks to the Java side through window.PackageMe; when that is missing (opened in a normal
   browser) a small mock stands in, so the whole interface can be tried on a desktop. */
'use strict';

/* ================= storage ================= */
const LS = {
  get(k, d) { try { const v = localStorage.getItem('packageme.' + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('packageme.' + k, JSON.stringify(v)); return true; } catch (e) { return false; } }
};

/* ================= helpers ================= */
const $ = s => document.querySelector(s);
const $$ = s => Array.from(document.querySelectorAll(s));
function esc(s) { return (s == null ? '' : String(s)).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';'); }
function fmtSize(b) { b = Number(b) || 0; if (b < 1024) return b + ' B'; if (b < 1048576) return (b / 1024).toFixed(1) + ' KB'; if (b < 1073741824) return (b / 1048576).toFixed(1) + ' MB'; return (b / 1073741824).toFixed(2) + ' GB'; }
function tAgo(ts) { const s = (Date.now() - ts) / 1000; if (s < 60) return 'just now'; if (s < 3600) return Math.floor(s / 60) + 'm ago'; if (s < 86400) return Math.floor(s / 3600) + 'h ago'; return Math.floor(s / 86400) + 'd ago'; }
function uid() { return 'j' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6); }
function toast(msg) {
  const box = $('#toasts'); if (!box) return;
  box.querySelectorAll('.toast').forEach(t => t.remove());
  const t = document.createElement('div'); t.className = 'toast'; t.textContent = msg; box.appendChild(t);
  requestAnimationFrame(() => t.classList.add('show'));
  setTimeout(() => { t.classList.remove('show'); setTimeout(() => t.remove(), 300); }, 2600);
}
function spinner(sm) { return '<div class="spinwrap' + (sm ? ' sm' : '') + '"><div class="spinner"></div></div>'; }
const view = () => $('#view');

const SVG = {
  star: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2.6l2.9 5.9 6.5.9-4.7 4.6 1.1 6.5-5.8-3-5.8 3 1.1-6.5L2.6 9.4l6.5-.9z"/></svg>',
  chev: '<svg class="chev" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"/></svg>',
  check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>',
  x: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>',
  arrow: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="5" y1="12" x2="19" y2="12"/><polyline points="13 6 19 12 13 18"/></svg>',
  link: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-1 1"/><path d="M14 11a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l1-1"/></svg>',
  package: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 8l-9-5-9 5 9 5 9-5z"/><path d="M3 8v8l9 5 9-5V8"/><line x1="12" y1="13" x2="12" y2="21"/></svg>',
  file: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v10"/><polyline points="7.5 10 12 14.5 16.5 10"/><line x1="5" y1="19" x2="19" y2="19"/></svg>',
  info: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><line x1="12" y1="11" x2="12" y2="16"/><line x1="12" y1="8" x2="12.01" y2="8"/></svg>',
  warn: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" style="flex-shrink:0"><path d="M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>',
  chevL: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 18 9 12 15 6"/></svg>',
  heart: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 21s-7.5-4.6-9.4-9A5.3 5.3 0 0 1 12 6.6 5.3 5.3 0 0 1 21.4 12C19.5 16.4 12 21 12 21z"/></svg>',
  tg: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M21.9 4.3 18.6 20c-.2 1.1-.9 1.3-1.8.8l-4.9-3.6-2.4 2.3c-.3.3-.5.5-1 .5l.4-5 9.1-8.2c.4-.4-.1-.6-.6-.2L6.1 13.4l-4.8-1.5c-1-.3-1.1-1 .2-1.5l18.9-7.3c.9-.3 1.6.2 1.5 1.2z"/></svg>',
  gh: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 .5C5.7.5.5 5.7.5 12c0 5.1 3.3 9.4 7.9 10.9.6.1.8-.2.8-.6v-2c-3.2.7-3.9-1.5-3.9-1.5-.5-1.3-1.3-1.7-1.3-1.7-1-.7.1-.7.1-.7 1.2.1 1.8 1.2 1.8 1.2 1 1.8 2.7 1.3 3.4 1 .1-.8.4-1.3.7-1.6-2.6-.3-5.3-1.3-5.3-5.8 0-1.3.5-2.3 1.2-3.1-.1-.3-.5-1.5.1-3.1 0 0 1-.3 3.3 1.2a11.4 11.4 0 0 1 6 0C17.6 4.7 18.6 5 18.6 5c.6 1.6.2 2.8.1 3.1.8.8 1.2 1.8 1.2 3.1 0 4.5-2.7 5.5-5.3 5.8.4.4.8 1.1.8 2.2v3.3c0 .4.2.7.8.6 4.6-1.5 7.9-5.8 7.9-10.9C23.5 5.7 18.3.5 12 .5z"/></svg>'
};

/* ================= native bridge (with a browser mock) ================= */
const MOCK = !window.PackageMe;
const BR = window.PackageMe || (function () {
  /* desktop preview: fake data, real flow */
  const fire = (o, ms) => setTimeout(() => window.packageme && window.packageme.event(o), ms || 0);
  const sample = {
    pkg: 'org.example.notes', label: 'Notes', versionName: '2.4.0', versionCode: 240, minSdk: 26, targetSdk: 34, icon: '',
    sharedUid: '', debuggable: false, source: 'notes.apks', size: 18200000, kind: 'update',
    perms: ['android.permission.INTERNET', 'android.permission.POST_NOTIFICATIONS', 'android.permission.CAMERA'],
    sigs: ['a1'], installed: { versionName: '2.3.1', versionCode: 231, sig: 'match', system: false },
    apks: [
      { name: 'base.apk', size: 14200000, sel: true, path: '/mock/base.apk', reason: '', split: false },
      { name: 'split_config.arm64_v8a.apk', size: 3200000, sel: true, path: '/mock/a.apk', reason: '', split: true },
      { name: 'split_config.x86_64.apk', size: 3400000, sel: false, path: '/mock/b.apk', reason: 'other CPU', split: true },
      { name: 'split_config.xxhdpi.apk', size: 800000, sel: true, path: '/mock/c.apk', reason: '', split: true }
    ], obbs: []
  };
  return {
    ready() { }, 
    setVtKey() { },
    diag(id) { setTimeout(() => window.packageme.event({ t: 'diag', id: id, ok: true, body: 'preview' }), 200); },
    secCheck(id, pkg) {
      const bad = /bad/.test(pkg);
      fire({ t: 'secResult', id: id, ok: true, pkg: pkg,
        hashes: { sha256: 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855', md5: 'd41d8cd98f00b204e9800998ecf8427e' },
        vt: { malicious: bad ? 3 : 0, total: 70, engines: [] } }, 500);
    },
    info() { return JSON.stringify({ sdk: 34, release: '14', brand: 'Preview', model: 'Browser', abi: 'arm64-v8a', version: '1.0', canInstall: true }); },
    auth() { return JSON.stringify({ shizuku: { lib: true, running: false, granted: false, installed: false }, root: 'unknown', dhizuku: false, canInstall: true, isDefault: false }); },
    cacheImage(id, url) { setTimeout(() => window.packageme.event({ t: 'img', id: id, ok: true, uri: 'content://preview/hof-1.png' }), 150); },
    setDefaultPrivileged(id) { setTimeout(() => window.packageme.event({ t: 'defSet', id: id, ok: true, msg: '' }), 300); },
    profileFetch(id, url) { setTimeout(() => window.packageme.event({ t: 'profile', id: id, ok: true, title: 'Preview', desc: 'Preview profile', image: 'https://example.invalid/p.png' }), 150); },
    hofRefresh(id, cached) { setTimeout(() => window.packageme.event({ t: 'hofData', id: id, ok: true, body: cached }), 150); },
    hofForceRefresh(id, cached) { setTimeout(() => window.packageme.event({ t: 'hofData', id: id, ok: true, body: cached }), 150); },
    hofPull(id) { setTimeout(() => window.packageme.event({ t: 'hofPull', id: id, ok: true, body: '' }), 200); },
    hofPush(id) { setTimeout(() => window.packageme.event({ t: 'hofPush', id: id, ok: true }), 400); },
    fetchText(id, url) {
      const gh = /github\.com\/([^\/?#]+)/.exec(url), tg = /t\.me\/([^\/?#]+)/.exec(url);
      const who = gh ? gh[1] : (tg ? tg[1] : '');
      const img = gh ? ('https://github.com/' + who + '.png') : ('https://t.me/i/userpic/320/' + who + '.jpg');
      fire({ t: 'text', id: id, ok: true,
        body: '<html><head><meta property="og:title" content="' + who + '">' +
              '<meta property="og:description" content="Preview profile for ' + who + '">' +
              '<meta property="og:image" content="' + img + '"></head></html>' }, 300);
    },
    checkRoot() { fire({ t: 'root', ok: true }, 900); }, shizukuRequest() { }, pick() { fire({ t: 'analyzing', src: 'picker' }, 50); fire({ t: 'analyzed', src: 'picker', groups: [sample] }, 900); },
    install(j) { const o = JSON.parse(j); [10, 35, 60, 85, 96].forEach((p, i) => fire({ t: 'progress', id: o.id, stage: 'write', pct: p, msg: i < 3 ? 'Copying' : 'Installing' }, 400 + i * 450)); fire({ t: 'result', id: o.id, pkg: o.pkg, label: o.label, ok: true, code: 'OK', msg: 'Installed' }, 3000); },
    cancel() { }, discard() { }, uninstall(j) { const o = JSON.parse(j); fire({ t: 'uninstalled', pkg: o.pkg, ok: true, code: 'OK', msg: '' }, 700); },
    appAction(j) { const o = JSON.parse(j); fire({ t: 'appAction', action: o.action, pkg: o.pkg, ok: true, code: 'OK', msg: '' }, 600); },
    listApps() { const l = []; for (let i = 0; i < 40; i++) l.push({ pkg: 'org.example.app' + i, label: ['Notes', 'Camera', 'Clock', 'Maps', 'Files', 'Music', 'Weather', 'Mail'][i % 8] + (i > 7 ? ' ' + i : ''), v: '1.' + i, sys: i % 5 === 0, on: i % 11 !== 0 }); fire({ t: 'apps', list: l }, 400); },
    icon() { return ''; },
    openLsposed() { toast('Opening LSPosed (preview)'); },
    sigInfo(p) { setTimeout(() => { window.packageme.event({ t: 'sigInfo', pkg: p, sigs: ['9F:2A:11:3C:0D:55:7E:12:44:8B:6C:01:9A:33:2F:80:1C:5D:6E:77:22:91:AB:4C:3D:5E:6F:70:81:92:A3:B4'] }); }, 150); },
    exportLog() { window.packageme.event({ t: 'info', msg: 'Log saved to /preview/packageme-log.txt' }); },
    fetchJson(id, url) { setTimeout(() => { const body = JSON.stringify([{ tag_name: 'v1.5.0', name: 'PackageMe 1.5.0', draft: false, prerelease: false, body: 'Centre card, debloater fixes and automatic updates.', assets: [{ name: 'PackageMe-1.5.0.apk', size: 2176000, browser_download_url: 'https://example.invalid/PackageMe-1.5.0.apk' }] }]); window.packageme.event({ t: 'http', id: id, ok: true, body: body }); }, 200); },
    http(p, m, b) { setTimeout(() => { window.packageme.event({ t: 'http', ok: true, body: JSON.stringify([
      { tag_name: 'v1.5.0', name: 'PackageMe 1.5.0', draft: false, prerelease: false,
        body: 'Centre card, debloater fixes and automatic updates.',
        assets: [{ name: 'PackageMe-1.5.0.apk', size: 2176000, browser_download_url: 'https://example.invalid/PackageMe-1.5.0.apk' }] }
    ]) }); }, 200); },
    adbFind() { setTimeout(() => { window.packageme.event({ t: 'adbPorts', connect: 37123, pairing: 40555, host: '127.0.0.1' }); }, 400); },
    adbConnectTls(h, p) { setTimeout(() => { window.packageme.event({ t: 'adbState', ok: false, msg: 'TLS handshake failed (pairing needed)' }); }, 400); },
    pairPrompt(h, p, a) { if (a && p) window.packageme.event({ t: 'info', msg: 'Pairing prompt for ' + h + ':' + p }); },
    adbDaemon(on, h, p, tls) { setTimeout(() => { window.packageme.event({ t: 'adbState', ok: on, msg: on ? (h + ':' + p) : 'Disconnected' }); }, 300); },
    adbConnect(h, p) { setTimeout(() => { window.packageme.event({ t: 'adbState', ok: true, msg: h + ':' + p }); }, 400); },
    adbState() { setTimeout(() => { window.packageme.event({ t: 'adbState', ok: false, msg: 'Not connected' }); }, 100); },
    adbDisconnect() { window.packageme.event({ t: 'adbState', ok: false, msg: 'Disconnected' }); },
    setAsks(on) { window.packageme.event({ t: 'info', msg: 'ASKS bypass ' + (on ? 'on' : 'off') + ' — reboot to be sure' }); },
    asksState() { window.packageme.event({ t: 'asksState', samsung: true, prop: 'true', on: false }); },
    rootBypass(w, on) { window.packageme.event({ t: 'info', msg: 'Applied — no reboot needed' }); },
    saveHookConfig(j) { window.packageme.event({ t: 'info', msg: 'Core Patch settings saved' }); },
    moduleState() { setTimeout(() => { window.packageme.event({ t: 'moduleState', lsposed: true, magisk: true, active: false, hook: '', module: '' }); }, 150); },
    setDefaultInstaller() { toast('Chooser (preview)'); },
    openAppDefaults() { toast('App settings (preview)'); },
    openModule() { toast('Module manager (preview)'); },
    shareApk() { toast('Preparing the APK…'); },
    backupApk() { window.packageme.event({ t: 'info', msg: 'Saved to /preview/backups' }); },
    perms(p) { setTimeout(() => { window.packageme.event({ t: 'perms', pkg: p, list: [{ p: 'android.permission.INTERNET', on: true }, { p: 'android.permission.CAMERA', on: false }] }); }, 150); },
    dual() { setTimeout(() => { window.packageme.event({ t: 'dualDone', ok: true, pkg: 'com.example.clone' }); }, 200); },
    debloat() { setTimeout(() => { window.packageme.event({ t: 'debloat', list: [
      { pkg:'com.google.android.apps.photos', label:'Photos', sys:true, on:true, r:'R', l:'Google', d:'Google Photos. Safe to remove if you use another gallery.' },
      { pkg:'com.samsung.android.bixby.agent', label:'Bixby Voice', sys:true, on:true, r:'A', l:'Oem', d:'Samsung voice assistant. Safe to remove, some Bixby features stop working.' },
      { pkg:'com.android.chrome', label:'Chrome', sys:true, on:true, r:'E', l:'Aosp', d:'System browser. Removing it can break in-app web views that rely on it.' },
      { pkg:'com.miui.analytics', label:'MIUI Analytics', sys:true, on:false, r:'R', l:'Oem', d:'Telemetry service. Safe to remove.' },
      { pkg:'com.google.android.gms', label:'Google Play services', sys:true, on:true, r:'U', l:'Google', d:'Core Google services. Removing it breaks most apps on the phone.' }
    ]}); }, 200); },
    debloatRefresh() { setTimeout(() => { window.packageme.event({ t: 'debloatRefreshed', ok: true, count: 5399 }); }, 400); },
    debloatRun(p, a, m) { setTimeout(() => { window.packageme.event({ t: 'debloatDone', pkg: p, action: a, ok: true, msg: '' }); }, 300); },
    icons(j) { setTimeout(() => { try { const a = JSON.parse(j), m = {}; const px = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=='; a.forEach(p => m[p] = px); window.packageme.event({ t: 'icons', map: m }); } catch (e) { } }, 120); }, launch() { toast('Launch (preview)'); }, appInfo() { }, requestInstallPermission() { }, openDefaultApps() { },
    theme() { }, systemAccent() { return '#0A84FF'; }, readLog() { return '07-12 10:04:11  install org.example.notes via Root (4 file(s))\n07-12 10:04:15  OK   org.example.notes OK Installed\n'; },
    setIcon(t) { window.__icon = t; },
    openLink(u) { window.__link = u; toast('Open ' + u); },
    cloneName(p) { const s = String(p || 'org.example.app'); return JSON.stringify({ name: s.slice(0, s.length - 3) + 'aab', pkg: s }); },
    unlock(id) { fire({ t: 'unlock', id: id, ok: true }, 300); },
    cloneSelfTest() { fire({ t: 'cloneTest', ok: true, expected: 'com.packageme.installer.aab', readBack: 'com.packageme.installer.aab', size: 779745 }, 900); },
    clearLog() { }, setNet() { }, downloadLink(u) { fire({ t: 'analyzing', src: 'link' }, 20); [20, 55, 90].forEach((x, i) => fire({ t: 'dlprogress', pct: x, done: x * 1e5, total: 1e7 }, 300 + i * 300)); fire({ t: 'analyzed', src: 'link', groups: [sample] }, 1400); }, cancelDownload() { }, fetchJson(id, u) { setTimeout(() => window.packageme.event({ t: 'http', id, ok: true, body: JSON.stringify([{ tag_name: 'v1.1.0', name: 'PackageMe 1.1', prerelease: false, draft: false, body: 'Faster installs.\n- Fixed splits', assets: [{ name: 'PackageMe.apk', size: 4200000, browser_download_url: 'https://github.com/x/y/releases/download/v1.1.0/a.apk' }] }]) }), 500); }, clip() { return 'https://example.com/app.apk'; }, reboot() { toast('Reboot (preview)'); }, copy(t) { try { navigator.clipboard.writeText(t); } catch (e) { } }, share() { }, hide() { toast('Moved to background (preview)'); }, quit() { }
  };
})();
function jget(fn, d) { try { return JSON.parse(BR[fn]() || '{}'); } catch (e) { return d || {}; } }

/* ================= settings & profiles ================= */
const DEFAULT_PROFILE = {
  id: 'default', name: 'Default', mode: 'inherit', installMode: 'inherit', installer: '',
  replace: true, downgrade: false, testOnly: false, grantAll: false, allUsers: false, userId: 0,
  bypassTarget: false, reason: 0, dexopt: '', deleteSource: true, deleteOriginal: false, splitMode: 'smart', blkPolicy: 'ask', sigPolicy: 'warn', noRing: true, sigCheck: true, confirmDowngrade: true
};
function profiles() {
  let p = LS.get('profiles', null);
  if (!Array.isArray(p) || !p.length) { p = [Object.assign({}, DEFAULT_PROFILE)]; LS.set('profiles', p); }
  return p;
}
function saveProfiles(p) { LS.set('profiles', p); }
function activeProfile() { const id = LS.get('activeProfile', 'default'); const ps = profiles(); return Object.assign({}, DEFAULT_PROFILE, ps.find(x => x.id === id) || ps[0]); }
function blk() { return Object.assign({ on: true, pkgs: [], uids: [] }, LS.get('blk', {})); }

const MODES = {
  auto: { name: 'Automatic', sub: 'Shizuku first, then Root' },
  root: { name: 'Root', sub: 'Full control. Needs a root manager to allow this app' },
  shizuku: { name: 'Shizuku', sub: 'Shell or root rights through the Shizuku service' },
  adb: { name: 'Wireless debugging', sub: 'Talk to this phone’s own adb daemon — no root needed' },
  dhizuku: { name: 'Dhizuku', sub: 'Device-owner delegation — not in this build' },
};
const INSTALL_MODES = {
  dialog: { name: 'Dialog', sub: 'Review the app in a sheet, then confirm' },
  auto: { name: 'Automatic', sub: 'Install straight away when nothing needs a second look' },
  notification: { name: 'Notification', sub: 'Install in the background and report in a notification' },
  popup: { name: 'Automatic with progress', sub: 'Installs by itself and shows the progress — nothing to tap' }
};
function effMode(p) {
  let m = (p && p.mode && p.mode !== 'inherit') ? p.mode : LS.get('mode', 'root');
  if (m === 'system') m = 'auto';          /* the system installer is gone */
  return m;
}
function effInstallMode(p) { return p && p.installMode && p.installMode !== 'inherit' ? p.installMode : LS.get('installMode', 'auto'); }

/* ================= theme ================= */
function shadeHex(hex, f) {
  const n = parseInt(hex.slice(1), 16); let r = n >> 16, g = (n >> 8) & 255, b = n & 255;
  const t = f < 0 ? 0 : 255, p = Math.abs(f);
  r = Math.round((t - r) * p + r); g = Math.round((t - g) * p + g); b = Math.round((t - b) * p + b);
  return '#' + ((1 << 24) | (r << 16) | (g << 8) | b).toString(16).slice(1);
}
const THEMES = [
  ['light', 'Light', ['#F2F2F2', '#FFFFFF', '#1B6EF3']],
  ['dark', 'Dark', ['#161719', '#242527', '#1B6EF3']],
  ['pitch', 'Pitch black', ['#000000', '#0D0D0F', '#1B6EF3']],
  ['material', 'Material', ['#E9EDE2', '#FFFFFF', '#4C6B2F']]
];
const THEME_BG = { light: '#F2F2F2', dark: '#161719', pitch: '#000000', material: '#E9EDE2' };
function applyTheme() {
  const t = LS.get('theme', 'material');
  document.body.classList.remove('dark', 'pitch', 'material');
  if (t === 'dark') document.body.classList.add('dark');
  else if (t === 'pitch') document.body.classList.add('pitch');
  else if (t === 'material') document.body.classList.add('material');
  document.body.classList.toggle('navglow', !!LS.get('navglow', false));
  document.body.classList.toggle('centercard', !!LS.get('centerCard', false));
  /* the home-screen icon follows the theme, like the opening animation */
  try { if (BR.setIcon) BR.setIcon(t === 'system' ? 'light' : t); } catch (e) { }
  const rt = document.documentElement, acc = LS.get('accent', t === 'material' ? 'sage' : 'blue');
  rt.dataset.accent = acc;
  ['--accent', '--accentD', '--glow'].forEach(v => rt.style.removeProperty(v));
  if (acc === 'custom') {
    const hex = (LS.get('accentHex', '#1B6EF3') + '').toUpperCase();
    if (/^#[0-9A-F]{6}$/.test(hex)) { rt.style.setProperty('--accent', hex); rt.style.setProperty('--accentD', shadeHex(hex, -0.25)); rt.style.setProperty('--glow', hex + '6B'); }
  }
  if (acc === 'dynamic') {
    let hex = ''; try { hex = BR.systemAccent() || ''; } catch (e) { }
    if (/^#[0-9A-F]{6}$/i.test(hex)) { hex = hex.toUpperCase(); rt.style.setProperty('--accent', hex); rt.style.setProperty('--accentD', shadeHex(hex, -0.25)); rt.style.setProperty('--glow', hex + '6B'); }
  }
  rt.dataset.glow = LS.get('glow', true) ? 'on' : 'off';
  rt.dataset.font = LS.get('sysFont', false) ? 'system' : 'app';
  try { BR.theme(THEME_BG[t] || '#F2F2F2', t === 'light' || t === 'material'); } catch (e) { }
  let ah = ''; try { ah = getComputedStyle(rt).getPropertyValue('--accent').trim(); } catch (e) { }
  if (/^#[0-9A-Fa-f]{6}$/.test(ah)) {
    const ch = v => { const c = parseInt(v, 16) / 255; return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); };
    const L = 0.2126 * ch(ah.slice(1, 3)) + 0.7152 * ch(ah.slice(3, 5)) + 0.0722 * ch(ah.slice(5, 7));
    rt.style.setProperty('--accentText', L > 0.45 ? '#151515' : '#fff');
  } else rt.style.setProperty('--accentText', '#fff');
  try { if (window.PackageMeMotion) window.PackageMeMotion.setEnabled(LS.get('fancyMotion', true)); } catch (e) { }
}

/* ================= sheets ================= */
/* rasterises the sheet card once at start-up so the first pop-up has no cold layer */
function warmSheet() {
  const s = $('#sheet'); if (!s || !s.hidden) return;
  s.innerHTML = '<div class="sheetcard" aria-hidden="true" style="height:120px;padding:0"></div>';
  s.style.opacity = '0'; s.style.pointerEvents = 'none'; s.hidden = false;
  void s.offsetHeight;
  setTimeout(() => {
    s.style.opacity = ''; s.style.pointerEvents = '';
    if (!document.body.classList.contains('sheetopen')) { s.hidden = true; s.innerHTML = ''; }
  }, 260);
}

function openSheet(inner) { try { if (window.BR && BR.immersive) BR.immersive(true); } catch (e) { }
  const s = $('#sheet'); s.innerHTML = '<div class="sheetcard">' + inner + '</div>'; s.hidden = false; s.onclick = sheetClick; s.onkeydown = sheetClick; document.body.classList.add('sheetopen'); }
function closeSheet() { try { if (window.BR && BR.immersive) BR.immersive(false); } catch (e) { }
  const s = $('#sheet'); if (s) { s.hidden = true; s.innerHTML = ''; }
  document.body.classList.remove('sheetopen');
  if (OVERLAY) setTimeout(() => { if (!sheetOpen()) { try { BR.quit(); } catch (e) { } } }, 60);
}
function sheetOpen() { const s = $('#sheet'); return s && !s.hidden; }
function confirmSheet(title, text, okLabel, danger) {
  return new Promise(res => {
    openSheet('<div class="sheethead"><b>' + esc(title) + '</b></div><div class="lsub lsubwrap" style="padding:0 10px 6px;white-space:normal">' + esc(text) + '</div>' +
      '<div class="sheetbtns"><button class="btn ghost" data-c="0">Cancel</button><button class="btn ' + (danger ? 'danger' : 'primary') + '" data-c="1">' + esc(okLabel || 'OK') + '</button></div>');
    $('#sheet').querySelectorAll('[data-c]').forEach(b => b.onclick = () => { closeSheet(); res(b.dataset.c === '1'); });
  });
}
function toggleRow(title, sub, on, key) {
  return '<div class="setrow"><div class="lmain"><div class="ltitle">' + esc(title) + '</div>' + (sub ? '<div class="lsub">' + esc(sub) + '</div>' : '') + '</div><button class="switch' + (on ? ' on' : '') + '" data-tg="' + esc(key) + '"></button></div>';
}
/* ---- scan chip in the install panel: the real VirusTotal answer for this package ---- */
let SCAN = null;   // { id, pkg, file, busy, vt }
let MODQ_RUN = null;   // { list, i, state: ['ok','run','wait',...] } while a module batch is flashing
let SEC_ID = '', SEC_TIMER = 0;   // the Scan tab's request, matched by id

function scanChipHtml(g) {
  const sc = SCAN;
  if (sc && sc.pkg === g.pkg) {
    if (sc.busy) return '<span class="chip pr">Scanning…</span>';
    const vt = sc.vt || {};
    if (vt.skipped) return '<button class="chip scanchip" data-sa="scan">Scan</button>';
    if (vt.error) return '<button class="chip warn scanchip" data-sa="scan">Scan failed · retry</button>';
    if (vt.unknown) return '<button class="chip scanchip" data-sa="scan">Not on VirusTotal</button>';
    if ((vt.malicious || 0) > 0) return '<span class="chip bad">' + vt.malicious + ' engines flagged it</span>';
    if (vt.total) return '<span class="chip ok">Clean on VirusTotal</span>';
  }
  return '<button class="chip scanchip" data-sa="scan">Scan</button>';
}

function scanStart(g) {
  if (!g) { toast('Nothing to scan'); return; }
  /* the file that is about to be installed, not the copy already on the device: those can be different APKs
     (splits, a different version) and therefore different hashes and different reports */
  const sel = (g.apks || []).filter(a => a.sel && a.path);
  const path = sel.length ? sel[0].path : '';
  if (!path) { toast('That file is not on disk'); return; }
  const sid = uid();
  SCAN = { id: sid, pkg: g.pkg, file: (sel[0].name || path.split('/').pop()), busy: true };
  /* a scan that never answers must not leave the chip spinning: after a minute it says so */
  SCAN.timer = setTimeout(() => {
    if (SCAN && SCAN.id === sid && SCAN.busy) {
      SCAN = { id: sid, pkg: g.pkg, file: SCAN.file, busy: false, vt: { error: 'VirusTotal did not answer — try again' } };
      if (CUR) installSheet();
    }
  }, 60000);
  if (CUR) installSheet();
  try {
    if (typeof BR.secCheckPath === 'function') BR.secCheckPath(sid, path, SCAN.file);
    else BR.secCheck(sid, g.pkg);
  } catch (e) { clearTimeout(SCAN.timer); SCAN = { id: sid, pkg: g.pkg, busy: false, vt: { error: 'Scanning is not available' } }; if (CUR) installSheet(); }
}


/* every engine, the file, the hashes — what the counts card opens */
function vtDetailSheet(vt, hashes) {
  const all = vt.engines || [];
  const bad = all.filter(e => e.category === 'malicious' || e.category === 'suspicious');
  const clean = all.filter(e => e.category !== 'malicious' && e.category !== 'suspicious');
  let h = '<div class="sheethead"><b>VirusTotal report</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>';
  h += '<div class="lsub" style="margin:0 0 8px">' + (vt.malicious || 0) + ' of ' + (vt.total || 0) + ' engines flagged this file' +
    (vt.analyzedAt ? ' · last analysed ' + new Date(vt.analyzedAt * 1000).toLocaleString() : '') + '</div>';
  h += '<div class="card"><div class="secgrid">' +
    '<div class="secstat bad"><b>' + (vt.malicious || 0) + '</b><span>malicious</span></div>' +
    '<div class="secstat warn"><b>' + (vt.suspicious || 0) + '</b><span>suspicious</span></div>' +
    '<div class="secstat ok"><b>' + (vt.harmless || 0) + '</b><span>harmless</span></div>' +
    '<div class="secstat"><b>' + (vt.undetected || 0) + '</b><span>undetected</span></div></div></div>';
  if (hashes && hashes.sha256) {
    h += '<div class="sect">The file</div><div class="card">' +
      '<div class="seceng"><span class="secengname">SHA-256</span><span class="secmono" style="font-size:10px;overflow-wrap:anywhere">' + esc(hashes.sha256) + '</span></div>' +
      (hashes.md5 ? '<div class="seceng"><span class="secengname">MD5</span><span class="secmono" style="font-size:10px;overflow-wrap:anywhere">' + esc(hashes.md5) + '</span></div>' : '') +
      (hashes.size ? '<div class="seceng"><span class="secengname">Size</span><span>' + fmtSize(hashes.size) + '</span></div>' : '') +
      (vt.name ? '<div class="seceng"><span class="secengname">Name</span><span>' + esc(vt.name) + '</span></div>' : '') +
      '</div>';
  }
  if (bad.length) {
    h += '<div class="sect">Flagged by ' + bad.length + '</div><div class="card">' + bad.map(e =>
      '<div class="seceng"><span class="secengname">' + esc(e.engine) + '</span><span class="secengres bad">' + esc(e.result || e.category) + '</span></div>').join('') + '</div>';
  }
  if (clean.length) {
    h += '<div class="sect">Said clean · ' + clean.length + '</div><div class="card">' + clean.slice(0, 60).map(e =>
      '<div class="seceng"><span class="secengname">' + esc(e.engine) + '</span><span class="secengres ok">clean</span></div>').join('') + '</div>';
  }
  h += '<div class="sheetbtns"><button class="btn ghost" data-sa="close">Close</button>' +
    (hashes && hashes.sha256 ? '<button class="btn primary" id="vtOpenFull">Open on VirusTotal</button>' : '') + '</div>';
  openSheet(h);
  const op = document.getElementById('vtOpenFull');
  if (op) op.onclick = () => { try { BR.openUrl('https://www.virustotal.com/gui/file/' + hashes.sha256); } catch (e) { } };
}

function scanResultSheet(g, vt) {
  const bad = (vt.malicious || 0) > 0;
  let h = '<div class="sheethead"><b>VirusTotal</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>' +
    ((SCAN && SCAN.file) ? '<div class="lsub" style="margin:-4px 0 8px;overflow-wrap:anywhere">' + esc(SCAN.file) + '</div>' : '');
  if (vt.skipped) {
    h += '<div class="card"><div class="ltitle">VirusTotal did not answer</div><div class="lsub" style="margin-top:6px">' +
      'The keyless lookup was refused. A free key in Settings › Network makes the check reliable.</div></div>';
  } else if (vt.error) {
    h += '<div class="card"><div class="ltitle">' + esc(vt.error) + '</div></div>';
  } else if (vt.unknown) {
    h += '<div class="card"><div class="ltitle">VirusTotal has not seen this file</div>' +
      '<div class="lsub" style="margin-top:6px">Nobody has uploaded it yet. The app can upload it for you and read the verdict when the scan finishes.</div></div>' +
      '<div class="lsub" style="margin-top:6px" id="vtUpStage">Uploading it now…</div>';
  } else {
    if (vt.keyless) h += '<div class="lsub" style="margin:0 0 8px">Read from VirusTotal\u2019s public page — no key used</div>';
    if (vt.total) h += '<div class="lsub" style="margin:0 0 8px">' + (vt.malicious || 0) + ' of ' + vt.total + ' engines flagged this file' +
      (vt.analyzedAt ? ' · last analysed ' + new Date(vt.analyzedAt * 1000).toLocaleDateString() : '') + '</div>';
    h += '<div class="card" data-vtdetail="1" style="cursor:pointer"><div class="secgrid">' +
      '<div class="secstat bad"><b>' + (vt.malicious || 0) + '</b><span>malicious</span></div>' +
      '<div class="secstat warn"><b>' + (vt.suspicious || 0) + '</b><span>suspicious</span></div>' +
      '<div class="secstat ok"><b>' + (vt.harmless || 0) + '</b><span>harmless</span></div>' +
      '<div class="secstat"><b>' + (vt.undetected || 0) + '</b><span>undetected</span></div></div>' +
      '<div class="lsub" style="margin-top:10px;text-align:center">Tap for every engine</div></div>';
    const engines = (vt.engines || []).filter(e => e.category === 'malicious' || e.category === 'suspicious');
    if (engines.length) h += '<div class="sect">What flagged it</div><div class="card">' + engines.slice(0, 20).map(e =>
      '<div class="seceng"><span class="secengname">' + esc(e.engine) + '</span><span class="secengres bad">' + esc(e.result || e.category) + '</span></div>').join('') + '</div>';
  }
  h += '<div class="sheetbtns"><button class="btn ghost" id="vtFresh">Check again</button>' +
    '<button class="btn primary" data-sa="scanopen">Open on VirusTotal</button></div>';
  openSheet(h);
  /* the upload starts by itself — the user asked for the verdict, not for a second button */
  if (vt.unknown && !(SCAN && SCAN.uploaded === g.pkg)) {
    if (SCAN) SCAN.uploaded = g.pkg;
    vtUpPanel();
    setTimeout(() => {
      try { BR.vtUpload(uid(), g.pkg); }
      catch (e) { vtUpPaint('Uploading is not available here', 0); }
    }, 80);
  }
}

/* live stages of an upload: the same panel the module flash uses */

/* the upload, as its own centred panel: big ring, big number, one line of what is happening */
function vtUpPanel() {
  openSheet('<div class="scanbig" style="padding:34px 10px 26px">' +
    '<div class="scanring"><div class="scanring-arc" style="animation:ringSpin 1.1s linear infinite"></div>' +
    '<div class="scanring-in" id="vtUpPct">0%</div></div>' +
    '<div class="ltitle" style="margin-top:18px;font-size:19px">Uploading to VirusTotal</div>' +
    '<div class="lsub" id="vtUpStage" style="margin-top:6px;text-align:center;max-width:260px">Starting…</div>' +
    '</div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-sa="close">Cancel</button></div>');
}

function vtUpPaint(msg, pct) {
  const st = document.getElementById('vtUpStage');
  if (st) st.textContent = msg || 'Working';
  const num = document.getElementById('vtUpPct');
  if (num && pct) num.textContent = pct + '%';
  const box = document.getElementById('vtUpLog');
  if (box) {
    box.insertAdjacentHTML('beforeend', '<div class="modline">' + esc(msg) + (pct ? ' · ' + pct + '%' : '') + '</div>');
    box.scrollTop = box.scrollHeight;
  }
}

function appIcon(src, label, lg) {
  const l = esc((label || '?').trim().charAt(0).toUpperCase());
  return '<div class="appico' + (lg ? ' lg' : '') + '">' + (src ? '<img alt="" src="' + src + '">' : l) + '</div>';
}

/* ================= install flow ================= */
const S = { auth: {}, info: {}, apps: null, appsFilter: 'user', appsQuery: '', histFilter: 'all' };
const ICONS = {};   // pkg -> data URI, so re-renders and searches paint instantly
const OVERLAY = !!window.PM_OVERLAY;
let OVERLAY_SEEN = false;   // the activity answered: analysis is under way   // opened from a share / open-with, as a floating window
const PENDING = {};
const DONE_JOBS = new Set();           // job id -> { done(result), progress(evt) }
const PENDING_UNLOCK = {};    // request id -> resolve(ok) for the device-credential prompt
let QUEUE = null;             // { groups, i, src, prof, results }

const HINTS = {
  INSTALL_FAILED_VERSION_DOWNGRADE: 'A newer version is already installed. Turn on “Allow downgrade” (needs Root or Shizuku), or uninstall the current one first.',
  INSTALL_FAILED_UPDATE_INCOMPATIBLE: 'This build is signed with a different key than the installed app. Uninstall the installed app first (its data will be lost) or get a build signed with the original key.',
  INSTALL_FAILED_INSUFFICIENT_STORAGE: 'There is not enough free storage. Free some space and try again.',
  INSTALL_FAILED_OLDER_SDK: 'This app needs a newer version of Android than this device runs.',
  INSTALL_FAILED_TEST_ONLY: 'This is a test-only build. Turn on “Allow test-only” in the profile or in this sheet.',
  INSTALL_FAILED_MISSING_SPLIT: 'A required split is missing or was deselected. Select all the splits and try again.',
  INSTALL_FAILED_NO_MATCHING_ABIS: 'The app has no native code for this device’s CPU.',
  INSTALL_FAILED_DEPRECATED_SDK_VERSION: 'Android blocks apps built for very old Android versions. Turn on “Bypass low target SDK block” in the profile (needs Root or Shizuku).',
  INSTALL_FAILED_USER_RESTRICTED: 'This device or user profile does not allow installing apps. On some ROMs a security option must be switched off.',
  INSTALL_FAILED_VERIFICATION_FAILURE: 'Play Protect or another verifier refused the package.',
  INSTALL_FAILED_INVALID_APK: 'The package is damaged or incomplete. Download it again.',
  INSTALL_FAILED_ALREADY_EXISTS: 'The app is already installed. Turn on “Replace existing”.',
  INSTALL_FAILED_DUPLICATE_PERMISSION: 'Another app already defines a permission this app also declares.',
  INSTALL_FAILED_CONFLICTING_PROVIDER: 'Another installed app uses the same content provider name.',
  NO_AUTHORIZER: 'The chosen authorizer is not ready. Open Settings › Authorizer and set one up.',
  USER_ABORTED: 'The installation was cancelled.',
  BLOCKED: 'The system blocked this installation. Check “Install unknown apps” for PackageMe in system settings.',
  CONFLICT: 'The package conflicts with an installed app.',
  INCOMPATIBLE: 'The package is not compatible with this device.',
  STORAGE: 'There is not enough free storage.',
  INVALID: 'The package is invalid.',
  TIMEOUT: 'The authorizer did not answer in time.',
  CANCELLED: 'Cancelled.',
  CLONE_FAILED: 'The package could not be rewritten into a second copy. Some apps cannot be cloned — usually because their manifest or signature scheme does not allow the package name to be changed.',
  NEEDS_ROOT: 'Flashing a module needs root access. Switch the authorizer to Root and allow this app in your root manager.',
  NO_MANAGER: 'No Magisk, KernelSU or APatch command was found on this device.',
  MODULE_FAILED: 'The module manager refused the zip. See the log below.',
  BAD_PATH: 'The file path is not safe to pass to a root shell.'
};
/* failures that one extra flag can fix; the result sheet offers to retry with it on */
const FIXES = {
  INSTALL_FAILED_VERSION_DOWNGRADE: ['downgrade', 'Allow downgrade and retry'],
  INSTALL_FAILED_TEST_ONLY: ['testOnly', 'Allow test-only and retry'],
  INSTALL_FAILED_DEPRECATED_SDK_VERSION: ['bypassTarget', 'Bypass the SDK block and retry'],
  INSTALL_FAILED_ALREADY_EXISTS: ['replace', 'Replace existing and retry']
};
function hintFor(code, msg) {
  if (HINTS[code]) return HINTS[code];
  if (/^INSTALL_PARSE_FAILED/.test(code)) return 'The package could not be read. It may be damaged, unsigned, or built for a different Android version.';
  return msg && msg.length < 300 ? msg : '';
}

/* what gets in the way of this install? */
function gate(g, prof, over) {
  const hard = [], soft = [], warn = [];
  const b = blk(), sdk = S.info.sdk || 0;
  if (g.minSdk && sdk && g.minSdk > sdk) hard.push('This app needs Android API ' + g.minSdk + ' or newer. This device runs API ' + sdk + '.');
  const bp = prof.blkPolicy || 'ask', bl = bp === 'block' ? hard : soft;
  if (b.on && bp !== 'off' && b.pkgs.indexOf(g.pkg) >= 0) bl.push('“' + g.pkg + '” is on your package blacklist.');
  if (b.on && bp !== 'off' && g.sharedUid && b.uids.indexOf(g.sharedUid) >= 0) bl.push('This app uses the blocked shared user ID “' + g.sharedUid + '”.');
  const inst = g.installed;
  if (prof.sigCheck !== false) {
    if (inst && inst.sig === 'mismatch') {
      if (prof.sigPolicy === 'block') soft.push('Its signature differs from the installed version.');
      else if (prof.sigPolicy === 'warn') warn.push('Its signature differs from the installed version. Android will refuse the update unless the old one is removed first.');
    }
    if (!g.sigs || !g.sigs.length) { if (prof.sigPolicy === 'block') soft.push('No signing certificate could be read.'); else if (prof.sigPolicy === 'warn') warn.push('No signing certificate could be read from this package.'); }
  }
  if (g.kind === 'downgrade' && !(over.downgrade)) warn.push('This is older than the installed version. Turn on “Allow downgrade” below.');
  if (g.targetSdk && g.targetSdk < 24 && sdk >= 34 && !(over.bypassTarget)) warn.push('Built for very old Android (API ' + g.targetSdk + '). Android 14+ may refuse it unless “Bypass low target SDK block” is on.');
  if (g.debuggable) warn.push('This is a debug build.');
  if (inst && inst.system) warn.push('This replaces a system app.');
  return { hard, soft, warn };
}

function optsFor(prof, over) {
  const p = Object.assign({}, prof, over || {});
  return {
    mode: effMode(prof), replace: !!p.replace, downgrade: !!p.downgrade, testOnly: !!p.testOnly, grantAll: !!p.grantAll,
    allUsers: !!p.allUsers, userId: Number(p.userId) || 0, sigCheck: p.sigCheck !== false, forceUninstall: !!p.forceUninstall, bypassTarget: !!p.bypassTarget, installer: (p.installer || '').trim(),
    reason: Number(p.reason) || 0, dexopt: p.dexopt || '', deleteSource: p.deleteSource !== false, copyObb: true,
    deleteOriginal: !!p.deleteOriginal, clearSec: Number(LS.get('clearSec', 0)) || 0
  };
}
function resolveInstaller(o) {
  if (o.installer === '@self') o.installer = S.info.pkg || '';
  else if (o.installer === '@initiator') o.installer = (QUEUE && QUEUE.from) || '';
  return o;
}
/* Xiaomi / HyperOS refuses system-app installs from an unknown source; com.android.shell is accepted. */
function withCompat(o) {
  if (!o.installer && /xiaomi|redmi|poco/i.test(S.info.brand || '')) o.installer = 'com.android.shell';
  return o;
}

function buildJob(g, prof, over, background, quiet) {
  if (g.module) return { id: uid(), pkg: g.pkg, label: g.label, module: true, background: false, files: g.apks.map(a => a.path), obbs: [], opts: { mode: 'root' } };
  return {
    id: uid(), pkg: g.pkg, label: g.label || g.pkg, background: !!background, quietProgress: !!quiet, clone: !!(over && over.clone),
    files: g.apks.filter(a => a.sel).map(a => a.path),
    obbs: (g.obbs || []).map(o => ({ path: o.path, rel: o.rel })),
    opts: withCompat(resolveInstaller(optsFor(prof, over)))
  };
}

/* ask for the screen lock, when the user turned that on; answers true when the device has no lock */
function askUnlock() {
  return new Promise(res => {
    if (!LS.get('gate', false) || typeof BR.unlock !== 'function') { res(true); return; }
    const id = uid();
    PENDING_UNLOCK[id] = res;
    try { BR.unlock(id); } catch (e) { delete PENDING_UNLOCK[id]; res(true); }
  });
}

function runJob(job, onProgress) {
  return new Promise(res => { PENDING[job.id] = { done: res, progress: onProgress }; BR.install(JSON.stringify(job)); });
}

function recordHistory(r, g) {
  const h = LS.get('history', []);
  h.unshift({
    pkg: r.pkg || (g && g.pkg) || '', label: r.label || (g && g.label) || r.pkg,
    v: g ? (g.versionName || '') : (r.versionName || ''), ok: !!r.ok, code: r.code || '',
    msg: r.msg || '', method: r.method || '', clone: r.clone || '',
    ts: Date.now(), icon: (g && ICONS[g.pkg]) || (g && g.icon) || (r.icon || '')
  });
  h.length = Math.min(h.length, 40);
  /* The icon used to be a base64 picture, so everything past the fifteenth entry had it deleted to keep the
     store small — that is why old rows fell back to a letter. Icons are content:// links now: a short string,
     cheap enough to keep on every row. */
  h.forEach(x => {
    if (x.icon && x.icon.length > 4096 && x.pkg && ICONS[x.pkg]) x.icon = ICONS[x.pkg];
  });
  LS.set('history', h);
}

function handleAnalyzed(e) {
  closeSheet();
  if (e.error || !e.groups || !e.groups.length) {
    openSheet('<div class="progwrap"><div class="statebig bad">' + SVG.x + '</div><div class="ltitle" style="font-size:17px">Nothing to install</div>' +
      '<div class="hintbox" style="text-align:center">' + esc(e.error || 'No installable package was found.') + '</div></div><div class="sheetbtns"><button class="btn ghost" data-sa="close">Close</button></div>');
    return;
  }
  const prof = activeProfile(), im = effInstallMode(prof);
  syncQuietMode();
  if (prof.splitMode === 'all') e.groups.forEach(g => { g.apks.forEach(a => { a.sel = true; a.reason = ''; }); g.size = g.apks.reduce((t, a) => t + a.size, 0); });
  /* several modules picked at once, or one added to a list already open: they go into the queue */
  const mods = e.groups.filter(g => g.module);
  if (mods.length && (MODQ_APPEND || mods.length > 1 || e.groups.every(g => g.module))) {
    MODQ_APPEND = false;
    mods.forEach(g => { if (!MODQ.some(x => x.pkg === g.pkg)) MODQ.push(g); });
    /* the queue is the job: without this the Flash button had nothing to run and did nothing at all */
    QUEUE = { groups: [MODQ[MODQ.length - 1]], i: 0, src: e.src, prof, results: [], from: e.from || '' };
    CUR = { g: MODQ[MODQ.length - 1], over: {}, prof: prof };
    moduleSheet(MODQ[MODQ.length - 1], true);
    return;
  }
  QUEUE = { groups: e.groups, i: 0, src: e.src, prof, results: [], from: e.from || '' };
  /* notification mode wins outright: no panel, no popup, nothing on screen but the notification */
  if (im === 'notification' && !e.groups.some(g => g.module)) {
    /* a downgrade is not a routine install: unless the option is off, it opens the panel and asks */
    const down = e.groups.filter(g => g.kind === 'downgrade');
    if (down.length && prof.confirmDowngrade !== false) {
      toast('This is a downgrade — confirm it here');
      installSheet();
      return;
    }
    installInBackground();
    return;
  }
  /* with "Scan before installing" on, the panel always opens, so nothing installs before the scan and the person decides */
  if (im !== 'dialog' && !LS.get('autoScan', false) && !e.groups.some(g => g.module)) {
    const clean = e.groups.every(g => { const x = gate(g, prof, prof); return !x.hard.length && !x.soft.length && !x.warn.length; });
    if (im === 'popup') { installWithProgress(); return; }
    if (im === 'notification') { installInBackground(); return; }
    if (clean) { installInBackground(); return; }
  }
  installSheet();
}

/* Automatic, but the progress is shown: the user only watches. */
function installWithProgress() {
  const q = QUEUE; if (!q) return;
  QUEUE = null;                       /* fired once: nothing may restart this install afterwards */
  q.groups.forEach(g => { const x = gate(g, q.prof, q.prof); if (!x.hard.length) BR.install(JSON.stringify(buildJob(g, q.prof, q.prof, false, true))); });
  const g0 = q.groups[0] || { label: 'the app' };
  progressSheet(g0, q.groups.length > 1 ? 'Installing ' + q.groups.length + ' apps…' : 'Installing…', 3);
  S.autoPopup = true;
  if (OVERLAY) { /* the floating window stays until the result arrives */ }
}

/* keep the native side in step: notification mode must never show the floating panel */
function syncQuietMode() {
  try {
    const p = activeProfile();
    if (BR && BR.setQuietOverlay) BR.setQuietOverlay(effInstallMode(p) === 'notification');
  } catch (e) { }
}

function installInBackground() {
  const q = QUEUE; if (!q) return;
  QUEUE = null;
  const started = [];
  q.groups.forEach(g => { const x = gate(g, q.prof, q.prof); if (!x.hard.length) { started.push(g); BR.install(JSON.stringify(buildJob(g, q.prof, q.prof, true, false))); } });
  /* no panel, no popup: the notification is the only thing the user sees, so it must carry the progress */
  if (!started.length) { toast('Nothing could be installed'); return; }
  if (q.src === 'intent' || OVERLAY) {
    /* the app was only opened to hand this file over: leave at once, before anything is drawn, instead of
       appearing and then vanishing a moment later */
    try { if (BR.leaveNow) BR.leaveNow(); else if (OVERLAY) BR.quit(); else BR.hide(); } catch (e) { }
  } else {
    toast('Installing ' + started.length + (started.length > 1 ? ' apps' : ' app') + ' — watch the notification');
  }
}

function verLine(g) {
  const i = g.installed;
  if (!i) return '<div class="vdiff"><i>' + esc(g.versionName || '—') + '</i></div>';
  const was = String(i.versionName || i.versionCode || '');
  const now = String(g.versionName || g.versionCode || '');
  const sameCode = String(i.versionCode || '') === String(g.versionCode || '');
  /* identical build: an arrow between two identical versions says nothing */
  if (was === now && (sameCode || !g.versionCode)) {
    return '<div class="vdiff"><i>' + esc(now) + '</i>' +
      '<span class="chip" style="margin-left:8px">Exactly the same</span></div>';
  }
  return '<div class="vdiff">' + esc(was) + SVG.arrow + '<i>' + esc(now) + '</i></div>';
}
const KIND = { install: ['New install', 'chip add'], update: ['Update', 'chip pr'], downgrade: ['Downgrade', 'chip warn'], reinstall: ['Reinstall', 'chip'] };

/* ---- Scan chip in the install panel: scan first, see the progress here, then decide ---- */
/** Is the install panel itself on screen (not the progress or result view)? Late events must not overwrite those. */
let RESULT_FIX = null;
let CUR = null; // working copy of the shown group + per-install overrides
function installSheet() {
  if (QUEUE && QUEUE.groups && QUEUE.groups.length) {
    const g0 = QUEUE.groups[Math.min(QUEUE.i, QUEUE.groups.length - 1)];
    if (g0 && g0.pkg) S.lastInstalled = { pkg: g0.pkg, clone: false };
  }
  const q = QUEUE; if (!q) return;
  const g = q.groups[q.i];
  if (g.module) { CUR = { g, over: {}, open: {} }; return moduleSheet(g); }
  if (!CUR || CUR.g !== g) CUR = { g, over: { downgrade: q.prof.downgrade, grantAll: q.prof.grantAll, testOnly: q.prof.testOnly, replace: q.prof.replace, bypassTarget: q.prof.bypassTarget, clone: false }, cloneTarget: '', open: {} };
  const prof = q.prof, mode = effMode(prof), x = gate(g, prof, CUR.over);
  const k = KIND[g.kind] || KIND.install;
  const sel = g.apks.filter(a => a.sel);
  const multi = q.groups.length > 1;
  const perms = (g.perms || []).map(p => '<span>' + esc(p.replace('android.permission.', '')) + '</span>').join('') || '<span>None requested</span>';
  const showPath = LS.get('showPath', false);
  const splits = g.apks.map((a, i) => '<div class="srow"><div class="lmain"><div class="ltitle">' + esc(a.name) + '</div><div class="lsub">' + fmtSize(a.size) + (a.reason ? ' · ' + esc(a.reason) : '') + '</div>' +
    (showPath ? '<div class="path">' + esc(a.path || '') + '</div>' : '') + '</div>' +
    '<button class="switch' + (a.sel ? ' on' : '') + '" data-sp="' + i + '"' + (a.split ? '' : ' disabled style="opacity:.55"') + '></button></div>').join('');
  const opt = (key, t, s) => toggleRow(t, s, !!CUR.over[key], 'ov:' + key);
  const acc = (id, title, meta, body) => '<div class="card acc list' + (CUR.open[id] ? ' open' : '') + '" style="margin-bottom:10px;padding:0"><div class="lrow" data-acc="' + id + '"><div class="lmain"><div class="ltitle">' + title + '</div></div><span class="lsub" style="margin:0">' + meta + '</span>' + SVG.chev + '</div><div class="accbody">' + body + '</div></div>';

  let warns = '';
  x.hard.forEach(t => warns += '<div class="warnbox bad">' + SVG.warn + '<div><b>Cannot install</b>' + esc(t) + '</div></div>');
  x.soft.forEach(t => warns += '<div class="warnbox bad">' + SVG.warn + '<div><b>Blocked by your rules</b>' + esc(t) + '</div></div>');
  x.warn.forEach(t => warns += '<div class="warnbox">' + SVG.warn + '<div>' + esc(t) + '</div></div>');

  const main = x.hard.length ? '<button class="btn primary btnblock" disabled>Install</button>' :
    '<button class="btn ' + (x.soft.length ? 'danger' : 'primary') + '" data-sa="go">' + (x.soft.length ? 'Install anyway' : 'Install') + '</button>';
  const left = q.groups.length - q.i - 1;

  openSheet(
    '<div class="sheethead"><b>' + (multi ? 'Package ' + (q.i + 1) + ' of ' + q.groups.length : 'Install') + '</b><button class="iconbtn" data-sa="close" aria-label="Close">' + SVG.x + '</button></div>' +
    (g.xposed ? '<div class="chips" style="margin:0 0 8px"><span class="chip pr">Xposed module</span>' +
      (g.xposed.min ? '<span class="chip">API ' + esc(g.xposed.min) + '+</span>' : '') + '</div>' : '') +
    '<div class="ihead">' + appIcon(g.icon, g.label, true) + '<div class="lmain"><div class="ltitle">' + esc(g.label) + '</div><div class="lsub">' + esc(g.pkg) + '</div>' + verLine(g) + '</div></div>' +
    '<div class="chips" style="margin:0 0 14px"><span class="' + k[1] + '">' + k[0] + '</span><span class="chip">' + fmtSize(g.size) + '</span>' +
    (g.apks.length > 1 ? '<span class="chip">' + sel.length + '/' + g.apks.length + ' APKs</span>' : '') +
    '<span class="chip">via ' + esc(MODES[mode].name) + '</span>' + (g.minSdk ? '<span class="chip">API ' + g.minSdk + '+</span>' : '') + (g.targetSdk ? '<span class="chip">Target ' + g.targetSdk + '</span>' : '') + scanChipHtml(g) + '</div>' +
    (showPath && g.apks.length ? '<div class="pathrow"><div class="lsub" style="margin:0">File</div><div class="path">' + esc(g.apks[0].path || '') + '</div></div>' : '') +
    warns +
    acc('perm', 'Permissions', (g.perms || []).length, '<div class="plist">' + perms + '</div>') +
    (g.apks.length > 1 ? acc('split', 'Splits', sel.length + ' selected', splits) : '') +
    acc('opt', 'Install options', '',
      toggleRow('Install as a clone', CUR.over.clone ? 'Goes in as ' + (CUR.cloneTarget || 'choosing a name…') + ' beside the original' : 'A second copy that runs next to the installed app', !!CUR.over.clone, 'ov:clone') +
      '<div class="clone-note"' + (CUR.over.clone ? '' : ' hidden') + ' id="cloneNote">The package is rewritten and signed again, so Android treats it as a different app. The original keeps its data and stays installed.</div>' +
      opt('replace', 'Replace existing', 'Update the app if it is already installed') + opt('downgrade', 'Allow downgrade', 'Install an older version over a newer one') + opt('grantAll', 'Grant all permissions', 'Approve every requested permission') + opt('testOnly', 'Allow test-only builds', 'Needed for apps built from an IDE') + opt('bypassTarget', 'Bypass low target SDK block', 'For apps built for very old Android (14+)') + opt('forceUninstall', 'Remove the installed copy first', 'Needed when the signature changed — the app’s data is lost')) +
    '<div class="sheetbtns">' + (multi ? '<button class="btn ghost" data-sa="skip">' + (left ? 'Skip' : 'Cancel') + '</button>' : '<button class="btn ghost" data-sa="close">Cancel</button>') + main + '</div>' +
    (multi && left > 0 && !x.hard.length ? '<button class="btn ghost btnblock" style="margin-top:10px" data-sa="all">Install all ' + (left + 1) + ' with the default options</button>' : ''));
  tintSheet(g.icon, g.pkg, g.tint);
}

/* One bar, one source of truth: the shown value walks toward the reported value, never backwards, so it reads as
   continuous progress instead of jumping between the coarse steps the installer reports. */
let PROG = { shown: 0, target: 0, timer: null, samples: [] };

/** An estimate built from the reports themselves: the rate over the last few seconds, nothing invented. */
function progEta() {
  if (PROG_INDET || PROG.target >= 99) return '';
  const s = PROG.samples || [];
  if (s.length < 2) return '';
  const first = s[0], last = s[s.length - 1];
  const span = (last.t - first.t) / 1000;
  const gained = last.pct - first.pct;
  if (span < 1.5 || gained <= 0.5) return '';
  const rate = gained / span;
  const left = (100 - last.pct) / rate;
  if (!isFinite(left) || left <= 0) return '';
  if (left > 900) return '';
  const secs = Math.max(1, Math.round(left));
  return '~' + (secs >= 60 ? Math.floor(secs / 60) + 'm ' + (secs % 60) + 's' : secs + 's') + ' left';
}

function progSample(pct) {
  PROG.samples = PROG.samples || [];
  PROG.samples.push({ t: Date.now(), pct: pct });
  if (PROG.samples.length > 8) PROG.samples.shift();
}

let PROG_INDET = false, PROG_INDET_TIMER = null;

function progIndeterminate(on) {
  const bar = document.getElementById('pgBar');
  const pct = document.getElementById('pgPct');
  const eta = document.getElementById('pgEta');
  if (on) {
    PROG_INDET = true;
    if (bar) { bar.classList.add('indet'); bar.style.width = '100%'; }
    /* the percentage is unknown: hide the slot rather than leave an empty column beside the bar */
    if (pct) { pct.textContent = ''; pct.style.display = 'none'; }
    if (eta) eta.textContent = '';
    return;
  }
  PROG_INDET = false;
  if (pct) pct.style.display = '';
  if (bar) { bar.classList.remove('indet'); bar.style.width = PROG.shown.toFixed(1) + '%'; }
}

function progPaint() {
  const stage = document.getElementById('pgTxt');
  if (stage && PROG.stage) stage.textContent = PROG.stage;
  const bar = document.getElementById('pgBar');
  if (bar) bar.style.width = PROG.shown.toFixed(1) + '%';
  const pct = document.getElementById('pgPct');
  if (pct && !PROG_INDET) pct.textContent = Math.round(PROG.shown) + '%';
  const eta = document.getElementById('pgEta');
  if (eta) eta.textContent = progEta();
}

function progTo(target) {
  if (target < 0) { progIndeterminate(true); return; }
  progIndeterminate(false);
  if (target > PROG.target) progSample(target);
  PROG.target = Math.max(PROG.target, target);
  if (PROG.timer) return;
  PROG.timer = setInterval(() => {
    const bar = document.getElementById('pgBar');
    if (!bar) { clearInterval(PROG.timer); PROG.timer = null; return; }
    if (PROG.shown >= PROG.target - 0.2) { PROG.shown = PROG.target; progPaint(); return; }
    /* a small step every 40 ms: the bar always moves, never stalls in the middle */
    PROG.shown += Math.max(0.35, (PROG.target - PROG.shown) * 0.14);
    progPaint();
  }, 40);
}

let PROG_WATCH = null;

function progWatch() {
  if (PROG_WATCH) clearInterval(PROG_WATCH);
  PROG_WATCH = setInterval(() => {
    if (!document.getElementById('pgBar')) { clearInterval(PROG_WATCH); PROG_WATCH = null; return; }
    if (Date.now() - (PROG.lastTick || Date.now()) > 1600 && PROG.shown < 99) progTo(-1);
  }, 700);
}


/* live output of a module flash: the manager prints every step, the sheet shows it as it arrives */
let MODLOG = [];
function modLogPaint() {
  const html = MODLOG.map(l => '<div class="modline' + (l.indexOf('== ') === 0 ? ' modsep' : '') + '">' + esc(l) + '</div>').join('');
  ['modLog', 'modConsole'].forEach(id => {
    const box = document.getElementById(id);
    if (!box) return;
    box.innerHTML = html;
    if (box.dataset.follow !== '0') box.scrollTop = box.scrollHeight;
  });
}

/* the whole run, in a window of its own */
function modConsoleSheet() {
  openSheet('<div class="sheethead"><b>Module console</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>' +
    '<div class="chips" style="margin:0 0 8px">' +
      '<span class="chip">' + MODLOG.length + ' lines</span>' +
      (MODQ_RUN ? '<span class="chip pr">' + (MODQ_RUN.i + 1) + ' of ' + MODQ_RUN.list.length + '</span>' : '') +
      '<button class="chip" id="modFollow">Follow: on</button>' +
      '<button class="chip" id="modCopyAll">Copy all</button></div>' +
    '<div class="modlog modconsole" id="modConsole"></div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-sa="close">Close</button></div>');
  const box = document.getElementById('modConsole');
  if (box) box.dataset.follow = '1';
  modLogPaint();
  const f = document.getElementById('modFollow');
  if (f) f.onclick = () => {
    const b = document.getElementById('modConsole'); if (!b) return;
    const on = b.dataset.follow !== '0';
    b.dataset.follow = on ? '0' : '1';
    f.textContent = 'Follow: ' + (on ? 'off' : 'on');
    if (!on) b.scrollTop = b.scrollHeight;
  };
  const c = document.getElementById('modCopyAll');
  if (c) c.onclick = () => { try { BR.copy(MODLOG.join('\n')); toast('Console copied'); } catch (e) { } };
}

function progressSheet(g, text, pct) {
  if (g && g.inPlace) text = (text || 'Installing') + ' · in place, no copy';
  PROG = { shown: pct || 2, target: pct || 2, timer: PROG.timer, stage: text || 'Installing', t0: Date.now(), samples: [] };
  openSheet('<div class="progwrap">' +
    (() => { const hide = activeProfile().noRing !== false;
      return '<div class="progring' + (hide ? ' plain' : '') + '">' + (hide ? '' : '<div class="progring-arc"></div>') +
        '<div class="progring-in">' + appIcon(g.icon, g.label, true) + '</div></div>'; })() +
    '<div class="ltitle" style="font-size:17px;margin-top:14px">' + esc(g.label) + '</div>' +
    (g.versionName ? '<div class="lsub" style="margin-top:2px">Installing ' + esc(g.versionName) + '</div>' : '') +
    '<div class="progline"><div class="bar"><span id="pgBar" style="width:' + (pct || 2) + '%"></span></div>' +
      '<span class="pgpct" id="pgPct">' + Math.round(pct || 2) + '%</span></div>' +
    '<div class="pgmeta"><span id="pgTxt">' + esc(text || 'Installing') + '</span><span id="pgEta"></span></div>' +
    (g && g.module ? '<div class="modlog" id="modLog"></div>' : '') +
    (MODQ_RUN && MODQ_RUN.list.length > 1 ? '<div style="margin-top:14px;width:100%">' + modQueueHtml() + '</div>' : '') +
    '</div>' +
    '<div class="sheetbtns">' + (g && g.module ? '<button class="btn ghost" id="modConsoleBtn">Console</button>' : '') +
      '<button class="btn ghost" data-sa="bg">Hide</button></div>');
  tintSheet(g.icon, g.pkg, g.tint);
  if (g && g.module) { MODLOG = []; modLogPaint(); }
  PROG.lastTick = Date.now();
  progTo(pct || 2);
  progWatch();
}

function resultSheet(g, r) {
  const openPkg = String((r && (r.pkg || r.clone)) || (g && g.pkg) || '').trim();
  if (r && r.ok) S.lastInstalled = { pkg: openPkg, clone: !!(r && r.clone) };
  const q = QUEUE, left = q ? q.groups.length - q.i - 1 : 0;
  const ok = !!r.ok;
  const hint = ok ? '' : hintFor(r.code, r.msg);
  const fix = (!ok && FIXES[r.code]) ? FIXES[r.code] : null;
  RESULT_FIX = fix;
  openSheet('<div class="progwrap"><div class="statebig ' + (ok ? 'ok' : 'bad') + '">' + (ok ? SVG.check : SVG.x) + '</div>' +
    '<div class="ltitle" style="font-size:18px">' + (ok ? (g.module ? 'Module flashed'
        : esc(g.label) + ' installed')
        : 'Installation failed') + '</div>' +
    '<div class="lsub lsubwrap" style="margin-top:6px">' + (ok
        ? (g.module ? esc(r.msg || 'Reboot to apply.')
            : (r.code === 'HANDOFF' ? 'Android shows its own confirmation — that is the only way to install without root or Shizuku.'
               : esc(g.versionName ? 'Version ' + g.versionName : g.pkg)))
        : esc(r.code || 'FAILED')) + '</div>' +
    (r.clone ? '<div class="chips" style="justify-content:center;margin-top:10px"><span class="chip pr">' + esc(r.clone) + '</span></div>' +
      '<div class="clone-note" style="text-align:center">Installed beside ' + esc(g.pkg) + ' as a separate app.</div>' : '') +
    (hint ? '<div class="hintbox">' + esc(hint) + '</div>' : '') +
    (!ok && r.msg && r.msg !== hint ? '<div class="hintbox" style="font-family:ui-monospace,monospace;font-size:11px;opacity:.8">' + esc(String(r.msg).slice(0, 400)) + '</div>' : '') +
    /* the flash log stays after the verdict: what the manager printed is part of the result */
    (g.module && MODLOG.length ? '<div class="modlog" id="modLog">' + MODLOG.map(l => '<div class="modline">' + esc(l) + '</div>').join('') + '</div>' +
      '<div class="rowbtns" style="margin-top:8px"><button class="btn ghost" data-sa="copyMod">Copy the log</button>' +
      '<button class="btn ghost" id="modConsoleBtn2">Console</button></div>' : '') + '</div>' +
    (ok && g.xposed ? '<div class="chips" style="justify-content:center;margin-top:12px"><span class="chip pr">Xposed module</span></div>' +
      '<p class="tiny" style="text-align:center;margin:8px 4px 0">Enable it in LSPosed, scope the apps you want it to hook, then reboot.</p>' : '') +
    '<div class="sheetbtns">' + (ok && g.xposed
      ? '<button class="btn ghost" data-sa="' + (left > 0 ? 'next' : 'close') + '">' + (left > 0 ? 'Next (' + left + ' left)' : 'Done') + '</button>' +
        '<button class="btn primary" data-sa="lsposed">Open in LSPosed</button>'
      : ok && r.code === 'HANDOFF' ? '<button class="btn primary" data-sa="close">Done</button>'
      : ok ? '<button class="btn ghost" data-sa="' + (left > 0 ? 'next' : 'close') + '">' + (left > 0 ? 'Next (' + left + ' left)' : 'Done') + '</button><button class="btn primary" data-sa="' + (g.module ? 'reboot' : 'open') + '" data-open="' + esc(openPkg) + '">' + (g.module ? 'Reboot' : 'Open') + '</button>' :
      '<button class="btn ghost" data-sa="' + (left > 0 ? 'next' : 'close') + '">' + (left > 0 ? 'Next (' + left + ' left)' : 'Close') + '</button><button class="btn primary" data-sa="' + (fix ? 'fix' : 'retry') + '">' + (fix ? fix[1] : 'Try again') + '</button>') + '</div>');
  const cb2 = document.getElementById('modConsoleBtn2');
  if (cb2) cb2.onclick = () => modConsoleSheet();
  tintSheet(g.icon, g.pkg, g.tint);
}

/* colour the sheet from the app's icon (Settings > Colour from app icon) */
const TINT_CACHE = {};
let LAST_TINT = null;

function tintApply(hex) {
  const c = document.querySelector('#sheet .sheetcard');
  if (!c || !hex) return;
  const dark = document.body.classList.contains('dark') || document.body.classList.contains('pitch');
  c.classList.add('tinted');
  c.style.setProperty('--accent', hex);
  /* on a light sheet the soft tones are pastels of the colour and the ink is a deep shade of it;
     on Dark / Pitch the soft tones are translucent and the ink is a lighter shade */
  c.style.setProperty('--accentD', dark ? hex : shadeHex(hex, -0.10));
  c.style.setProperty('--accentSoft', dark ? hex + '2E' : shadeHex(hex, 0.80));
  c.style.setProperty('--accentLine', dark ? hex + '55' : shadeHex(hex, 0.62));
  c.style.setProperty('--accentInk', dark ? shadeHex(hex, 0.30) : shadeHex(hex, -0.45));
  c.style.setProperty('--glow', hex + '66');
  const ch = v => { const x = parseInt(v, 16) / 255; return x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); };
  const L = 0.2126 * ch(hex.slice(1, 3)) + 0.7152 * ch(hex.slice(3, 5)) + 0.0722 * ch(hex.slice(5, 7));
  c.style.setProperty('--accentText', L > 0.45 ? '#151515' : '#fff');
}

function tintFromImage(src, pkg) {
  const img = new Image();
  img.onload = () => {
    try {
      const cv = document.createElement('canvas'); cv.width = cv.height = 32;
      const cx = cv.getContext('2d'); cx.drawImage(img, 0, 0, 32, 32);
      const d = cx.getImageData(0, 0, 32, 32).data;
      let r = 0, g = 0, b = 0, w = 0;
      for (let i = 0; i < d.length; i += 4) {
        if (d[i + 3] < 200) continue;
        const mx = Math.max(d[i], d[i + 1], d[i + 2]), mn = Math.min(d[i], d[i + 1], d[i + 2]);
        const sat = mx ? (mx - mn) / mx : 0, lum = (mx + mn) / 510;
        const wt = sat * sat * (1 - Math.abs(lum - 0.5));
        r += d[i] * wt; g += d[i + 1] * wt; b += d[i + 2] * wt; w += wt;
      }
      if (w < 0.5) { try { BR.log('tint ' + pkg + ': icon has no colour'); } catch (e) { } return; }
      const hex = '#' + ((1 << 24) | (Math.round(r / w) << 16) | (Math.round(g / w) << 8) | Math.round(b / w)).toString(16).slice(1).toUpperCase();
      LAST_TINT = { pkg: pkg, hex: hex };
      tintApply(hex);
      try { BR.log('tint ' + pkg + ' (from the icon): ' + hex); } catch (e) { }
    } catch (e) { try { BR.log('tint ' + pkg + ': canvas refused'); } catch (er) { } }
  };
  img.onerror = () => { try { BR.log('tint ' + pkg + ': icon did not load'); } catch (e) { } };
  img.src = src;
}

function tintSheet(src, pkg, given) {
  if (given && given.indexOf('#') === 0) { LAST_TINT = { pkg: pkg, hex: given }; tintApply(given); try { BR.log('tint ' + pkg + ' (with the group): ' + given); } catch (e) { } return; }
  if (LAST_TINT && pkg && LAST_TINT.pkg === pkg) { tintApply(LAST_TINT.hex); return; }
  const card = document.querySelector('#sheet .sheetcard'); if (!card) return;
  if (pkg && typeof BR.iconTint === 'function') {
    let hex = '';
    try { hex = BR.iconTint(pkg) || ''; } catch (e) { }
    if (hex) {
      tintApply(hex);
      LAST_TINT = { pkg: pkg, hex: hex };
      try { BR.log('tint ' + pkg + ': ' + hex); } catch (e) { }
      return;
    }
    try { BR.log('tint ' + pkg + ': none from the app'); } catch (e) { }
    try {
      const data = (typeof BR.icon === 'function') ? (BR.icon(pkg) || '') : '';
      if (data && data.indexOf('data:') === 0) { tintFromImage(data, pkg); return; }
    } catch (e) { }
    /* the icon may not be readable at the first call: try once more, shortly after */
    setTimeout(() => {
      try {
        const again = BR.iconTint(pkg) || '';
        if (again) { LAST_TINT = { pkg: pkg, hex: again }; tintApply(again); try { BR.log('tint ' + pkg + ' (retry): ' + again); } catch (e) { } }
      } catch (e) { }
    }, 350);
  }
  const apply = hex => { if (hex) { tintApply(hex); if (pkg) LAST_TINT = { pkg: pkg, hex: hex }; } };
  if (TINT_CACHE[src]) { apply(TINT_CACHE[src]); return; }
  const img = new Image();
  img.onload = () => {
    try {
      const cv = document.createElement('canvas'); cv.width = cv.height = 24; const cx = cv.getContext('2d'); cx.drawImage(img, 0, 0, 24, 24);
      const d = cx.getImageData(0, 0, 24, 24).data; let r = 0, g = 0, b = 0, w = 0;
      for (let i = 0; i < d.length; i += 4) {
        if (d[i + 3] < 200) continue; const mx = Math.max(d[i], d[i + 1], d[i + 2]), mn = Math.min(d[i], d[i + 1], d[i + 2]);
        const sat = mx ? (mx - mn) / mx : 0, lum = (mx + mn) / 510; const wt = sat * sat * (1 - Math.abs(lum - 0.5));
        r += d[i] * wt; g += d[i + 1] * wt; b += d[i + 2] * wt; w += wt;
      }
      if (w < 0.5) return; r = Math.round(r / w); g = Math.round(g / w); b = Math.round(b / w);
      const hex = '#' + ((1 << 24) | (r << 16) | (g << 8) | b).toString(16).slice(1).toUpperCase(); TINT_CACHE[src] = hex; apply(hex);
    } catch (e) { }
  };
  img.src = src;
}

/* Magisk / KernelSU / APatch modules */
let MODQ = [];   // modules waiting to be flashed together
let MOD_FLASH_DONE = null, MOD_FLASH_FAILED = false;

/* the batch, as a list: each module with its own state, so the progress of every one is visible */
function modQueueHtml() {
  if (!MODQ_RUN || MODQ_RUN.list.length < 2) return '';
  const rows = MODQ_RUN.list.map((g, i) => {
    const st = MODQ_RUN.state[i] || 'wait';
    const chip = st === 'ok' ? '<span class="chip ok">Done</span>'
      : st === 'fail' ? '<span class="chip bad">Failed</span>'
      : st === 'run' ? '<span class="chip pr">Flashing…</span>'
      : '<span class="chip">Waiting</span>';
    return '<div class="lrow" style="padding:8px 2px">' +
      '<div class="lmain"><div class="ltitle" style="font-size:13px">' + esc(g.label) + '</div>' +
      (g.versionName ? '<div class="lsub">' + esc(g.versionName) + '</div>' : '') + '</div>' + chip + '</div>';
  }).join('');
  return '<div class="card list" style="padding:2px 14px;margin-bottom:12px;max-height:170px;overflow:auto">' + rows + '</div>';
}



function moduleSheet(g, extra) {
  const m = g.module || {};
  /* a second module picked while the sheet is open joins the first instead of replacing it */
  if (!extra) MODQ = [];
  if (!MODQ.some(x => x.pkg === g.pkg && (x.apks[0] || {}).path === (g.apks[0] || {}).path)) MODQ.push(g);
  QUEUE = { groups: [g], i: 0, src: 'module', prof: activeProfile(), results: [], from: '' };
  CUR = { g: g, over: {}, prof: activeProfile() };
  if (MODQ.length > 1) {
    const rows = MODQ.map((x, i) => '<div class="lrow"><span class="chip pr">' + (i + 1) + '</span><div class="lmain"><div class="ltitle">' + esc(x.label) + '</div>' +
      '<div class="lsub">' + esc((x.module || {}).id || x.pkg) + (x.versionName ? ' · ' + esc(x.versionName) : '') + '</div></div>' +
      '<button class="iconbtn" data-modrm="' + i + '" aria-label="Remove">' + SVG.x + '</button></div>').join('');
    openSheet('<div class="sheethead"><b>Flash ' + MODQ.length + ' modules</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>' +
      '<div class="card list" style="padding:0">' + rows + '</div>' +
      '<div class="warnbox" style="margin-top:10px">' + SVG.warn + '<div>They are flashed one after another. A faulty module can stop the phone from booting.</div></div>' +
      '<div class="sheetbtns"><button class="btn ghost" id="modAdd">Add another</button>' +
      '<button class="btn primary" data-sa="modall">Flash all ' + MODQ.length + '</button></div>');
    const rm = document.querySelectorAll('[data-modrm]');
  rm.forEach(b => b.onclick = () => { MODQ.splice(+b.dataset.modrm, 1); if (MODQ.length) moduleSheet(MODQ[MODQ.length - 1], true); else closeSheet(); });
  const cb = document.getElementById('modConsoleBtn');
  if (cb) cb.onclick = () => modConsoleSheet();
  const add = document.getElementById('modAdd');
    if (add) add.onclick = () => { MODQ_APPEND = true; try { BR.pick(); } catch (e) { } };
    return;
  }
  openSheet('<div class="sheethead"><b>Flash module</b><button class="iconbtn" data-sa="close" aria-label="Close">' + SVG.x + '</button></div>' +
    '<div class="ihead">' + appIcon('', g.label, true) + '<div class="lmain"><div class="ltitle">' + esc(g.label) + '</div><div class="lsub">' + esc(m.id || g.pkg) + '</div><div class="vdiff"><i>' + esc(g.versionName || '') + '</i></div></div></div>' +
    '<div class="chips" style="margin:0 0 14px"><span class="chip pr">Module</span><span class="chip">' + fmtSize(g.apks[0] ? g.apks[0].size : 0) + '</span><span class="chip">Root only</span>' + (m.author ? '<span class="chip">' + esc(m.author) + '</span>' : '') + '</div>' +
    (m.desc ? '<div class="card" style="padding:14px 18px;margin-bottom:10px"><div class="lsub lsubwrap" style="white-space:normal;line-height:1.55">' + esc(m.desc) + '</div></div>' : '') +
    '<div class="warnbox">' + SVG.warn + '<div>A faulty module can stop the phone from booting. Only flash modules you trust and know how to disable.</div></div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-sa="close">Cancel</button><button class="btn primary" data-sa="go">Flash module</button></div>');
}

let MODQ_APPEND = false;

/* flash the collected modules one by one, reporting which one is being written */
async function flashAllModules() {
  if (!MODQ.length) return;
  const list = MODQ.slice();
  MODQ = [];
  MODQ_RUN = { list: list, i: 0, state: list.map(() => 'wait') };
  for (let i = 0; i < list.length; i++) {
    const g = list[i];
    MODQ_RUN.i = i;
    MODQ_RUN.state[i] = 'run';
    MODLOG.push('== ' + (g.label || g.pkg) + (g.versionName ? ' ' + g.versionName : '') + ' ==');
    modLogPaint();
    const q = { groups: [g], i: 0, src: 'module', prof: activeProfile(), results: [], from: '' };
    QUEUE = q; CUR = { g: g, over: {}, prof: q.prof };
    await new Promise(res => {
      MOD_FLASH_DONE = res;
      doInstallCurrent();
    });
    MODQ_RUN.state[i] = MOD_FLASH_FAILED ? 'fail' : 'ok';
    /* repaint the list so this module's outcome is on screen while the next one starts */
    if (MODQ_RUN && list.length > 1) { try { progressSheet(list[Math.min(i + 1, list.length - 1)], MOD_FLASH_FAILED ? 'Stopped' : 'Done', MOD_FLASH_FAILED ? 100 : 100); } catch (e) { } }
    if (MOD_FLASH_FAILED) { toast('Stopped at ' + g.label + ' — the rest were not flashed'); break; }
  }
  MOD_FLASH_DONE = null;
  setTimeout(() => { MODQ_RUN = null; }, 1500);
}

async function doInstallCurrent() {
  const q = QUEUE, g = CUR.g; if (!q) return;
  const x = g.module ? { hard: [], soft: [], warn: [] } : gate(g, q.prof, CUR.over);
  const confirmTxt = x.soft.slice();
  if (confirmTxt.length) { const ok = await confirmSheet('Install anyway?', confirmTxt.join(' '), 'Install anyway', true); if (!ok) { installSheet(); return; } }
  if (!(await askUnlock())) { toast('Install cancelled — the device was not unlocked'); installSheet(); return; }
  progressSheet(g, 'Preparing', 3);
  const job = buildJob(g, q.prof, CUR.over, false, true);
  CUR.jobId = job.id;
  let r = await runJob(job, e => {
    if (e.msg) PROG.stage = e.msg;
    const raw = Number(e.pct);
    PROG.lastTick = Date.now();
    if (raw < 0) progTo(-1); else progTo(Math.max(3, Math.min(100, raw || 0)));
  });
  /* the chosen authorizer may be missing: try whichever is actually available before giving up */
  if (!r.ok && /NO_AUTHORIZER|UNAVAILABLE/i.test(r.code || '') && LS.get('tryAllAuth', true) && job.opts.mode !== 'auto') {
    toast('Trying another authorizer…');
    job.opts.mode = 'auto';
    r = await runJob(job, e => { const b = $('#pgBar'), t = $('#pgTxt'); if (b) b.style.width = Math.max(3, e.pct || 0) + '%'; if (t) t.textContent = e.msg || ''; });
  }
  r.label = g.label; recordHistory(r, g); q.results.push(r);
  S.lastInstalled = { pkg: r.pkg || r.clone || g.pkg, clone: !!r.clone };
  if (sheetOpen() || true) resultSheet(g, r);
  if (r.ok && !g.module) { S.apps = null; }
}

async function installAllRest() {
  const q = QUEUE; if (!q) return;
  if (!(await askUnlock())) { toast('Install cancelled — the device was not unlocked'); return; }
  for (; q.i < q.groups.length; q.i++) {
    const g = q.groups[q.i]; CUR = { g, over: Object.assign({}, q.prof), open: {} };
    const x = gate(g, q.prof, CUR.over);
    if (x.hard.length) { q.results.push({ ok: false, code: 'SKIPPED', msg: x.hard[0] }); continue; }
    progressSheet(g, 'Package ' + (q.i + 1) + ' of ' + q.groups.length, 3);
    const r = await runJob(buildJob(g, q.prof, CUR.over, false), e => { const b = $('#pgBar'), t = $('#pgTxt'); if (b) b.style.width = Math.max(3, e.pct || 0) + '%'; if (t) t.textContent = (e.msg || '') + ' · ' + (q.i + 1) + '/' + q.groups.length; });
    r.label = g.label; recordHistory(r, g); q.results.push(r);
  S.lastInstalled = { pkg: r.pkg || r.clone || g.pkg, clone: !!r.clone };
  }
  const ok = q.results.filter(r => r.ok).length, bad = q.results.length - ok;
  QUEUE = null; CUR = null; S.apps = null;
  openSheet('<div class="progwrap"><div class="statebig ' + (bad ? 'bad' : 'ok') + '">' + (bad ? SVG.x : SVG.check) + '</div><div class="ltitle" style="font-size:18px">' + ok + ' installed' + (bad ? ', ' + bad + ' failed' : '') + '</div>' +
    (bad ? '<div class="hintbox">' + q.results.filter(r => !r.ok).map(r => esc((r.label || '') + ': ' + (r.code || '')) + (r.raw ? '<div class="secmono" style="margin-top:6px">' + esc(r.raw) + '</div>' : '')).join('<br>') + '</div>' : '') + '</div><div class="sheetbtns"><button class="btn primary" data-sa="close">Done</button></div>');
  if (route.current === '#/home') renderHome();
}

function sheetClick(e) {
  const t = e.target.closest('[data-sa],[data-acc],[data-sp],[data-tg]'); if (!t) return;
  e.__saDone = true;
  const q = QUEUE, g = CUR && CUR.g;
  if (t.dataset.acc) {
    if (!CUR) return;
    CUR.open = CUR.open || {};
    CUR.open[t.dataset.acc] = !CUR.open[t.dataset.acc];
    const card = t.closest('.acc') || t.parentElement;
    if (card) card.classList.toggle('open', !!CUR.open[t.dataset.acc]);
    return;
  }
  if (t.dataset.sp != null) { const a = g.apks[+t.dataset.sp]; if (!a.split) return; a.sel = !a.sel; t.classList.toggle('on', a.sel); g.size = g.apks.filter(z => z.sel).reduce((s, z) => s + z.size, 0); return; }
  if (t.dataset.tg && t.dataset.tg.indexOf('ov:') === 0) {
    if (!CUR) return;
    const key = t.dataset.tg.slice(3);
    CUR.over[key] = !CUR.over[key];
    const on = !!CUR.over[key];
    /* flip the switch in place — the sheet is never rebuilt, so nothing scrolls or flashes */
    document.querySelectorAll('#sheet [data-tg="ov:' + key + '"]').forEach(el => el.classList.toggle('on', on));
    if (key === 'clone') {
      CUR.cloneTarget = '';
      if (on && g && g.pkg) { try { CUR.cloneTarget = (JSON.parse(BR.cloneName(g.pkg) || '{}').name) || ''; } catch (e) { CUR.cloneTarget = ''; } }
      const sub = document.getElementById('cloneSub'), note = document.getElementById('cloneNote');
      if (sub) sub.textContent = on
        ? 'Goes in as ' + (CUR.cloneTarget || 'choosing a name…') + ' beside the original'
        : 'A second copy that runs next to the installed app';
      if (note) note.hidden = !on;
    }
    return;
  }
  const a = t.dataset.sa;
  if (a === 'close') { discardQueue(); closeSheet(); QUEUE = null; CUR = null; }
  else if (a === 'scan') { scanStart(g); return; }
  else if (a === 'scanopen') { try { BR.openUrl('https://www.virustotal.com/gui/file/' + ((SCAN && SCAN.hashes) || {}).sha256); } catch (e) { } return; }
  else if (a === 'copyMod') { try { BR.copy(MODLOG.join('\n')); toast('Log copied'); } catch (er) { toast('Could not copy'); } return; }
  else if (a === 'modall') { closeSheet(); flashAllModules(); return; }
  else if (a === 'go') doInstallCurrent();
  else if (a === 'all') installAllRest();
  else if (a === 'skip') { if (q.i + 1 < q.groups.length) { q.i++; installSheet(); } else { discardQueue(); closeSheet(); QUEUE = null; CUR = null; } }
  else if (a === 'next') { q.i++; installSheet(); }
  else if (a === 'retry') installSheet();
  else if (a === 'fix' && RESULT_FIX) { CUR.over[RESULT_FIX[0]] = true; doInstallCurrent(); }
  else if (a === 'reboot') { confirmSheet('Reboot now?', 'The phone restarts immediately.', 'Reboot', true).then(ok => { if (ok) BR.reboot(); else closeSheet(); }); }
  else if (a === 'open') {
    const target = String(t.dataset.open || (S.lastInstalled && S.lastInstalled.pkg) || (g && g.pkg) || '').trim();
    if (target) {
      if (typeof BR.launch === 'function') { try { BR.launch(target); } catch (er) { toast('Could not reach the installer'); } }
      else toast('launch() is missing from the bridge');
    }
    else toast('No package name to open');
    setTimeout(() => { closeSheet(); QUEUE = null; CUR = null; }, 160);
  }
  else if (a === 'lsposed') { try { BR.openLsposed(); } catch (e) { toast('No module manager found'); } setTimeout(() => { closeSheet(); QUEUE = null; CUR = null; }, 200); }
  else if (a === 'canceldl') { try { BR.cancelDownload(); } catch (er) { } closeSheet(); }
  else if (a === 'bg') {
    closeSheet();
    /* the panel is gone: the notification is now the only place to watch the progress */
    try { BR.panelHidden(CUR && CUR.jobId ? CUR.jobId : ''); } catch (er) { }
    try { if (OVERLAY) BR.quit(); else BR.hide(); } catch (er) { }
  }
}
function discardQueue() { try { if (QUEUE) QUEUE.groups.forEach(g => g.apks.forEach(a => BR.discard(a.path))); } catch (e) { } }

const HTTP_WAIT = {};
function httpJson(url) { return new Promise(res => { const id = uid(); HTTP_WAIT[id] = res; BR.fetchJson(id, url); setTimeout(() => { if (HTTP_WAIT[id]) { delete HTTP_WAIT[id]; res({ ok: false, error: 'Timed out' }); } }, 30000); }); }

/* ================= events from the native side ================= */
window.packageme = {
  event(e) {
    switch (e.t) {
      case 'analyzing': OVERLAY_SEEN = true;
        if (e.src === 'link') { openSheet('<div class="progwrap"><div class="ltitle">Downloading…</div><div class="bar"><span id="dlBar" style="width:3%"></span></div><div class="lsub" id="dlTxt"></div></div><div class="sheetbtns"><button class="btn ghost" data-sa="canceldl">Cancel</button></div>'); break; }
        openSheet('<div class="progwrap"><div class="spinner" style="margin:0 auto"></div><div class="ltitle" style="margin-top:20px">Reading package…</div><div class="lsub">Checking splits, signature and version</div></div>'); break;
      case 'analyzed': OVERLAY_SEEN = true; handleAnalyzed(e); break;
      case 'pickCancelled': break;
      case 'toast': toast(e.msg); break;
      case 'http': { const w = HTTP_WAIT[e.id]; if (w) { delete HTTP_WAIT[e.id]; w(e); } break; }
      case 'hofPush': { delete HOF_WAIT[e.id]; fameUpDone(!!e.ok, e.msg); if (!e.ok) toast('Could not publish: ' + (e.msg || 'no answer')); break; }
      case 'img': {
        if (window.PMSetup && PMSetup.img(e)) break;       /* the setup screen's channel picture */
        const m = FAME_IMG[e.id];
        delete FAME_IMG[e.id];
        if (e.ok && m && e.uri) {
          m.picLocal = e.uri;
          try { LS.set('fame', FAME || fameCached() || { members: [] }); } catch (er) { }
          /* swap just this picture, instead of redrawing the whole list */
          const key = fameKey(m);
          document.querySelectorAll('#view .card.list .lrow').forEach((r, i) => {
            const mm = (FAME || { members: [] }).members[i];
            if (!mm || fameKey(mm) !== key) return;
            const img = r.querySelector('img');
            if (img) img.src = e.uri;
          });
        }
        break;
      }
      case 'defSet': {
        if (e.ok) {
          toast('PackageMe is now the default for package files');
          try { BR.refreshAuth(); } catch (er) { }
        } else {
          const why = String(e.msg || 'refused');
          openSheet('<div class="sheethead"><b>Could not set the default</b><button class="iconbtn" data-def="x">' + SVG.x + '</button></div>' +
            '<div class="lsub lsubwrap" style="white-space:normal;margin:0 4px 10px">' + esc(why) + '</div>' +
            '<div class="sheetbtns"><button class="btn primary" data-def="x">Close</button></div>');
          $('#sheet').onclick = ev => { if (ev.target.closest('[data-def]')) closeSheet(); };
        }
        break;
      }
      case 'profile': {
        const w = PROFILE_WAIT[e.id];
        if (w) { delete PROFILE_WAIT[e.id]; w(e.ok ? e : null); }
        if (e.rateLimited) S.fameRateLimited = true;      /* stop asking: GitHub counts every request */
        break;
      }
      case 'diag': {
        const dOut = document.getElementById('diagOut');
        if (dOut) dOut.innerHTML = '<div class="card"><div class="secmono" style="white-space:pre-wrap">' + esc(e.body || '') + '</div></div>';
        break;
      }
      case 'icons': {
        const m = e.map || {};
        const hist = LS.get('history', []);
        let ch = false;
        hist.forEach(x => { if (!x.icon && m[x.pkg]) { x.icon = m[x.pkg]; ch = true; } });
        if (ch) LS.set('history', hist);
        Object.keys(m).forEach(p => { ICONS[p] = m[p]; });
        if (route.current === '#/history') renderHistory();
        break;
      }
      case 'moduleLog': {
        MODLOG.push(String(e.msg || ''));
        if (MODLOG.length > 200) MODLOG.shift();
        modLogPaint();
        break;
      }
      case 'vtUp': { vtUpPaint(e.msg || 'Working', e.pct || 0); break; }
      case 'vtDone': {
        if (!e.ok) { vtUpPaint('Failed: ' + (e.msg || ''), 0); toast('Upload failed: ' + (e.msg || '')); break; }
        if (e.link) {
          /* uploaded without a key: show the link and the one tap that asks VirusTotal about it */
          vtUpPaint('Uploaded', 100);
          openSheet('<div class="sheethead"><b>Uploaded</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>' +
            '<div class="card"><div class="ltitle">The file is on GoFile</div>' +
            '<div class="secmono" style="margin-top:6px">' + esc(e.link) + '</div></div>' +
            '<div class="hintbox">VirusTotal cannot be asked about a file without its key. Open the link on their site and it will scan it — or paste your free key in Settings › Network and the app will do the whole thing itself.</div>' +
            '<div class="sheetbtns"><button class="btn ghost" id="vtCopy">Copy link</button>' +
            '<button class="btn primary" id="vtScanLink">Scan this link on VirusTotal</button></div>');
          const fr = document.getElementById('vtFresh');
  if (fr) fr.onclick = () => {
    try {
      const sha = (SCAN && SCAN.hashes && SCAN.hashes.sha256) || SEC_SHA[g.pkg] || '';
      if (sha) { const c = vtCache(); delete c[sha]; LS.set('vtCache', c); }
      const sid = uid();
      SCAN = { id: sid, pkg: g.pkg, file: (SCAN && SCAN.file) || '', busy: true };
      SCAN.timer = setTimeout(() => {
        if (SCAN && SCAN.id === sid && SCAN.busy) {
          SCAN = { id: sid, pkg: g.pkg, busy: false, vt: { error: 'VirusTotal did not answer — try again' } };
          if (CUR) installSheet();
        }
      }, 60000);
      SEC = null;
      if (CUR) installSheet();
      BR.secCheck(sid, g.pkg);
      toast('Asking VirusTotal again');
    } catch (e) { }
  };
  const det = document.querySelector('[data-vtdetail]');
  if (det) det.onclick = () => vtDetailSheet(vt, (SCAN && SCAN.hashes) || {});
  const cp = document.getElementById('vtCopy');
          if (cp) cp.onclick = () => { try { BR.copy(e.link); toast('Link copied'); } catch (er) { } };
          const sl = document.getElementById('vtScanLink');
          if (sl) sl.onclick = () => { try { BR.openUrl('https://www.virustotal.com/gui/home/url'); } catch (er) { } };
          break;
        }
        vtUpPaint('Report ready', 100);
        SEC = { pkg: e.pkg, hashes: e.hashes, vt: e.vt || {} };
        scanResultSheet({ pkg: e.pkg }, e.vt || {});
        break;
      }
      case 'dexoptDone': {
        if (e.ok) toast('Optimised');
        else toast('Could not optimise: ' + (e.msg || 'unknown'));
        break;
      }
      case 'secResult': {
        /* matched by id: the answer for a file carries the file's name, not the package name */
        if (SEC_ID && e.id === SEC_ID && !(SCAN && SCAN.busy)) { clearTimeout(SEC_TIMER); SEC_BUSY = false; SEC = e; if (route.current === '#/security') secRepaint(); break; }
        if (SCAN && (SCAN.id ? e.id === SCAN.id : e.pkg === SCAN.pkg)) {
          clearTimeout(SCAN.timer);
          SCAN = { id: SCAN.id, pkg: SCAN.pkg, file: e.file || SCAN.file || '', busy: false,
                   vt: e.vt || {}, hashes: e.hashes || {}, uploaded: SCAN.uploaded || '' };
          if (CUR) installSheet();
          scanResultSheet(CUR ? CUR.g : { pkg: e.pkg }, e.vt || {});
        }
        break;
      }
      case 'appIcons': {
        const map = e.map || {};
        Object.keys(map).forEach(pkg => {
          ICONS[pkg] = map[pkg];
          document.querySelectorAll('[data-ic="' + pkg + '"]').forEach(el => {
            const img = el.querySelector('img');
            if (img) img.src = map[pkg];
            else el.innerHTML = '<img alt="" decoding="async" src="' + map[pkg] + '">';
          });
        });
        (S.apps || []).forEach(a => { if (map[a.pkg]) a.icon = map[a.pkg]; });
        break;
      }
      case 'secResult': {
        SEC_BUSY = false;
        /* keep every answer: a file checked once answers from the device next time, with no network at all */
        try { if (e.ok && e.hashes && e.hashes.sha256 && e.vt) vtCachePut(e.hashes.sha256, e.vt); } catch (er) { }
        if (!e.ok) { SEC = null; toast(e.msg || 'The check failed'); if (route.current === '#/security') secRepaint(); break; }
        SEC = e; if (e.hashes && e.hashes.sha256) vtCachePut(e.hashes.sha256, e.vt); if (route.current === '#/security') secRepaint();
        break;
      }
case 'hofData': {
        S.fameSyncing = false;
        if (FAME_PULL[e.id]) { const w = FAME_PULL[e.id]; delete FAME_PULL[e.id]; w(e); }
        /* A refresh the user asked for wins. The ordinary poll answers from a copy that can be a day old — if it
           replaced the fresh list, the live pictures and names would flip back to the old ones moments after
           they appeared, which is exactly what was happening. */
        if (e.force) FAME_FORCED_AT = Date.now();
        else if (FAME_FORCED_AT && (Date.now() - FAME_FORCED_AT) < 10 * 60 * 1000) break;
        setTimeout(() => { try { (FAME || { members: [] }).members.forEach(m => fameCachePic(m)); } catch (er) { } }, 900);
        if (e.ok && e.body) {
          try {
            const o = JSON.parse(e.body);
            if (o && Array.isArray(o.members)) {
              const had = FAME || { members: [] };
              const before = JSON.stringify(had.members);
              if (JSON.stringify(o.members) !== before) {
                const old = {};
                had.members.forEach(m => { old[fameKey(m)] = 1; });
                const fresh = o.members.filter(m => !old[fameKey(m)]).map(fameKey);
                FAME = { members: o.members };
                LS.set('fame', FAME);
                fameRepaint(fresh);
              }
            }
          } catch (er) { }
        } else {
          fameRepaint(null);
        }
        break;
      }
      case 'hofPull':
        S.fameSyncing = false;
        if (e.ok && e.body) fameApplyRemote(e.body);
        else if (e.ok && !e.body && (S.newsTab || 'ann') === 'fame' && route.current === '#/announcements') renderAnnouncements();
        if (e.ok && !e.body && fameIsAdmin() && !S.hofSeeded) {
          /* nothing published yet (or it expired): the owner's device puts the list back */
          S.hofSeeded = true;
          setTimeout(() => fameSyncPublish(), 600);
        }
        break;


      case 'text': { const tr = FAME_TEXT[e.id]; if (tr) { delete FAME_TEXT[e.id]; tr(e.ok ? e.body : null); } break; }
      case 'dlprogress': { const b = $('#dlBar'), t = $('#dlTxt'); if (b && e.pct >= 0) b.style.width = Math.max(3, e.pct) + '%'; if (t) t.textContent = e.total > 0 ? fmtSize(e.done) + ' / ' + fmtSize(e.total) : fmtSize(e.done); break; }
      case 'linkBlocked': confirmSheet('Network access is off', 'Turn it on to download “' + String(e.url).slice(0, 80) + '” and install it?', 'Turn on').then(ok => { if (ok) { LS.set('net', true); BR.setNet(true); BR.downloadLink(e.url); } }); break;
      case 'progress': {
        if (DONE_JOBS.has(e.id)) break;          /* a late event must not reopen the progress sheet */
        const p = PENDING[e.id];
        if (p && p.progress) { p.progress(e); break; }
        /* the popup mode has no promise attached: paint the bar straight from the event */
        if (e.msg) PROG.stage = e.msg;
        const raw = Number(e.pct);
        PROG.lastTick = Date.now();
        if (raw < 0) progTo(-1);                       /* no measurable number: show motion */
        else progTo(Math.max(2, Math.min(100, raw || 0)));
        break;
      }
      case 'result': {
        DONE_JOBS.add(e.id);
        if (MOD_FLASH_DONE) {
          const res = MOD_FLASH_DONE; MOD_FLASH_DONE = null;
          MOD_FLASH_FAILED = !e.ok;
          try { res(e); } catch (er) { }
        }
        if (S.autoPopup) { S.autoPopup = false; try { closeSheet(); } catch (er) { } }
        const p = PENDING[e.id];
        if (p) { delete PENDING[e.id]; p.done(e); }
        else { recordHistory(e, null); toast((e.label || e.pkg) + (e.ok ? ' installed' : ' failed: ' + (e.code || ''))); if (route.current === '#/home') renderHome(); }
        break;
      }
      case 'info': toast(e.msg || ''); break;
      case 'perms': permsSheet(e.pkg, e.list || []); break;
      case 'sigInfo': sigSheet(e.pkg, e.sigs || []); break;
      case 'adbPorts': {
        S.adbPorts = { connect: e.connect || 0, pairing: e.pairing || 0, host: e.host || '' };
        if (e.connect) { LS.set('adbPort', e.connect); if (e.host) LS.set('adbHost', e.host); }
        if (e.pairing) S.adbPorts = Object.assign({}, S.adbPorts, { pairing: e.pairing, host: e.host || '127.0.0.1' });
        if (e.pairing && LS.get('mode', 'auto') === 'adb') { try { BR.pairPrompt(e.host || '', e.pairing, LS.get('mode', 'auto') === 'adb'); } catch (er) { } }
        if (route.current === '#/authorizer') renderAuthorizer();
        toast(e.connect ? ('Found port ' + e.connect) : 'No wireless debugging port found');
        break;
      }
      case 'adbState': if (LS.get('mode', 'auto') !== 'adb') break;
        if (!e.ok && route.current === '#/authorizer' && !S.pairShown) { S.pairShown = true; setTimeout(() => adbPairSheet(), 400); }
        S.adb = e; if (route.current === '#/authorizer') renderAuthorizer(); break;
      case 'adbStateOld': S.adb = { ok: !!e.ok, msg: e.msg || '' }; if (route.current === '#/authorizer') renderAuthorizer(); break;
      case 'asksState': S.asks = e; if (route.current === '#/settings') renderSettings(); break;
      case 'moduleState': S.module = e; if (route.current === '#/settings') renderSettings(); break;
      case 'dualDone': toast(e.ok ? 'Dual app installed' : ('Could not create the dual app: ' + (e.msg || ''))); if (e.ok) { S.apps = null; try { BR.listApps(); } catch (er) { } } break;
      case 'launchFailed': break;   /* the log has the reason; the Open button stays silent */
      case 'shizukuState': {
        S.auth.shizuku = Object.assign({}, S.auth.shizuku || {}, { granted: !!e.granted, running: true, lib: true });
        toast(e.granted ? 'Shizuku access granted' : 'Shizuku access was refused');
        if (window.PMSetup) PMSetup.update();
        if (route.current === '#/authorizer') renderAuthorizer();
        if (route.current === '#/home') renderHome();
        break;
      }
      case 'root': S.auth.root = e.ok ? 'yes' : 'no'; if (window.PMSetup) PMSetup.update(); if (route.current === '#/authorizer') renderAuthorizer(); if (route.current === '#/home') renderHome(); break;
      case 'debloatRefreshed':
        if (S.syncPending) { finishSync(!!e.ok); break; }
        toast(e.ok ? ('Debloat list updated · ' + e.count + ' entries') : ('Could not update: ' + (e.msg || '')));
        S.dlList = null;
        try { BR.debloat(); } catch (er) { }
        if (route.current === '#/debloat') renderDebloat();
        break;
      case 'debloat': S.dlList = e.list; if (route.current === '#/debloat') renderDebloat(); break;
      case 'debloatDone': {
        const bt = S.dlBatch;
        if (bt) {
          bt.left--; if (e.ok) bt.ok++; else bt.fail++;
          if (bt.left <= 0) {
            toast((bt.action === 'restore' ? 'Restored ' : 'Removed ') + bt.ok + (bt.fail ? ' · ' + bt.fail + ' failed' : ''));
            S.dlBatch = null; S.dlList = null; S.apps = null;
            try { BR.debloat(); } catch (er) { } try { BR.listApps(); } catch (er) { }
            if (S.dl) { S.dl.picked = []; S.dl.sel = false; }
            if (route.current === '#/debloat') renderDebloat();
          }
          break;
        }
        const btn = S.dlSheetBtn;
        if (btn) {
          btn.disabled = false;
          btn.textContent = S.dlSheetAction === 'restore' ? 'Restore' : 'Remove';
          S.dlSheetBtn = null;
        }
        toast(e.ok ? (e.action === 'restore' ? 'Restored' : 'Removed') : ('Failed: ' + (e.msg || 'unknown error')));
        if (e.ok) {
          S.dlList = null; S.apps = null;
          try { BR.debloat(); } catch (er) { } try { BR.listApps(); } catch (er) { }
          closeSheet();
          if (route.current === '#/debloat') renderDebloat();
        }
        break;
      }
      case 'apps':
        S.apps = e.list || [];
        /* every row that came with its icon is already in the cache: the list paints with pictures */
        S.apps.forEach(a => { if (a.icon) ICONS[a.pkg] = a.icon; });
        if (route.current === '#/apps') renderApps(); else prefetchIcons();
        break;
      case 'icons': {
        const m = e.map || {};
        Object.keys(m).forEach(pkg => {
          if (!m[pkg]) return;
          ICONS[pkg] = m[pkg];
          const el = document.querySelectorAll('[data-ic="' + pkg + '"]');
          if (el && el.length) el.forEach(x => { if (!x.querySelector('img')) x.innerHTML = '<img alt="" src="' + m[pkg] + '">'; });
        });
        break;
      }
      case 'uninstalled': toast(e.ok ? 'Uninstalled' : ('Failed: ' + (e.code || e.msg))); if (e.ok) { S.apps = null; if (route.current === '#/apps') loadApps(); } break;
      case 'appAction': toast(e.ok ? 'Done' : ('Failed: ' + (e.msg || e.code))); if (route.current === '#/apps') loadApps(); break;
      case 'uninstallRequest': S.pendingUninstall = e.pkg; appSheet(e.pkg, true); break;
      case 'unlock': { const f = PENDING_UNLOCK[e.id]; if (f) { delete PENDING_UNLOCK[e.id]; f(!!e.ok); } break; }
      case 'cloneTest': {
        const ok = !!e.ok;
        openSheet('<div class="progwrap"><div class="statebig ' + (ok ? 'ok' : 'bad') + '">' + (ok ? SVG.check : SVG.x) + '</div>' +
          '<div class="ltitle" style="font-size:17px">' + (ok ? 'Cloning works on this device' : 'Cloning failed') + '</div>' +
          '<div class="lsub lsubwrap" style="margin-top:6px">' + (ok ? esc(e.expected) + ' · ' + fmtSize(e.size) : esc(e.error || 'The clone could not be written')) + '</div>' +
          (ok ? '<div class="hintbox" style="text-align:center">PackageMe’s own APK was rewritten, signed again and read back as <b>' + esc(e.readBack) + '</b>.</div>'
            : '<div class="hintbox" style="text-align:center">Nothing was installed. The log in Settings › Logs has the details.</div>') + '</div>' +
          '<div class="sheetbtns"><button class="btn primary" data-sa="close">Done</button></div>');
        break;
      }
      case 'resume': refreshAuth(); break;
    }
  }
};

/* ================= auth status ================= */
function refreshAuth() {
  S.auth = Object.assign({}, S.auth, jget('auth'));
  S.info = jget('info', S.info);
  if (route.current === '#/home') renderHome();
  if (route.current === '#/authorizer') renderAuthorizer();
}
function modeState(m) {
  if (m === 'adb') return S.adb && S.adb.ok ? { ok: true, name: 'Ready' } : { ok: false, name: 'Not connected' };
  const a = S.auth, sz = a.shizuku || {};
  if (m === 'auto') return { ok: true, text: 'Ready' };
  if (m === 'root') return a.root === 'yes' ? { ok: true, text: 'Ready' } : a.root === 'no' ? { ok: false, text: 'No access' } : { ok: null, text: 'Not checked' };
  if (m === 'shizuku') {
    if (!sz.lib) return { ok: false, text: 'Library missing' };
    if (!sz.installed && !sz.running) return { ok: false, text: 'Not installed' };
    if (!sz.running) return { ok: false, text: 'Not running' };
    if (!sz.granted) return { ok: null, text: 'Needs permission' };
    return { ok: true, text: 'Ready' };
  }
  if (m === 'dhizuku') return { ok: false, text: 'Not in this build' };
  if (m === 'system') return a.privileged ? { ok: true, text: 'Silent' } : a.canInstall === false ? { ok: null, text: 'Needs permission' } : { ok: true, text: 'Ready' };
  return { ok: null, text: '' };
}
function stateChip(st) { return '<span class="chip ' + (st.ok === true ? 'ok' : st.ok === false ? 'warn' : '') + '">' + esc(st.text) + '</span>'; }
function dotFor(st) { return '<span class="dot ' + (st.ok === true ? 'ok' : st.ok === false ? 'bad' : 'warn') + '"></span>'; }

/* ================= Home ================= */
/* who made it — shown in About › Credits */
const DEV = {
  name: 'BonkerUnkil (Bonki)',
  age: '20',
  role: 'Prompt Engineering · Android Debugging · UI/UX Designer',
  telegram: '@WorkFluentlySupport',
  telegramUrl: 'https://t.me/WorkFluentlySupport',
  owner: 'MockUpToAlive'
};
/* the Telegram mark, inlined so the About page needs no network */
const TG_ICON = '<svg class="tglogo" width="22" height="22" aria-label="Telegram" xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 240 240"><defs><linearGradient id="tgGrad" x1="120" y1="240" x2="120" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#1d93d2"/><stop offset="1" stop-color="#38b0e3"/></linearGradient></defs><circle cx="120" cy="120" r="120" fill="url(#tgGrad)"/><path d="M81.229,128.772l14.237,39.406s1.78,3.687,3.686,3.687,30.255-29.492,30.255-29.492l31.525-60.89L81.737,118.6Z" fill="#c8daea"/><path d="M100.106,138.878l-2.733,29.046s-1.144,8.9,7.754,0,17.415-15.763,17.415-15.763" fill="#a9c6d8"/><path d="M81.486,130.178,52.2,120.636s-3.5-1.42-2.373-4.64c.232-.664.7-1.229,2.1-2.2,6.489-4.523,120.106-45.36,120.106-45.36s3.208-1.081,5.1-.362a2.766,2.766,0,0,1,1.885,2.055,9.357,9.357,0,0,1,.254,2.585c-.009.752-.1,1.449-.169,2.542-.692,11.165-21.4,94.493-21.4,94.493s-1.239,4.876-5.678,5.043A8.13,8.13,0,0,1,146.1,172.5c-8.711-7.493-38.819-27.727-45.472-32.177a1.27,1.27,0,0,1-.546-.9c-.093-.469.417-1.05.417-1.05s52.426-46.6,53.821-51.492c.108-.379-.3-.566-.848-.4-3.482,1.281-63.844,39.4-70.506,43.607A3.21,3.21,0,0,1,81.486,130.178Z" fill="#fff"/></svg>';

/* the owner card's mark; replaced by their logo file when it is added */
function ownerMark(size) {
  const t = LS.get('theme', 'material');
  const bg = t === 'material' ? 'linear-gradient(135deg,#7FA655,#3F5E25)'
           : (t === 'dark' || t === 'pitch') ? 'linear-gradient(135deg,#2B3245,#0F131E)'
           : 'linear-gradient(135deg,#22A0FF,#0A1DEF)';
  return '<span class="ownermark" style="width:' + size + 'px;height:' + size + 'px;background:' + bg + '">W</span>';
}

/* the PackageMe mark, from pm-logo.js, in the palette of the current theme */
function pmLogo(size) {
  const t = LS.get('theme', 'material');
  const v = t === 'material' ? 'material' : (t === 'dark' || t === 'pitch') ? 'dark' : 'light';
  try {
    if (window.PMLogo) return '<span class="pmlogo" style="width:' + size + 'px;height:' + size + 'px">' +
      window.PMLogo.svg({ variant: v, uid: 'lg' + size }) + '</span>';
  } catch (e) { }
  return SVG.file;
}

/* Setting PackageMe as the default installer. Android has no public API for it, so the app shows
   the system chooser with its own APK — pick PackageMe there and tap "Always". */
function defaultInstallerSheet() {
  const a = S.auth || {};
  openSheet('<div class="sheethead"><b>Default installer</b><button class="iconbtn" data-def="x">' + SVG.x + '</button></div>' +
    '<div class="lsub lsubwrap" style="white-space:normal;margin:0 4px 12px">Two ways work. The first is this app’s own settings page; the second is the file manager’s “Open with” menu, which is what One UI actually respects.</div>' +
    '<div class="card list" style="padding:0">' +
      '<div class="lrow" data-def="force"><div class="lmain"><div class="ltitle">Set PackageMe as the default <span class="chip ok">root · Shizuku</span></div>' +
        '<div class="lsub">Clears the current handler and registers this app — no chooser, no “Always” needed</div></div>' + SVG.chev + '</div>' +
      '<div class="lrow" data-def="openby"><div class="lmain"><div class="ltitle">Open by default</div>' +
        '<div class="lsub">This app’s page in system settings — “Open by default”, then “Always”</div></div>' + SVG.chev + '</div>' +
      '<div class="lrow" data-def="files"><div class="lmain"><div class="ltitle">Open an APK from My Files</div>' +
        '<div class="lsub">Tap an APK there → Open with → PackageMe → Always</div></div>' + SVG.chev + '</div>' +
      (a.canInstall === false ? '<div class="lrow" data-def="unknown"><div class="lmain"><div class="ltitle">Allow installing apps</div>' +
        '<div class="lsub">Needed before anything can install</div></div>' + SVG.chev + '</div>' : '') +
      '<div class="lrow" data-def="sys"><div class="lmain"><div class="ltitle">Default apps</div>' +
        '<div class="lsub">The system list, if your ROM has a package installer row</div></div>' + SVG.chev + '</div>' +
    '</div>' +
    '<div class="hintbox" style="margin-top:12px">Android has no switch that names a third-party app as “the installer”. It only remembers your answer to “Open with”. If One UI greys that out, Root, Shizuku or the module installs without it.</div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-def="x">Close</button><button class="btn primary" data-def="force">Make it the default</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-def]'); if (!t) return;
    const w = t.dataset.def;
    if (w === 'x') { closeSheet(); return; }
    if (w === 'force') {
      closeSheet();
      toast('Registering PackageMe…');
      try { BR.setDefaultPrivileged(uid()); } catch (er) { toast('Root or Shizuku is needed for this'); }
      return;
    }
    if (w === 'openby') { try { BR.openAppDefaults(); } catch (er) { } closeSheet(); toast('Tap “Open by default”, then “Always”'); return; }
    if (w === 'files') { try { BR.openFilesApp(); } catch (er) { } closeSheet(); return; }
    if (w === 'unknown') { try { BR.requestInstallPermission(); } catch (er) { } closeSheet(); return; }
    if (w === 'sys') { try { BR.openDefaultApps(); } catch (er) { } closeSheet(); return; }
  };
}

function renderHome() {
  const prof = activeProfile(), mode = effMode(prof), st = modeState(mode);
  const hist = LS.get('history', []);
  const a = S.auth;
  let h = '<div id="updBanner"></div><div class="card hero"><div class="hlogo pm">' + pmLogo(84) + '</div><h2>Install apps</h2>' +
    '<p>Open an APK, APKS, APKM, XAPK or a ZIP of them.<br>You can also open files from any app and choose PackageMe.</p>' +
    '<button class="btn primary btnblock" id="pickBtn">Choose files</button>' +
    '<button class="btn ghost btnblock" id="modBtn" style="margin-top:10px">' + SVG.package + '<span>Flash modules</span></button>' +
    '<button class="btn ghost btnblock" id="linkBtn" style="margin-top:10px">' + SVG.link + '<span>Install from link</span></button></div>';
  h += '<div class="card list" style="padding:0">' +
    '<div class="lrow" data-go="#/authorizer">' + dotFor(st) + '<div class="lmain"><div class="ltitle">Authorizer · ' + esc(MODES[mode].name) + '</div><div class="lsub">' + esc(st.ok === true ? 'Installs run with these rights' : (mode === 'root' ? 'Tap to check root access' : 'Tap to set it up')) + '</div></div>' + stateChip(st) + SVG.chev + '</div>' +
    '<div class="lrow" data-go="#/profiles"><span class="dot ok"></span><div class="lmain"><div class="ltitle">Profile · ' + esc(prof.name) + '</div><div class="lsub">' + esc(INSTALL_MODES[effInstallMode(prof)].name) + ' install' + (prof.installer ? ' · as ' + esc(prof.installer) : '') + '</div></div>' + SVG.chev + '</div>' +
    '<div class="lrow" id="defRow" data-act="defsheet"><span class="dot ' + (a.isDefault ? 'ok' : 'warn') + '"></span><div class="lmain"><div class="ltitle">Default installer</div><div class="lsub">' + (a.isDefault ? 'Package files open here' : 'Tap to make package files open here') + '</div></div><span class="chip ' + (a.isDefault ? 'ok' : '') + '">' + (a.isDefault ? 'Set' : 'Not set') + '</span></div>' +
    '</div>';
  h += '<div class="sect">Recent</div>';
  if (!hist.length) h += '<div class="card empty">Nothing installed yet.<br>Your last installs will appear here.</div>';
  else h += '<div class="card list" style="padding:0">' + hist.slice(0, 12).map((x, i) =>
    '<div class="lrow" data-homerec="' + i + '">' + appIcon(x.icon, x.label) + '<div class="lmain"><div class="ltitle">' + esc(x.label) + '</div><div class="lsub">' + esc(x.v ? x.v + ' · ' : '') + tAgo(x.ts) + (x.ok ? '' : ' · ' + esc(x.code)) + '</div></div><span class="chip ' + (x.ok ? 'ok' : 'warn') + '">' + (x.ok ? 'Installed' : 'Failed') + '</span></div>').join('') + '</div>';
  if (hist.length) h += '<button class="btn ghost btnblock" id="clearHist" style="margin-top:4px">Clear history</button>';
  view().innerHTML = h;
  renderUpdBanner();
  const pb = $('#pickBtn'); if (pb) pb.onclick = () => { MODQ_APPEND = false; BR.pick(); };
  const mb = $('#modBtn'); if (mb) mb.onclick = () => { MODQ = []; MODQ_APPEND = true; toast('Pick one or more module zips'); BR.pick(); };
  const lb = $('#linkBtn'); if (lb) lb.onclick = linkSheet;
  const dr = $('#defRow'); if (dr) dr.onclick = ev => { ev.stopPropagation(); defaultInstallerSheet(); };
  fillHistoryIcons(hist);
  const ch = $('#clearHist'); if (ch) ch.onclick = () => { LS.set('history', []); renderHome(); };
}

function linkSheet() {
  openSheet('<div class="sheethead"><b>Install from link</b><button class="iconbtn" data-lk="x">' + SVG.x + '</button></div>' +
    '<div class="lsub lsubwrap" style="padding:0 6px 10px;white-space:normal">Paste an https link to an APK, APKS, APKM, XAPK, ZIP or module file.</div>' +
    '<input class="fld" id="lkUrl" placeholder="https://" autocomplete="off" spellcheck="false" autocapitalize="off">' +
    '<div class="sheetbtns"><button class="btn ghost" data-lk="paste">Paste</button><button class="btn primary" data-lk="go">Download</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-lk]'); if (!t) return; const k = t.dataset.lk;
    if (k === 'x') closeSheet();
    else if (k === 'paste') { const c = (BR.clip() || '').trim(); if (c) $('#lkUrl').value = c; else toast('Clipboard is empty'); }
    else if (k === 'go') {
      const u = $('#lkUrl').value.trim();
      if (!/^https:\/\/\S+$/i.test(u)) { toast('Enter an https link'); return; }
      if (!LS.get('net', true)) { closeSheet(); confirmSheet('Network access is off', 'Turn it on to download this file?', 'Turn on').then(ok => { if (ok) { LS.set('net', true); BR.setNet(true); BR.downloadLink(u); } }); return; }
      BR.downloadLink(u);
    }
  };
}

/* ================= Authorizer ================= */
/* History rows used to be stored without an icon when the result arrived from a
   background install. The package is installed by then, so ask the system for
   its icon once and remember it. */
function fillHistoryIcons(hist) {
  const rows = document.querySelectorAll('#view .lrow[data-open]');
  let changed = false;
  hist.slice(0, 12).forEach((x, i) => {
    if (x.icon || !x.pkg) return;
    let d = '';
    try { d = BR.icon(x.pkg) || ''; } catch (e) { return; }
    if (!d) return;
    x.icon = d;
    changed = true;
    const el = rows[i] && rows[i].querySelector('.appico');
    if (el) el.innerHTML = '<img alt="" src="' + d + '">';
  });
  if (changed) LS.set('history', hist);
}

/* A pairing wizard that mirrors what the user sees in the developer options: find the pairing service,
   type the code, and get the one line that completes the pairing. */
function adbPairSheet() {
  const ports = S.adbPorts || {};
  const addr = (ports.host && ports.pairing) ? (ports.host + ':' + ports.pairing) : '';
  openSheet('<div class="sheethead"><b>Pair wireless debugging</b><button class="iconbtn" data-pair="x">' + SVG.x + '</button></div>' +
    '<div class="lsub lsubwrap" style="white-space:normal;margin:0 4px 10px">Open <b>Wireless debugging → Pair device with pairing code</b> and type the six digits shown there. The address is found for you.</div>' +
    '<div class="card" style="padding:12px 14px;margin-bottom:10px"><div class="lsub" style="margin:0">' +
      (addr ? 'Pairing service <b>' + esc(addr) + '</b>'
            : '<span id="pairAddr">Not advertised yet — turn on <b>Wireless debugging</b>, open <b>Pair device with pairing code</b>, then tap Find again.</span>') + '</div></div>' +
    '<input class="fld sm" id="pairCode" placeholder="six-digit pairing code" inputmode="numeric" maxlength="6" style="margin-bottom:10px">' +
    '<div class="hintbox" id="pairLine">Shizuku turns that code into a key with SPAKE2 in native code, which is not published for other apps. The code is therefore used by one command; connecting, keeping the link and reconnecting are done here.</div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-pair="x">Close</button>' +
    '<button class="btn primary" data-pair="cmd">Pair</button></div>');
  if (!addr) { try { BR.adbFind(); } catch (er) { } }
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-pair]'); if (!t) return;
    const k = t.dataset.pair;
    if (k === 'x') { closeSheet(); return; }
    if (k === 'cmd') {
      const p2 = S.adbPorts || {};
      const a2 = (p2.host && p2.pairing) ? (p2.host + ':' + p2.pairing) : '';
      const code = ((document.getElementById('pairCode') || {}).value || '').trim();
      if (!a2) { toast('Still looking for the pairing service'); try { BR.adbFind(); } catch (er) { } return; }
      if (!/^\d{6}$/.test(code)) { toast('Enter the six-digit code'); return; }
      const cmd = 'adb pair ' + a2 + ' ' + code;
      try { BR.copy(cmd); } catch (er) { }
      const box = document.getElementById('pairLine');
      if (box) box.innerHTML = '<b>Copied.</b> Run it on a computer with adb:<br><br>' +
        '<span style="font-family:ui-monospace,monospace">' + esc(cmd) + '</span><br><br>' +
        'Then press Connect — the app keeps the link and reconnects by itself.';
      toast('Command copied');
      return;
    }
  };
}

function adbCard() {
  const st = S.adb || {}, ports = S.adbPorts || {};
  const host = LS.get('adbHost', '127.0.0.1'), port = LS.get('adbPort', ports.connect || 5555);
  return '<div class="sect">Wireless debugging</div><div class="card">' +
    '<div class="lrow" style="border-bottom:none;padding:0 0 8px"><div class="lmain">' +
      '<div class="ltitle">adb connection</div>' +
      '<div class="lsub">' + (st.ok ? esc(st.msg || 'Connected') : esc(st.msg || 'Not connected')) + '</div></div>' +
      '<span class="chip ' + (st.ok ? 'ok' : '') + '">' + (st.ok ? 'On' : 'Off') + '</span></div>' +
    (ports.connect ? '<div class="hintbox" style="margin:0 0 10px">Wireless debugging is advertising port <b>' + ports.connect + '</b>' +
      (ports.pairing ? ' (pairing port <b>' + ports.pairing + '</b>)' : '') + '.</div>' : '') +
    (ports.pairing ? '<div class="hintbox" style="margin:0 0 10px">Pairing service on <b>' + esc((ports.host || '127.0.0.1') + ':' + ports.pairing) + '</b> — tap <b>Pair</b> and type the six digits from the phone.</div>' : '') +
    '<div class="rowbtns"><button class="btn ghost" data-adb="pair">Pair</button>' +
      '<button class="btn ghost" data-adb="find">Find port</button>' +
      '<button class="btn primary" data-adb="connect">' + (st.ok ? 'Reconnect' : 'Connect') + '</button>' +
      (st.ok ? '<button class="btn ghost" data-adb="off">Disconnect</button>' : '') + '</div>' +
    '<p class="tiny" style="margin:10px 4px 0">Nothing to type but the six digits: the address is discovered, the connection is held by a background service and reconnects by itself. Wireless debugging on Android 11+ only accepts a <b>paired</b> key over TLS, and the code→key step (SPAKE2) is native code that Shizuku ships and Android does not expose, so that single command runs on a computer once.</p>' +
    '</div>';
}

/* Making PackageMe the default handler for package files. */
async function systemInstallerSetup() {
  const a = S.auth || {};
  if (a.canInstall === false) {
    const ok = await confirmSheet('Allow installing apps', 'Android needs this switch on before any app can install. It opens the right settings page.', 'Open settings');
    if (ok) { try { BR.requestInstallPermission(); } catch (e) { } }
    return;
  }
  if (!a.isDefault) {
    const ok = await confirmSheet('Make PackageMe the default?', 'So package files open here instead of the Android dialog every time.', 'Set as default');
    if (ok) { try { BR.setDefaultInstaller(); } catch (e) { } }
  }
}

function renderAuthorizer() {
  const cur = LS.get('mode', 'auto'), a = S.auth, sz = a.shizuku || {};
  const row = (m, extra) => {
    const st = modeState(m);
    return '<div class="lrow' + (cur === m ? ' sel' : '') + (m === 'dhizuku' ? ' off' : '') + '" data-mode="' + m + '"><span class="radio"></span><div class="lmain"><div class="ltitle">' + esc(MODES[m].name) + '</div><div class="lsub lsubwrap" style="white-space:normal">' + esc(MODES[m].sub) + '</div>' + (extra || '') + '</div>' + stateChip(st) + '</div>';
  };
  let rootBtn = '<div class="rowbtns"><button class="btn ghost" data-act="checkRoot">Check root access</button></div>';
  let szBtn = '';
  if (sz.lib && sz.running && !sz.granted) szBtn = '<div class="rowbtns"><button class="btn primary" data-act="szAllow">Allow Shizuku access</button></div>';
  else if (!sz.lib) szBtn = '<div class="hintbox">Add the Shizuku API libraries to <b>libs/</b> and rebuild — see the README.</div>';
  else if (!sz.running) szBtn = '<div class="hintbox">Start the Shizuku service first, then return here.</div>';
  let sysBtn = a.canInstall === false ? '<div class="rowbtns"><button class="btn primary" data-act="allowUnknown">Allow installing apps</button></div>' : '';
  view().innerHTML = '<div class="card list" style="padding:0">' + row('root', rootBtn) + row('shizuku', szBtn) + row('adb') + row('dhizuku') + '</div>' +
    '<div class="card" style="margin:10px 0"><div class="ltitle" style="font-size:14px">Silent install check</div>' +
      '<div class="lsub" style="margin-top:4px">' +
        'System app: <b>' + (a.priv ? 'yes' : 'no') + '</b> · INSTALL_PACKAGES: <b>' + (a.installGranted ? 'granted' : 'not granted') + '</b>' +
      '</div>' +
      '<div class="lsub" style="margin-top:4px">' + (a.priv ? 'This build holds INSTALL_PACKAGES, so installs need no dialog.'
              : 'Flash the PackageMe module once to give this app INSTALL_PACKAGES.') + '</div>' +
    '</div>' +
    '<p class="tiny">Root, Shizuku and Wireless debugging install silently, replace system apps, set the install source, allow downgrades and copy OBB data.</p>' +
    adbCard();
}

/* ================= Apps ================= */
function loadApps() { try { BR.listApps(); } catch (e) { } }
function renderApps() {
  if (!S.apps) { view().innerHTML = spinner(); return; }
  const f = S.appsFilter, q = S.appsQuery.trim().toLowerCase();
  const list = S.apps.filter(a => (f === 'all' || (f === 'system' ? a.sys : !a.sys)) && (!q || a.label.toLowerCase().indexOf(q) >= 0 || a.pkg.toLowerCase().indexOf(q) >= 0));
  let h = '<input id="appQ" class="fld sm search" placeholder="Search apps" value="' + esc(S.appsQuery) + '" autocomplete="off" spellcheck="false">' +
    '<button class="btn ghost btnblock" data-go="#/debloat" style="margin-bottom:10px">Debloater · remove system apps safely</button>' +
    '<div class="seg sm"><button class="segb' + (f === 'user' ? ' on' : '') + '" data-af="user">User</button><button class="segb' + (f === 'system' ? ' on' : '') + '" data-af="system">System</button><button class="segb' + (f === 'all' ? ' on' : '') + '" data-af="all">All</button></div>';
  if (!list.length) h += '<div class="card empty">No apps match.</div>';
  else {
    const shown = list.slice(0, S.appsShown || 80);
    h += '<div class="card list" style="padding:0" id="appList">' + shown.map(a =>
      '<div class="lrow" data-app="' + esc(a.pkg) + '"><div class="appico" data-ic="' + esc(a.pkg) + '">' + (ICONS[a.pkg] ? '<img alt="" loading="lazy" decoding="async" src="' + ICONS[a.pkg] + '">' : esc(a.label.charAt(0).toUpperCase())) + '</div><div class="lmain"><div class="ltitle">' + esc(a.label) + '</div><div class="lsub">' + esc(a.pkg) + (a.v ? ' · ' + esc(a.v) : '') + '</div></div>' + (a.on ? '' : '<span class="chip warn">Frozen</span>') + '</div>').join('') + '</div>';
    if (list.length > shown.length) h += '<button class="btn ghost btnblock" id="moreApps">Show more (' + (list.length - shown.length) + ')</button>';
  }
  const had = document.activeElement && document.activeElement.id === 'appQ';
  view().innerHTML = h;
  const qi = $('#appQ');
  if (qi) { let tmr = 0; qi.oninput = () => { const v = qi.value; clearTimeout(tmr); tmr = setTimeout(() => { S.appsQuery = v; S.appsShown = 80; renderApps(); const n = $('#appQ'); if (n) { n.focus(); n.setSelectionRange(n.value.length, n.value.length); } }, 130); }; if (had) { qi.focus(); qi.setSelectionRange(qi.value.length, qi.value.length); } }
  const mb = $('#moreApps'); if (mb) mb.onclick = () => { S.appsShown = (S.appsShown || 80) + 120; renderApps(); };
  lazyIcons();
}
function lazyIcons() {
  const els = $$('#view [data-ic]');
  if (!els.length) return;
  let painted = 0;
  els.forEach(el => {
    const p = el.dataset.ic;
    if (p && ICONS[p] && !el.querySelector('img')) { el.innerHTML = '<img alt="" decoding="async" src="' + ICONS[p] + '">'; painted++; }
  });
  if (painted) { /* the rest of this call only asks for the missing ones */ }
  const want = [];
  els.forEach(el => {
    const p = el.dataset.ic;
    if (!p || ICONS[p] || want.indexOf(p) > -1) return;
    const app = (S.apps || []).find(a => a.pkg === p);
    if (app && app.icon) { ICONS[p] = app.icon; return; }   /* it came with the list: nothing to fetch */
    want.push(p);
  });
  if (!want.length || typeof BR.icons !== 'function') return;
  /* small batches: the first icons land almost immediately instead of waiting for a big batch */
  for (let i = 0; i < want.length; i += 16) {
    try { BR.icons(JSON.stringify(want.slice(i, i + 16))); } catch (e) { }
  }
}

/* warm the icons for the first screenful of apps while the user is still on another tab */
function prefetchIcons() {
  if (!S.apps || typeof BR.icons !== 'function') return;
  const list = S.apps.filter(a => !a.sys).slice(0, 48);
  const want = list.map(a => a.pkg).filter(p => !ICONS[p]);
  if (!want.length) return;
  for (let i = 0; i < want.length; i += 16) {
    try { BR.icons(JSON.stringify(want.slice(i, i + 16))); } catch (e) { }
  }
}
/* Signing certificate fingerprints. */
function sigSheet(pkg, sigs) {
  const list = (sigs && sigs.length) ? sigs : [];
  openSheet('<div class="sheethead"><b>Signature</b><button class="iconbtn" data-sigclose="1">' + SVG.x + '</button></div>' +
    '<div class="lsub" style="margin:0 4px 10px">' + esc(pkg) + '</div>' +
    (list.length ? list.map(x => '<div class="card" style="padding:14px 16px"><div class="lsub" style="margin:0 0 4px">SHA-256</div>' +
      '<div class="ltitle" style="font-size:12.5px;font-family:ui-monospace,monospace;overflow-wrap:anywhere">' + esc(x) + '</div></div>').join('')
      : '<div class="card empty">No signing certificate found.</div>') +
    '<div class="sheetbtns"><button class="btn ghost" data-sigcopy="' + esc(list[0] || '') + '">Copy</button>' +
    '<button class="btn primary" data-sigclose="1">Close</button></div>');
  $('#sheet').onclick = ev => {
    const c = ev.target.closest('[data-sigcopy]');
    if (c) { try { BR.copy(c.dataset.sigcopy); } catch (e) { } toast('Copied'); return; }
    if (ev.target.closest('[data-sigclose]')) closeSheet();
  };
}

/* Permissions of an installed app, grouped by granted and not granted. */
function permsSheet(pkg, list) {
  const granted = list.filter(x => x.on), missing = list.filter(x => !x.on);
  const li = x => '<div class="lrow" style="padding:10px 0"><div class="lmain"><div class="ltitle" style="font-size:13px">' +
    esc(String(x.p).replace('android.permission.', '')) + '</div></div>' +
    '<span class="chip ' + (x.on ? 'ok' : '') + '">' + (x.on ? 'Granted' : 'Not granted') + '</span></div>';
  openSheet('<div class="sheethead"><b>Permissions</b><button class="iconbtn" data-aa="close">' + SVG.x + '</button></div>' +
    '<div class="lsub" style="margin:0 4px 10px">' + esc(pkg) + '</div>' +
    (list.length ? '<div class="card list" style="padding:0 14px">' + granted.concat(missing).map(li).join('') + '</div>'
      : '<div class="card empty">This app asks for no permissions.</div>') +
    '<div class="sheetbtns"><button class="btn ghost" data-aa="close">Close</button>' +
    '<button class="btn primary" data-permsinfo="1">App info</button></div>');
  const b = document.querySelector('[data-permsinfo]');
  if (b) b.onclick = () => { BR.appInfo(pkg); closeSheet(); };
  $('#sheet').onclick = ev => { if (ev.target.closest('[data-aa="close"]')) closeSheet(); };
}

/* "Create dual" for an installed app: take its APKs and install them again as a clone. */
function dualApp(pkg) {
  const a = (S.apps || []).find(x => x.pkg === pkg) || { pkg, label: pkg };
  confirmSheet('Create a dual app?', 'A copy of ' + (a.label || pkg) + ' is rewritten, signed and installed beside the original as a separate app. The original keeps its data.',
    'Create dual', false).then(ok => {
    if (!ok) return;
    closeSheet();
    try { BR.backupApk(pkg); } catch (e) { }
    toast('Preparing the dual app…');
    try { BR.dual(pkg); } catch (e) { toast('Needs Root or Shizuku'); }
  });
}

function appSheet(pkg, fromRequest) {
  const a = (S.apps || []).find(x => x.pkg === pkg) || { pkg, label: pkg, v: '', sys: false, on: true };
  const mode = effMode(activeProfile()), priv = modeState(mode === 'system' ? 'auto' : mode).ok || a.privOk;
  const row = (act, t, s, danger) => '<div class="lrow" data-aa="' + act + '"><div class="lmain"><div class="ltitle"' + (danger ? ' style="color:var(--danger)"' : '') + '>' + t + '</div>' + (s ? '<div class="lsub">' + s + '</div>' : '') + '</div></div>';
  openSheet('<div class="sheethead"><b>' + esc(a.label) + '</b><button class="iconbtn" data-aa="close">' + SVG.x + '</button></div>' +
    '<div class="ihead" style="padding-top:0"><div class="appico lg" id="shIc">' + esc(a.label.charAt(0)) + '</div><div class="lmain"><div class="lsub" style="white-space:normal;overflow-wrap:anywhere">' + esc(a.pkg) + '</div><div class="vdiff">' + esc(a.v || '') + (a.sys ? ' · System app' : '') + '</div></div></div>' +
    '<div class="card list" style="padding:0;background:var(--chip);margin:0">' +
    row('open', 'Open', '') + row('sig', 'Signature', 'SHA-256 of the signing certificate') +
    row('dexopt', 'Optimise now', 'Run dex2oat for this app — speed first, then a lighter form if that fails') +
    row('shareapk', 'Share APK', 'Send the installed APK to another app') +
    row('backupapk', 'Backup APKs', 'Copy the base and split APKs into the app folder') +
    row('perms', 'Permissions', 'What this app asks for, and what it has') +
    row('dual', 'Create dual', 'A second copy that runs beside this one') +
    row('info', 'App info', 'System settings page') +
    row('uninstall', 'Uninstall', 'Removed with the authorizer, no Android dialog', true) +
    row('uninstalluser', 'Uninstall for this user', 'Removes it for you only, other users keep it', true) +
    row('uninstallall', 'Uninstall for all users', 'Removes it from every user on this device', true) +
    row('keep', 'Uninstall, keep data', 'Needs Root or Shizuku') +
    row(a.on ? 'freeze' : 'unfreeze', a.on ? 'Freeze' : 'Unfreeze', 'Needs Root or Shizuku') +
    row('stop', 'Force stop', 'Needs Root or Shizuku') + row('clear', 'Clear data', 'Needs Root or Shizuku', true) +
    row('copy', 'Copy package name', '') + '</div>');
  try { const d = BR.icon(pkg); if (d) $('#shIc').innerHTML = '<img alt="" src="' + d + '">'; } catch (e) { }
  /* tap the icon to share the APK */
  const ic = $('#shIc');
  if (ic) { ic.style.cursor = 'pointer'; ic.title = 'Tap to share the APK'; ic.onclick = () => { try { BR.shareApk(pkg, a.label); toast('Preparing the APK…'); } catch (e) { } }; }
  $('#sheet').onclick = async ev => {
    const t = ev.target.closest('[data-aa]'); if (!t) return; const act = t.dataset.aa; const prof = activeProfile(), m = effMode(prof);
    if (act === 'close') { closeSheet(); return; }
    if (act === 'open') { BR.launch(pkg); closeSheet(); }
    else if (act === 'shareapk') { try { BR.shareApk(pkg, a.label); toast('Preparing the APK…'); } catch (e) { toast('Could not share this APK'); } closeSheet(); }
    else if (act === 'backupapk') { try { BR.backupApk(pkg); toast('Backing up the APKs…'); } catch (e) { toast('Could not back up this APK'); } closeSheet(); }
    else if (act === 'perms') { try { BR.perms(pkg); } catch (e) { toast('Could not read permissions'); } }
    else if (act === 'sig') { try { BR.sigInfo(pkg); } catch (e) { toast('Could not read the signature'); } }
    else if (act === 'dexopt') {
      toast('Optimising ' + (a.label || pkg) + '…');
      try { BR.dexoptNow(uid(), pkg, 'speed'); } catch (e) { toast('Could not start'); }
    }
    else if (act === 'dual') { dualApp(pkg); }
    else if (act === 'info') BR.appInfo(pkg);
    else if (act === 'copy') { BR.copy(pkg); toast('Copied'); closeSheet(); }
    else if (act === 'uninstalluser' || act === 'uninstallall') {
      const all = act === 'uninstallall';
      const ok = LS.get('uninstallAsk', true)
        ? await confirmSheet(all ? 'Uninstall for all users?' : 'Uninstall for this user?',
            all ? 'The app is removed from every user on this device.' : 'The app is removed for you; other users keep it.',
            'Uninstall', true) : true;
      if (ok) {
        const authMode = LS.get('mode', 'auto') === 'system' ? 'auto' : LS.get('mode', 'auto');
        BR.uninstall(JSON.stringify({ pkg, mode: authMode, keepData: false, userId: prof.userId, allUsers: all }));
      }
    }
    else if (act === 'uninstall' || act === 'keep') {
      const keep = act === 'keep' || LS.get('uninstallKeep', false);
      const ok = LS.get('uninstallAsk', true) ? await confirmSheet('Uninstall ' + a.label + '?', keep ? 'The app is removed but its data is kept, so reinstalling restores it.' : 'The app and its data will be removed.', 'Uninstall', true) : true;
      if (ok) {
        const authMode = LS.get('mode', 'auto') === 'system' ? 'auto' : LS.get('mode', 'auto');
        BR.uninstall(JSON.stringify({ pkg, mode: authMode, keepData: keep, userId: prof.userId, allUsers: prof.allUsers }));
        if (!LS.get('uninstallAsk', true)) closeSheet();
      }
    } else if (act === 'clear') {
      const ok = await confirmSheet('Clear data?', 'All of ' + a.label + '’s data is deleted and cannot be restored.', 'Clear data', true);
      if (ok) BR.appAction(JSON.stringify({ action: 'clear', pkg, mode: m, userId: prof.userId }));
    } else BR.appAction(JSON.stringify({ action: act, pkg, mode: m, userId: prof.userId }));
    if (act !== 'clear' && act !== 'uninstall' && act !== 'keep') closeSheet();
  };
}

/* ================= History ================= */
function kvRow(k, v) {
  return '<div class="kv"><span>' + esc(k) + '</span><span>' + esc(v) + '</span></div>';
}

function historySheet(x) {
  const ok = !!x.ok;
  openSheet('<div class="ihead">' + appIcon(x.icon, x.label, true) + '<div class="lmain"><div class="ltitle">' + esc(x.label || x.pkg) + '</div><div class="lsub">' + esc(x.pkg || '') + '</div></div></div>' +
    '<div class="chips" style="margin:0 0 12px"><span class="chip ' + (ok ? 'ok' : 'warn') + '">' + (ok ? 'Installed' : 'Failed') + '</span>' +
    (x.method ? '<span class="chip pr">' + esc(x.method) + '</span>' : '') +
    (x.clone ? '<span class="chip">clone ' + esc(x.clone) + '</span>' : '') +
    (x.code ? '<span class="chip">' + esc(x.code) + '</span>' : '') + '</div>' +
    '<div class="card" style="padding:4px 16px">' +
    kvRow('Version', x.v || '—') +
    kvRow('Operation', 'Install') +
    kvRow('Time', new Date(x.ts).toLocaleString()) +
    (x.msg ? kvRow('Result', x.msg) : '') +
    '</div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-hs="close">Close</button>' +
    (ok && x.pkg ? '<button class="btn ghost" data-hs="uninstall">Uninstall</button>' : '') +
    (ok && x.pkg ? '<button class="btn primary" data-hs="open">Open</button>' : '') + '</div>');
  $('#sheet').querySelectorAll('[data-hs]').forEach(b => b.onclick = () => {
    if (b.dataset.hs === 'uninstall') {
      const mode = LS.get('mode', 'auto') === 'system' ? 'auto' : LS.get('mode', 'auto');
      try { BR.uninstall(JSON.stringify({ pkg: x.pkg, mode: mode, keepData: !!LS.get('uninstallKeep', false), userId: activeProfile().userId, allUsers: false })); } catch (e) { }
      closeSheet();
      return;
    }
    if (b.dataset.hs === 'open') {
      if (typeof BR.launch === 'function') { try { BR.launch(x.pkg); } catch (e) { } }
      else toast('launch() is missing from the bridge');
    }
    closeSheet();
  });
}

function renderHistory() {
  const all = LS.get('history', []);
  let changed = false;
  /* Old rows were written before the package name was stored with them, so there was nothing to look an icon
     up by and every one of them fell back to a letter. Match those by label against the installed apps — only
     when the label is unique — and keep the package so it never has to be guessed again. */
  const byLabel = {};
  (S.apps || []).forEach(a => { const k = String(a.label || '').toLowerCase(); if (!k) return; byLabel[k] = byLabel[k] === undefined ? a.pkg : null; });
  all.forEach(x => {
    if (x.pkg || !x.label) return;
    const hit = byLabel[String(x.label).toLowerCase()];
    if (hit) { x.pkg = hit; changed = true; }
  });
  /* the ones already cached on disk come from the same store the app list uses */
  all.slice(0, 40).forEach(x => {
    if (x.icon || !x.pkg) return;
    const c = ICONS[x.pkg];
    if (c) { x.icon = c; changed = true; }
  });
  if (changed) LS.set('history', all);
  /* anything still without a picture: ask once, in the background, and fill the rows when the answer lands */
  const missing = Array.from(new Set(all.filter(x => !x.icon && x.pkg).slice(0, 40).map(x => x.pkg)));
  if (missing.length) {
    try { BR.icons(JSON.stringify(missing)); } catch (e) { }
    /* a slow bridge is fine: ask for the first few inline so the visible rows settle, the rest arrive later */
    let done = 0;
    setTimeout(() => {
      const h2 = LS.get('history', []);
      let ch = false;
      h2.forEach(x => {
        if (done >= 12 || x.icon || !x.pkg) return;
        try { const d = BR.icon(x.pkg) || ''; if (d) { x.icon = d; ICONS[x.pkg] = d; ch = true; done++; } } catch (e) { }
      });
      if (ch) { LS.set('history', h2); if (route.current === '#/history') renderHistory(); }
    }, 30);
  }

  const f = S.histFilter || 'all';
  const rows = all.filter(x => f === 'all' || (f === 'ok' ? x.ok : !x.ok));
  let h = '<div class="seg compact" id="histSeg" style="margin-top:6px">' +
    [['all', 'All'], ['ok', 'Installed'], ['fail', 'Failed']].map(x =>
      '<button class="segb' + (f === x[0] ? ' on' : '') + '" data-hf="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>';

  if (!rows.length) {
    h += '<div class="card empty">' + (all.length ? 'Nothing matches this filter.' : 'Installs appear here once you install something.') + '</div>';
  } else {
    h += '<div class="card list" style="padding:0">' + rows.map(x => {
      const i = all.indexOf(x);
      return '<div class="lrow" data-hist="' + i + '">' + appIcon(x.icon, x.label) +
        '<div class="lmain"><div class="ltitle">' + esc(x.label || x.pkg) + '</div>' +
        '<div class="lsub">' + esc((x.v ? x.v + ' · ' : '') + (x.method ? x.method + ' · ' : '') + tAgo(x.ts)) + '</div></div>' +
        '<span class="chip ' + (x.ok ? 'ok' : 'warn') + '">' + (x.ok ? 'Installed' : 'Failed') + '</span></div>';
    }).join('') + '</div>';
  }
  if (all.length) h += '<button class="btn danger btnblock" id="histClear" style="margin-top:4px">Clear install history · ' + all.length + '</button>';
  view().innerHTML = h;

  const seg = $('#histSeg');
  if (seg) seg.onclick = e => { const b = e.target.closest('[data-hf]'); if (!b) return; S.histFilter = b.dataset.hf; renderHistory(); };
  view().onclick = e => {
    if (e.target.closest('#histClear')) {
      LS.set('history', []); toast('History cleared'); renderHistory(); return;
    }
    const r = e.target.closest('[data-hist]');
    if (r) { const x = all[+r.dataset.hist]; if (x) historySheet(x); }
  };
}

/* switch a segmented row to the tapped button without re-rendering the page */
function segPick(el) {
  const seg = el.parentElement; if (!seg) return;
  seg.querySelectorAll('button').forEach(b => b.classList.toggle('on', b === el));
}

/* ================= Settings ================= */
function renderSettings() {
  const prof = activeProfile(), mode = LS.get('mode', 'auto'), st = modeState(mode), theme = LS.get('theme', 'material'), acc = LS.get('accent', theme === 'material' ? 'sage' : 'blue');
  const rowGo = (go, t, s, right) => '<div class="lrow" data-go="' + go + '"><div class="lmain"><div class="ltitle">' + t + '</div>' + (s ? '<div class="lsub">' + esc(s) + '</div>' : '') + '</div>' + (right || '') + SVG.chev + '</div>';
  const sw = [['sage', '#4C6B2F'], ['blue', '#1B6EF3'], ['purple', '#8B5CF6'], ['green', '#12B76A'], ['pink', '#EC4899'], ['amber', '#F59E0B']];
  const SET_TABS = [['install', 'Installing'], ['look', 'Appearance'], ['net', 'Network'], ['more', 'Advanced']];
  const setTab = S.setTab || 'install';
  const tabsHtml = '<div class="seg compact sm scroll" style="margin:6px 0 2px">' +
    SET_TABS.map(x => '<button class="segb' + (setTab === x[0] ? ' on' : '') + '" data-stab="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>';
  let h = tabsHtml + (setTab === 'install' ? '<div class="sect" style="margin-top:6px">Installing</div><div class="card list" style="padding:0">' +
    rowGo('#/authorizer', 'Authorizer', MODES[mode].name, stateChip(st)) +
    rowGo('#/profiles', 'Profiles', prof.name + ' is active') +
    rowGo('#/blacklist', 'Blacklist', blk().on ? blk().pkgs.length + ' packages · ' + blk().uids.length + ' shared UIDs' : 'Off') + '</div>' +
    '<div class="card"><div class="ltitle" style="margin-bottom:10px">Install mode</div><div class="seg modes">' +
    Object.keys(INSTALL_MODES).map(k => '<button class="segb' + (LS.get('installMode', 'auto') === k ? ' on' : '') + '" data-im="' + k + '">' + INSTALL_MODES[k].name + '</button>').join('') + '</div>' +
    '<div class="lsub lsubwrap" id="imSub" style="white-space:normal">' + esc(INSTALL_MODES[LS.get('installMode', 'auto')].sub) + '</div></div>' +
    '<div class="card">' +
    toggleRow('Ask for device unlock', 'Confirm with the screen lock before installing', LS.get('gate', false), 'gate') +
    toggleRow('Show file path in the dialog', 'The full path of the package being installed', LS.get('showPath', false), 'showPath') + '</div>' : setTab === 'look' ? '<div class="sect">Appearance</div><div class="card"><div class="themegrid" id="themeGrid">' +
    THEMES.map(x => '<button class="themecard' + (theme === x[0] ? ' on' : '') + '" data-th="' + x[0] + '">' +
      '<span class="dots">' + x[2].map(c => '<i style="background:' + c + '"></i>').join('') + '</span>' +
      '<b>' + x[1] + '</b></button>').join('') + '</div>' +
    '<div class="sub-h">Accent</div><div class="swatches">' + sw.map(x => '<button class="sw' + (acc === x[0] ? ' on' : '') + '" data-ac="' + x[0] + '" style="background:' + x[1] + '" aria-label="' + x[0] + '"></button>').join('') +
    '<button class="sw' + (acc === 'custom' ? ' on' : '') + '" data-ac="custom" style="background:' + esc(LS.get('accentHex', '#1B6EF3')) + '"><span style="color:#fff;font-weight:800;font-size:18px;line-height:32px">#</span></button>' +
    '<button class="sw' + (acc === 'dynamic' ? ' on' : '') + '" data-ac="dynamic" style="background:conic-gradient(#ff5c5c,#ffb300,#5be27a,#3bb7ff,#a96bff,#ff5c5c)" aria-label="Dynamic"></button></div>' +
    toggleRow('Glow', 'Soft light around buttons and cards', LS.get('glow', true), 'glow') +
    toggleRow('Smooth animations', 'Page slides, sliding nav pill and loading shimmer', LS.get('fancyMotion', true), 'fancyMotion') +
    '<div class="sub-h">Opening animation</div><div class="seg" id="splashSeg">' +
    [['bloom', 'Bloom'], ['classic', 'Classic']].map(x => '<button class="segb' + (LS.get('splashAnim', 'bloom') === x[0] ? ' on' : '') + '" data-sa="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>' +
    '<div class="lsub lsubwrap" id="saSub" style="white-space:normal;margin-top:6px">' + esc(SPLASH_SUB[LS.get('splashAnim', 'bloom')]) + '</div>' +
    toggleRow('Navigation glow', 'Light around the bottom bar', LS.get('navglow', false), 'navglow') +
    toggleRow('Centre card', 'Show sheets as a floating card in the middle instead of a bottom panel', LS.get('centerCard', false), 'centerCard') +
    toggleRow('Colour from app icon', 'Install sheet takes its colour from the app', LS.get('iconColor', true), 'iconColor') +
    toggleRow('System font', 'Use the phone’s own font instead of the bundled one', !!LS.get('sysFont', false), 'sysFont') + '</div>'  : setTab === 'net' ? '<div class="sect">Uninstalling</div><div class="card">' + toggleRow('Ask before uninstalling', 'Show a confirmation first', LS.get('uninstallAsk', true), 'uninstallAsk') + toggleRow('Keep data by default', 'Uninstall keeps the app’s data (Root or Shizuku)', LS.get('uninstallKeep', false), 'uninstallKeep') + '</div>' +
    '<div class="sect">Network and notifications</div><div class="card">' +
    toggleRow('Allow network access', 'Needed to install from a link', LS.get('net', true), 'net') +
    '<div class="sub-h">Advanced · VirusTotal key (optional)</div>' +
    '<div class="lsub" style="margin:-4px 0 8px">You can ignore this. Scanning already works with no key; this only adds the VirusTotal report. It stays on this device.</div>' +
    '<input class="fld sm" id="vtKey" placeholder="Paste your API key" value="' + esc(LS.get('vtKey', '')) + '" autocomplete="off" spellcheck="false" style="margin-bottom:8px">' +
    '<div class="sub-h">Advanced · abuse.ch key (optional)</div>' +
    '<div class="lsub" style="margin:-4px 0 8px">You can ignore this. Only for people who already have a free abuse.ch key; it adds one more online lookup.</div>' +
    '<input class="fld sm" id="abKey" placeholder="Paste your Auth-Key" value="' + esc(LS.get('abKey', '')) + '" autocomplete="off" spellcheck="false" style="margin-bottom:8px">' +
    '<div class="sub-h">Updates</div>' +
    '<input class="fld sm" id="updRepo" placeholder="owner/repository" value="' + esc(updRepo()) + '" autocomplete="off" spellcheck="false" autocapitalize="off">' + '<div class="rowbtns"><button class="btn ghost" data-act="checkUpd">Check for updates</button>' +
      '<button class="btn ghost" data-act="changelog">Changelog</button></div>' +
    toggleRow('Check automatically', 'Look for a new release at start-up, at most every six hours', LS.get('updAuto', true), 'updAuto') +
    toggleRow('Download automatically', 'Fetch and open the installer when a release appears', LS.get('updAutoDownload', false), 'updAutoDownload') +
    '<div class="sub-h">Battery</div><div class="lsub" style="margin:-4px 0 8px">If a notification ever gets stuck, this is usually why.</div>' + '<div class="rowbtns"><button class="btn ghost" data-act="battery">Ignore battery optimisation</button></div>' + '<div class="sub-h">Clear success notification</div><div class="seg sm compact">' + [[0, 'Never'], [5, '5 s'], [15, '15 s'], [60, '1 min']].map(x => '<button class="segb' + (Number(LS.get('clearSec', 0)) === x[0] ? ' on' : '') + '" data-cs="' + x[0] + '">' + x[1] + '</button>').join('') + '</div></div>'  : '<div class="sect">Installer module</div><div class="card">' +
    '<div class="lrow" style="border-bottom:none;padding:0 0 6px"><div class="lmain"><div class="ltitle">Module status</div>' +
    '<div class="lsub">' + (S.module ? (moduleActive() ? 'Active — installs from other apps land here' : 'Not detected — enable it in your module manager and reboot') : 'Checking…') + '</div></div>' +
    (S.module ? '<span class="chip ' + (moduleActive() ? 'ok' : '') + '">' + (moduleActive() ? 'Active' : 'Off') + '</span>' : '') + '</div>' +
    toggleRow('Mark the module as active', 'Use this when the detection cannot read it on your ROM', !!LS.get('modManual', false), 'modManual') +
    '<div class="rowbtns" style="margin-top:2px"><button class="btn ghost" data-act="modopen">Open module manager</button>' +
    '<button class="btn ghost" data-act="modcheck">Check again</button></div></div>' +
    cpCard() + rootBypassCard() +
    '<div class="sect">Data</div><div class="card list" style="padding:0">' +
    '<div class="lrow" data-act="sync"><div class="lmain"><div class="ltitle">Refresh and sync</div>' +
    '<div class="lsub">Reload apps and pull the newest debloat data</div></div>' + SVG.chev + '</div>' +
    '<div class="lrow" style="pointer-events:none"><div class="lmain"><div class="lsub" style="margin:0">' +
    (LS.get('lastSync', 0) ? 'Last synced ' + tAgo(LS.get('lastSync', 0)) : 'Not synced yet') + '</div></div></div></div>' +
    '<div class="sect">More</div><div class="card list" style="padding:0">' +
    '<div class="lrow" data-act="lang"><div class="lmain"><div class="ltitle">Language</div></div><span class="lsub" style="margin:0">' + esc(LANG_LABEL()) + '</span>' + SVG.chev + '</div>' +
    rowGo('#/integration', 'System integration', 'Silent installs as a system app') +
    '<div class="lrow" data-act="backup"><div class="lmain"><div class="ltitle">Backup and restore</div><div class="lsub">Profiles, blacklist and settings</div></div>' + SVG.chev + '</div>' +
    rowGo('#/log', 'Logs', 'What the installer did') + rowGo('#/about', 'About', 'PackageMe ' + (S.info.version || '')) + '</div>' +
    '<div class="sect">Clone</div><div class="card list" style="padding:0">' +
    '<div class="lrow" data-act="cloneTest"><div class="lmain"><div class="ltitle">Clone self-test</div><div class="lsub">Rewrites and re-signs this app’s own APK to prove cloning works here</div></div>' + SVG.chev + '</div></div>' +
    '<p class="tiny">Installing an app as a clone gives it a new package name, so Android keeps it beside the original instead of replacing it. Turn it on in the install sheet with “Install as a clone”.</p>');
  view().innerHTML = h + '<div style="height:8px"></div>';
}

/* ================= Profiles ================= */
function renderProfiles() {
  const act = LS.get('activeProfile', 'default');
  view().innerHTML = '<div class="card list" style="padding:0">' + profiles().map(p =>
    '<div class="lrow' + (p.id === act ? ' sel' : '') + '" data-pf="' + esc(p.id) + '"><span class="radio" data-pfsel="' + esc(p.id) + '"></span><div class="lmain"><div class="ltitle">' + esc(p.name) + '</div><div class="lsub">' +
    esc((p.mode === 'inherit' ? 'Global authorizer' : MODES[p.mode].name) + ' · ' + (p.installMode === 'inherit' ? 'Global mode' : INSTALL_MODES[p.installMode].name) + (p.installer ? ' · as ' + p.installer : '')) + '</div></div>' + SVG.chev + '</div>').join('') + '</div>' +
    '<button class="btn primary btnblock" id="newProfile" style="margin-top:6px">New profile</button>' +
    '<p class="tiny">A profile decides how a package is installed: which authorizer, which flags, what install source to declare. The one with the filled circle is used for every install.</p>';
  $('#newProfile').onclick = () => { const ps = profiles(); const p = Object.assign({}, DEFAULT_PROFILE, { id: 'p' + Date.now().toString(36), name: 'Profile ' + (ps.length + 1) }); ps.push(p); saveProfiles(ps); location.hash = '#/profile/' + p.id; };
}
const INSTALLER_PRESETS = [['', 'None'], ['@initiator', 'Initiating app'], ['@self', 'PackageMe'], ['com.android.vending', 'Play Store'], ['com.android.shell', 'Shell'], ['com.google.android.packageinstaller', 'Package installer'], ['custom', 'Custom']];
const DEXOPTS = [['', 'Off'], ['speed-profile', 'Speed profile'], ['speed', 'Speed'], ['everything', 'Everything']];
function renderProfile(id) {
  const ps = profiles(), p = ps.find(x => x.id === id);
  if (!p) { view().innerHTML = '<div class="card empty">This profile no longer exists.</div>'; return; }
  const seg = (key, opts, val) => '<div class="seg sm compact" style="flex-wrap:wrap">' + opts.map(o => '<button class="segb' + (val === o[0] ? ' on' : '') + '" data-ps="' + key + '" data-v="' + esc(o[0]) + '">' + esc(o[1]) + '</button>').join('') + '</div>';
  const preset = INSTALLER_PRESETS.some(x => x[0] === p.installer && x[0] !== 'custom') ? p.installer : 'custom';
  const tg = (key, t, s) => toggleRow(t, s, !!p[key], 'pf:' + key);
  view().innerHTML =
    '<div class="card"><label class="fldlabel">Name</label><input class="fld" id="pfName" value="' + esc(p.name) + '" maxlength="32" autocomplete="off"></div>' +
    '<div class="card"><div class="ltitle" style="margin-bottom:10px">Authorizer</div>' + seg('mode', [['inherit', 'Global'], ['auto', 'Auto'], ['root', 'Root'], ['shizuku', 'Shizuku'], ['system', 'System']], p.mode) +
    '<div class="ltitle" style="margin:12px 0 10px">Install mode</div>' + seg('installMode', [['inherit', 'Global'], ['dialog', 'Dialog'], ['auto', 'Auto'], ['notification', 'Notification']], p.installMode) + '</div>' +
    '<div class="card"><div class="ltitle">Declared install source</div><div class="lsub lsubwrap" style="white-space:normal;margin:2px 0 10px">Which app Android should record as the installer. Root or Shizuku only. Some ROMs (HyperOS) require a known source to install system apps.</div>' +
    '<div class="seg sm compact" style="flex-wrap:wrap">' + INSTALLER_PRESETS.map(o => '<button class="segb' + (preset === o[0] ? ' on' : '') + '" data-ins="' + esc(o[0]) + '">' + esc(o[1]) + '</button>').join('') + '</div>' +
    (preset === 'custom' ? '<input class="fld sm" id="pfIns" placeholder="com.example.store" value="' + esc(p.installer) + '" autocomplete="off" spellcheck="false" style="margin-top:6px">' : '') + '</div>' +
    '<div class="card">' + (effInstallMode(p) === 'notification' ? tg('confirmDowngrade', 'Ask before downgrading', 'A downgrade opens the panel for approval instead of installing silently in the background') : '') + tg('sigCheck', 'Check app signatures', 'Compare the package\u2019s certificate with the installed one. Turn it off to install without the comparison — on a device patched to allow it') + tg('replace', 'Replace existing', 'Update apps that are already installed') + tg('downgrade', 'Allow downgrade', 'Install older versions over newer ones') + tg('testOnly', 'Allow test-only builds', '') +
    tg('noRing', 'Hide the ring around the icon', 'On by default — the icon sits still while installing') + tg('grantAll', 'Grant all permissions', 'Approve every requested permission') + tg('bypassTarget', 'Bypass low target SDK block', 'Android 14+') + tg('allUsers', 'Install for all users', '') + tg('deleteSource', 'Delete package after install', 'Removes the copy this app made') + tg('deleteOriginal', 'Delete the original file', 'Also removes the file you picked, when Android allows it') + '</div>' +
    '<div class="card"><div class="ltitle" style="margin-bottom:10px">Optimise after install</div>' + seg('dexopt', DEXOPTS, p.dexopt) +
    '</div>' +
    '<div class="card"><div class="ltitle" style="margin-bottom:10px">When the signature differs</div>' + seg('sigPolicy', [['allow', 'Ignore'], ['warn', 'Warn'], ['block', 'Block']], p.sigPolicy) +
    '<div class="ltitle" style="margin:12px 0 10px">Blacklist policy</div>' + seg('blkPolicy', [['off', 'Off'], ['ask', 'Ask'], ['block', 'Block']], p.blkPolicy) + '</div>' +
    '<div class="card"><div class="ltitle" style="margin-bottom:10px">Split selection</div>' + seg('splitMode', [['smart', 'Smart'], ['all', 'All']], p.splitMode) + '</div>' +
    '<div class="card"><div class="ltitle">Target user</div><input class="fld sm" id="pfUser" inputmode="numeric" placeholder="User ID (0 is the owner)" value="' + esc(p.userId || 0) + '" style="margin:8px 0 12px">' +
    '<div class="ltitle" style="margin-bottom:10px">Install reason</div>' + seg('reason', [['0', 'Default'], ['4', 'User'], ['1', 'Policy'], ['3', 'Device setup']], String(p.reason || 0)) + '</div>' +
    '<div class="sheetbtns" style="margin-top:0"><button class="btn ghost" id="pfUse">' + (LS.get('activeProfile', 'default') === p.id ? 'In use' : 'Use this profile') + '</button>' + (p.id === 'default' ? '' : '<button class="btn danger" id="pfDel">Delete</button>') + '</div>';
  const save = () => { saveProfiles(ps); };
  $('#pfName').oninput = e => { p.name = e.target.value.slice(0, 32) || 'Profile'; save(); };
  const pu = $('#pfUser'); if (pu) pu.oninput = e => { p.userId = Math.max(0, parseInt(e.target.value, 10) || 0); save(); };
  const pi = $('#pfIns'); if (pi) pi.oninput = e => { p.installer = e.target.value.trim(); save(); };
  $('#pfUse').onclick = () => { LS.set('activeProfile', p.id); toast('Using ' + p.name); renderProfile(id); };
  const del = $('#pfDel'); if (del) del.onclick = async () => { if (await confirmSheet('Delete profile?', '“' + p.name + '” will be removed.', 'Delete', true)) { saveProfiles(ps.filter(x => x.id !== p.id)); if (LS.get('activeProfile') === p.id) LS.set('activeProfile', 'default'); history.back(); } };
  view().onclick = e => {
    const s = e.target.closest('[data-ps]'); if (s) { p[s.dataset.ps] = (s.dataset.ps === 'reason') ? Number(s.dataset.v) : s.dataset.v; save(); segPick(s); return; }
    const i = e.target.closest('[data-ins]'); if (i) { p.installer = i.dataset.ins === 'custom' ? (preset === 'custom' ? p.installer : 'com.example.store') : i.dataset.ins; save(); renderProfile(id); return; }
    const t = e.target.closest('[data-tg^="pf:"]'); if (t) { const k = t.dataset.tg.slice(3); p[k] = !p[k]; t.classList.toggle('on', !!p[k]); save(); }
  };
}

/* ================= Blacklist ================= */
function renderBlacklist() {
  const b = blk();
  const list = (arr, kind) => arr.length ? '<div class="card list" style="padding:0">' + arr.map((x, i) => '<div class="lrow"><div class="lmain"><div class="ltitle" style="font-family:ui-monospace,monospace;font-size:13px">' + esc(x) + '</div></div><button class="iconbtn" data-rm="' + kind + ':' + i + '" aria-label="Remove">' + SVG.x + '</button></div>').join('') + '</div>' : '<div class="card empty" style="padding:22px">None yet</div>';
  view().innerHTML = '<div class="card">' + toggleRow('Use blacklist', 'Ask before installing blocked apps', b.on, 'bl:on') + '</div>' +
    '<div class="sub-h">Package names</div>' + list(b.pkgs, 'pkgs') + '<div style="display:flex;gap:8px;margin:0 0 6px"><input id="blP" class="fld sm" placeholder="com.example.app" autocomplete="off" spellcheck="false"><button class="btn primary" id="blPAdd" style="min-height:46px;padding:0 20px">Add</button></div>' +
    '<div class="sub-h">Shared user IDs</div>' + list(b.uids, 'uids') + '<div style="display:flex;gap:8px"><input id="blU" class="fld sm" placeholder="android.uid.system" autocomplete="off" spellcheck="false"><button class="btn primary" id="blUAdd" style="min-height:46px;padding:0 20px">Add</button></div>' +
    '<p class="tiny">Apps that use a blocked shared UID can take over system rights, so they are worth a second look.</p>';
  const add = (key, input) => { const v = $(input).value.trim(); if (!/^[A-Za-z0-9_.\-]{3,}$/.test(v)) { toast('Enter a valid name'); return; } if (b[key].indexOf(v) < 0) b[key].push(v); LS.set('blk', b); renderBlacklist(); };
  $('#blPAdd').onclick = () => add('pkgs', '#blP'); $('#blUAdd').onclick = () => add('uids', '#blU');
  view().onclick = e => {
    const r = e.target.closest('[data-rm]'); if (r) { const [k, i] = r.dataset.rm.split(':'); b[k].splice(+i, 1); LS.set('blk', b); renderBlacklist(); return; }
    const t = e.target.closest('[data-tg="bl:on"]'); if (t) { b.on = !b.on; LS.set('blk', b); t.classList.toggle('on', b.on); }
  };
}

/* ================= System integration & language ================= */
const PRIV_XML = '<?xml version="1.0" encoding="utf-8"?>\n<permissions>\n    <privapp-permissions package="com.packageme.installer">\n        <permission name="android.permission.INSTALL_PACKAGES"/>\n        <permission name="android.permission.DELETE_PACKAGES"/>\n    </privapp-permissions>\n</permissions>';
function renderIntegration() {
  refreshAuthQuiet();
  const priv = !!S.auth.privileged;
  view().innerHTML = '<div class="card list" style="padding:0"><div class="lrow"><span class="dot ' + (priv ? 'ok' : 'warn') + '"></span><div class="lmain"><div class="ltitle">Running as a system app</div><div class="lsub lsubwrap" style="white-space:normal">' + (priv ? 'Yes — installs need no dialog.' : 'No — Android asks for confirmation each time.') + '</div></div><span class="chip ' + (priv ? 'ok' : '') + '">' + (priv ? 'Silent' : 'Not set') + '</span></div></div>' +
    '<div class="sub-h">Magisk / KernelSU module</div><div class="card"><div class="lsub lsubwrap" style="white-space:normal;line-height:1.6">Run <b>./build.sh module</b> on your computer. It packs this app as a privileged system app in <b>PackageMe-module.zip</b>. Flash it in Magisk or KernelSU and reboot: this app then holds INSTALL_PACKAGES and installs without a root prompt or a confirmation dialog.</div></div>' +
    '<div class="sub-h">Permission allow-list</div><pre class="logbox" style="max-height:none">' + esc(PRIV_XML) + '</pre><div class="rowbtns" style="margin:0 0 10px"><button class="btn ghost" data-act="copyXml">Copy</button></div>' +
    '<div class="sub-h">Default installer</div><div class="card"><div class="lsub lsubwrap" style="white-space:normal;line-height:1.6">Use the status card on the Install page to pick PackageMe for package files. If your ROM locks the installer to its own app, a module such as InxLocker can redirect it.</div></div>' +
    '<p class="tiny">Replacing a system app is risky. A wrong permission file can stop the phone from booting — keep a way to disable modules (Magisk safe mode or a recovery) before you flash.</p>';
}
function customAccentSheet() {
  const cur = LS.get('accentHex', '#1B6EF3');
  const pal = ['#E53935', '#F4511E', '#FB8C00', '#FDD835', '#7CB342', '#00ACC1', '#3949AB', '#8E24AA', '#D81B60', '#546E7A'];
  openSheet('<div class="sheethead"><b>Custom accent</b><button class="iconbtn" data-cx="x">' + SVG.x + '</button></div>' +
    '<div class="swatches" style="justify-content:center;margin-bottom:12px">' + pal.map(c => '<button class="sw" data-cx="' + c + '" style="background:' + c + '"></button>').join('') + '</div>' +
    '<input class="fld" id="cxHex" value="' + esc(cur) + '" maxlength="7" autocomplete="off" spellcheck="false" placeholder="#1B6EF3">' +
    '<div class="sheetbtns"><button class="btn ghost" data-cx="x">Cancel</button><button class="btn primary" data-cx="ok">Use colour</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-cx]'); if (!t) return; const k = t.dataset.cx;
    if (k === 'x') { closeSheet(); return; }
    if (k !== 'ok') { $('#cxHex').value = k; return; }
    let v = $('#cxHex').value.trim(); if (v[0] !== '#') v = '#' + v;
    if (!/^#[0-9A-Fa-f]{6}$/.test(v)) { toast('Enter a colour like #1B6EF3'); return; }
    LS.set('accentHex', v.toUpperCase()); LS.set('accent', 'custom'); closeSheet(); applyTheme(); renderSettings();
  };
}
function LANG_LABEL() { const p = LS.get('lang', 'auto'); return p === 'auto' ? I18N.tr('Device language') : I18N.names[p]; }
function langSheet() {
  const cur = LS.get('lang', 'auto');
  const row = (k, n) => '<div class="lrow' + (cur === k ? ' sel' : '') + '" data-lang="' + k + '"><span class="radio"></span><div class="lmain"><div class="ltitle">' + esc(n) + '</div></div></div>';
  openSheet('<div class="sheethead"><b>Language</b><button class="iconbtn" data-lang="__x">' + SVG.x + '</button></div><div class="card list" style="padding:0;background:var(--chip);margin:0">' + row('auto', 'Device language') + Object.keys(I18N.names).map(k => row(k, I18N.names[k])).join('') + '</div>');
  I18N.apply();
  $('#sheet').onclick = e => { const t = e.target.closest('[data-lang]'); if (!t) return; closeSheet(); if (t.dataset.lang === '__x') return; LS.set('lang', t.dataset.lang); I18N.set(t.dataset.lang); route(); I18N.apply(); };
}

/* ================= Updates, backup ================= */
function cmpVer(a, b) {
  const pa = String(a).replace(/^[^0-9]*/, '').split(/[^0-9]+/).filter(Boolean).map(Number), pb = String(b).replace(/^[^0-9]*/, '').split(/[^0-9]+/).filter(Boolean).map(Number);
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) { const d = (pa[i] || 0) - (pb[i] || 0); if (d) return d > 0 ? 1 : -1; }
  return 0;
}
/* ================= update prompt =================
   Shown when the app opens and a newer release exists. "Remind me later" only silences it for this launch, so the
   next open asks again — an update nobody hears about is the problem this solves. */
let UPD_REL = null;

function updFetch() {
  return new Promise(async res => {
    const repo = (LS.get('updRepo', UPD_REPO_DEFAULT) + '').trim();
    if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) { res(null); return; }
    if (!LS.get('net', true)) { res(null); return; }
    const r = await httpJson('https://api.github.com/repos/' + repo + '/releases?per_page=10');
    if (!r.ok) { res(null); return; }
    let list; try { list = JSON.parse(r.body); } catch (e) { res(null); return; }
    const stable = LS.get('updChannel', 'release') === 'release';
    const rel = (list || []).find(x => !x.draft && (!stable || !x.prerelease) && (x.assets || []).some(a => /\.apk$/i.test(a.name)));
    if (!rel) { res(null); return; }
    const cur = S.info.version || '0';
    if (cmpVer(rel.tag_name, cur) <= 0) { res(null); return; }
    const asset = rel.assets.find(a => /\.apk$/i.test(a.name));
    UPD_REL = { tag: String(rel.tag_name).replace(/^v/i, ''), name: rel.name || rel.tag_name, body: rel.body || '',
                size: asset.size || 0, url: asset.browser_download_url, pre: !!rel.prerelease };
    /* the panel notification, once per version, so an update is visible without opening the app */
    try {
      const tag = String(rel.tag_name);
      if (LS.get('updNotified', '') !== tag) {
        LS.set('updNotified', tag);
        BR.notifyUpdate('PackageMe ' + UPD_REL.tag + ' is available', 'Open PackageMe to install it');
      }
    } catch (e) { }
    res(UPD_REL);
  });
}

function updPrompt(rel) {
  openSheet('<div class="sheethead"><b>Update available</b><button class="iconbtn" data-upd="later">' + SVG.x + '</button></div>' +
    '<div class="ihead"><div class="lmain"><div class="ltitle">' + esc(rel.name) + '</div>' +
      '<div class="vdiff">' + esc(S.info.version || '') + SVG.arrow + '<i>' + esc(rel.tag) + '</i></div></div></div>' +
    '<div class="chips" style="margin-bottom:14px"><span class="chip ok">' + fmtSize(rel.size) + '</span>' +
      (rel.pre ? '<span class="chip warn">Pre-release</span>' : '') + '</div>' +
    '<div class="sheetbtns"><button class="btn ghost" data-upd="later">Remind me later</button>' +
      '<button class="btn ghost" data-upd="log">Changelog</button>' +
      '<button class="btn primary" data-upd="now">Install now</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-upd]'); if (!t) return;
    if (t.dataset.upd === 'later') { closeSheet(); return; }
    if (t.dataset.upd === 'log') { closeSheet(); location.hash = '#/update'; return; }
    closeSheet();
    BR.downloadLink(rel.url);
  };
}

function renderUpdatePage() {
  const rel = UPD_REL;
  if (!rel) {
    view().innerHTML = '<div class="card empty">Checking for an update…</div>';
    updFetch().then(r => { if (r) renderUpdatePage(); else view().innerHTML = '<div class="card empty">You are on the newest version.</div>'; });
    return;
  }
  const notes = String(rel.body || '').trim();
  view().innerHTML =
    '<div class="card"><div class="ltitle" style="font-size:19px">' + esc(rel.name) + '</div>' +
      '<div class="vdiff" style="margin-top:8px">' + esc(S.info.version || '') + SVG.arrow + '<i>' + esc(rel.tag) + '</i></div>' +
      '<div class="chips" style="margin-top:12px"><span class="chip ok">' + fmtSize(rel.size) + '</span>' +
        (rel.pre ? '<span class="chip warn">Pre-release</span>' : '') + '</div></div>' +
    '<div class="sect">Changelog</div>' +
    '<div class="card"><div class="lsub notes famenote" style="margin:0">' +
      (notes ? esc(notes) : 'No notes were written for this release.') + '</div></div>' +
    '<div class="rowbtns" style="margin-top:6px"><button class="btn ghost" data-updpage="later">Remind me later</button>' +
      '<button class="btn primary" data-updpage="now">Update now</button></div>';
  view().onclick = e => {
    const t = e.target.closest('[data-updpage]'); if (!t) return;
    if (t.dataset.updpage === 'later') { location.hash = '#/home'; return; }
    BR.downloadLink(rel.url);
  };
}

async function checkUpdates() {
  const repo = (LS.get('updRepo', '') + '').trim();
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) { toast('Enter the GitHub repository as owner/name'); return; }
  if (!LS.get('net', true)) { const ok = await confirmSheet('Network access is off', 'Turn it on to check for updates?', 'Turn on'); if (!ok) return; LS.set('net', true); BR.setNet(true); }
  toast('Checking…');
  const r = await httpJson('https://api.github.com/repos/' + repo + '/releases?per_page=10');
  if (!r.ok) { toast('Could not check: ' + (r.error || 'unknown')); return; }
  let list; try { list = JSON.parse(r.body); } catch (e) { toast('Unexpected answer'); return; }
  const stable = LS.get('updChannel', 'release') === 'release';
  const rel = (list || []).find(x => !x.draft && (!stable || !x.prerelease) && (x.assets || []).some(a => /\.apk$/i.test(a.name)));
  if (!rel) { toast('No release with an APK was found'); return; }
  const cur = S.info.version || '0', newer = cmpVer(rel.tag_name, cur) > 0;
  const asset = rel.assets.find(a => /\.apk$/i.test(a.name));
  if (newer) {
    const seen = LS.get('updNotified', '');
    if (seen !== rel.tag_name) {
      LS.set('updNotified', rel.tag_name);
      /* the panel notification: the same news, without the user having to open the app to find it */
      try { BR.notifyUpdate('PackageMe ' + String(rel.tag_name).replace(/^v/i, '') + ' is available', 'Tap to open PackageMe and install it'); } catch (e) { }
    }
  }
  openSheet('<div class="sheethead"><b>' + (newer ? 'Update available' : 'You are up to date') + '</b><button class="iconbtn" data-up="x">' + SVG.x + '</button></div>' +
    '<div class="ihead"><div class="lmain"><div class="ltitle">' + esc(rel.name || rel.tag_name) + '</div><div class="vdiff">' + esc(cur) + SVG.arrow + '<i>' + esc(String(rel.tag_name).replace(/^v/i, '')) + '</i></div></div></div>' +
    '<div class="chips" style="margin-bottom:12px">' + (rel.prerelease ? '<span class="chip warn">Pre-release</span>' : '<span class="chip ok">Release</span>') + '<span class="chip">' + fmtSize(asset.size) + '</span></div>' +
    (rel.body ? '<div class="card" style="padding:14px 18px;margin-bottom:10px;max-height:200px;overflow:auto"><div class="lsub notes">' + esc(String(rel.body).slice(0, 800)) + '</div></div>' : '') +
    '<div class="sheetbtns"><button class="btn ghost" data-up="x">Close</button>' + (newer ? '<button class="btn primary" data-up="go">Download and install</button>' : '') + '</div>');
  $('#sheet').onclick = e => { const t = e.target.closest('[data-up]'); if (!t) return; if (t.dataset.up === 'x') closeSheet(); else BR.downloadLink(asset.browser_download_url); };
}
const SPLASH_SUB = { bloom: 'The icon swells, tilts and re-forms sharp. Takes effect the next time the app opens.', classic: 'The icon builds up piece by piece. Takes effect the next time the app opens.' };
const BACKUP_KEYS = ['splashAnim', 'profiles', 'activeProfile', 'blk', 'mode', 'installMode', 'theme', 'accent', 'accentHex', 'glow', 'fancyMotion', 'navglow', 'iconColor', 'net', 'clearSec', 'lang', 'updRepo', 'updChannel', 'uninstallKeep', 'uninstallAsk'];
function backupSheet() {
  const data = { app: 'installerx-one', v: 1 }; BACKUP_KEYS.forEach(k => { const v = LS.get(k, undefined); if (v !== undefined) data[k] = v; });
  const txt = JSON.stringify(data);
  openSheet('<div class="sheethead"><b>Backup and restore</b><button class="iconbtn" data-bk="x">' + SVG.x + '</button></div>' +
    '<div class="lsub lsubwrap" style="padding:0 6px 10px;white-space:normal">Profiles, blacklist and settings as text. Copy it somewhere safe, or paste a backup below to restore it.</div>' +
    '<div class="rowbtns" style="margin:0 0 12px"><button class="btn ghost" data-bk="copy">Copy</button><button class="btn ghost" data-bk="share">Share</button></div>' +
    '<textarea class="fld" id="bkTxt" rows="4" placeholder="Paste a backup here" style="width:100%;resize:none;font:12px ui-monospace,monospace" spellcheck="false"></textarea>' +
    '<div class="sheetbtns"><button class="btn ghost" data-bk="paste">Paste</button><button class="btn primary" data-bk="import">Restore</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-bk]'); if (!t) return; const k = t.dataset.bk;
    if (k === 'x') closeSheet();
    else if (k === 'copy') { BR.copy(txt); toast('Copied'); }
    else if (k === 'share') BR.share(txt);
    else if (k === 'paste') { $('#bkTxt').value = BR.clip() || ''; }
    else if (k === 'import') {
      let d; try { d = JSON.parse($('#bkTxt').value.trim()); } catch (er) { toast('That is not a valid backup'); return; }
      if (!d || d.app !== 'installerx-one') { toast('That is not a valid backup'); return; }
      BACKUP_KEYS.forEach(key => { if (d[key] !== undefined) LS.set(key, d[key]); });
      closeSheet(); I18N.set(LS.get('lang', 'auto')); applyTheme(); try { BR.setNet(!!LS.get('net', false)); } catch (er) { } route(); toast('Restored');
    }
  };
}

/* a small text prompt (WebView has no window.prompt) */
function askText(title, value) {
  return new Promise(res => {
    openSheet('<div class="sheethead"><b>' + esc(title) + '</b></div>' +
      '<input class="fld" id="askIn" value="' + esc(value || '') + '" autocomplete="off">' +
      '<div class="sheetbtns"><button class="btn ghost" data-ask="x">Cancel</button>' +
      '<button class="btn primary" data-ask="ok">Save</button></div>');
    const inp = document.getElementById('askIn');
    if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
    document.querySelectorAll('[data-ask]').forEach(b => b.onclick = () => {
      const v = b.dataset.ask === 'ok' ? (document.getElementById('askIn') || {}).value : null;
      closeSheet(); res(v || null);
    });
  });
}

/* Pulls the newest debloat data and reloads everything the UI shows from it. */
function syncAll() {
  S.apps = null; S.dlList = null;
  if (!LS.get('net', true)) {
    /* without network access there is nothing newer to pull, but the local data can still reload */
    finishSync(false);
    toast('Turn on network access to sync debloat data');
    return;
  }
  toast('Syncing…');
  S.syncPending = true;
  try { BR.listApps(); } catch (e) { }
  try { BR.debloatRefresh(); } catch (e) { S.syncPending = false; finishSync(false); }
  setTimeout(() => { if (S.syncPending) finishSync(false); }, 15000);
}

function finishSync(refreshed) {
  S.syncPending = false;
  LS.set('lastSync', Date.now());
  S.apps = null; S.dlList = null;
  try { BR.listApps(); } catch (e) { }
  try { BR.debloat(); } catch (e) { }
  if (route.current === '#/debloat') renderDebloat();
  if (route.current === '#/apps') renderApps();
  if (route.current === '#/settings') renderSettings();
  toast(refreshed ? 'Synced with the latest data' : 'App data reloaded');
}

function moduleActive() {
  return !!(LS.get('modManual', false) || (S.module && S.module.active));
}

/* ================= Core Patch (bypasses) ================= */
const CP_KEYS = [
  ['downgrade', 'Bypass downgrade', 'Install an older version over a newer one'],
  ['verification', 'Bypass verification', 'Install APKs with an invalid or modified signature'],
  ['digest', 'Bypass digest', 'Reinstall an app that is signed differently'],
  ['verificationAgent', 'Disable the verification agent', 'For example Google Play Protect'],
  ['blocklist', 'Bypass the installation blocklist', 'Devices that refuse some packages, such as Nothing Phone'],
  ['exactSignature', 'Bypass exact signature match', 'Let split APKs use different signatures'],
  ['minSdk', 'Bypass the minimum SDK check', 'Install packages built for a very old Android'],
  ['previousSignatures', 'Use previous signatures', 'Treat the installed app’s signature as the one to match'],
  ['sharedUser', 'Bypass shared user verification', 'Packages sharing a user id may be signed differently'],
  ['hiddenApis', 'Allow hidden APIs for system apps', 'System apps without the platform signature may use them']
];

/* The same goals without LSPosed, done with root. */
const ROOT_BYPASS = [
  ['verifier', 'Turn off the package verifier', 'Play Protect no longer blocks an install'],
  ['hiddenapi', 'Lift the hidden API policy', 'System apps may use hidden APIs'],
  ['blocklist', 'Clear the install blocklist', 'For devices that refuse certain packages']
];

function rootBypassCard() {
  const c = LS.get('rootBypass', {}) || {};
  const asks = S.asks || {};
  return '<div class="sect">Bypass without LSPosed</div><div class="card">' +
    '<div class="lsub lsubwrap" style="white-space:normal;margin:0 0 10px">These use root only — no module, no reboot. They cover the verifier, hidden APIs and the blocklist; the signature and downgrade checks are handled at install time with the flags in the install sheet.</div>' +
    ROOT_BYPASS.map(r => '<div class="lrow" data-rb="' + r[0] + '" style="padding:10px 0"><div class="lmain">' +
      '<div class="ltitle" style="font-size:14px">' + r[1] + '</div><div class="lsub">' + r[2] + '</div></div>' +
      '<span class="chip ' + (c[r[0]] ? 'ok' : '') + '">' + (c[r[0]] ? 'On' : 'Set') + '</span></div>').join('') +
    (asks.samsung ? '<div class="lrow" data-asks="1" style="padding:10px 0"><div class="lmain">' +
      '<div class="ltitle" style="font-size:14px">Samsung signature check (ASKS)</div>' +
      '<div class="lsub">Sets ro.build.official.release=false, as the ASKS Disabler module does. Knox and Secure Folder stop working.</div></div>' +
      '<span class="chip ' + (asks.on ? 'ok' : '') + '">' + (asks.on ? 'On' : 'Off') + '</span></div>' : '') +
    '</div>';
}



function cpCfg() { return LS.get('hookCfg', { master: false }) || { master: false }; }

function cpSave() {
  const c = cpCfg();
  try { BR.saveHookConfig(JSON.stringify(c)); } catch (e) { toast('Could not save'); }
}

function cpToggle(key) {
  const c = cpCfg();
  c[key] = !c[key];
  LS.set('hookCfg', c);
  cpSave();
  renderSettings();
}

function cpCard() {
  const c = cpCfg();
  return '<div class="sect">Core Patch</div><div class="card">' +
    '<div class="lrow" style="border-bottom:none;padding:0 0 8px"><div class="lmain">' +
      '<div class="ltitle">Bypass the system checks</div>' +
      '<div class="lsub">Runs inside the package manager through LSPosed</div></div>' +
      '<span class="chip ' + (c.master ? 'ok' : '') + '">' + (c.master ? 'On' : 'Off') + '</span></div>' +
    toggleRow('Enable Core Patch', 'Turn the bypasses on at all', !!c.master, 'cp:master') +
    CP_KEYS.map(k => toggleRow(k[1], k[2], !!c[k[0]], 'cp:' + k[0])).join('') +
    '<div class="hintbox" style="margin-top:10px">Enable this module in LSPosed and scope it to <b>System Framework</b>, then reboot. ' +
      'These change how the system verifies packages — leave them off unless a specific install is being refused.</div>' +
    '<div class="rowbtns"><button class="btn ghost" data-act="modopen">Open LSPosed</button></div></div>';
}

/* ================= Automatic updates from GitHub ================= */
const UPD_REPO_DEFAULT = 'SwitchToWork/PackageMe';
let UPD = null;            // { tag, name, url, size, body, pre }
let UPD_CHECKING = false;

function updRepo() {
  const v = (LS.get('updRepo', '') + '').trim();
  return /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(v) ? v : UPD_REPO_DEFAULT;
}

/* Looks for a newer release. Runs at start-up and when Settings asks for it. */
async function autoUpdateCheck(force) {
  if (UPD_CHECKING) return null;
  if (!force && !LS.get('updAuto', true)) return null;
  if (!LS.get('net', true)) return null;
  const last = Number(LS.get('updCheckedAt', 0)) || 0;
  if (!force && Date.now() - last < 6 * 3600 * 1000) { if (UPD) renderUpdBanner(); return UPD; }
  UPD_CHECKING = true;
  try {
    const r = await httpJson('https://api.github.com/repos/' + updRepo() + '/releases?per_page=10');
    if (!r.ok) return null;
    let list; try { list = JSON.parse(r.body); } catch (e) { return null; }
    if (!Array.isArray(list)) return null;
    const stable = LS.get('updChannel', 'release') === 'release';
    const rel = list.find(x => !x.draft && (!stable || !x.prerelease) && (x.assets || []).some(a => /\.apk$/i.test(a.name)));
    LS.set('updCheckedAt', Date.now());
    if (!rel) { UPD = null; renderUpdBanner(); return null; }
    const cur = (S.info && S.info.version) || '0';
    const tag = String(rel.tag_name || rel.name || '').replace(/^v/i, '');
    const asset = (rel.assets || []).find(a => /\.apk$/i.test(a.name)) || {};
    if (!tag || cmpVer(tag, cur) <= 0) { UPD = null; renderUpdBanner(); return null; }
    UPD = { tag: tag, name: rel.name || rel.tag_name || tag, url: asset.browser_download_url || '',
            size: asset.size || 0, body: String(rel.body || '').slice(0, 800), pre: !!rel.prerelease };
    /* one quiet notice per release, unless the user asked for automatic downloading */
    if (LS.get('updAutoDownload', false) && LS.get('updDl', '') !== UPD.tag && UPD.url) {
      LS.set('updDl', UPD.tag);
      BR.downloadLink(UPD.url);
      toast('Downloading PackageMe ' + UPD.tag + '…');
    } else if (LS.get('updShown', '') !== UPD.tag) {
      LS.set('updShown', UPD.tag);
      if (!(window.PMSetup && PMSetup.isOpen())) toast('PackageMe ' + UPD.tag + ' is available');   /* not over the setup screen */
    }
    renderUpdBanner();
    return UPD;
  } catch (e) {
    return null;
  } finally {
    UPD_CHECKING = false;
  }
}

/* Release notes of the published releases, so the description can be read without updating. */
async function changelogSheet() {
  if (!LS.get('net', true)) {
    const ok = await confirmSheet('Network access is off', 'Turn it on to read the release notes?', 'Turn on');
    if (!ok) return;
    LS.set('net', true); BR.setNet(true);
  }
  toast('Loading…');
  const r = await httpJson('https://api.github.com/repos/' + updRepo() + '/releases?per_page=10');
  if (!r.ok) { toast('Could not load: ' + (r.error || 'unknown')); return; }
  let list; try { list = JSON.parse(r.body); } catch (e) { toast('Unexpected answer'); return; }
  if (!Array.isArray(list) || !list.length) { toast('No releases published yet'); return; }
  const cur = (S.info && S.info.version) || '';
  const item = rel => {
    const tag = String(rel.tag_name || rel.name || '').replace(/^v/i, '');
    const date = rel.published_at ? String(rel.published_at).slice(0, 10) : '';
    const notes = String(rel.body || '').trim() || 'No notes were written for this release.';
    const isCur = tag && cmpVer(tag, cur) === 0;
    return '<div class="card" style="margin-bottom:10px;padding:14px 16px">' +
      '<div class="chips" style="margin-bottom:8px"><span class="chip ' + (rel.prerelease ? 'warn' : 'ok') + '">' +
        (rel.prerelease ? 'Pre-release' : 'Release') + '</span>' +
        (isCur ? '<span class="chip pr">Installed</span>' : '') +
        (date ? '<span class="chip">' + esc(date) + '</span>' : '') + '</div>' +
      '<div class="ltitle" style="font-size:15px">' + esc(rel.name || tag || 'Release') + '</div>' +
      '<div class="lsub notes" style="margin-top:6px">' +
        esc(notes.length > 1600 ? notes.slice(0, 1600) + '…' : notes) + '</div></div>';
  };
  openSheet('<div class="sheethead"><b>Changelog</b><button class="iconbtn" data-cl="x">' + SVG.x + '</button></div>' +
    '<div class="lsub" style="margin:0 4px 10px">' + esc(updRepo()) + '</div>' +
    list.filter(x => !x.draft).map(item).join('') +
    '<div class="sheetbtns"><button class="btn ghost" data-cl="x">Close</button>' +
    (UPD ? '<button class="btn primary" data-cl="upd">Update to ' + esc(UPD.tag) + '</button>' : '') + '</div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-cl]'); if (!t) return;
    if (t.dataset.cl === 'upd') { updSheet(); return; }
    closeSheet();
  };
}

/* The card on the Install page. */
function renderUpdBanner() {
  const host = document.getElementById('updBanner');
  if (!host) return;
  if (!UPD) { host.innerHTML = ''; return; }
  host.innerHTML = '<div class="card updcard">' +
    '<div class="lrow" style="border-bottom:none;padding:0"><div class="lmain">' +
      '<div class="ltitle">Update available · ' + esc(UPD.tag) + '</div>' +
      '<div class="lsub">' + (UPD.size ? fmtSize(UPD.size) + ' · ' : '') + 'Tap to download and install</div></div>' +
      '<button class="iconbtn" data-upd="later" title="Later">' + SVG.x + '</button>' +
      '<button class="btn primary sm" data-upd="go">Update</button></div>' +
    '</div>';
}

function updSheet() {
  if (!UPD) return;
  openSheet('<div class="sheethead"><b>Update available</b><button class="iconbtn" data-up="x">' + SVG.x + '</button></div>' +
    '<div class="ihead"><div class="lmain"><div class="ltitle">' + esc(UPD.name) + '</div>' +
      '<div class="vdiff">' + esc((S.info && S.info.version) || '') + SVG.arrow + '<i>' + esc(UPD.tag) + '</i></div></div></div>' +
    '<div class="chips" style="margin-bottom:12px">' + (UPD.pre ? '<span class="chip warn">Pre-release</span>' : '<span class="chip ok">Release</span>') +
      (UPD.size ? '<span class="chip">' + fmtSize(UPD.size) + '</span>' : '') + '</div>' +
    (UPD.body ? '<div class="card" style="padding:14px 18px;margin-bottom:10px;max-height:220px;overflow:auto"><div class="lsub notes">' + esc(UPD.body) + '</div></div>' : '') +
    '<div class="sheetbtns"><button class="btn ghost" data-up="x">Later</button>' +
    '<button class="btn primary" data-up="go">Download and install</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-up]'); if (!t) return;
    if (t.dataset.up === 'x') { closeSheet(); return; }
    if (UPD.url) { BR.downloadLink(UPD.url); closeSheet(); toast('Downloading…'); }
  };
}

/* ================= Debloater (built on the UAD list) ================= */
const DL_CATS = [
  ['Recommended', 'Safe for almost everyone'],
  ['Advanced', 'Safe, but read the description first'],
  ['Expert', 'Can break features you may want'],
  ['Unsafe', 'Can break the device or stop updates']
];
const DL_LISTS = [['all', 'All'], ['Aosp', 'AOSP'], ['Oem', 'OEM'], ['Carrier', 'Carrier'], ['Google', 'Google'], ['Misc', 'Misc']];
const DL_ORDER = { Recommended: 0, Advanced: 1, Expert: 2, Unsafe: 3, '': 4 };

function dlState() {
  if (!S.dl) S.dl = { cat: 'all', list: 'all', q: '', sort: 'name', sel: false, picked: [] };
  return S.dl;
}
function dlSaved() { return LS.get('dlSaved', []) || []; }
function dlPresets() { return LS.get('dlPresets', []) || []; }
function dlToggleSave(pkg) {
  const a = dlSaved(); const i = a.indexOf(pkg);
  if (i < 0) a.push(pkg); else a.splice(i, 1);
  LS.set('dlSaved', a); return i < 0;
}
function dlCat(r) { return ({ R: 'Recommended', A: 'Advanced', E: 'Expert', U: 'Unsafe' })[r] || ''; }
function dlEntry(pkg) { return (S.dlList || []).filter(x => x.pkg === pkg)[0]; }

function dlRowHtml(a, st, saved) {
  const cat = dlCat(a.r), isSaved = saved.indexOf(a.pkg) >= 0, picked = st.picked.indexOf(a.pkg) >= 0;
  const right = !a.on
    ? '<span class="dlbadge warn">Removed</span>'
    : cat
      ? '<span class="dlbadge ' + dlTone(cat) + '">' + esc(cat) + '</span>'
      : '<span class="dlbadge">No data</span>';
  return '<div class="lrow dlrow' + (picked ? ' picked' : '') + '" data-dla="' + esc(a.pkg) + '">' +
    (st.sel ? '<span class="dlcheck' + (picked ? ' on' : '') + '"></span>' : '') +
    '<div class="appico" data-ic="' + esc(a.pkg) + '">' + (ICONS[a.pkg] ? '<img alt="" loading="lazy" decoding="async" src="' + ICONS[a.pkg] + '">' : esc((a.label || '?').charAt(0).toUpperCase())) + '</div>' +
    '<div class="lmain"><div class="ltitle">' + esc(a.label || a.pkg) + '</div>' +
    '<div class="lsub">' + esc(a.pkg) + '</div></div>' +
    right + (isSaved ? '<span class="dlstar">★</span>' : '') + '</div>';
}

/* one place for the tint of each category, so the list and the sheet agree */
function dlTone(cat) { return cat === 'Recommended' ? 'ok' : cat === 'Advanced' ? 'pr' : cat ? 'warn' : ''; }

function renderDebloat() {
  const st = dlState();
  if (!S.dlList) {
    try { BR.debloat(); } catch (e) { }
    view().innerHTML = '<div class="card empty">Reading the debloat list…</div>';
    return;
  }
  const all = S.dlList, saved = dlSaved(), presets = dlPresets();
  const counts = { all: 0, Recommended: 0, Advanced: 0, Expert: 0, Unsafe: 0, saved: 0, removed: 0 };
  all.forEach(a => {
    if (a.on) counts.all++; else counts.removed++;
    const c = dlCat(a.r); if (a.on && c) counts[c]++;
    if (saved.indexOf(a.pkg) >= 0) counts.saved++;
  });

  const q = st.q.trim().toLowerCase();
  const rows = all.filter(a => {
    if (st.cat === 'removed') { if (a.on) return false; }
    else if (st.cat === 'saved') { if (saved.indexOf(a.pkg) < 0) return false; }
    else if (st.cat !== 'all') { if (!a.on || dlCat(a.r) !== st.cat) return false; }
    if (st.list !== 'all' && a.l !== st.list) return false;
    if (!q) return true;
    return (a.label || '').toLowerCase().indexOf(q) >= 0 || a.pkg.toLowerCase().indexOf(q) >= 0;
  }).sort((a, b) => {
    if (st.sort === 'cat') return ((DL_ORDER[dlCat(a.r)] ?? 4) - (DL_ORDER[dlCat(b.r)] ?? 4)) || (a.label || '').localeCompare(b.label || '');
    return (a.label || a.pkg).localeCompare(b.label || b.pkg);
  });

  const tab = (key, label, n) => '<button class="dlchip' + (st.cat === key ? ' on' : '') + '" data-dc="' + key + '">' +
    '<span>' + label + '</span><b>' + n + '</b></button>';

  let h = '<div class="card dlwarn"><div class="dlwarnhead">' + SVG.info + '<div class="ltitle" style="font-size:15px">Debloat with care</div></div>' +
    '<div class="lsub lsubwrap" style="white-space:normal;line-height:1.5;margin-top:6px">Removing a system app for this user frees the phone, but the wrong one can break features. ' +
    'Each app carries its category and the list’s own description — read it first. Data is kept, so anything here can be put back.</div></div>';

  if (LS.get('net', false)) {
    h += '<div class="card list" style="padding:0;margin-bottom:10px"><div class="lrow" data-dlrefresh="1">' +
      '<div class="lmain"><div class="ltitle">Update the debloat list</div><div class="lsub">Pull the newest list from the UAD repository</div></div>' +
      SVG.chev + '</div></div>';
  }

  if (presets.length) {
    h += '<div class="sect">Presets</div><div class="card list" style="padding:0">' + presets.map((p, i) =>
      '<div class="lrow"><div class="lmain"><div class="ltitle">' + esc(p.name) + '</div>' +
      '<div class="lsub">' + p.pkgs.length + ' apps</div></div>' +
      '<button class="btn ghost sm" data-dlpre="' + i + '">Apply</button>' +
      '<button class="iconbtn" data-dlprx="' + i + '">' + SVG.x + '</button></div>').join('') + '</div>';
  }

  h += '<div class="dlbar2">' +
    '<div class="dlscroll">' + tab('all', 'Installed', counts.all) + tab('Recommended', 'Recommended', counts.Recommended) +
    tab('Advanced', 'Advanced', counts.Advanced) + tab('Expert', 'Expert', counts.Expert) +
    tab('Unsafe', 'Unsafe', counts.Unsafe) + tab('saved', 'Saved', counts.saved) + tab('removed', 'Removed', counts.removed) + '</div>' +
    '<div class="dlrow2"><button class="dlmini" data-dlsort="1">' + (st.sort === 'cat' ? 'By category' : 'By name') + '</button>' +
    '<button class="dlmini' + (st.sel ? ' on' : '') + '" data-dlsel="1">' + (st.sel ? 'Done' : 'Select') + '</button></div>' +
    (st.sel ? '<div class="dlrow2" style="margin-top:6px"><button class="dlmini" data-dlall="rec">All recommended</button>' +
      '<button class="dlmini" data-dlall="none">Clear</button></div>' : '') + '</div>';

  h += '<input id="dlQ" class="fld sm search" placeholder="Search apps" value="' + esc(st.q) + '" autocomplete="off" spellcheck="false">';
  h += '<div class="chips" style="margin:0 0 10px">' + DL_LISTS.map(x => '<button class="chip' + (st.list === x[0] ? ' pr' : '') + '" data-dl="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>';

  const catInfo = DL_CATS.filter(x => x[0] === st.cat)[0];
  if (catInfo) h += '<p class="tiny" style="margin:0 4px 10px">' + esc(catInfo[1]) + '</p>';

  const page = 80;
  if (st.shown == null) st.shown = page;
  if (!rows.length) h += '<div class="card empty">Nothing matches.</div>';
  else {
    h += '<div class="card list" style="padding:0" id="dlList">' +
      rows.slice(0, st.shown).map(a => dlRowHtml(a, st, saved)).join('') + '</div>' +
      '<div id="dlSentinel" style="height:1px"></div>';
    if (rows.length > st.shown) {
      h += '<button class="btn ghost btnblock" id="dlMore" style="margin-top:8px">Show more (' + (rows.length - st.shown) + ')</button>';
    }
  }
  S.dlRows = rows; S.dlSavedCache = saved;

  if (st.sel && st.picked.length) {
    h += '<div class="dlact"><div class="dlactn">' + st.picked.length + ' selected</div>' +
      '<button class="btn ghost sm" data-dlbatch="save">Save</button>' +
      '<button class="btn ghost sm" data-dlbatch="restore">Restore</button>' +
      '<button class="btn primary sm" data-dlbatch="remove">Remove</button></div>';
  }
  view().innerHTML = h;

  view().onclick = e => {
    let el;
    if ((el = e.target.closest('[data-dc]'))) { st.cat = el.dataset.dc; st.shown = 80; renderDebloat(); return; }
    if ((el = e.target.closest('[data-dl]'))) { st.list = el.dataset.dl; st.shown = 80; renderDebloat(); return; }
    if ((el = e.target.closest('[data-dlsort]'))) { st.sort = st.sort === 'cat' ? 'name' : 'cat'; renderDebloat(); return; }
    if ((el = e.target.closest('[data-dlsel]'))) { st.sel = !st.sel; if (!st.sel) st.picked = []; renderDebloat(); return; }
    if ((el = e.target.closest('[data-dlall]'))) {
      st.picked = el.dataset.dlall === 'none' ? []
        : all.filter(a => a.on && dlCat(a.r) === 'Recommended').map(a => a.pkg);
      renderDebloat(); return;
    }
    if ((el = e.target.closest('[data-dlrefresh]'))) {
      el.querySelector('.lsub').textContent = 'Downloading…';
      try { BR.debloatRefresh(); } catch (er) { toast('Needs network access'); }
      return;
    }
    if ((el = e.target.closest('[data-dlpre]'))) { dlApplyPreset(+el.dataset.dlpre); return; }
    if ((el = e.target.closest('[data-dlprx]'))) {
      const i = +el.dataset.dlprx; const ps = dlPresets(); ps.splice(i, 1); LS.set('dlPresets', ps); renderDebloat(); return;
    }
    if ((el = e.target.closest('[data-dlbatch]'))) {
      const act = el.dataset.dlbatch;
      if (act === 'save') {
        const picked = st.picked.slice();
        askText('Preset name', 'Preset ' + (dlPresets().length + 1)).then(name => {
          if (!name) return;
          const ps = dlPresets(); ps.push({ name: String(name).slice(0, 32), pkgs: picked });
          LS.set('dlPresets', ps); st.picked = []; st.sel = false;
          if (route.current === '#/debloat') renderDebloat();
          toast('Preset saved');
        });
        return;
      }
      dlRunBatch(act === 'remove' ? 'uninstall-user' : 'restore', st.picked.slice());
      return;
    }
    if ((el = e.target.closest('[data-dla]'))) {
      const pkg = el.dataset.dla;
      if (st.sel) {
        const i = st.picked.indexOf(pkg);
        if (i < 0) st.picked.push(pkg); else st.picked.splice(i, 1);
        renderDebloat();
      } else dlSheet(pkg);
      return;
    }
  };
  const qi = document.getElementById('dlQ');
  if (qi) qi.oninput = () => { st.q = qi.value; st.shown = page; const pos = qi.selectionStart; renderDebloat(); const n = document.getElementById('dlQ'); if (n) { n.focus(); n.setSelectionRange(pos, pos); } };
  const more = document.getElementById('dlMore');
  if (more) more.onclick = () => dlMore();
  dlObserve();
  lazyIcons();
}

/* Appends the next page of rows in place — the list keeps scrolling, nothing jumps. */
function dlMore() {
  const st = dlState();
  const rows = S.dlRows || [], saved = S.dlSavedCache || [];
  const list = document.getElementById('dlList');
  if (!list) return;
  const from = st.shown || 0, to = Math.min(rows.length, from + 80);
  list.insertAdjacentHTML('beforeend', rows.slice(from, to).map(a => dlRowHtml(a, st, saved)).join(''));
  st.shown = to;
  const more = document.getElementById('dlMore');
  if (more) {
    if (rows.length > to) more.textContent = 'Show more (' + (rows.length - to) + ')';
    else more.remove();
  }
  lazyIcons();
}

/* Load the next page as the sentinel scrolls into view. */
let DL_OBS = null;
function dlObserve() {
  if (DL_OBS) { DL_OBS.disconnect(); DL_OBS = null; }
  const sentinel = document.getElementById('dlSentinel');
  if (!sentinel || !('IntersectionObserver' in window)) return;
  DL_OBS = new IntersectionObserver(es => {
    if (es.some(x => x.isIntersecting) && document.getElementById('dlMore')) dlMore();
  }, { root: document.getElementById('scroller'), rootMargin: '400px' });
  DL_OBS.observe(sentinel);
}

/* run an action over a list of packages, refreshing once when the last one answers */
function dlRunBatch(action, pkgs) {
  if (!pkgs.length) return;
  S.dlBatch = { action: action, left: pkgs.length, ok: 0, fail: 0 };
  toast((action === 'restore' ? 'Restoring ' : 'Removing ') + pkgs.length + ' apps…');
  pkgs.forEach(p => { try { BR.debloatRun(p, action, LS.get('mode', 'auto')); } catch (e) { S.dlBatch.left--; } });
}

function dlApplyPreset(i) {
  const p = dlPresets()[i];
  if (!p) return;
  const missing = p.pkgs.filter(pkg => { const e = dlEntry(pkg); return e && !e.on; });
  if (!missing.length) { toast('Everything in this preset is already installed'); return; }
  dlRunBatch('restore', missing);
}

function dlSheet(pkg) {
  const a = dlEntry(pkg);
  if (!a) return;
  const cat = dlCat(a.r), isSaved = dlSaved().indexOf(pkg) >= 0;
  const dep = (a.dep || []).join(', '), need = (a.need || []).join(', ');
  openSheet('<div class="ihead">' + appIcon(ICONS[pkg], a.label, true) +
    '<div class="lmain"><div class="ltitle">' + esc(a.label || pkg) + '</div><div class="lsub">' + esc(pkg) + '</div></div></div>' +
    '<div class="chips" style="margin:0 0 12px">' + (cat ? '<span class="chip ' + dlTone(cat) + '">' + esc(cat) + '</span>' : '<span class="chip">No data</span>') +
    '<span class="chip">' + esc(a.l || 'Misc') + '</span>' + (a.on ? '<span class="chip">Installed</span>' : '<span class="chip warn">Removed</span>') + '</div>' +
    (!a.d ? '<div class="hintbox" style="margin-bottom:10px">This app is not in the debloat list, so there is no description or category for it. Removing it still works, and it can be put back.</div>' : '') +
    (a.d ? '<div class="card" style="padding:14px 16px"><div class="lsub lsubwrap" style="white-space:normal;line-height:1.55">' + esc(a.d) + '</div></div>' : '') +
    (dep ? '<p class="tiny" style="margin:10px 4px 0">Needed by other apps: ' + esc(dep) + '</p>' : '') +
    (need ? '<p class="tiny" style="margin:4px 4px 0">Depends on: ' + esc(need) + '</p>' : '') +
    (cat === 'Expert' || cat === 'Unsafe'
      ? '<div class="hintbox" style="margin-top:12px">' + (cat === 'Unsafe' ? 'Marked Unsafe: removing it can break the device or stop system updates.' : 'Marked Expert: it can break features you might want.') + '</div>' : '') +
    (!a.on ? '<div class="hintbox" style="margin-top:12px">If Restore fails, the app was uninstalled completely rather than only for this user — install it again from the store.</div>' : '') +
    '<div class="sheetbtns"><button class="btn ghost" data-dlact="save">' + (isSaved ? 'Saved' : 'Save') + '</button>' +
    '<button class="btn ' + (a.on ? 'danger' : 'primary') + '" data-dlact="' + (a.on ? 'uninstall' : 'restore') + '">' + (a.on ? 'Remove' : 'Restore') + '</button></div>');

  const b = document.querySelector('[data-dlact="save"]');
  if (b) b.onclick = () => { const on = dlToggleSave(pkg); b.textContent = on ? 'Saved' : 'Save'; toast(on ? 'Saved to your list' : 'Removed from your list'); };
  const act = document.querySelector('[data-dlact="uninstall"], [data-dlact="restore"]');
  if (act) act.onclick = () => {
    const action = act.dataset.dlact === 'uninstall' ? 'uninstall-user' : 'restore';
    act.disabled = true; act.textContent = action === 'restore' ? 'Restoring…' : 'Removing…';
    S.dlSheetBtn = act; S.dlSheetAction = action; S.dlSheetPkg = pkg;
    try { BR.debloatRun(pkg, action, LS.get('mode', 'auto')); }
    catch (e) { act.disabled = false; act.textContent = action === 'restore' ? 'Restore' : 'Remove'; toast('Needs Root or Shizuku'); }
  };
}

/* ================= Security =================
   One source: VirusTotal. The file is hashed on the phone and the hash is looked up with the user's own free key;
   every answer is kept on the device, so a file checked once resolves without a network. */
let SEC = null, SEC_BUSY = false, SEC_PKG = '', SEC_Q = '';

function vtCache() { return LS.get('vtCache', {}) || {}; }
function vtCacheGet(sha) { if (!sha) return null; const c = vtCache(); return c[sha] || null; }
function vtCachePut(sha, vt) {
  if (!sha || !vt) return;
  const c = vtCache();
  c[sha] = { at: Date.now(), vt: { malicious: vt.malicious || 0, suspicious: vt.suspicious || 0, harmless: vt.harmless || 0,
    undetected: vt.undetected || 0, total: vt.total || 0, name: vt.name || '', engines: (vt.engines || []).slice(0, 90) } };
  const keys = Object.keys(c);
  if (keys.length > 200) keys.sort((a, b) => (c[a].at || 0) - (c[b].at || 0)).slice(0, keys.length - 200).forEach(k => delete c[k]);
  LS.set('vtCache', c);
}
function vtCachedCount() { return Object.keys(vtCache()).length; }

function secVerdict(r) {
  const vt = r.vt || {};
  if (vt.malicious > 0) return { k: 'bad', t: 'Flagged by ' + vt.malicious + ' engines' };
  if (vt.total > 0) return { k: 'ok', t: 'Clean on VirusTotal' };
  if (vt.unknown) return { k: 'warn', t: 'VirusTotal has not seen this file' };
  if (vt.skipped) return { k: 'warn', t: 'VirusTotal did not answer — a free key makes it reliable' };
  return { k: 'warn', t: 'No answer yet' };
}

function secBody() {
  if (SEC_BUSY) return '<div class="card empty">Scanning…</div>';
  if (!SEC) {
    const n = vtCachedCount();
    return (n ? '<div class="card"><div class="secrow"><span class="secname">Saved answers</span><span class="secval">' + n + ' file' + (n === 1 ? '' : 's') + '</span></div>' +
      '<div class="lsub" style="margin-top:6px">Every file you have checked is kept on the device, so checking it again works with no network.</div></div>' : '') +
      '<div class="card"><div class="ltitle">Check an app</div>' +
      '<div class="lsub" style="margin-top:4px">The file is hashed and scanned on this phone. Only hashes are ever sent to the online lookups — never the file.</div>' +
      '<input class="fld sm" id="secQ" placeholder="Search installed apps" value="' + esc(SEC_Q) + '" autocomplete="off" style="margin-top:12px">' +
      '</div>' + secList();
  }
  const v = secVerdict(SEC), h = SEC.hashes || {};
  let out = '<div class="card sechead ' + v.k + '"><div class="secverdict">' + (v.k === 'ok' ? SVG.check : v.k === 'bad' ? SVG.x : SVG.star) + '</div>' +
    '<div class="ltitle" style="margin-top:10px">' + esc(v.t) + '</div>' +
    '<div class="lsub" style="margin-top:2px">' + esc(SEC.pkg || '') + '</div></div>';
  out += '<div class="card"><div class="lsub" style="margin:0">SHA-256</div><div class="secmono">' + esc(h.sha256 || '') + '</div>' +
    '<div class="lsub" style="margin:10px 0 0">MD5</div><div class="secmono">' + esc(h.md5 || '') + '</div></div>';
  out += secVtCard(SEC);
  out += '<div class="lsub" style="margin:4px 4px 12px">This finds malware that is already known by its hash. It cannot judge a new or modified app, so “no match” is not a promise that an app is safe.</div>';
  out += '<div class="rowbtns"><button class="btn ghost" id="secAgain">Check another</button>' +
    '<button class="btn ghost" id="secOpen">Open on VirusTotal</button></div>';
  return out;
}

/* The one source, as a card. Tapping it opens the engine detail. */
function secVtCard(r) {
  const vt = (r && r.vt) || {};
  const val = vt.skipped ? 'no key'
    : vt.error ? esc(vt.error)
    : vt.unknown ? 'not seen yet'
    : vt.total ? vt.malicious + ' / ' + vt.total + ' engines' : '—';
  return '<div class="card" data-secvt="1" style="cursor:pointer"><div class="secrow">' +
    '<span class="secname">VirusTotal' + (vt.total ? ' <span class="secmore">details ›</span>' : '') + '</span>' +
    '<span class="secval">' + val + '</span></div>' +
    (vt.skipped ? '<div class="lsub" style="margin-top:6px">Add your free key in Settings › Network, or upload the file on VirusTotal.</div>'
      : vt.name ? '<div class="lsub" style="margin-top:6px">' + esc(vt.name) + '</div>' : '') + '</div>';
}

function secList() {
  const all = (S.apps || []).filter(a => !SEC_Q || (a.label || '').toLowerCase().indexOf(SEC_Q.toLowerCase()) >= 0);
  if (!S.apps) return '<div class="card empty">Reading the app list…</div>';
  return '<div class="card list" style="padding:0">' + all.slice(0, 60).map(a =>
    '<div class="lrow" data-secpkg="' + esc(a.pkg) + '"><div class="appico" data-ic="' + esc(a.pkg) + '">' + esc((a.label || '?').charAt(0)) + '</div>' +
    '<div class="lmain"><div class="ltitle">' + esc(a.label) + '</div><div class="lsub">' + esc(a.pkg) + '</div></div>' + SVG.chev + '</div>').join('') +
    '</div>';
}

/* Repaints the panel in place. Re-rendering the whole view is what made the page jump and re-open when a
   result arrived, so nothing outside #secWrap is touched here. */
function secRepaint() {
  const w = document.getElementById('secWrap');
  if (!w) { renderSecurity(); return; }
  w.innerHTML = secBody();
  const q = document.getElementById('secQ');
  if (q) q.oninput = () => { SEC_Q = q.value; const ww = document.getElementById('secWrap'); if (ww) { ww.innerHTML = secBody(); const q2 = document.getElementById('secQ'); if (q2) { q2.focus(); q2.oninput = q.oninput; } } };
}

/* Real commands, real answers: the page that turns "it does not work" into a readable reason. */
function renderDiag() {
  view().innerHTML = '<div class="card"><div class="ltitle">Device answers</div>' +
    '<div class="lsub" style="margin-top:4px">Runs the same commands the installer runs and prints what this device replies. Nothing is changed.</div>' +
    '<div class="rowbtns" style="margin-top:12px"><button class="btn primary" id="diagRun">Run</button></div></div>' +
    '<div id="diagOut"></div>';
  const b = document.getElementById('diagRun');
  if (b) b.onclick = () => {
    const out = document.getElementById('diagOut');
    out.innerHTML = '<div class="card empty">Running…</div>';
    try { BR.diag(uid()); } catch (e) { out.innerHTML = '<div class="card empty">Not available here</div>'; }
  };
}

function renderSecurity() {
  view().innerHTML = '<div id="secWrap" class="secfixed">' + secBody() + '</div>';
  const q = document.getElementById('secQ');
  if (q) q.oninput = () => { SEC_Q = q.value; const w = document.getElementById('secWrap'); if (w) { w.innerHTML = secBody(); const q2 = document.getElementById('secQ'); if (q2) { q2.focus(); q2.oninput = q.oninput; } } };
  view().onclick = e => {
    const row = e.target.closest('[data-secpkg]');
    if (row) { secRun(row.dataset.secpkg); return; }
    if (e.target.closest('#secAgain')) { SEC = null; secRepaint(); return; }
    if (e.target.closest('[data-secvt]') && SEC) { secVtSheet(); return; }
    if (e.target.closest('#secOpen') && SEC) {
      try { BR.openUrl('https://www.virustotal.com/gui/file/' + SEC.hashes.sha256); } catch (er) { }
    }
  };
  if (!S.apps) loadApps();
}

/* The detail behind the VirusTotal chip: every engine that was asked, and what it said. */
function secVtSheet() {
  const vt = (SEC && SEC.vt) || {};
  const engines = (vt.engines || []).slice().sort((a, b) => {
    const rank = x => x.category === 'malicious' ? 0 : x.category === 'suspicious' ? 1 : 2;
    return rank(a) - rank(b) || String(a.engine).localeCompare(String(b.engine));
  });
  const flagged = engines.filter(e => e.category === 'malicious' || e.category === 'suspicious');
  let h = '<div class="sheethead"><b>VirusTotal</b><button class="iconbtn" data-sa="close">' + SVG.x + '</button></div>';
  if (vt.skipped) {
    h += '<div class="card"><div class="ltitle">No API key</div><div class="lsub" style="margin-top:6px">' +
      'The free sources below still ran. Paste a VirusTotal key in Settings › Network to get the full report here — ' +
      'VirusTotal needs a key for programmatic lookups, and their upload page is protected against background clients.</div></div>' +
      '<div class="sheetbtns"><button class="btn primary" id="vtUpload">Upload it on VirusTotal</button></div>';
  } else if (vt.error) {
    h += '<div class="card"><div class="ltitle">' + esc(vt.error) + '</div></div>';
  } else if (vt.unknown) {
    h += '<div class="card"><div class="ltitle">Not seen by VirusTotal yet</div>' +
      '<div class="lsub" style="margin-top:6px">No engine has this file. You can upload it there once and the result will show here next time.</div></div>' +
      '<div class="sheetbtns"><button class="btn primary" id="vtUpload">Upload it on VirusTotal</button></div>';
  } else {
    h += '<div class="card"><div class="secgrid">' +
      '<div class="secstat bad"><b>' + (vt.malicious || 0) + '</b><span>malicious</span></div>' +
      '<div class="secstat warn"><b>' + (vt.suspicious || 0) + '</b><span>suspicious</span></div>' +
      '<div class="secstat ok"><b>' + (vt.harmless || 0) + '</b><span>harmless</span></div>' +
      '<div class="secstat"><b>' + (vt.undetected || 0) + '</b><span>undetected</span></div>' +
      '</div></div>';
    if (flagged.length) {
      h += '<div class="sect">What flagged it</div><div class="card">' + flagged.map(e =>
        '<div class="seceng"><span class="secengname">' + esc(e.engine) + '</span><span class="secengres bad">' + esc(e.result || e.category) + '</span></div>').join('') + '</div>';
    }
    if (engines.length) {
      const clean = engines.filter(e => e.category !== 'malicious' && e.category !== 'suspicious');
      if (clean.length) h += '<div class="sect">Said clean</div><div class="card">' +
        clean.map(e => '<div class="seceng"><span class="secengname">' + esc(e.engine) + '</span><span class="secengres">' + esc(e.result || 'clean') + '</span></div>').join('') + '</div>';
    }
    h += '<div class="sheetbtns"><button class="btn ghost" id="vtOpen2">Open the full report</button></div>';
  }
  openSheet(h);
  const up0 = document.getElementById('vtUpload');
  if (up) up.onclick = () => { try { BR.openUrl('https://www.virustotal.com/gui/home/upload'); } catch (e) { } };
  const op = document.getElementById('vtOpen2');
  if (op) op.onclick = () => { try { BR.openUrl('https://www.virustotal.com/gui/file/' + (SEC.hashes || {}).sha256); } catch (e) { } };
}

function secRun(pkg) {
  SEC_PKG = pkg; SEC = null; SEC_BUSY = true;
  secRepaint();
  /* keys live in the page's storage; hand them to the native side before every check, so a key typed in an
     earlier version (which was never passed on) still works */
  try { BR.setVtKey(String(LS.get('vtKey', '') || '')); BR.setBazaarKey(String(LS.get('abKey', '') || '')); } catch (er) { }
  const sid = uid();
  SEC_ID = sid;
  clearTimeout(SEC_TIMER);
  SEC_TIMER = setTimeout(() => {
    if (SEC_BUSY && SEC_ID === sid) { SEC_BUSY = false; SEC = { pkg: pkg, vt: { error: 'VirusTotal did not answer — try again' } }; secRepaint(); }
  }, 60000);
  try { BR.secCheck(sid, pkg); }
  catch (e) { SEC_BUSY = false; toast('Could not start the check'); renderSecurity(); }
}

/* ================= Hall of Fame =================
   The list lives in a public gist (hall-of-fame.json), so every user reads the same one straight from the raw
   host — no API, no key. Reading is all this app does; the owner edits it with the admin login and copies the
   JSON back into the gist. */
const FAME_USER = 'SwitchToMonk';
const FAME_FILE = 'hall-of-fame.json';
const FAME_ADMIN_USER = 'SwitchToMonk';
const FAME_ADMIN_PASS = 'BonkerUnkilBonki';
let FAME = null, FAME_LOADING = false;
let FAME_FORCED_AT = 0;   // when the user last asked for live profiles
/* Ships with the app: no gist, no account, nothing to publish. The owner can add to it and the profile details
   are filled in from the public GitHub and Telegram pages. */
const FAME_DEFAULT = [
  { login: 'SwitchToMonk', name: '', helped: 'Built PackageMe and the Gitly design language it uses.' },
  { telegram: 'WorkFluentAgency', name: '', helped: 'Owned by WorkFluently — design and support.' }
];
const FAME_TEXT = {};
const FAME_PULL = {};   // id -> resolve, while a pull is waiting for the channel's answer

function fameFetch(url) {
  return new Promise(res => {
    const id = uid();
    FAME_TEXT[id] = res;
    try { BR.fetchText(id, url); } catch (e) { res(null); return; }
    setTimeout(() => { if (FAME_TEXT[id]) { delete FAME_TEXT[id]; res(null); } }, 20000);
  });
}

function fameCached() {
  try { const v = LS.get('fame', null); return (v && Array.isArray(v.members)) ? v : null; }
  catch (e) { return null; }
}

async function fameLoad(force) {
  if (FAME && !force) return FAME;
  FAME = fameCached() || { members: [] };
  LS.set('fame', FAME);
  /* nothing stored on this device (a fresh install, or the app was uninstalled): read the server copy, which is
     what makes the list survive the app being deleted */
  if (!(FAME.members || []).length) await famePullRemote();
  return FAME;
}

/* the shared channel: the app's own sync, no account, no key, no repository */
function famePullRemote() {
  return new Promise(res => {
    const id = uid();
    FAME_PULL[id] = (e) => {
      if (!e || !e.ok || !e.body) { res(false); return; }
      try {
        const o = JSON.parse(e.body);
        if (o && Array.isArray(o.members) && o.members.length) {
          FAME = { members: o.members };
          LS.set('fame', FAME);
          res(true);
          return;
        }
      } catch (er) { }
      res(false);
    };
    try { BR.hofRefresh(id, JSON.stringify(FAME || fameCached() || { members: [] })); }
    catch (e) { delete FAME_PULL[id]; res(false); }
    setTimeout(() => { if (FAME_PULL[id]) { delete FAME_PULL[id]; res(false); } }, 20000);
  });
}

/* ---- admin: seven taps on the version, then the login ---- */
let VER_TAPS = 0, VER_TAP_AT = 0;
function fameIsAdmin() { return !!LS.get('fameAdmin', false); }
function versionTapped() {
  const now = Date.now();
  if (now - VER_TAP_AT > 2500) VER_TAPS = 0;
  VER_TAP_AT = now;
  VER_TAPS++;
  if (VER_TAPS < 7) { if (VER_TAPS >= 4) toast((7 - VER_TAPS) + ' more taps'); return; }
  VER_TAPS = 0;
  if (fameIsAdmin()) { toast('Admin access is already on'); return; }
  fameLoginSheet();
}

function fameLoginSheet() {
  openSheet('<div class="sheethead"><b>Admin access</b><button class="iconbtn" data-fl="x">' + SVG.x + '</button></div>' +
    '<div class="lsub" style="margin:0 4px 10px">Only the owner can change the Hall of Fame.</div>' +
    '<input class="fld sm" id="flUser" placeholder="code name" autocomplete="off" autocapitalize="none" style="margin-bottom:8px">' +
    '<input class="fld sm" id="flPass" type="password" placeholder="password" autocomplete="off" style="margin-bottom:10px">' +
    '<div class="sheetbtns"><button class="btn ghost" data-fl="x">Cancel</button><button class="btn primary" data-fl="in">Sign in</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-fl]'); if (!t) return;
    if (t.dataset.fl === 'x') { closeSheet(); return; }
    const u = ((document.getElementById('flUser') || {}).value || '').trim();
    const p = ((document.getElementById('flPass') || {}).value || '').trim();
    if (u.toLowerCase() === FAME_ADMIN_USER.toLowerCase() && p === FAME_ADMIN_PASS) {
      LS.set('fameAdmin', true);
      closeSheet();
      toast('Admin access granted');
      if (route.current === '#/announcements') renderAnnouncements();
    } else {
      toast('Wrong name or password');
    }
  };
}

/* ---- helpers copied from the source ---- */
function fameCleanLogin(v) {
  return String(v || '').trim().replace(/^https?:\/\/(www\.)?github\.com\//i, '').replace(/^(www\.)?github\.com\//i, '')
    .replace(/^@/, '').replace(/\/+$/, '').split(/[/?#]/)[0];
}
function fameCleanTg(v) {
  return String(v || '').trim().replace(/^https?:\/\/(www\.)?(t\.me|telegram\.me|telegram\.dog)\//i, '')
    .replace(/^(www\.)?(t\.me|telegram\.me)\//i, '').replace(/^@/, '').replace(/\/+$/, '').split(/[/?#]/)[0];
}
function fameDecode(v) {
  return String(v == null ? '' : v)
    .replace(/&quot;/g, '"').replace(/&#0*39;|&#x27;/gi, "'").replace(/&apos;/g, "'")
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&').replace(/&#(\d+);/g, (_, n) => String.fromCharCode(+n));
}
/* Some contributors were saved with their list in `helped`, others only with it in `bio`. Both must look the same,
   so one function decides which text is the contribution and which is a real about. */
function fameContribution(m) {
  const helped = String((m && m.helped) || '').trim();
  if (helped) return helped;
  const bio = String((m && m.bio) || '').trim();
  /* a bio that reads like a list is a contribution, not an about */
  const lines = bio.split('\n').map(x => x.trim()).filter(x => x);
  const listy = lines.length > 0 && lines.filter(x => /^[-•*·]\s*/.test(x)).length >= Math.max(1, Math.ceil(lines.length / 2));
  return listy ? bio : '';
}

function fameAbout(m) {
  const bio = String((m && m.bio) || '').trim();
  if (!bio) return '';
  return fameContribution(m) === bio ? '' : bio;
}

function fameMemberLabel(m) {
  const nm = fameDecode(String(m.name || '')).trim();
  if (nm && !/^https?:\/\//i.test(nm) && !/^@/.test(nm) && nm.indexOf('github.com') < 0 && nm.indexOf('t.me') < 0) return nm;
  const gh = fameCleanLogin(m.login); if (gh) return gh;
  const tg = fameCleanTg(m.telegram); if (tg) return tg;
  return nm || 'Unknown';
}
function fameMemberSub(m) {
  const gh = fameCleanLogin(m.login), tg = fameCleanTg(m.telegram);
  if (gh) return '@' + gh;
  if (tg) return '@' + tg + ' on Telegram';
  return '';
}
const FAME_IMG = {};
function fameCachePic(m) {
  if (m.picLocal) return;                      /* already on the device */
  const src = m.tgAvatar || m.ghAvatar || (fameCleanLogin(m.login) ? 'https://github.com/' + fameCleanLogin(m.login) + '.png' : '');
  if (!src) return;
  const id = uid();
  FAME_IMG[id] = m;
  try { BR.cacheImage(id, src); } catch (e) { delete FAME_IMG[id]; }
}

function fameRemotePic(m) {
  /* the address 1.4.85 used: the picture the page itself carries, else GitHub's own .png */
  if (m.ghAvatar) return m.ghAvatar;
  if (m.tgAvatar) return m.tgAvatar;
  const gh = fameCleanLogin(m.login);
  return gh ? ('https://github.com/' + gh + '.png') : '';
}

function famePic(m) {
  if (m.picLocal) {
    /* already on the device: instant, works offline. The stamp defeats the WebView's own image cache, which
       otherwise keeps showing the previous photo after a refresh. */
    const v = m.picAt || m.fetchedAt || 0;
    return m.picLocal + (m.picLocal.indexOf('?') > -1 ? '&' : '?') + 'v=' + v;
  }
  return fameRemotePic(m);
}
function fameAvatar(m) {
  const src = famePic(m);
  return src
    ? '<img class="fameav" src="' + esc(src) + '" alt="" data-fb="' + esc(fameRemotePic(m)) + '" onerror="var f=this.getAttribute(\'data-fb\');if(f&&this.src!==f){this.src=f;}else{this.style.display=\'none\';}" style="width:42px;height:42px;border-radius:50%;object-fit:cover;flex:0 0 auto;background:var(--seg)">'
    : '<span style="width:42px;height:42px;border-radius:50%;flex:0 0 auto;background:var(--seg);display:flex;align-items:center;justify-content:center;font-weight:700">' +
      esc(fameMemberLabel(m).charAt(0).toUpperCase()) + '</span>';
}

/* ================= live profiles =================
   The same trick the Gitly source uses: a public GitHub or Telegram page carries the name, the description and
   the picture in its preview tags, so nothing needs an account, a token or an API. */
function fameMeta(html, prop) {
  const tag = new RegExp('<meta[^>]*?(?:property|name)=["\']' + prop + '["\'][^>]*?>', 'i').exec(html);
  if (!tag) return '';
  const c = /content=["']([^"']*)["']/i.exec(tag[0]);
  return c ? fameDecode(c[1]) : '';
}
function fameNameIsPlaceholder(name, handle) {
  const a = String(name || '').trim().toLowerCase(), b = String(handle || '').trim().toLowerCase();
  return !a || a === b || a === '@' + b;
}

const PROFILE_WAIT = {};
function profileFetch(url) {
  return new Promise(res => {
    const id = uid();
    PROFILE_WAIT[id] = res;
    try { BR.profileFetch(id, url); } catch (e) { delete PROFILE_WAIT[id]; res(null); return; }
    setTimeout(() => { if (PROFILE_WAIT[id]) { delete PROFILE_WAIT[id]; res(null); } }, 12000);
  });
}

async function fameProfile(m) {
  if (!m) return m;
  const gh = fameCleanLogin(m.login), tg = fameCleanTg(m.telegram);
  if (gh) {
    const p = await profileFetch('https://github.com/' + gh);
    if (p) {
      const nm = String(p.title || '').replace(/\s*[·|]\s*GitHub.*$/i, '').replace(/^GitHub\s*[-–]\s*/i, '').trim();
      if (nm && fameNameIsPlaceholder(m.name, gh)) m.name = fameDecode(nm);
      if (p.desc && !m.bio) m.bio = fameDecode(String(p.desc).replace(/\s+/g, ' ').trim());
      if (p.image) m.ghAvatar = p.image;
    }
  }
  if (tg) {
    const p = await profileFetch('https://t.me/' + tg);
    if (p) {
      if (p.title && fameNameIsPlaceholder(m.name, tg)) m.name = fameDecode(String(p.title).trim());
      if (p.desc && !m.bio) m.bio = fameDecode(String(p.desc).replace(/\s+/g, ' ').trim());
      if (p.image) m.tgAvatar = p.image;
    }
  }
  fameCachePic(m);
  return m;
}

/* The admin's Refresh: forget every cached profile and picture, then fetch all of them again. */
function fameForceRefresh() {
  const d = FAME || fameCached();
  if (!d || !Array.isArray(d.members)) { toast('Nothing to refresh yet'); return; }
  d.members.forEach(m => { m.fetchedAt = 0; m.picLocal = ''; m.bio = ''; m.ghAvatar = ''; m.tgAvatar = ''; });
  FAME = d; LS.set('fame', d);
  LS.set('fameRefreshAt', 0);
  FAME_REFRESHED = false;
  SPOT_I = 0;
  fameRepaint(null);
  toast('Refreshing every profile…');
  FAME_FORCED_AT = Date.now();
  if (HOF_POLL) { clearInterval(HOF_POLL); HOF_POLL = null; }
  try { BR.hofForceRefresh(uid(), JSON.stringify(d)); }
  catch (e) { try { BR.hofRefresh(uid(), JSON.stringify(d)); } catch (er) { toast('Could not refresh'); } }
}

/* Fills in every member that is missing a picture or a name — once per session, like the source. */
let FAME_REFRESHED = false;
async function fameRefreshMissing(force) {
  const d0 = FAME || fameCached();
  const incomplete = !!d0 && Array.isArray(d0.members) && d0.members.some(m => {
    const h = fameCleanLogin(m.login) || fameCleanTg(m.telegram);
    return (m.login && !m.ghAvatar) || (m.telegram && !m.tgAvatar) || !m.bio || fameNameIsPlaceholder(m.name, h);
  });
  /* once an hour at most: the old code ran on every open and hit GitHub's rate limit */
  const lastRun = Number(LS.get('fameRefreshAt', 0));
  if (!force && !incomplete && (Date.now() - lastRun) < 3600 * 1000) return;
  if (FAME_REFRESHED && !force && !incomplete) return;
  LS.set('fameRefreshAt', Date.now());
  FAME_REFRESHED = true;
  const d = FAME || fameCached();
  if (!d || !Array.isArray(d.members)) return;
  let changed = false;
  const work = [];
  for (const m of d.members) {
    const handle = fameCleanLogin(m.login) || fameCleanTg(m.telegram);
    const fresh = (Date.now() - Number(m.fetchedAt || 0)) < 24 * 3600 * 1000;
    const complete = !!m.name && !fameNameIsPlaceholder(m.name, handle) && !!m.bio && (!!m.ghAvatar || !!m.tgAvatar || !!m.picLocal);
    if (fresh && complete) continue;                 /* nothing to do: this is what hammered GitHub */
    if (S.fameRateLimited) continue;
    work.push((async () => {
      const before = [m.name, m.bio, m.ghAvatar, m.tgAvatar].join('|');
      try { await fameProfile(m); } catch (e) { try { BR.log('profile ' + handle + ': ' + e.message); } catch (er) { } }
      m.fetchedAt = Date.now();
      if ([m.name, m.bio, m.ghAvatar, m.tgAvatar].join('|') !== before) changed = true;
    })());
  }
  /* one after another: four parallel page reads is what froze the page */
  for (const job of work) { try { await job(); } catch (e) { } }
  if (changed) {
    LS.set('fame', d);
    const w = document.getElementById('fameWrap');
    if (w) w.innerHTML = fameListHTML();
  }
}

/* ================= Hall of Fame sync =================
   The list travels over a public MQTT broker — no account, no key, no server of our own. The owner publishes a
   retained message, so a device that installs later receives the list the moment it subscribes. */
let SYNC_OK = false, SYNC_TRIED = false;



function fameKey(m) { return (fameCleanLogin(m.login) || fameCleanTg(m.telegram) || fameMemberLabel(m) || '').toLowerCase(); }

function fameApplyRemote(payload) {
  let o = null;
  try { o = JSON.parse(payload); } catch (e) { return; }
  if (!o || !Array.isArray(o.members)) return;
  const had = FAME || fameCached() || { members: [] };
  const before = JSON.stringify(had.members);
  if (JSON.stringify(o.members) === before) return;

  /* remember which people are new, so their rows can come in with the Gitly animation */
  const old = {};
  had.members.forEach(m => { old[fameKey(m)] = 1; });
  const fresh = o.members.filter(m => !old[fameKey(m)]).map(fameKey);

  FAME = { members: o.members };
  LS.set('fame', FAME);                 /* stored straight away: no delay next time */
  FAME_REFRESHED = false;
  if ((S.newsTab || 'ann') === 'fame' && route.current === '#/announcements') {
    renderAnnouncements();
    const rows = document.querySelectorAll('#view .card.list .lrow');
    rows.forEach((r, i) => {
      const m = FAME.members[i];
      if (!m) return;
      if (fresh.indexOf(fameKey(m)) > -1) r.classList.add('new-in');
      else if (fresh.length) r.classList.add('slide-top');
    });
  }
}

/* ================= upload indicator (admin only) ================= */
let FAME_UP_TIMER = null;
function fameUpShow(text, pct) {
  if (!fameIsAdmin()) return;          /* a normal user never sees any of this */
  let box = document.getElementById('fameUp');
  if (!box) {
    box = document.createElement('div');
    box.id = 'fameUp';
    box.innerHTML = '<div class="fspin"></div><div class="lmain"><div class="ltitle" style="font-size:13.5px" id="fameUpT">Uploading…</div>' +
      '<div class="fbar"><span id="fameUpB"></span></div></div>';
    document.body.appendChild(box);
  }
  const t = document.getElementById('fameUpT'), b = document.getElementById('fameUpB');
  if (t && text) t.textContent = text;
  if (b && pct != null) b.style.width = Math.max(6, Math.min(100, pct)) + '%';
}
function fameUpDone(ok, why) {
  if (!fameIsAdmin()) return;
  fameUpShow(ok ? 'Published to every device' : ('Could not publish: ' + (why || 'no answer')), 100);
  clearTimeout(FAME_UP_TIMER);
  FAME_UP_TIMER = setTimeout(() => { const b = document.getElementById('fameUp'); if (b) b.remove(); }, ok ? 1400 : 3200);
}

const HOF_WAIT = {};

function fameSyncPublish() {
  const json = JSON.stringify({ members: (FAME || fameCached() || { members: [] }).members }, null, 2);
  fameUpShow('Preparing the list…', 12);
  setTimeout(() => fameUpShow('Sending to the server…', 45), 200);
  const id = uid();
  HOF_WAIT[id] = true;
  try { BR.hofPush(id, json); } catch (e) { fameUpDone(false, 'the sync bridge is missing'); return false; }
  setTimeout(() => fameUpShow('Waiting for the answer…', 78), 900);
  return true;
}

let HOF_POLL = null, HOF_AUTO_DONE = false;

/* Runs once per launch, for every user: the shared list, then every profile and picture refreshed. A normal tab
   visit keeps the cache; this is the pass that makes an edited Telegram photo or bio show up on open. */
function fameAutoSync() {
  if (HOF_AUTO_DONE) return;
  HOF_AUTO_DONE = true;
  const d = FAME || fameCached() || { members: [] };
  if (!(d.members || []).length) { fameSyncPull(true); return; }   /* nothing cached yet: the normal pull fills it */
  FAME_FORCED_AT = Date.now();
  if (HOF_POLL) { clearInterval(HOF_POLL); HOF_POLL = null; }
  try { BR.hofForceRefresh(uid(), JSON.stringify(d)); }
  catch (e) { try { BR.hofRefresh(uid(), JSON.stringify(d)); } catch (er) { } }
}

function fameSyncPull(force) {
  const id = uid();
  S.fameSyncing = !(FAME && (FAME.members || []).length);
  if (S.fameSyncing) fameRepaint(null);
  /* empty on this device: the durable copy is the file on the server, so ask for it */
  if (!(FAME && (FAME.members || []).length)) {
    famePullRemote().then(ok => {
      S.fameSyncing = false;
      if (ok) { fameRepaint(null); }
      else if (route.current === '#/announcements' && (S.newsTab || 'ann') === 'fame') { S.fameEmpty = true; fameRepaint(null); }
    });
  }
  const cached = JSON.stringify(FAME || fameCached() || { members: [] });
  /* a forced pass is already in flight: an ordinary pull now would answer with the older copy */
  if (!(FAME_FORCED_AT && (Date.now() - FAME_FORCED_AT) < 10 * 60 * 1000)) {
    try { BR.hofRefresh(id, cached); } catch (e) { }
  }
  if (HOF_POLL) return;
  if (FAME_FORCED_AT && (Date.now() - FAME_FORCED_AT) < 10 * 60 * 1000) return;   /* already fresh */
  /* one pass a minute at most; the native side does the work and answers once */
  HOF_POLL = setInterval(() => {
    if (route.current !== '#/announcements' || (S.newsTab || 'ann') !== 'fame') { clearInterval(HOF_POLL); HOF_POLL = null; return; }
    try { BR.hofRefresh(uid(), JSON.stringify(FAME || fameCached() || { members: [] })); } catch (e) { }
  }, 60000);
}

/* ================= Hall of Fame — full page ================= */
function fameHeroAvatar(m) {
  const src = famePic(m), fb = fameRemotePic(m);
  const letter = esc(fameMemberLabel(m).charAt(0).toUpperCase());
  if (!src) return '<div class="fallback">' + letter + '</div>';
  return '<img class="fameav" src="' + esc(src) + '" alt="" data-fb="' + esc(fb || '') + '" data-letter="' + letter + '"' +
    ' onerror="var f=this.getAttribute(\'data-fb\');if(f&&this.src!==f){this.src=f;}else{' +
    'var d=document.createElement(\'div\');d.className=\'fallback\';d.textContent=this.getAttribute(\'data-letter\')||\'\';' +
    'this.replaceWith(d);}">';
}

function renderFamePerson(idx) {
  const d = FAME || fameCached() || { members: [] };
  const m = d.members[idx];
  if (!m) {
    view().innerHTML = '<div class="card empty">Loading this person…</div>';
    fameLoad().then(() => renderFamePerson(idx)).catch(() => { });
    return;
  }
  const gh = fameCleanLogin(m.login), tg = fameCleanTg(m.telegram);
  const links = (m.links || []).filter(l => l && l.url);
  const pic = famePic(m);
  let h = '<div class="famehero">' +
    fameHeroAvatar(m) +
    '<div class="ltitle" style="font-size:22px;margin-top:16px">' + esc(fameMemberLabel(m)) + '</div>' +
    (fameAbout(m) ? '<div class="lsub lsubwrap famenote famebio" style="margin-top:10px;max-width:32em">' + esc(fameDecode(fameAbout(m))) + '</div>' : '') +
    '</div>';

  h += '<div class="sect">Handles</div>';
  if (tg) h += '<div class="famehandle" data-fx2="tg" data-handle="' + esc(tg) + '">' +
    '<span class="ic" style="color:#2AABEE">' + SVG.tg + '</span>' +
    '<div class="lmain"><div class="who">@' + esc(tg) + '</div><div class="what">Telegram</div></div>' + SVG.chev + '</div>';
  if (gh) h += '<div class="famehandle" data-fx2="gh" data-handle="' + esc(gh) + '">' +
    '<span class="ic">' + SVG.gh + '</span>' +
    '<div class="lmain"><div class="who">@' + esc(gh) + '</div><div class="what">GitHub</div></div>' + SVG.chev + '</div>';
  if (!tg && !gh) h += '<div class="card empty">No handles yet.</div>';

  const contrib = fameContribution(m);
  if (contrib) {
    const items = contrib.split('\n').map(x => fameDecode(x).replace(/^\s*[-•*·]\s*/, '').trim()).filter(x => x);
    h += '<div class="famethanks fameinplace">' + SVG.heart +
      '<span>Thank you for your contribution and your support.</span></div>' +
      '<div class="card famecontrib">' +
      items.map(t => '<div class="fameitem"><span class="famedot"></span><span>' + esc(t) + '</span></div>').join('') +
      '</div>';
  }
  if (m.contact) h += '<div class="sect">Contact</div><div class="card"><div class="lsub" style="margin:0">' + esc(m.contact) + '</div></div>';
  if (links.length) {
    h += '<div class="sect">Links</div><div class="card list" style="padding:0">' + links.map(l =>
      '<div class="lrow" data-fx2="link" data-url="' + esc(l.url) + '"><div class="lmain"><div class="ltitle" style="font-size:14px">' +
      esc(l.label || l.url) + '</div><div class="lsub">' + esc(l.url) + '</div></div>' + SVG.chev + '</div>').join('') + '</div>';
  }
  h += '<div style="height:20px"></div>';
  view().innerHTML = h;
  view().onclick = e => {
    const t = e.target.closest('[data-fx2]'); if (!t) return;
    const k = t.dataset.fx2;
    if (k === 'tg') { try { BR.openLink('https://t.me/' + t.dataset.handle); } catch (er) { } return; }
    if (k === 'gh') { try { BR.openLink('https://github.com/' + t.dataset.handle); } catch (er) { } return; }
    if (k === 'link') { try { BR.openLink(t.dataset.url); } catch (er) { } return; }
  };
}

/* Repaints only the list, never the page: a full render replays the page entrance animation, which looked
   like a refresh every time new data arrived. */
function fameRepaint(freshKeys) {
  if ((S.newsTab || 'ann') !== 'fame' || route.current !== '#/announcements') return;
  const w = document.getElementById('fameWrap');
  if (!w) { renderAnnouncements(); return; }
  if (freshKeys && freshKeys.length) {
    S.fameNew = freshKeys;
    SPOT_I = Math.max(0, (FAME || { members: [] }).members.findIndex(m => freshKeys.indexOf(fameKey(m)) > -1));
  }
  const sw = document.getElementById('fameSpotWrap');
  if (sw) { sw.innerHTML = fameSpotlightHTML(); fameSpotBind(); }
  w.innerHTML = fameListHTML();
  const rows = w.querySelectorAll('.card.list .lrow');
  rows.forEach((r, i) => {
    const m = (FAME || { members: [] }).members[i];
    if (!m) return;
    if (freshKeys && freshKeys.indexOf(fameKey(m)) > -1) r.classList.add('new-in');
    else if (freshKeys && freshKeys.length) r.classList.add('slide-top');
  });
}

/* ================= Hall of Fame spotlight =================
   A card at the top that shows one contributor at a time and moves on by itself, so the hall feels alive without
   anybody touching it. A person who has just been added gets a welcome slide first. */
let SPOT_TIMER = null, SPOT_I = 0;

/* Whole items only: the spotlight shows a few complete lines of what somebody did, never a line cut in half. */
function fameSpotItems(m) {
  const raw = String(m.helped || m.bio || '').trim();
  if (!raw) return { shown: [], more: false };
  const all = raw.split('\n').map(x => fameDecode(x).replace(/^\s*[-•*·]\s*/, '').trim()).filter(x => x.length > 0);
  const shown = [];
  let lines = 0;
  for (let i = 0; i < all.length; i++) {
    const t = all[i];
    const need = Math.max(1, Math.ceil(t.length / 42));
    if (lines + need > 3) break;
    shown.push(t);
    lines += need;
  }
  const more = shown.length < all.length;
  if (more && shown.length > 2) shown.length = 2;   /* the chip needs its own room */
  return { shown: shown, more: more };
}

function fameSpotMarkup(m, fresh) {
  const pic = famePic(m), letter = esc(fameMemberLabel(m).charAt(0).toUpperCase());
  const items = fameSpotItems(m);
  return '<div class="spot-sub">' +
    (fresh ? '<div class="spot-new">' + (SVG.star || '') + 'New contributor</div>' : '') +
    '<div class="spot-row">' +
      '<div class="spot-pic">' + (pic
        ? '<img src="' + esc(pic) + '" alt="" data-fb="' + esc(fameRemotePic(m) || '') + '" onerror="var f=this.getAttribute(\'data-fb\');if(f&&this.src!==f){this.src=f;}else{this.style.visibility=\'hidden\';}">'
        : '<span>' + letter + '</span>') + '</div>' +
      '<div class="spot-main"><div class="spot-name">' + esc(fameMemberLabel(m)) + '</div>' +
        '<div class="spot-role">Contributor</div></div>' +
    '</div>' +
    (items.shown.length
      ? '<div class="spot-items">' + items.shown.map(t => '<div class="spot-li"><span class="spot-dotm"></span>' + esc(t) + '</div>').join('') + '</div>'
      : '') +
    (items.more ? '<div class="spot-more" data-spotmore="1">View more' + SVG.arrow + '</div>' : '') +
    '</div>';
}

function fameSpotOrder() {
  const d = FAME || fameCached() || { members: [] };
  const n = (d.members || []).length;
  if (!S.spotOrder || S.spotOrder.length !== n) {
    S.spotOrder = Array.from({ length: n }, (_, i) => i);
    for (let i = n - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); const t = S.spotOrder[i]; S.spotOrder[i] = S.spotOrder[j]; S.spotOrder[j] = t; }
  }
  return S.spotOrder;
}

function fameSpotlightHTML() {
  const d = FAME || fameCached() || { members: [] };
  const ms = d.members || [];
  if (!ms.length) return '';
  const order = fameSpotOrder();
  SPOT_I = Math.min(SPOT_I, order.length - 1);
  const m = ms[order[SPOT_I]];
  if (!m) return '';
  const dots = order.map((_, k) => '<i class="spot-dot' + (k === SPOT_I ? ' on' : '') + '"></i>').join('');
  return '<div class="card spot" id="fameSpot" data-spotopen="' + order[SPOT_I] + '">' +
    '<div class="spot-head"><span class="spot-title">Contributor spotlight</span><span class="spot-ctl">' +
      '<button class="spot-arrow" data-spotstep="-1" aria-label="Previous">' + SVG.chevL + '</button>' +
      '<button class="spot-arrow" data-spotstep="1" aria-label="Next">' + SVG.chev + '</button>' +
    '</span></div>' +
    '<div class="spot-thanks">' + SVG.heart + '<span>Thank you for your contribution and your support.</span></div>' +
    '<div class="spot-inner">' + fameSpotMarkup(m, (S.fameNew || []).indexOf(fameKey(m)) > -1) + '</div>' +
    '<div class="spot-dots">' + dots + '</div></div>';
}

function fameSpotShow(dir) {
  const d = FAME || fameCached() || { members: [] };
  const order = fameSpotOrder(), ms = d.members || [];
  if (!order.length) return;
  SPOT_I = (SPOT_I + (dir || 1) + order.length) % order.length;
  const m = ms[order[SPOT_I]];
  const card = document.getElementById('fameSpot');
  if (!card || !m) return;
  card.setAttribute('data-spotopen', String(order[SPOT_I]));
  card.querySelector('.spot-dots').innerHTML = order.map((_, k) => '<i class="spot-dot' + (k === SPOT_I ? ' on' : '') + '"></i>').join('');
  const holder = card.querySelector('.spot-inner');
  if (holder) {
    const cur = holder.querySelector('.spot-sub');
    const box = document.createElement('div');
    box.innerHTML = fameSpotMarkup(m, (S.fameNew || []).indexOf(fameKey(m)) > -1);
    const next = box.firstChild;
    if (next) {
      /* the arriving card waits just outside the frame, on the side the motion comes from */
      next.style.position = 'absolute';
      next.style.inset = '0';
      next.style.transform = 'translateX(' + (dir < 0 ? '-100%' : '100%') + ')';
      holder.appendChild(next);
      const go = () => {
        next.style.transform = 'translateX(0)';
        if (cur) { cur.style.transform = 'translateX(' + (dir < 0 ? '100%' : '-100%') + ')'; cur.style.opacity = '0'; }
      };
      setTimeout(go, 30);
      setTimeout(() => {
        if (cur && cur.parentNode) cur.parentNode.removeChild(cur);
        next.style.position = '';
        next.style.inset = '';
        next.style.transform = '';
      }, 480);
    }
  }
}

function fameSpotBind() {
  const card = document.getElementById('fameSpot');
  if (!card) return;
  card.querySelectorAll('[data-spotstep]').forEach(b => {
    b.onclick = ev => { ev.stopPropagation(); fameSpotShow(Number(b.dataset.spotstep) || 1); fameSpotStart(); };
  });
  card.onclick = ev => {
    if (ev.target.closest('[data-spotstep]')) return;
    const idx = Number(card.dataset.spotopen);
    if (!isNaN(idx)) location.hash = '#/fame/' + idx;
  };
}

function fameSpotStart() {
  fameSpotStop();
  const d = FAME || fameCached() || { members: [] };
  if ((d.members || []).length < 2) return;
  if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  SPOT_TIMER = setInterval(() => {
    if (route.current !== '#/announcements' || (S.newsTab || 'ann') !== 'fame') { fameSpotStop(); return; }
    fameSpotShow(1);
  }, 5200);
}

function fameSpotStop() { if (SPOT_TIMER) { clearInterval(SPOT_TIMER); SPOT_TIMER = null; } }

function fameListHTML() {
  const data = FAME || fameCached();
  if (!data) {
    return '<div class="card empty"><div class="famespin"></div>Syncing the Hall of Fame…</div>';
  }
  const ms = data.members || [];
  if (!ms.length) {
    if (S.fameSyncing) {
      return '<div class="card empty"><div class="famespin"></div>Syncing the Hall of Fame…</div>';
    }
    return '<div class="card empty">Nothing on this device, and the server copy could not be read.' +
      '<div style="margin-top:14px;display:flex;gap:8px;justify-content:center;flex-wrap:wrap">' +
      '<button class="btn ghost" data-fameretry>Try again</button>' +
      (fameIsAdmin() ? '<button class="btn primary" data-fameadd>Add the first person</button>' : '') + '</div></div>';
  }
  return '<div class="card list" style="padding:0">' + ms.map((m, i) =>
    '<div class="lrow" data-fameopen="' + i + '">' + fameAvatar(m) +
    '<div class="lmain"><div class="ltitle">' + esc(fameMemberLabel(m)) + '</div>' +
    '<div class="lsub famenote">' + esc(fameMemberSub(m) || m.helped || '') + '</div></div>' +
    SVG.chev + '</div>').join('') + '</div>' +
    (fameIsAdmin() ? '<button class="btn primary btnblock" data-fameadd style="margin-top:12px">Add a person</button>' +
      '<button class="btn ghost btnblock" data-famepush style="margin-top:8px">Publish to the server</button>' +
'<p class="tiny">Admin is on. Every save is published to the shared channel, and every device reads the newest copy. Name, picture and about are fetched from the public GitHub and Telegram pages of each handle.</p>' : '');
}

function fameSheet(idx) {
  const d = FAME || fameCached() || { members: [] };
  const m = d.members[idx];
  if (!m) { toast('That person is no longer in the Hall of Fame'); return; }
  const gh = fameCleanLogin(m.login), tg = fameCleanTg(m.telegram);
  const links = (m.links || []).filter(l => l && l.url);
  openSheet('<div class="sheethead"><b>Hall of Fame</b><button class="iconbtn" data-fx="x">' + SVG.x + '</button></div>' +
    '<div style="display:flex;flex-direction:column;align-items:center;text-align:center;padding:6px 0 12px">' +
      '<div style="transform:scale(1.6);margin-bottom:10px" data-fx="full">' + fameAvatar(m) + '</div>' +
      '<div class="ltitle" style="font-size:17px;margin-top:12px">' + esc(fameMemberLabel(m)) + '</div>' +
      '<div class="lsub">' + esc(fameMemberSub(m)) + '</div>' +
    '</div>' +
    (fameAbout(m) ? '<div class="sect" style="margin-top:2px">About</div><div class="card" style="padding:14px 16px;margin-bottom:10px"><div class="lsub famenote famebio" style="margin:0">' + esc(fameDecode(fameAbout(m))) + '</div></div>' : '') +
    (fameContribution(m) ? '<div class="famethanks fameinplace" style="margin:12px 0 8px">' + SVG.heart +
      '<span>Thank you for your contribution and your support.</span></div>' +
      '<div class="card famecontrib" style="margin-bottom:10px">' +
      fameContribution(m).split('\n').map(x => fameDecode(x).replace(/^\s*[-•*·]\s*/, '').trim()).filter(x => x)
        .map(t => '<div class="fameitem"><span class="famedot"></span><span>' + esc(t) + '</span></div>').join('') +
      '</div>' : '') +
    (m.contact ? '<div class="card" style="padding:14px 16px;margin-bottom:10px"><div class="lsub" style="margin:0">Contact · ' + esc(m.contact) + '</div></div>' : '') +
    links.map(l => '<div class="lrow" data-fx="link" data-url="' + esc(l.url) + '"><div class="lmain"><div class="ltitle" style="font-size:14px">' + esc(l.label || l.url) + '</div></div>' + SVG.chev + '</div>').join('') +
    '<div class="sheetbtns">' +
      (gh ? '<button class="btn ghost" data-fx="gh">GitHub</button>' : '') +
      (tg ? '<button class="btn ghost" data-fx="tg">Telegram</button>' : '') +
      (fameIsAdmin() ? '<button class="btn ghost" data-fx="edit">Edit</button>' : '') +
      '<button class="btn ghost" data-fx="full">Full details</button>' +
      '<button class="btn primary" data-fx="x">Close</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-fx]'); if (!t) return;
    const k = t.dataset.fx;
    if (k === 'x') { closeSheet(); return; }
    if (k === 'gh' && gh) { try { BR.openLink('https://github.com/' + gh); } catch (er) { } return; }
    if (k === 'tg' && tg) { try { BR.openLink('https://t.me/' + tg); } catch (er) { } return; }
    if (k === 'link') { try { BR.openLink(t.dataset.url); } catch (er) { } return; }
    if (k === 'edit') { fameEditSheet(idx); return; }
    if (k === 'full') { closeSheet(); S.fameIdx = idx; location.hash = '#/fame/' + idx; return; }
  };
}

function fameEditSheet(idx) {
  if (!fameIsAdmin()) { toast('Admin access is off'); return; }
  const d = FAME || fameCached() || { members: [] };
  const m = idx >= 0 ? (d.members[idx] || {}) : {};
  openSheet('<div class="sheethead"><b>' + (idx >= 0 ? 'Edit person' : 'Add to Hall of Fame') + '</b>' +
    '<button class="iconbtn" data-fe="x">' + SVG.x + '</button></div>' +
    '<label class="lsub" style="margin:0 4px 4px">GitHub username</label>' +
    '<input class="fld sm" id="feLogin" value="' + esc(m.login || '') + '" placeholder="octocat" style="margin-bottom:8px" autocomplete="off" autocapitalize="none">' +
    '<label class="lsub" style="margin:0 4px 4px">Telegram username</label>' +
    '<input class="fld sm" id="feTg" value="' + esc(m.telegram || '') + '" placeholder="username" style="margin-bottom:8px" autocomplete="off" autocapitalize="none">' +
    '<label class="lsub" style="margin:0 4px 4px">Name</label>' +
    '<input class="fld sm" id="feName" value="' + esc(m.name || '') + '" style="margin-bottom:8px">' +
    '<label class="lsub" style="margin:0 4px 4px">What did they contribute?</label>' +
    '<textarea class="fld sm" id="feHelped" style="min-height:70px;margin-bottom:8px">' + esc(m.helped || '') + '</textarea>' +
    '<label class="lsub" style="margin:0 4px 4px">About</label>' +
    '<textarea class="fld sm" id="feBio" style="min-height:60px;margin-bottom:8px">' + esc(m.bio || '') + '</textarea>' +
    '<label class="lsub" style="margin:0 4px 4px">Contact</label>' +
    '<input class="fld sm" id="feContact" value="' + esc(m.contact || '') + '" style="margin-bottom:10px">' +
    '<div class="sheetbtns">' + (idx >= 0 ? '<button class="btn ghost" data-fe="del">Remove</button>' : '') +
      '<button class="btn primary" data-fe="save">Save</button></div>');
  $('#sheet').onclick = e => {
    const t = e.target.closest('[data-fe]'); if (!t) return;
    const k = t.dataset.fe;
    if (k === 'x') { closeSheet(); return; }
    const data = FAME || fameCached() || { members: [] };
    if (k === 'del') {
      data.members.splice(idx, 1);
      FAME = data; LS.set('fame', data);
      closeSheet(); renderAnnouncements();
      toast(fameSyncPublish() ? 'Removed — shared with everyone' : 'Removed');
      return;
    }
    const val = id => ((document.getElementById(id) || {}).value || '').trim();
    const person = {
      login: fameCleanLogin(val('feLogin')), telegram: fameCleanTg(val('feTg')),
      name: val('feName'), helped: val('feHelped'), bio: val('feBio'), contact: val('feContact'),
      links: (m.links || [])
    };
    if (!person.login && !person.telegram && !person.name) { toast('A name or a handle is needed'); return; }
    if (idx >= 0) data.members[idx] = Object.assign({}, m, person);
    else data.members.push(person);
    FAME = data; LS.set('fame', data);
    closeSheet(); renderAnnouncements();
    toast(fameSyncPublish() ? 'Saved — shared with everyone' : 'Saved on this device');
    fameProfile(idx >= 0 ? data.members[idx] : data.members[data.members.length - 1]).then(() => {
      LS.set('fame', data); const w = document.getElementById('fameWrap'); if (w) w.innerHTML = fameListHTML();
    });
  };
}

/* ================= Announcements ================= */
/* Newest first. Add an entry here to publish news with the next build. */
const ANNOUNCEMENTS = [
  { id: '166', tag: 'FASTER', date: '2026-11-14', title: 'Root installs skip the pipe',
    body: 'With root the package goes straight to pm from /data/local/tmp instead of streaming through the app. That removes the second copy of every byte, which is most of the wait on a big APK.' },
  { id: '165', tag: 'NEW', date: '2026-11-14', title: 'Hall of Fame',
    body: 'A tab beside Announcements: the people who helped, with their picture, their about and their handles. Tapping someone opens a card; tapping their picture opens the full page, every handle on its own line with its own mark.' },
  { id: '164', tag: 'FASTER', date: '2026-11-14', title: 'Installs are quicker',
    body: 'The package is streamed in 512 KB chunks instead of 64 KB, the session copy uses 256 KB buffers, and the integrity scan is skipped where it only repeated work.' },
  { id: '163', tag: 'NEW', date: '2026-11-14', title: 'It asks for its own permission',
    body: 'Root and Shizuku are requested at start-up, so the prompt appears by itself instead of sending you into the root manager.' },
  { id: '162', tag: 'NEW', date: '2026-11-13', title: 'Settings is four tabs',
    body: 'Installing · Appearance · Network · Advanced. A feature is one tap away instead of a long scroll, and the rows no longer clip their labels.' },
  { id: '161', tag: 'NEW', date: '2026-11-13', title: 'System font',
    body: 'Settings › Appearance › System font uses the phone’s own font instead of the bundled one. Code stays monospace.' },
  { id: '160', tag: 'NEW', date: '2026-11-13', title: 'Automatic with progress',
    body: 'A fourth install mode: it installs by itself and keeps the progress sheet on screen, so you watch and tap nothing.' },
  { id: '159', tag: 'NEW', date: '2026-11-12', title: 'Uninstall from inside PackageMe',
    body: 'The Apps tab has an Uninstall apps screen: search, then remove through Root, Shizuku or wireless debugging with PackageMe’s own confirmation.' },
  { id: '158', tag: 'FIX', date: '2026-11-12', title: 'Default installer, the honest way',
    body: 'The button now uses the same two hidden calls InstallerX Revived uses — clear the other handlers, register this app — through root or Shizuku. No chooser, no “Always”.' },
  { id: '157', tag: 'NEW', date: '2026-11-11', title: 'Updates from GitHub',
    body: 'The app checks SwitchToWork/PackageMe at start-up and offers a newer release on the Install page, with its notes shown in full.' }
];

function seenIds() { return LS.get('annSeen', []) || []; }
function unreadCount() { const seen = seenIds(); return ANNOUNCEMENTS.filter(a => seen.indexOf(a.id) < 0).length; }

/* ================= downloads (developer only) =================
   GitHub counts every download of every asset, so the developer can see how the releases actually did. */
let DL = null, DL_BUSY = false;

async function dlFetch() {
  const repo = (LS.get('updRepo', UPD_REPO_DEFAULT) + '').trim();
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) return null;
  const r = await httpJson('https://api.github.com/repos/' + repo + '/releases?per_page=100');
  if (!r.ok) return null;
  let list; try { list = JSON.parse(r.body); } catch (e) { return null; }
  return (list || []).map(rel => ({
    tag: String(rel.tag_name || '').replace(/^v/i, ''),
    name: rel.name || rel.tag_name,
    pre: !!rel.prerelease,
    date: rel.published_at || '',
    assets: (rel.assets || []).map(a => ({ name: a.name, size: a.size || 0, count: a.download_count || 0 }))
  }));
}

function dlTotal(rel) { return (rel.assets || []).reduce((n, a) => n + (a.count || 0), 0); }

function dlBody() {
  if (DL_BUSY && !DL) return '<div class="card empty">Reading the release list…</div>';
  if (!DL) return '<div class="card empty">No release data. Check the repository in Settings › Network.</div>';
  const total = DL.reduce((n, r) => n + dlTotal(r), 0);
  let h = '<div class="card" style="padding:16px 18px"><div class="lsub" style="margin:0">Downloads across every release</div>' +
    '<div style="font-size:30px;font-weight:800;letter-spacing:-1px;margin-top:4px">' + total.toLocaleString() + '</div>' +
    '<div class="lsub" style="margin:6px 0 0">' + DL.length + ' releases · ' +
      DL.reduce((n, r) => n + r.assets.length, 0) + ' files</div></div>';
  if (!DL.length) return h + '<div class="card empty">No releases yet.</div>';
  DL.forEach(rel => {
    h += '<div class="card" style="padding:14px 16px;margin-bottom:10px">' +
      '<div style="display:flex;align-items:baseline;justify-content:space-between;gap:10px">' +
        '<div class="ltitle" style="font-size:15px">v' + esc(rel.tag) + (rel.pre ? ' · pre-release' : '') + '</div>' +
        '<div class="pgpct">' + dlTotal(rel).toLocaleString() + '</div>' +
      '</div>' +
      (rel.date ? '<div class="lsub" style="margin:2px 0 8px">' + esc(String(rel.date).slice(0, 10)) + '</div>' : '') +
      (rel.assets.length ? rel.assets.map(a =>
        '<div class="drow"><span class="dname">' + esc(a.name) + '</span>' +
        '<span class="dsize">' + fmtSize(a.size) + '</span>' +
        '<span class="dcount">' + (a.count || 0).toLocaleString() + '</span></div>').join('')
        : '<div class="lsub">No files on this release.</div>') +
      '</div>';
  });
  return h;
}

function renderDownloadsInto() {
  const host = document.getElementById('dlHost');
  if (!host) return;
  host.innerHTML = dlBody() + '<div class="rowbtns" style="margin-top:6px"><button class="btn ghost" id="dlRefresh">Refresh</button></div>';
  const b = document.getElementById('dlRefresh');
  if (b) b.onclick = () => { DL = null; DL_BUSY = true; renderDownloadsInto(); dlFetch().then(d => { DL = d; DL_BUSY = false; renderDownloadsInto(); }); };
  if (!DL && !DL_BUSY) { DL_BUSY = true; dlFetch().then(d => { DL = d; DL_BUSY = false; if ((S.newsTab || 'ann') === 'downloads') renderDownloadsInto(); }); }
}

function renderDownloads() {
  if (!fameIsAdmin()) { view().innerHTML = '<div class="card empty">This is for the developer only.</div>'; return; }
  view().innerHTML = '<div id="dlWrap">' + dlBody() + '</div>' +
    '<div class="rowbtns" style="margin-top:6px"><button class="btn ghost" id="dlRefresh">Refresh</button></div>';
  const b = document.getElementById('dlRefresh');
  if (b) b.onclick = () => { DL = null; DL_BUSY = true; renderDownloads(); dlFetch().then(d => { DL = d; DL_BUSY = false; renderDownloads(); }); };
  if (!DL && !DL_BUSY) { DL_BUSY = true; dlFetch().then(d => { DL = d; DL_BUSY = false; if ((S.newsTab || 'ann') === 'downloads') renderDownloads(); }); }
}

function renderAnnouncements() {
  const sub = S.newsTab || 'ann';
  const seg = '<div class="seg compact" style="margin-top:6px">' +
    ([['ann', 'News'], ['fame', 'Hall of Fame']].concat(fameIsAdmin() ? [['downloads', 'Downloads']] : [])).map(x =>
      '<button class="segb' + (sub === x[0] ? ' on' : '') + '" data-news="' + x[0] + '">' + x[1] + '</button>').join('') + '</div>';
  if (sub === 'downloads') {
    view().innerHTML = seg + '<div id="dlHost"></div>';
    view().onclick = e => { const b = e.target.closest('[data-news]'); if (b) { S.newsTab = b.dataset.news; renderAnnouncements(); } };
    renderDownloadsInto();
    return;
  }
  if (sub === 'fame') {
    view().innerHTML = seg + '<div id="fameSpotWrap">' + fameSpotlightHTML() + '</div>' +
      '<div class="rowbtns" style="margin:2px 0 10px"><button class="btn ghost" data-famerefresh="1">Refresh profiles</button></div>' +
    '<div id="fameWrap">' + fameListHTML() + '</div>';
    SPOT_I = 0;
    fameSpotBind();
    fameSpotStart();
    view().onclick = e => {
      const b = e.target.closest('[data-news]');
      if (b) { S.newsTab = b.dataset.news; renderAnnouncements(); return; }
      if (e.target.closest('[data-famerefresh]')) { fameForceRefresh(); return; }
      if (e.target.closest('[data-fameretry]')) { S.fameSyncing = true; fameRepaint(null); famePullRemote().then(ok => { S.fameSyncing = false; fameRepaint(null); if (!ok) toast('The server copy could not be read'); }); return; }
      if (e.target.closest('[data-famepush]')) { fameSyncPublish(); return; }
      const add = e.target.closest('[data-fameadd]');
      if (add) { fameEditSheet(-1); return; }
      const cp = e.target.closest('[data-famecopy]');
      if (cp) {
        try { BR.copy(JSON.stringify({ members: (FAME || fameCached() || { members: [] }).members }, null, 2)); toast('List copied as JSON'); }
        catch (er) { toast('Could not copy'); }
        return;
      }
      const r = e.target.closest('[data-fameopen]');
      if (r) fameSheet(Number(r.dataset.fameopen));
    };
    if (!FAME) FAME = fameCached() || { members: [] };
    const w0 = document.getElementById('fameWrap');
    if (w0) w0.innerHTML = fameListHTML();
    /* the tab is on screen before any work starts */
    setTimeout(() => { try { fameSyncPull(); } catch (e) { } }, 60);
    return;
  }
  view().onclick = e => {
    const b = e.target.closest('[data-news]');
    if (b) { S.newsTab = b.dataset.news; renderAnnouncements(); }
  };
  renderAnnouncementsBody(seg);
}

function renderAnnouncementsBody(seg) {
  const seen = seenIds();
  let h = seg || '';
  if (!ANNOUNCEMENTS.length) h += '<div class="card empty">Nothing announced yet.</div>';
  else {
    h += ANNOUNCEMENTS.map(a => {
      const fresh = seen.indexOf(a.id) < 0;
      return '<div class="card ann' + (fresh ? ' fresh' : '') + '">' +
        '<div class="annhead"><span class="chip pr">' + esc(a.tag) + '</span>' +
          '<span class="anndate">' + esc(a.date) + '</span>' +
          (fresh ? '<span class="anndot"></span>' : '') + '</div>' +
        '<div class="ltitle" style="font-size:16px;margin-top:8px">' + esc(a.title) + '</div>' +
        '<div class="lsub lsubwrap" style="white-space:normal;line-height:1.55;margin-top:4px">' + esc(a.body) + '</div>' +
        '</div>';
    }).join('');
    h += '<button class="btn ghost btnblock" id="annRead" style="margin-top:4px">Mark all as read</button>';
  }
  view().innerHTML = h;
  const b = document.getElementById('annRead');
  if (b) b.onclick = () => { LS.set('annSeen', ANNOUNCEMENTS.map(a => a.id)); renderAnnouncements(); paintAnnBadge(); toast('All announcements marked as read'); };
  /* opening the tab counts as reading what is on it */
  LS.set('annSeen', ANNOUNCEMENTS.map(a => a.id));
  paintAnnBadge();
}

/* the little dot on the News tab while something is unread */
function paintAnnBadge() {
  const btn = document.querySelector('.navbtn[data-tab="3"]');
  if (!btn) return;
  let dot = btn.querySelector('.navdot');
  const n = unreadCount();
  if (n > 0) {
    if (!dot) { dot = document.createElement('i'); dot.className = 'navdot'; btn.appendChild(dot); }
  } else if (dot) dot.remove();
}

/* ================= Logs & About ================= */
function renderLog() {
  setTimeout(() => {
    const box = document.getElementById('logBox');
    if (box && !document.getElementById('logExport')) {
      const b = document.createElement('button');
      b.id = 'logExport'; b.className = 'btn ghost btnblock';
      b.style.marginTop = '10px'; b.textContent = 'Export log to a file';
      b.onclick = () => { try { BR.exportLog(); } catch (e) { toast('Could not export the log'); } };
      box.parentNode.insertBefore(b, box.nextSibling);
    }
  }, 30);
  const txt = (BR.readLog() || '').trim();
  view().innerHTML = (txt ? '<pre class="logbox">' + esc(txt) + '</pre>' : '<div class="card empty">The log is empty.</div>') +
    '<div class="sheetbtns" style="margin-top:0"><button class="btn ghost" data-lg="copy">Copy</button><button class="btn ghost" data-lg="share">Share</button><button class="btn danger" data-lg="clear">Clear</button></div>';
  view().onclick = e => {
    const t = e.target.closest('[data-lg]'); if (!t) return;
    if (t.dataset.lg === 'copy') { BR.copy(txt); toast('Copied'); } else if (t.dataset.lg === 'share') BR.share(txt); else { BR.clearLog(); renderLog(); }
  };
}

/* Live audience of the Telegram channel, the same reading the setup screen does: t.me puts
   "12 345 subscribers" in <div class="tgme_page_extra">. Nothing is requested when network access is off. */
function aboutSubs() {
  const box = document.getElementById('tgSubsTxt');
  if (!box) return;
  const cached = LS.get('tgSubs', null);
  if (cached && cached.at && (Date.now() - cached.at) < 10 * 60 * 1000) {
    box.textContent = Number(cached.n).toLocaleString() + ' ' + (cached.label || 'subscribers');
    return;
  }
  if (LS.get('net', true) === false) { box.textContent = ''; return; }
  const h = /t\.me\/([^\/?#]+)/i.exec(String(DEV.telegramUrl || ''));
  const handle = h ? h[1] : String(DEV.telegram || '').replace(/^@/, '');
  if (!handle) { box.textContent = ''; return; }
  fameFetch('https://t.me/' + handle).then(html => {
    const el = document.getElementById('tgSubsTxt');
    if (!el) return;
    if (!html) { el.textContent = ''; return; }
    const ex = /<div class="tgme_page_extra"[^>]*>\s*([^<]*?)\s*<\/div>/i.exec(html);
    const line = ex ? ex[1] : '';
    const m = /([\d][\d\s.,]*)\s*([KkMm])?\s*(subscribers?|members?)/i.exec(line);
    if (!m) { el.textContent = ''; return; }
    let n;
    if (m[2]) n = Math.round(parseFloat(m[1].replace(/[\s]/g, '').replace(',', '.')) * (/m/i.test(m[2]) ? 1e6 : 1e3));
    else n = parseInt(m[1].replace(/\D/g, ''), 10);
    const label = /member/i.test(m[3]) ? 'members' : 'subscribers';
    if (!isFinite(n)) { el.textContent = ''; return; }
    LS.set('tgSubs', { n: n, label: label, at: Date.now() });
    el.textContent = n.toLocaleString() + ' ' + label;
  });
}

function renderAbout() {
  const i = S.info;
  const stack = ['Java', 'Shell', 'JavaScript', 'HTML', 'CSS', 'XML', 'Python'];
  /* old layout: logo on the left, everything else stacked to its right, all left aligned */
  const line = (k, v) => '<div class="lsub devline"><b>' + esc(k) + '</b> · ' + esc(v) + '</div>';
  view().innerHTML =
    '<div class="sect" style="margin-top:6px">Developer</div>' +
    '<div class="card">' +
      '<div class="devrow">' +
        '<div class="devavatar"><img src="dev-avatar.jpg" alt=""></div>' +
        '<div class="lmain">' +
          '<div class="ltitle" style="font-size:17px">' + esc(DEV.name) + '</div>' +
          line('Age', DEV.age) +
          line('Profession', DEV.role) +
        '</div>' +
      '</div>' +
    '</div>' +

    '<div class="sect">Owned by</div>' +
    '<div class="card">' +
      '<div class="devrow">' +
        '<div class="devavatar owner"><img src="owner-logo.jpg" alt=""></div>' +
        '<div class="lmain"><div class="lsub">Owned by</div>' +
          '<div class="ltitle" style="font-size:17px">' + esc(DEV.owner) + '</div></div>' +
      '</div>' +
      '<div class="devtg" id="tgRow">' + TG_ICON + '<span>' + esc(DEV.telegram) + '</span>' + SVG.chev + '</div>' +
      '<div class="devsubs" id="tgSubs"><span class="lsub" id="tgSubsTxt">Reading the channel…</span></div>' +
    '</div>' +

    '<div class="sect">Languages used</div>' +
    '<div class="card"><div class="chips" style="margin:0">' +
      stack.map(k => '<span class="chip">' + esc(k) + '</span>').join('') +
    '</div></div>' +

    '<div class="sect">App</div>' +
    '<div class="card"><div class="devrow">' +
      '<div class="devavatar app">' + pmLogo(64) + '</div>' +
      '<div class="lmain"><div class="ltitle" style="font-size:17px">PackageMe</div>' +
        '<div data-vertap="1" style="cursor:default">' + line('Version', (i.version || '') + ' · Android ' + (i.release || '?') + ' (API ' + (i.sdk || '?') + ')') + '</div>' +
        line('Licence', 'GPL-3.0') + '</div>' +
    '</div></div>' +
    '<p class="tiny" style="margin:8px 4px 0">PackageMe is built on the Gitly design language — the same ' +
      'stylesheet, motion layer, splash, font and component set.</p>';

  const tgRow = document.getElementById('tgRow');
  if (tgRow) tgRow.onclick = () => { try { BR.openLink(DEV.telegramUrl); } catch (e) { } };
  aboutSubs();
}

/* ================= router ================= */
/* ================= Uninstaller ================= */
function renderUninstaller() {
  const q = (S.unQuery || '').toLowerCase();
  const mode = LS.get('mode', 'auto') === 'system' ? 'auto' : LS.get('mode', 'auto');
  const st = modeState(mode);
  const all = (S.apps || []).filter(a => a.on !== false);
  const rows = all.filter(a => !q || (a.label || '').toLowerCase().includes(q) || (a.pkg || '').toLowerCase().includes(q));
  let h = '<div class="card" style="padding:14px 16px;margin-top:6px"><div class="lsub" style="margin:0">' +
    'Removing through <b>' + esc(MODES[mode] ? MODES[mode].name : mode) + '</b> — Android’s own uninstall dialog is not used.' +
    (st.ok ? '' : '<br><b style="color:var(--warn)">This authorizer is not ready.</b>') + '</div></div>' +
    '<input class="fld" id="unSearch" placeholder="Search apps" value="' + esc(S.unQuery || '') + '" style="margin:10px 0" autocomplete="off">';
  if (!S.apps) {
    h += '<div class="card empty">Reading the app list…</div>';
    loadApps();
  } else if (!rows.length) {
    h += '<div class="card empty">Nothing matches.</div>';
  } else {
    h += '<div class="card list" style="padding:0">' + rows.slice(0, 120).map(a =>
      '<div class="lrow" data-un="' + esc(a.pkg) + '" data-label="' + esc(a.label || a.pkg) + '">' +
        appIcon(ICONS[a.pkg], a.label) +
        '<div class="lmain"><div class="ltitle">' + esc(a.label || a.pkg) + '</div>' +
        '<div class="lsub">' + esc(a.pkg) + (a.sys ? ' · system' : '') + '</div></div>' +
        '<span class="chip warn">Uninstall</span></div>').join('') + '</div>';
    if (rows.length > 120) h += '<p class="tiny">Showing 120 of ' + rows.length + ' — search to narrow it down.</p>';
  }
  view().innerHTML = h;
  lazyIcons();
  const box = $('#unSearch');
  if (box) box.oninput = () => { S.unQuery = box.value; const p = box.selectionStart; renderUninstaller(); const b2 = $('#unSearch'); if (b2) { b2.focus(); b2.setSelectionRange(p, p); } };
  view().onclick = e => {
    const r = e.target.closest('[data-un]');
    if (r) appSheet(r.dataset.un);
  };
}

const ROUTES = [
  { re: /^#\/home$/, tab: 0, title: () => 'Install', big: () => 'PackageMe', sub: () => 'APK · APKS · APKM · XAPK · ZIP', render: renderHome },
  { re: /^#\/debloat$/, tab: 1, title: () => 'Debloater', sub: () => 'Remove system apps, safely', render: renderDebloat },
  { re: /^#\/uninstall$/, tab: 1, title: () => 'Uninstall apps', sub: () => 'Through your authorizer, no Android dialog', render: () => { renderUninstaller(); if (!S.apps) loadApps(); } },
  { re: /^#\/apps$/, tab: 1, title: () => 'Apps', render: () => { renderApps(); if (!S.apps) loadApps(); }, refresh: () => { S.apps = null; renderApps(); loadApps(); } },
  { re: /^#\/security$/, tab: 4, title: () => 'Scan', sub: () => 'VirusTotal, for real', render: renderSecurity },
  { re: /^#\/history$/, tab: 2, title: () => 'History', sub: () => 'Every install this app performed', render: renderHistory },
  { re: /^#\/fame\/(\d+)$/, tab: 3, title: () => 'Hall of Fame', sub: () => 'Contributor', render: m => renderFamePerson(+m[1]) },
  { re: /^#\/update$/, tab: 0, detail: true, title: () => 'Update', sub: () => 'What is new in this release', render: renderUpdatePage },
  { re: /^#\/announcements$/, tab: 3, title: () => 'Announcements', sub: () => 'What is new in PackageMe', render: renderAnnouncements },
  { re: /^#\/settings$/, tab: -1, title: () => 'Settings', render: renderSettings },
  { re: /^#\/authorizer$/, tab: -1, detail: true, title: () => 'Authorizer', sub: () => 'Who performs the installation', render: () => { refreshAuthQuiet(); renderAuthorizer(); } },
  { re: /^#\/profiles$/, tab: -1, detail: true, title: () => 'Profiles', sub: () => 'How packages are installed', render: renderProfiles },
  { re: /^#\/profile\/([^\/]+)$/, tab: -1, detail: true, title: () => 'Profile', render: m => renderProfile(decodeURIComponent(m[1])) },
  { re: /^#\/blacklist$/, tab: -1, detail: true, title: () => 'Blacklist', render: renderBlacklist },
  { re: /^#\/log$/, tab: -1, detail: true, title: () => 'Logs', render: renderLog },
  { re: /^#\/integration$/, tab: -1, detail: true, title: () => 'System integration', sub: () => 'Silent installs as a system app', render: renderIntegration },
  { re: /^#\/about$/, tab: -1, detail: true, title: () => 'About', render: renderAbout }
];
function refreshAuthQuiet() { S.auth = Object.assign({}, S.auth, jget('auth')); }
let ENTER_T = null;
function enterView() { document.body.classList.add('entering'); clearTimeout(ENTER_T); ENTER_T = setTimeout(() => document.body.classList.remove('entering'), 1100); }
let CURRENT_ROUTE = null;
function route() {
  const h = location.hash || '#/home';
  let matched = null, m = null;
  for (const r of ROUTES) { m = h.match(r.re); if (m) { matched = r; break; } }
  if (!matched) { location.hash = '#/home'; return; }
  route.current = h; CURRENT_ROUTE = matched;
  view().onclick = null;
  $$('#navbar .navbtn').forEach(b => b.classList.toggle('active', b.dataset.tab == matched.tab));
  const title = matched.title(m);
  $('#bigTitle').textContent = matched.big ? matched.big(m) : title;
  $('#appbarTitle').textContent = title;
  const sub = matched.sub ? matched.sub(m) : '';
  $('#bigSub').textContent = sub; $('#bigSub').style.display = sub ? '' : 'none';
  $('#backBig').hidden = !matched.detail; $('#backApp').hidden = !matched.detail;
  const canRefresh = !matched.detail && (h === '#/apps');
  $('#refreshBig').hidden = !canRefresh; $('#refreshApp').hidden = !canRefresh;
  $('#settingsBig').hidden = h === '#/settings' || !!matched.detail; $('#settingsApp').hidden = h === '#/settings' || !!matched.detail;
  $('#appbar').classList.remove('on');
  $('#scroller').scrollTop = 0;
  closeSheet(); navShow();
  enterView();
  try { matched.render(m); } catch (e) { view().innerHTML = '<div class="card empty">' + esc(e && e.message || 'Something went wrong') + '</div>'; }
}
route.current = '';
function goBack() { if (history.length > 1) history.back(); else location.hash = '#/settings'; }
function navShow() { const n = $('#navbar'); if (n) n.classList.remove('hide'); }

window.packagemeBack = function () {
  if (window.PMSetup && PMSetup.isOpen()) return PMSetup.back();
  if (sheetOpen()) { closeSheet(); return true; }
  if (CURRENT_ROUTE && CURRENT_ROUTE.detail) { goBack(); return true; }
  if (route.current !== '#/home') { location.hash = '#/home'; return true; }
  return false;
};

/* ================= global interactions ================= */
const GLOBAL_TOGGLES = { sysFont: 1, updAuto: 1, updAutoDownload: 1, modManual: 1, glow: 1, fancyMotion: 1, navglow: 1, gate: 1, showPath: 1, iconColor: 1, net: 1, uninstallAsk: 1, uninstallKeep: 1, centerCard: 1 };
document.addEventListener('click', e => {
  const vt = e.target.closest ? e.target.closest('[data-vertap]') : null;
  if (vt) { versionTapped(); return; }
  const nb = e.target.closest ? e.target.closest('[data-news]') : null;
  if (nb) { S.newsTab = nb.dataset.news; renderAnnouncements(); return; }
  const asks = e.target.closest ? e.target.closest('[data-asks]') : null;
  if (asks) {
    const on = !(S.asks && S.asks.on);
    try { BR.setAsks(on); } catch (er) { toast('This needs root'); }
    S.asks = Object.assign({}, S.asks, { on: on });
    renderSettings();
    return;
  }
  const rb = e.target.closest ? e.target.closest('[data-rb]') : null;
  if (rb) {
    const key = rb.dataset.rb, c = LS.get('rootBypass', {}) || {};
    const on = !c[key]; c[key] = on; LS.set('rootBypass', c);
    try { BR.rootBypass(key, on); } catch (er) { toast('This needs root'); }
    renderSettings();
    return;
  }
  const cp = e.target.closest ? e.target.closest('[data-tg^="cp:"]') : null;
  if (cp) { cpToggle(cp.dataset.tg.slice(3)); return; }
  /* safety net: if a sheet replaced #sheet.onclick, its buttons would otherwise do nothing */
  if (!e.__saDone && e.target && e.target.closest) {
    const b = e.target.closest('#sheet [data-sa]');
    if (b) { sheetClick(e); if (e.__saDone) return; }
  }
  const up = e.target.closest ? e.target.closest('[data-upd]') : null;
  if (up) {
    if (up.dataset.upd === 'go') updSheet();
    else { UPD = null; renderUpdBanner(); toast('Not now'); }
    return;
  }
  const adbBtn = e.target.closest ? e.target.closest('[data-adb]') : null;
  if (adbBtn) {
    const what = adbBtn.dataset.adb;
    if (what === 'find') { toast('Looking for the wireless debugging port…'); try { BR.adbFind(); } catch (er) { } return; }
    if (what === 'pair') { adbPairSheet(); return; }
    if (what === 'connect') {
      const h = (S.adbPorts && S.adbPorts.host) || '127.0.0.1';
      const p = parseInt((document.getElementById('adbPort') || {}).value || '5555', 10) || 5555;
      LS.set('adbHost', h.trim()); LS.set('adbPort', p);
      toast('Connecting to ' + h.trim() + ':' + p + '…');
      try {
        /* the daemon owns the connection: it reconnects on its own when the link drops */
        LS.set('adbAuto', true);
        BR.adbDaemon(true, h.trim(), p, p !== 5555);
        toast('Connecting to ' + h.trim() + ':' + p + '…');
      } catch (er) { toast('Could not start the connection'); }
    } else {
      try { BR.adbDaemon(false, '', 0, false); } catch (er) { }
      try { BR.adbDisconnect(); } catch (er) { }
      S.adb = { ok: false, msg: 'Not connected' };
      if (route.current === '#/authorizer') renderAuthorizer();
    }
    return;
  }
  const t = e.target;
  if (t.id === 'sheet') { if (!$('#pgBar')) { closeSheet(); } return; }
  if (t.closest('#sheet')) return;
  let el;
  if ((el = t.closest('#backBig,#backApp'))) { goBack(); return; }
  if ((el = t.closest('#refreshBig,#refreshApp'))) { if (CURRENT_ROUTE && CURRENT_ROUTE.refresh) CURRENT_ROUTE.refresh(); else route(); return; }
  if ((el = t.closest('[data-pfsel]'))) { e.stopPropagation(); LS.set('activeProfile', el.dataset.pfsel); renderProfiles(); return; }
  if ((el = t.closest('[data-pf]'))) { location.hash = '#/profile/' + encodeURIComponent(el.dataset.pf); return; }
  if ((el = t.closest('[data-go]'))) { const g = el.dataset.go; if (g !== location.hash) location.hash = g; return; }
  if ((el = t.closest('[data-mode]'))) {
    const m = el.dataset.mode; if (m === 'dhizuku') { toast('Dhizuku is not supported in this build'); return; }
    LS.set('mode', m);
    if (m === 'root' || m === 'auto') BR.checkRoot();
    if (m === 'shizuku' || m === 'auto') { try { BR.shizukuAuto(); } catch (er) { } }
    renderAuthorizer();
    if (m === 'system') { toast('That mode is no longer available'); return; }
    return;
  }
  if ((el = t.closest('[data-act]'))) {
    const a = el.dataset.act;
    if (a === 'checkRoot') { toast('Checking root access…'); BR.checkRoot(); try { BR.shizukuAuto(); } catch (er) { } }
    else if (a === 'szAllow') BR.shizukuRequest();
    else if (a === 'allowUnknown') BR.requestInstallPermission();
    else if (a === 'cloneTest') { toast('Cloning this app…'); try { BR.cloneSelfTest(); } catch (er) { toast('Clone is not available in this build'); } }
    else if (a === 'sync') syncAll();
    else if (a === 'defsheet') defaultInstallerSheet();
    else if (a === 'modopen') { try { BR.openModule(); } catch (e) { toast('No module manager found'); } }
    else if (a === 'adbConnect') {
      const h = ($('#adbHost') || {}).value || '127.0.0.1';
      const p = parseInt(($('#adbPort') || {}).value || '5555', 10) || 5555;
      LS.set('adbHost', h.trim()); LS.set('adbPort', p);
      toast('Connecting to ' + h.trim() + ':' + p + '…');
      try { BR.adbConnect(h.trim(), p); } catch (e) { toast('Could not start the connection'); }
    }
    else if (a === 'modcheck') { S.module = null; try { BR.moduleState(); } catch (e) { } renderSettings(); }
    else if (a === 'lang') langSheet();
    else if (a === 'battery') { try { BR.batteryExempt(); } catch (e) { toast('Could not open the setting'); } }
    else if (a === 'changelog') changelogSheet();
    else if (a === 'checkUpd') { (async () => { const u = await autoUpdateCheck(true); if (u) updSheet(); else toast('You are up to date'); })(); }
    else if (a === 'backup') backupSheet();
    else if (a === 'copyXml') { BR.copy(PRIV_XML); toast('Copied'); }
    return;
  }
  if ((el = t.closest('[data-sa]'))) {
    LS.set('splashAnim', el.dataset.sa); segPick(el);
    const sub = document.getElementById('saSub');
    if (sub) sub.textContent = SPLASH_SUB[el.dataset.sa];
    return;
  }
  if ((el = t.closest('[data-uc]'))) { LS.set('updChannel', el.dataset.uc); segPick(el); return; }
  if ((el = t.closest('[data-cs]'))) { LS.set('clearSec', Number(el.dataset.cs)); segPick(el); return; }
  if ((el = t.closest('[data-stab]'))) { S.setTab = el.dataset.stab; renderSettings(); return; }
  if ((el = t.closest('[data-im]'))) {
    LS.set('installMode', el.dataset.im); segPick(el);
    const sub = document.getElementById('imSub');
    if (sub) sub.textContent = INSTALL_MODES[el.dataset.im].sub;
    return;
  }
  if ((el = t.closest('[data-th]'))) {
    const th = el.dataset.th; LS.set('theme', th);
    /* the Material palette brings its own sage accent; leaving it restores the default blue */
    if (th === 'material') LS.set('accent', 'sage');
    else if (LS.get('accent', 'blue') === 'sage') LS.set('accent', 'blue');
    document.querySelectorAll('#themeGrid .themecard').forEach(b => b.classList.toggle('on', b === el));
    applyTheme(); return;
  }
  if ((el = t.closest('[data-ac]'))) {
    if (el.dataset.ac === 'custom') { customAccentSheet(); return; }
    LS.set('accent', el.dataset.ac);
    document.querySelectorAll('.swatches .sw').forEach(b => b.classList.toggle('on', b === el));
    applyTheme(); return;
  }
  if ((el = t.closest('[data-tg]'))) {
    const k = el.dataset.tg;
    if (GLOBAL_TOGGLES[k]) {
      /* these switches are off unless the user turned them on */
      const offByDefault = (k === 'navglow' || k === 'uninstallKeep' || k === 'gate'
        || k === 'showPath' || k === 'centerCard' || k === 'sysFont');
      const on = !LS.get(k, !offByDefault);
      LS.set(k, on); el.classList.toggle('on', on);
      if (k === 'net') { try { BR.setNet(on); } catch (e) { } }
      else if (k === 'sysFont') {
        document.documentElement.dataset.font = on ? 'system' : 'app';
        toast(on ? 'Using the phone’s font' : 'Using the app font');
      }
      else if (k === 'centerCard') {
        document.body.classList.toggle('centercard', on);
        toast(on ? 'Sheets open as a centre card' : 'Sheets open from the bottom');
        applyTheme();
      }
      else if (k === 'gate' || k === 'showPath') {
        toast(k === 'gate' ? (on ? 'The screen lock will be asked for' : 'The screen lock is no longer asked for') : (on ? 'The file path is shown in the dialog' : 'The file path is hidden'));
        applyTheme();
      } else applyTheme();
    }
    return;
  }
  if ((el = t.closest('[data-af]'))) { S.appsFilter = el.dataset.af; S.appsShown = 80; renderApps(); return; }
  if ((el = t.closest('[data-app]'))) { appSheet(el.dataset.app); return; }
  if ((el = t.closest('[data-homerec]'))) {
    const list = LS.get('history', []);
    const x = list[+el.dataset.homerec];
    if (x) historySheet(x);
    return;
  }
  if ((el = t.closest('[data-open]'))) { if (el.dataset.open) BR.launch(el.dataset.open); return; }
});

document.addEventListener('input', e => {
  const t = e.target; if (!t) return;
  if (t.id === 'updRepo') LS.set('updRepo', t.value.trim());
  /* the two reputation keys are saved as typed, and passed to the native side right away */
  else if (t.id === 'vtKey') { LS.set('vtKey', t.value.trim()); try { BR.setVtKey(t.value.trim()); } catch (er) { } }
  else if (t.id === 'abKey') { LS.set('abKey', t.value.trim()); try { BR.setBazaarKey(t.value.trim()); } catch (er) { } }
});

/* scroll: compact app bar + auto-hiding navigation bar */
(function () {
  const sc = $('#scroller'); let last = 0;
  sc.addEventListener('scroll', () => {
    const y = sc.scrollTop;
    $('#appbar').classList.toggle('on', y > 70);
    const nb = $('#navbar');
    if (y > last + 8 && y > 120) nb.classList.add('hide'); else if (y < last - 8 || y < 60) nb.classList.remove('hide');
    last = y;
  }, { passive: true });
})();

/* ================= boot ================= */
/* one-time move of the settings saved under the old name, so an update keeps them */
(function migrateStorage() {
  try {
    if (localStorage.getItem('packageme.migrated') === '1') return;
    const move = [];
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i);
      if (k && k.indexOf('onex.') === 0) move.push(k);
    }
    move.forEach(k => {
      const nk = 'packageme.' + k.slice(5);
      if (localStorage.getItem(nk) === null) localStorage.setItem(nk, localStorage.getItem(k));
    });
    localStorage.setItem('packageme.migrated', '1');
  } catch (e) { }
})();

(function boot() {
  I18N.set(LS.get('lang', 'auto'));
  applyTheme();
  if (OVERLAY) {
    document.body.classList.add('overlay');
    /* belt and braces: no stylesheet rule may paint a background behind the overlay */
    try {
      document.documentElement.style.background = 'transparent';
      document.body.style.background = 'transparent';
    } catch (e) { }
    window.addEventListener('hashchange', route);
    /* show the window straight away, so the overlay is never an invisible tap */
    openSheet('<div class="progwrap"><div class="spinner" style="margin:0 auto"></div>' +
      '<div class="ltitle" style="margin-top:20px">Reading package…</div>' +
      '<div class="lsub">Checking splits, signature and version</div></div>');
    try { BR.ready(); } catch (e) { }
    I18N.apply();
    /* Only say "nothing came through" when the activity really never answered. A big APK can take
       many seconds to copy, and the old fixed 5 s timer cut it off mid-read. */
    setTimeout(() => {
      if (OVERLAY_SEEN || !sheetOpen() || !document.querySelector('#sheet .spinner')) return;
      openSheet('<div class="progwrap"><div class="statebig bad">' + SVG.x + '</div>' +
        '<div class="ltitle" style="font-size:17px">Nothing to install</div>' +
        '<div class="hintbox" style="text-align:center">No package came through. Try sharing the file again.</div></div>' +
        '<div class="sheetbtns"><button class="btn ghost" data-sa="close">Close</button></div>');
    }, 20000);
    return;
  }
  S.info = jget('info'); S.auth = jget('auth');
  try { BR.setNet(!!LS.get('net', false)); } catch (e) { }
  if (!location.hash) history.replaceState(null, '', '#/home');
  window.addEventListener('hashchange', route);
  route();
  try { BR.ready(); } catch (e) { }
  /* every launch, for everyone: refresh the Hall of Fame list, profiles and pictures in the background */
  setTimeout(() => { try { fameAutoSync(); } catch (e) { } }, 2200);
  /* first run: the setup screen goes on top, and it asks for root / Shizuku itself, once the user has chosen */
  const FIRST_RUN = !!(window.PMSetup && PMSetup.pending());
  if (FIRST_RUN) PMSetup.open();
  const m = LS.get('mode', 'auto');
  if (!FIRST_RUN && (m === 'root' || m === 'auto') && S.auth.root === 'unknown') { try { BR.checkRoot(); } catch (e) { } }
  try { BR.moduleState(); } catch (e) { }
  try { BR.asksState(); } catch (e) { }
  try { BR.setNet(LS.get('net', true)); } catch (e) { }
  /* the permission prompt appears on its own: root through su, Shizuku through its own dialog */
  if (LS.get('updCheck', true) !== false) {
    setTimeout(() => { updFetch().then(rel => { if (rel && !S.updShown && !(window.PMSetup && PMSetup.isOpen())) { S.updShown = true; updPrompt(rel); } }); }, 2500);
  }
  setTimeout(() => {
    if (FIRST_RUN) return;
    const m = LS.get('mode', 'auto');
    if (m === 'root' || m === 'auto') { try { BR.checkRoot(); } catch (e) { } }
    if (m === 'shizuku' || m === 'auto') { try { BR.shizukuAuto(); } catch (e) { } }
  }, 700);
  /* the shared Hall of Fame is fetched at start-up, so opening the tab shows it at once */
  setTimeout(() => { try { fameSyncPull(); } catch (e) { } }, 900);
  if (LS.get('adbAuto', false) && LS.get('adbPort', 0)) {
    setTimeout(() => {
      try { BR.adbDaemon(true, LS.get('adbHost', '127.0.0.1'), Number(LS.get('adbPort', 5555)), Number(LS.get('adbPort', 5555)) !== 5555); } catch (e) { }
    }, 3000);
  }
  setTimeout(() => { autoUpdateCheck(false); }, 2500);
  setTimeout(warmSheet, 600);
  setTimeout(() => { if (!S.apps) { try { BR.listApps(); } catch (e) { } } }, 1100);
  setTimeout(prefetchIcons, 2200);
  I18N.apply();
  if (MOCK) { document.title = 'PackageMe (preview)'; }
})();

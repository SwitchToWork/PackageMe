/* PackageMe — first-run setup.
   Three pages: what the app does, who made it (with the live Telegram channel), and how it should get
   permission (Root or Shizuku). Shown exactly once: finishing stores packageme.setupDone = true.

   Motion: the frame (dots, Back, Next) is built once and only its parts change, so every change can
   animate. Pages cross-slide, their blocks rise in one after another, the Root / Shizuku details open
   and close smoothly, status text swaps in place, and the whole screen fades out on Finish.
   Everything honours prefers-reduced-motion.

   Loaded before app.js; it only uses app.js globals (LS, BR, S, DEV, SVG, esc, toast, pmLogo, fameFetch,
   fameMeta …) when called. */
(function () {
  'use strict';

  const STEPS = 3, EASE = 'cubic-bezier(.22,.75,.25,1)';
  let step = 0, open = false, busy = false, poll = null, raf = 0, imgWait = {};

  /* ---------------------------------------------------------------- motion helpers */
  const reduced = () => { try { return window.matchMedia('(prefers-reduced-motion: reduce)').matches; } catch (e) { return false; } };
  const $ = id => document.getElementById(id);
  const q = (el, s) => (el || document).querySelector(s);

  /* Web Animations: resolves when done, or at once when motion is off / unsupported */
  function anim(el, frames, ms, opt) {
    if (!el || !el.animate || reduced()) return Promise.resolve();
    try {
      const a = el.animate(frames, Object.assign({ duration: ms, easing: EASE, fill: 'none' }, opt || {}));
      return a.finished ? a.finished.catch(() => { }) : new Promise(r => { a.onfinish = r; });
    } catch (e) { return Promise.resolve(); }
  }
  function clearAnims(el) { try { el.getAnimations().forEach(a => a.cancel()); } catch (e) { } }

  /* first text appears at once; later changes fade */
  function setText(el, text) { if (!el) return; if (!el.textContent) el.textContent = text; else swapText(el, text); }

  /* replace an element's text with a short out/in, only when it really changed */
  function swapText(el, text) {
    if (!el || el.textContent === text) return;
    if (reduced() || !el.animate) { el.textContent = text; return; }
    anim(el, [{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'translateY(-5px)' }], 110, { easing: 'ease-in', fill: 'forwards' }).then(() => {
      el.textContent = text; clearAnims(el);
      anim(el, [{ opacity: 0, transform: 'translateY(5px)' }, { opacity: 1, transform: 'none' }], 200);
    });
  }

  /* ---------------------------------------------------------------- content */
  const ICON = {
    box: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 8l-9-5-9 5v8l9 5 9-5z"/><polyline points="3.3 7.5 12 12.5 20.7 7.5"/><line x1="12" y1="22" x2="12" y2="12.5"/></svg>',
    bolt: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>',
    apps: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>',
    trash: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6M14 11v6"/><path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/></svg>',
    shield: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><polyline points="9 12 11 14 15 10"/></svg>'
  };

  const FEATURES = [
    [ICON.box, 'Opens every package', 'APK, APKS, APKM, XAPK and ZIP. Split APKs and OBB data are handled for you. Install from a file, a link, or straight from another app.'],
    [ICON.bolt, 'Silent installs', 'Installs run in the background with a progress notification, through Root or Shizuku, with no system dialog in the way.'],
    [ICON.apps, 'Manage your apps', 'Search your apps, share or back up an APK, check permissions and signatures, freeze, clear data, or install a dual (clone) beside the original.'],
    [ICON.trash, 'Debloater', 'Remove system apps with the Universal Android Debloater list. Every app comes with a warning, and anything removed can be restored.'],
    [ICON.shield, 'Private by design', 'No ads, no analytics, no account. Signature checks, a screen-lock confirmation before installing, and a full history with logs.']
  ];

  /* ---------------------------------------------------------------- permission state */
  const choice = () => { const m = LS.get('mode', ''); return (m === 'root' || m === 'shizuku') ? m : ''; };

  function refreshAuth() {
    try {
      const prev = (S.auth && S.auth.root) || 'unknown';
      S.auth = Object.assign({}, S.auth, jget('auth'));
      /* an answer we already have is never replaced by "not checked yet" */
      if (S.auth.root === 'unknown' && prev !== 'unknown') S.auth.root = prev;
    } catch (e) { }
  }

  function status(m) {
    const a = S.auth || {}, sz = a.shizuku || {};
    if (m === 'root') {
      if (a.root === 'yes') return { ok: true, chip: 'Ready', text: 'Root access is granted. You are all set.' };
      if (a.root === 'no') return { ok: false, chip: 'Not granted', text: 'Root access was not granted. Allow PackageMe in your root manager, then tap Check again.' };
      return { ok: null, chip: 'Checking…', text: 'Waiting for the root prompt. Tap Allow when it appears.' };
    }
    if (!sz.lib) return { ok: false, chip: 'Unavailable', text: 'This build has no Shizuku support. Choose Root instead.' };
    if (!sz.installed && !sz.running) return { ok: false, chip: 'Not installed', text: 'The Shizuku app is not installed. Install it, start it, then tap Check again.' };
    if (!sz.running) return { ok: false, chip: 'Not running', text: 'Shizuku is installed but not running. Open the Shizuku app and start it, then tap Check again.' };
    if (!sz.granted) return { ok: null, chip: 'Needs permission', text: 'Shizuku is running. Tap Allow Shizuku access, or approve the prompt if it is on screen.' };
    return { ok: true, chip: 'Ready', text: 'Shizuku access is granted. You are all set.' };
  }

  /* ---------------------------------------------------------------- Telegram channel (live) */
  const TG = { handle: '', url: '', state: 'idle', name: '', subs: null, label: 'subscribers', pic: '', picTried: false, noNet: false, timer: 0 };

  const num = n => { try { return Number(n).toLocaleString(); } catch (e) { return String(n); } };

  /* t.me puts the audience in <div class="tgme_page_extra">12 345 subscribers</div> (members for a group);
     for a person or a bot that line is just the @handle, and then no number is shown at all. */
  function parseTg(html) {
    const out = { name: '', pic: '', subs: null, label: 'subscribers' };
    let t = fameMeta(html, 'og:title') || '';
    const tt = /<div class="tgme_page_title"[^>]*>\s*(?:<span[^>]*>)?([^<]+)/i.exec(html);
    if (tt && tt[1].trim()) t = fameDecode(tt[1].trim());
    t = t.replace(/\s*[·|]\s*Telegram.*$/i, '').replace(/^Telegram\s*[-–:]\s*(Contact\s*)?/i, '').trim();
    out.name = t;
    let img = fameMeta(html, 'og:image') || '';
    if (!img) { const pi = /class="tgme_page_photo_image"[^>]*src="([^"]+)"/i.exec(html); if (pi) img = fameDecode(pi[1]); }
    /* a page without a photo carries Telegram's own logo instead: that is not this channel's picture */
    if (/^https:\/\//i.test(img) && !/telegram\.org\/img\//i.test(img)) out.pic = img;
    const ex = /<div class="tgme_page_extra"[^>]*>\s*([^<]*?)\s*<\/div>/i.exec(html);
    const line = ex ? fameDecode(ex[1]) : '';
    const m = /([\d][\d\s  .,]*)\s*([KkMm])?\s*(subscribers?|members?)/i.exec(line);
    if (m) {
      let n;
      if (m[2]) n = Math.round(parseFloat(m[1].replace(/[\s  ]/g, '').replace(',', '.')) * (/m/i.test(m[2]) ? 1e6 : 1e3));
      else n = parseInt(m[1].replace(/\D/g, ''), 10);
      if (isFinite(n)) { out.subs = n; out.label = /member/i.test(m[3]) ? 'members' : 'subscribers'; }
    }
    return out;
  }

  function loadChannel(force) {
    const url = String(DEV.telegramUrl || '');
    const h = /t\.me\/([^\/?#]+)/i.exec(url);
    TG.handle = h ? h[1] : String(DEV.telegram || '').replace(/^@/, '');
    TG.url = url;
    if (!TG.handle) return;
    if (TG.state === 'loading' || (TG.state === 'ok' && !force)) return;
    /* respect Settings › network access: nothing is requested when it is off */
    if (LS.get('net', true) === false) { TG.state = 'fail'; TG.noNet = true; paintTg(); return; }
    TG.noNet = false; TG.state = 'loading'; paintTg();
    clearTimeout(TG.timer);
    TG.timer = setTimeout(() => { if (TG.state === 'loading') { TG.state = 'fail'; paintTg(); } }, 12000);
    let done = false;
    fameFetch('https://t.me/' + TG.handle).then(html => {
      done = true; clearTimeout(TG.timer);
      if (!html) { if (TG.state !== 'ok') { TG.state = 'fail'; paintTg(); } return; }
      const p = parseTg(html);
      TG.name = p.name; TG.subs = p.subs; TG.label = p.label; TG.state = 'ok';
      paintTg();
      if (p.pic && !TG.pic && !TG.picTried) {
        TG.picTried = true;
        const id = uid();
        imgWait[id] = uri => { TG.pic = uri; paintTg(); };
        /* the app downloads the picture once and serves it from its own cache, like the Hall of Fame */
        try { BR.cacheImage(id, p.pic); } catch (e) { delete imgWait[id]; }
      }
    }).catch(() => { if (!done && TG.state !== 'ok') { TG.state = 'fail'; paintTg(); } });
  }

  function countUp(el, to) {
    cancelAnimationFrame(raf);
    if (reduced() || to < 2) { el.textContent = num(to); return; }
    const t0 = performance.now(), D = 1100;
    const f = t => {
      const p = Math.min(1, (t - t0) / D), e = 1 - Math.pow(1 - p, 3);
      el.textContent = num(Math.round(to * e));
      if (p < 1) raf = requestAnimationFrame(f);
    };
    raf = requestAnimationFrame(f);
  }

  /* update the card in place; the blocks fade between their states instead of being rebuilt */
  function paintTg() {
    const card = $('suTgCard'); if (!card) return;
    const was = card.dataset.state, st = TG.state;
    card.dataset.state = st;
    const name = q(card, '.su-tgname'), cnt = q(card, '.su-tgcount'), note = q(card, '.su-tgnote');
    const nm = TG.name || ('@' + TG.handle);
    if (name.textContent !== nm) name.textContent = nm;
    const ini = q(card, '.su-tgini'); if (ini) ini.textContent = (nm.replace(/^@/, '').charAt(0) || 'T').toUpperCase();
    const hasCount = st === 'ok' && TG.subs != null;
    cnt.classList.toggle('on', hasCount);
    if (hasCount) {
      q(card, '.su-tglbl').textContent = (TG.subs === 1 ? TG.label.replace(/s$/, '') : TG.label);
      if (was !== 'ok' || !cnt.dataset.done) { cnt.dataset.done = '1'; countUp(q(card, '.su-tgnum'), TG.subs); }
    }
    const msg = st === 'fail' ? (TG.noNet ? 'Network access is off in Settings, so the live channel details are not loaded.' : 'Could not load the live channel details. Check your connection and try again.') : '';
    note.classList.toggle('on', !!msg); if (msg) note.textContent = msg;
    const retry = q(card, '.su-retry'); if (retry) retry.classList.toggle('show', st === 'fail' && !TG.noNet);
    if (TG.pic) {
      const img = q(card, '.su-tgimg');
      if (img && img.getAttribute('src') !== TG.pic) {
        img.onload = () => img.classList.add('in');
        img.onerror = () => { img.classList.remove('in'); };
        img.src = TG.pic;
      }
    }
    if (was && was !== st && st === 'ok') anim(card.querySelector('.su-tgbody'), [{ opacity: .35, transform: 'translateY(6px)' }, { opacity: 1, transform: 'none' }], 450);
  }

  /* ---------------------------------------------------------------- pages */
  const stag = i => ' style="--i:' + i + '"';

  function pageWelcome() {
    return '<div class="su-hero"' + stag(0) + '><div class="su-logo">' + pmLogo(84) + '</div>' +
      '<h2>Welcome to PackageMe</h2>' +
      '<p class="su-lead">A lightweight package installer for Android: small, fast, and free of the usual clutter.</p></div>' +
      '<div class="sect" style="margin-top:18px"' + stag(1) + '>What it does</div>' +
      '<div class="card" style="padding:6px 18px"' + stag(2) + '>' +
      FEATURES.map((f, i) =>
        '<div class="su-feat" style="--i:' + (3 + i) + '"><div class="su-fic">' + f[0] + '</div><div><div class="su-ft">' + esc(f[1]) + '</div><div class="su-fs">' + esc(f[2]) + '</div></div></div>'
      ).join('') + '</div>';
  }

  function pageDeveloper() {
    return '<div class="su-hero"' + stag(0) + '><h2>Who made it</h2><p class="su-lead">PackageMe is built and maintained by a small independent team.</p></div>' +
      '<div class="sect" style="margin-top:14px"' + stag(1) + '>Developer</div>' +
      '<div class="card"' + stag(2) + '><div class="devrow"><div class="devavatar"><img src="dev-avatar.jpg" alt=""></div>' +
        '<div class="lmain"><div class="ltitle" style="font-size:17px">' + esc(DEV.name) + '</div>' +
        '<div class="lsub devline">' + esc(DEV.role) + '</div></div></div></div>' +
      '<div class="sect"' + stag(3) + '>Owned by</div>' +
      '<div class="card"' + stag(4) + '><div class="devrow"><div class="devavatar owner"><img src="owner-logo.jpg" alt=""></div>' +
        '<div class="lmain"><div class="lsub">Owned by</div><div class="ltitle" style="font-size:17px">' + esc(DEV.owner) + '</div></div></div></div>' +
      '<div class="sect"' + stag(5) + '>Support channel</div>' +
      '<div class="card su-tg" id="suTgCard" data-state="idle"' + stag(6) + '>' +
        '<div class="su-tgrow">' +
          '<div class="su-tgav"><span class="su-tgini">T</span><img class="su-tgimg" alt=""></div>' +
          '<div class="su-tgbody lmain">' +
            '<div class="su-tgname"></div>' +
            '<div class="su-tgsub">@' + esc(String(DEV.telegram || '').replace(/^@/, '')) + '</div>' +
            '<div class="su-tgcount"><b class="su-tgnum">0</b> <span class="su-tglbl">subscribers</span></div>' +
            '<div class="su-sk su-sk1"></div><div class="su-sk su-sk2"></div>' +
          '</div>' +
        '</div>' +
        '<div class="su-tgnote"></div>' +
        '<div class="su-act"><button class="btn primary su-join" data-su-join="1">' + SVG.tg + '<span>Join now</span></button>' +
        '<button class="btn ghost su-retry" data-su-retry="1">Retry</button></div>' +
      '</div>' +
      '<p class="su-credit"' + stag(7) + '>Built on the shoulders of InstallerX Revived and InstallerX by Rosan (GPL-3.0). ' +
        'Debloat data from the Universal Android Debloater list. PackageMe is licensed under GPL-3.0.</p>';
  }

  function optionCard(m, i) {
    const info = m === 'root'
      ? { t: 'Root', s: 'For rooted phones. Works with Magisk, KernelSU or APatch.',
          h: 'If the root prompt doesn’t appear', b: 'Grant it manually. Open your root manager (Magisk, KernelSU or APatch), go to <b>Superuser</b>, find <b>PackageMe</b> and set it to <b>Allow</b>. Then come back here and tap <b>Check again</b>.' }
      : { t: 'Shizuku', s: 'For phones without root. Needs the Shizuku app running.',
          h: 'If the Shizuku prompt doesn’t appear', b: 'Grant it manually. Open the <b>Shizuku</b> app (it must say it is running), go to <b>Authorized applications</b> and switch <b>PackageMe</b> on. Then come back here and tap <b>Check again</b>.' };
    return '<div class="su-opt" data-su-pick="' + m + '" style="--i:' + i + '">' +
      '<div class="su-ohead"><span class="radio"></span><div class="lmain"><div class="su-otitle">' + info.t + '</div><div class="su-osub">' + info.s + '</div></div><span class="chip su-chip"></span></div>' +
      '<div class="su-more"><div class="su-morein">' +
        '<div class="su-stat"><div class="su-stxt"></div></div>' +
        '<div class="su-act"><button class="btn ghost" data-su-check="1">Check again</button>' +
        (m === 'shizuku' ? '<button class="btn primary su-allow" data-su-allow="1">Allow Shizuku access</button>' : '') + '</div>' +
      '</div></div>' +
      '<div class="su-help"><span class="su-hh">' + info.h + '</span>' + info.b + '</div></div>';
  }

  function pageAccess() {
    return '<div class="su-hero"' + stag(0) + '><h2>How should PackageMe install?</h2>' +
      '<p class="su-lead">To install and remove apps silently, PackageMe needs elevated rights. Pick the one your phone has. You can change it later in Settings.</p></div>' +
      '<div style="margin-top:18px">' + optionCard('root', 1) + optionCard('shizuku', 2) + '</div>';
  }

  const PAGES = [pageWelcome, pageDeveloper, pageAccess];

  /* update the two option cards in place: classes flip (CSS animates them), text swaps with a fade */
  function paintAccess() {
    ['root', 'shizuku'].forEach(m => {
      const o = q(null, '[data-su-pick="' + m + '"]'); if (!o) return;
      const on = choice() === m;
      o.classList.toggle('sel', on);
      if (!on) return;
      const st = status(m), sz = (S.auth && S.auth.shizuku) || {};
      const chip = q(o, '.su-chip');
      chip.className = 'chip su-chip ' + (st.ok === true ? 'ok' : st.ok === false ? 'warn' : '');
      setText(chip, st.chip);
      setText(q(o, '.su-stxt'), st.text);
      const al = q(o, '.su-allow'); if (al) al.classList.toggle('show', m === 'shizuku' && !!sz.lib && !!sz.running && !sz.granted);
    });
  }

  /* ---------------------------------------------------------------- frame (built once) */
  function frame() {
    let dots = ''; for (let i = 0; i < STEPS; i++) dots += '<span class="su-dot"></span>';
    return '<div class="su-top"><div class="su-dots">' + dots + '</div></div>' +
      '<div class="su-body" id="suBody"><div class="su-page" id="suPage"></div></div>' +
      '<div class="su-note" id="suNote"></div>' +
      '<div class="su-bar"><button class="btn ghost su-back hide" data-su-back="1">Back</button>' +
      '<button class="btn primary su-next" data-su-next="1"><span class="su-nl">Next</span></button></div>';
  }

  /* dots, Back, Next and the hint line follow the step; each is a persistent element so it can transition */
  function chrome() {
    const el = $('setup'); if (!el) return;
    el.querySelectorAll('.su-dot').forEach((d, i) => d.classList.toggle('on', i === step));
    q(el, '.su-back').classList.toggle('hide', step === 0);
    const last = step === STEPS - 1, can = !last || !!choice();
    const nx = q(el, '.su-next'); nx.disabled = !can;
    swapText(q(nx, '.su-nl'), last ? 'Finish' : 'Next');
    const note = $('suNote');
    const txt = last ? (choice() ? 'You can switch method any time in Settings › Authorizer.' : 'Choose Root or Shizuku to continue.') : '';
    note.classList.toggle('on', !!txt);
    if (txt) { if (note.textContent) swapText(note, txt); else note.textContent = txt; }
  }

  /* put a page in the page slot; first=true plays the intro, otherwise the cross-slide */
  function showPage(dir, first) {
    const pg = $('suPage'), body = $('suBody'); if (!pg) return Promise.resolve();
    const fill = () => {
      clearAnims(pg);
      pg.innerHTML = PAGES[step]();
      pg.classList.remove('stag'); void pg.offsetWidth; pg.classList.add('stag');
      body.scrollTop = 0;
      try { I18N.apply(); } catch (e) { }
      if (step === 1) { loadChannel(); paintTg(); }
      if (step === 2) paintAccess();
      clearTimeout(showPage.t); showPage.t = setTimeout(() => pg.classList.remove('stag'), 1500);
    };
    if (first) { fill(); return Promise.resolve(); }
    return anim(pg, [{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'translateX(' + (-22 * dir) + 'px)' }], 170, { easing: 'ease-in', fill: 'forwards' })
      .then(() => { fill(); return anim(pg, [{ opacity: 0, transform: 'translateX(' + (26 * dir) + 'px)' }, { opacity: 1, transform: 'none' }], 340); });
  }

  function go(n) {
    n = Math.max(0, Math.min(STEPS - 1, n));
    if (n === step || busy) return;
    const dir = n > step ? 1 : -1;
    step = n; busy = true; chrome();
    if (step === STEPS - 1) { refreshAuth(); startPoll(); } else stopPoll();
    showPage(dir, false).then(() => { busy = false; }, () => { busy = false; });
  }

  /* ---------------------------------------------------------------- permission actions */
  function update() {
    if (!open || step !== STEPS - 1) return;
    refreshAuth(); paintAccess(); chrome();
  }
  function startPoll() {
    stopPoll();
    /* Shizuku can be started or approved outside the app, so look again every couple of seconds */
    poll = setInterval(() => { if (open && step === STEPS - 1 && choice() === 'shizuku') update(); }, 2500);
  }
  function stopPoll() { if (poll) { clearInterval(poll); poll = null; } }

  function pick(m) {
    if (choice() === m) return;
    LS.set('mode', m);
    refreshAuth(); paintAccess(); chrome();
    /* the card opens over ~0.4 s; bring it fully into view once it has */
    setTimeout(() => { const o = q(null, '[data-su-pick="' + m + '"]'); if (o && o.scrollIntoView) { try { o.scrollIntoView({ behavior: reduced() ? 'auto' : 'smooth', block: 'nearest' }); } catch (e) { } } }, 420);
    /* ask for the permission straight away: su shows its prompt, Shizuku shows its dialog */
    if (m === 'root') { try { BR.checkRoot(); } catch (e) { } }
    else { try { BR.shizukuAuto(); } catch (e) { } }
  }

  function check() {
    const m = choice(); if (!m) return;
    toast(m === 'root' ? 'Checking root access…' : 'Checking Shizuku…');
    if (m === 'root') { try { BR.checkRoot(); } catch (e) { } }
    else { try { BR.shizukuAuto(); } catch (e) { } }
    setTimeout(update, 1200);
  }

  function finish() {
    if (!choice()) return;
    LS.set('setupDone', true);
    close();
    try { if (location.hash !== '#/home') location.hash = '#/home'; } catch (e) { }
    /* the start-up permission requests were held back while this screen was open */
    const m = choice();
    try { if (m === 'root') BR.checkRoot(); else BR.shizukuAuto(); } catch (e) { }
    try { refreshAuthQuiet(); if (typeof renderHome === 'function' && route.current === '#/home') renderHome(); } catch (e) { }
  }

  function close() {
    open = false; stopPoll(); cancelAnimationFrame(raf);
    const el = $('setup'); if (!el) return;
    el.style.pointerEvents = 'none';
    /* the app underneath rises in while the setup screen lifts away */
    try { if (typeof enterView === 'function') enterView(); } catch (e) { }
    anim(el, [{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'scale(1.035) translateY(14px)' }], 440, { fill: 'forwards', easing: 'cubic-bezier(.4,0,.2,1)' }).then(() => {
      clearAnims(el); el.hidden = true; el.innerHTML = ''; el.style.pointerEvents = '';
      document.body.classList.remove('setupopen');
    });
  }

  function onClick(e) {
    const t = e.target; let el;
    if (!t.closest) return;
    if ((el = t.closest('[data-su-next]'))) { if (el.disabled || busy) return; if (step === STEPS - 1) finish(); else go(step + 1); return; }
    if ((el = t.closest('[data-su-back]'))) { if (!busy) go(step - 1); return; }
    if ((el = t.closest('[data-su-join]'))) { try { BR.openLink(DEV.telegramUrl); } catch (er) { } return; }
    if ((el = t.closest('[data-su-retry]'))) { TG.state = 'idle'; loadChannel(true); return; }
    if ((el = t.closest('[data-su-allow]'))) { try { BR.shizukuRequest(); } catch (er) { } setTimeout(update, 1200); return; }
    if ((el = t.closest('[data-su-check]'))) { check(); return; }
    if ((el = t.closest('[data-su-pick]'))) { pick(el.dataset.suPick); return; }
  }

  function show() {
    let el = $('setup');
    if (!el) { el = document.createElement('div'); el.id = 'setup'; document.body.appendChild(el); el.addEventListener('click', onClick); }
    clearAnims(el);
    el.hidden = false; el.style.pointerEvents = ''; open = true; step = 0; busy = false;
    document.body.classList.add('setupopen');
    refreshAuth();
    el.innerHTML = frame();
    showPage(1, true); chrome();
    anim(el, [{ opacity: 0, transform: 'scale(.985)' }, { opacity: 1, transform: 'none' }], 480);
    /* start reading the channel now, so it is on screen by the time the second page opens */
    setTimeout(() => { if (open) loadChannel(); }, 400);
  }

  window.PMSetup = {
    /* true while the screen has not been completed */
    pending: () => LS.get('setupDone', false) !== true,
    open: show,
    isOpen: () => open,
    update: update,
    /* the app's 'img' event: true when it was ours (the channel picture) */
    img: e => { const f = imgWait[e.id]; if (!f) return false; delete imgWait[e.id]; if (e.ok && e.uri) f(e.uri); return true; },
    /* Android back key: step back; on the first page let the app handle it */
    back: () => { if (!open) return false; if (busy) return true; if (step > 0) { go(step - 1); return true; } return false; }
  };
})();

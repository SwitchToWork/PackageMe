/*!
 * PackageMe — in-app motion layer (motion.js)
 * ------------------------------------------------------------------
 * Drop-in, dependency-free, purely additive: it does not edit app.js or app.css.
 * Add ONE line to assets/www/index.html, right after the splash script:
 *
 *     <script src="splash.js"></script>
 *     <script src="motion.js"></script>
 *
 * What it adds
 *  1. Directional page transitions: tabs slide left/right the way you move,
 *     opening a screen slides in from the right, going back slides from the left.
 *  2. A liquid nav pill: one blue pill glides (and springs) between Home / Repos /
 *     Commits instead of each tab just switching colour; the active icon pops.
 *  3. Longer, softer cascade: long lists and repo cards fade up one after another;
 *     rows below the fold reveal as you scroll to them.
 *  4. Profile entrance: avatar springs in, the three stats pop in and count up.
 *  5. Skeleton shimmer cards instead of a lone spinner while a screen loads.
 *  6. Bottom sheets: blurred backdrop, spring-in card, rows cascade in.
 *  7. Springy toasts, a title that slides on screen change, refresh icon spin.
 *
 * It follows the app's own "Reduce motion" switch (Settings) and the phone's
 * system setting: when either is on, everything is instant.
 *
 * ON/OFF TOGGLE: the setting is stored under the key "packageme.fancyMotion"
 * (true = on, default). Call PackageMeMotion.setEnabled(true|false) to switch it
 * live, no restart needed. See INTEGRATION_TOGGLE.md for the Settings switch.
 * Switch parts off in CONFIG below. Remove the <script> line to remove all of it.
 */
(function () {
  'use strict';
  if (window.PackageMeMotion) return;

  var CONFIG = {
    pageTransitions: true,
    navPill: true,
    scrollReveal: true,
    countUp: true,
    skeletons: true,
    sheets: true,
    toasts: true,
    titleSlide: true,
    refreshSpin: true
  };

  var root = document.documentElement;
  var EASE_OUT = 'cubic-bezier(.22,.75,.25,1)';
  var SPRING = 'cubic-bezier(.34,1.56,.64,1)';

  /* the user's Settings switch ("Smooth animations"), default ON */
  function readSetting() {
    try {
      var v = localStorage.getItem('packageme.fancyMotion');
      return v === null ? true : JSON.parse(v) !== false;
    } catch (e) { return true; }
  }
  var ON = readSetting();

  function reduced() {
    if (!ON) return true;
    try {
      if (window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches) return true;
      return !!(document.body && document.body.classList.contains('reducemotion'));
    } catch (e) { return false; }
  }

  /* ================================================================= CSS */
  var css = [];
  function add(s) { css.push(s); }

  /* keyframes */
  add('@keyframes moInR{from{opacity:0;transform:translateX(42px) scale(.985)}to{opacity:1;transform:none}}');
  add('@keyframes moInL{from{opacity:0;transform:translateX(-42px) scale(.985)}to{opacity:1;transform:none}}');
  add('@keyframes moRise{from{opacity:0;transform:translateY(22px) scale(.985)}to{opacity:1;transform:none}}');
  add('@keyframes moFade{from{opacity:0}to{opacity:1}}');
  add('@keyframes moSheet{0%{opacity:0;transform:translateY(70px) scale(.97)}100%{opacity:1;transform:none}}');
  add('@keyframes moRow{from{opacity:0;transform:translateY(14px)}to{opacity:1;transform:none}}');
  add('@keyframes moAvatar{0%{opacity:0;transform:scale(.55)}100%{opacity:1;transform:none}}');
  add('@keyframes moPop{0%{opacity:0;transform:translateY(12px) scale(.82)}100%{opacity:1;transform:none}}');
  add('@keyframes moIcon{0%{transform:scale(.7) translateY(3px)}60%{transform:scale(1.18) translateY(-2px)}100%{transform:none}}');
  add('@keyframes moShimmer{0%{background-position:160% 0}100%{background-position:-60% 0}}');
  add('@keyframes moTitle{from{opacity:0;transform:translateY(8px)}to{opacity:1;transform:none}}');

  /* 1. directional page transitions (animation-name only, so your own stagger delays stay) */
  if (CONFIG.pageTransitions) {
    add('html[data-mo="right"] body.entering #view > *,html[data-mo="fwd"] body.entering #view > *{animation-name:moInR;animation-duration:.46s;animation-timing-function:' + EASE_OUT + '}');
    add('html[data-mo="left"] body.entering #view > *,html[data-mo="back"] body.entering #view > *{animation-name:moInL;animation-duration:.46s;animation-timing-function:' + EASE_OUT + '}');
  }

  /* 4. longer cascade (your CSS stops staggering after item 6) */
  add('html body.entering #view > *:nth-child(7){animation-delay:.27s}');
  add('html body.entering #view > *:nth-child(8){animation-delay:.30s}');
  add('html body.entering #view > *:nth-child(9){animation-delay:.33s}');
  add('html body.entering #view > *:nth-child(10){animation-delay:.36s}');
  add('html body.entering #view > *:nth-child(n+11){animation-delay:.39s}');
  add('html body.entering .card.list .lrow:not(.new-in):not(.slide-top):nth-child(6){animation-delay:.18s}');
  add('html body.entering .card.list .lrow:not(.new-in):not(.slide-top):nth-child(7){animation-delay:.21s}');
  add('html body.entering .card.list .lrow:not(.new-in):not(.slide-top):nth-child(8){animation-delay:.24s}');
  add('html body.entering .card.list .lrow:not(.new-in):not(.slide-top):nth-child(9){animation-delay:.27s}');
  add('html body.entering .card.list .lrow:not(.new-in):not(.slide-top):nth-child(n+10){animation-delay:.30s}');

  /* scroll reveal */
  add('.mo-hide{opacity:0!important;transform:translateY(26px) scale(.985)!important}');
  add('.mo-show{transition:opacity .5s ' + EASE_OUT + ',transform .55s ' + SPRING + '}');

  /* 5. profile entrance */
  add('body.entering .card.profile .pav{animation:moAvatar .8s .1s ' + SPRING + ' both}');
  add('body.entering .card.profile .pstat{animation:moPop .55s ' + SPRING + ' both}');
  add('body.entering .card.profile .pstat:nth-child(1){animation-delay:.28s}');
  add('body.entering .card.profile .pstat:nth-child(2){animation-delay:.36s}');
  add('body.entering .card.profile .pstat:nth-child(3){animation-delay:.44s}');

  /* 2. liquid nav pill */
  if (CONFIG.navPill) {
    add('#navbar .navbtn{position:relative;z-index:1}');
    add('#navbar .navbtn.mo-on,#navbar .navbtn.active{background:transparent!important;box-shadow:none!important}');
    add('#mo-pill{position:absolute;left:0;top:0;z-index:0;background:var(--navpill,var(--accent));border-radius:999px;pointer-events:none;opacity:0;will-change:transform,width,height;box-shadow:0 3px 10px rgba(0,0,0,.22)}');
    add('#mo-pill.mo-ready{transition:transform .52s cubic-bezier(.34,1.38,.5,1),width .52s cubic-bezier(.34,1.38,.5,1),height .3s ease,opacity .2s}');
    add('body.navglow #mo-pill{box-shadow:0 3px 10px rgba(0,0,0,.22),0 0 16px var(--glow)}');
    add('#navbar .navbtn.active .nic svg{animation:moIcon .6s ' + SPRING + '}');
  }

  /* skeleton shimmer in place of the big spinner (small inline spinners are untouched) */
  if (CONFIG.skeletons) {
    add('.spinwrap:not(.sm){display:block;padding:4px 0}');
    add('.spinwrap:not(.sm) .spinner{display:none}');
    add('.spinwrap:not(.sm)::before,.spinwrap:not(.sm)::after{content:"";display:block;height:78px;border-radius:26px;margin-bottom:12px;' +
      'background:linear-gradient(100deg,var(--card) 30%,var(--chip) 50%,var(--card) 70%);background-size:300% 100%;animation:moShimmer 1.35s linear infinite;border:1px solid var(--divider)}');
    add('.spinwrap:not(.sm)::after{height:118px;animation-delay:.18s}');
  }

  /* 7. sheets */
  if (CONFIG.sheets) {
    /* no backdrop blur: blurring the whole viewport on every sheet open is what made it stutter */
    add('#sheet:not([hidden]){animation:moFade .24s ease both}');
    add('#sheet .sheetcard{animation:moSheet .52s cubic-bezier(.2,.95,.3,1.04) both}');
    add('#sheet .sheetcard > *{animation:moRow .42s ' + EASE_OUT + ' both}');
    for (var i = 1; i <= 9; i++) add('#sheet .sheetcard > *:nth-child(' + i + '){animation-delay:' + (0.08 + i * 0.04).toFixed(2) + 's}');
  }

  /* 8. toasts + title */
  if (CONFIG.toasts) {
    add('.toast{transform:translateY(16px) scale(.9);transition:opacity .22s ease,transform .5s ' + SPRING + '}');
    add('.toast.show{transform:none}');
  }
  add('.mo-title{animation:moTitle .38s ' + EASE_OUT + ' both}');

  /* the app's own reduce-motion switch + system setting turn everything off */
  add('body.reducemotion .mo-hide{opacity:1!important;transform:none!important}');
  add('@media (prefers-reduced-motion:reduce){.mo-hide{opacity:1!important;transform:none!important}#mo-pill{transition:none!important}}');
  add('body.reducemotion #mo-pill{transition:none!important}');

  var style = document.createElement('style');
  style.id = 'gitly-motion-css';
  style.textContent = css.join('\n');
  style.disabled = !ON;
  (document.head || root).appendChild(style);

  /* ============================================= 1. direction of travel */
  var TAB = { '#/home': 0, '#/apps': 1, '#/settings': 2 };
  function depth(h) { return h.replace(/^#\/?/, '').split('?')[0].split('/').filter(Boolean).length; }
  var prev = location.hash || '#/home';
  if (CONFIG.pageTransitions) {
    window.addEventListener('hashchange', function () {
      var h = location.hash || '#/home', dir;
      if (!ON) { prev = h; return; }
      if (h in TAB && prev in TAB) dir = TAB[h] >= TAB[prev] ? 'right' : 'left';
      else dir = depth(h) >= depth(prev) ? 'fwd' : 'back';
      root.setAttribute('data-mo', dir);
      prev = h;
    });
  }

  /* ============================================================ helpers */
  var raf = window.requestAnimationFrame || function (f) { return setTimeout(f, 16); };
  var pending = {};
  function once(key, fn) { if (pending[key]) return; pending[key] = true; raf(function () { pending[key] = false; try { fn(); } catch (e) { } }); }

  /* ============================================================ nav pill */
  var pill = null, pillReady = false;
  function placePill() {
    var nav = document.getElementById('navbar');
    if (!nav) return;
    if (!ON) { if (pill) pill.style.display = 'none'; return; }
    if (!pill) {
      pill = document.createElement('div');
      pill.id = 'mo-pill';
      nav.insertBefore(pill, nav.firstChild);
    }
    pill.style.display = '';
    var act = nav.querySelector('.navbtn.active');
    if (!act) { pill.style.opacity = '0'; return; }
    var nr = nav.getBoundingClientRect(), r = act.getBoundingClientRect();
    if (!r.width || !nr.width) return;                       /* still hidden: try again later */
    pill.style.width = r.width + 'px';
    pill.style.height = r.height + 'px';
    pill.style.borderRadius = getComputedStyle(act).borderRadius;
    pill.style.transform = 'translate(' + (r.left - nr.left - nav.clientLeft) + 'px,' + (r.top - nr.top - nav.clientTop) + 'px)';
    pill.style.opacity = '1';
    if (!pillReady) { pillReady = true; raf(function () { raf(function () { pill.classList.add('mo-ready'); }); }); }
  }

  /* ========================================================== count-up */
  var lastVal = {};
  function countUps() {
    if (!CONFIG.countUp) return;
    var els = document.querySelectorAll('#view .pstat b');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.__moRun) continue;                      /* our own animation is writing here: never restart it */
      var txt = (el.textContent || '').trim();
      if (!/^\d{1,3}(,\d{3})*$/.test(txt) || el.getAttribute('data-mo-n') === txt) continue;
      el.setAttribute('data-mo-n', txt);
      var n = parseInt(txt.replace(/,/g, ''), 10);
      var par = el.parentNode, key = (par && par.getAttribute('data-go')) || ('i' + i);
      var from = (key in lastVal) ? lastVal[key] : 0;
      lastVal[key] = n;
      if (reduced() || from === n || n > 1e7) continue;
      runCount(el, from, n);
    }
  }
  function runCount(el, from, to) {
    var t0 = null, dur = from === 0 ? 1100 : 600, delay = from === 0 ? 380 : 0;
    el.__moRun = true;                               /* guard: text writes below must not re-trigger countUps */
    el.textContent = from.toLocaleString('en-US');
    function step(ts) {
      if (!el.isConnected) { el.__moRun = false; return; }
      if (t0 === null) t0 = ts + delay;
      var p = Math.min(1, Math.max(0, (ts - t0) / dur));
      var e = 1 - Math.pow(1 - p, 4);
      el.textContent = Math.round(from + (to - from) * e).toLocaleString('en-US');
      if (p < 1) raf(step);
      else {
        el.textContent = to.toLocaleString('en-US');
        /* release the guard after the observer has flushed our last write */
        setTimeout(function () { el.__moRun = false; }, 0);
      }
    }
    raf(step);
  }

  /* ======================================================= scroll reveal */
  var io = null;
  function revealScan() {
    if (!CONFIG.scrollReveal || reduced() || !('IntersectionObserver' in window)) return;
    if (!io) {
      io = new IntersectionObserver(function (ents) {
        var batch = 0;
        ents.forEach(function (en) {
          if (!en.isIntersecting) return;
          var el = en.target; io.unobserve(el);
          setTimeout(function () { el.classList.add('mo-show'); el.classList.remove('mo-hide'); setTimeout(function () { el.classList.remove('mo-show'); }, 800); }, batch++ * 45);
        });
      }, { rootMargin: '0px 0px -6% 0px', threshold: 0.01 });
    }
    var cand = document.querySelectorAll('#view > .card:not([data-mo]), #view .card.list > .lrow:not([data-mo])');
    var vh = window.innerHeight;
    for (var i = 0; i < cand.length; i++) {
      var el = cand[i];
      el.setAttribute('data-mo', '1');
      var top = el.getBoundingClientRect().top;
      if (top > vh * 1.0) { el.classList.add('mo-hide'); io.observe(el); }
    }
  }

  /* ============================================================ titles */
  function watchTitle(id) {
    var el = document.getElementById(id);
    if (!el || el.__mo) return;
    el.__mo = 1;
    var last = el.textContent;
    new MutationObserver(function () {
      if (el.textContent === last) return;
      last = el.textContent;
      if (reduced() || !CONFIG.titleSlide) return;
      el.classList.remove('mo-title'); void el.offsetWidth; el.classList.add('mo-title');
    }).observe(el, { childList: true, characterData: true, subtree: true });
  }

  /* ============================================================== boot */
  function boot() {
    if (CONFIG.refreshSpin) {
      document.addEventListener('click', function (e) {
        var b = e.target && e.target.closest ? e.target.closest('#refreshApp,#refreshBig') : null;
        if (!b || reduced()) return;
        var s = b.querySelector('svg');
        if (s && s.animate) s.animate([{ transform: 'rotate(0deg)' }, { transform: 'rotate(360deg)' }], { duration: 720, easing: 'cubic-bezier(.4,0,.2,1)' });
      }, true);
    }

    watchTitle('bigTitle'); watchTitle('appbarTitle');

    var obs = new MutationObserver(function (muts) {
      var viewChanged = false, navChanged = false;
      for (var i = 0; i < muts.length; i++) {
        var m = muts[i];
        if (m.type === 'attributes') navChanged = true;
        else {
          /* ignore the count-up's own per-frame text writes (they caused a restart loop = flicker) */
          var t = m.target, tn = t && t.nodeType === 3 ? t.parentNode : t;
          if (tn && tn.__moRun) continue;
          viewChanged = true;
        }
      }
      if (CONFIG.navPill && navChanged) once('pill', placePill);
      if (viewChanged) { once('view', function () { countUps(); revealScan(); }); }
    });
    obs.observe(document.body, { attributes: true, attributeFilter: ['class', 'hidden'], subtree: true, childList: true });

    if (CONFIG.navPill) {
      window.addEventListener('resize', function () { once('pill', placePill); });
      window.addEventListener('orientationchange', function () { setTimeout(placePill, 250); });
      var nav = document.getElementById('navbar');
      if (nav && 'ResizeObserver' in window) new ResizeObserver(function () { once('pill', placePill); }).observe(nav);
      /* the app's font loads late and shifts the tabs a little: re-place once everything is ready */
      if (document.fonts && document.fonts.ready) document.fonts.ready.then(function () { once('pill', placePill); });
      placePill();
    }
    once('view', function () { countUps(); revealScan(); });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else boot();

  /* live switch: used by the Settings toggle */
  function setEnabled(on) {
    ON = !!on;
    style.disabled = !ON;                               /* all animation CSS goes away, original look returns */
    if (!ON) {
      root.removeAttribute('data-mo');
      var hid = document.querySelectorAll('.mo-hide');
      for (var i = 0; i < hid.length; i++) hid[i].classList.remove('mo-hide');
    }
    placePill();
    if (ON) once('view', function () { countUps(); revealScan(); });
  }

  window.PackageMeMotion = { config: CONFIG, setEnabled: setEnabled, isEnabled: function () { return ON; } };
})();

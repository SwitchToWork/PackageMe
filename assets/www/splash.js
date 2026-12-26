/*!
 * PackageMe — opening / loading animation (splash.js)
 * ------------------------------------------------------------------
 * Drop-in, dependency-free. Add ONE line as the first script in the
 * <head> of assets/www/index.html:
 *
 *     <script src="splash.js"></script>
 *
 * What it does
 *  - Paints a full-screen splash the moment the page starts parsing
 *    (no grey/white WebView flash between the system splash and the UI).
 *  - Two SEPARATE animations, chosen in Settings > Look > "Opening animation"
 *    (localStorage "packageme.splashAnim" = "bloom" | "classic"). They never mix.
 *      classic : the logo builds piece by piece - squircle springs in, box pops up,
 *                app cards slide in, console tile rises out of the box, sparkles
 *                twinkle, a light sweep passes, wordmark rises, loading dots breathe.
 *      bloom   : the finished logo appears at once, then swells and tilts back in 3D
 *                inside a soft colour wash, blurs, and re-forms sharp from the bottom
 *                up while it tilts smoothly back to rest.
 *  - Follows the app's saved theme (light / dark / pitch black).
 *  - Hides itself automatically once the app screen (#app or #login) is
 *    visible, after a minimum display time so it never just flickers.
 *  - Honors "reduce motion" (shows a calm fade instead).
 *
 * Optional: window.PackageMeSplash.hide() to dismiss manually.
 * Tweak the numbers in CONFIG below.
 */
(function () {
  'use strict';
  if (window.PackageMeSplash) return;
  if (window.PM_OVERLAY) return;   // an overlay opens straight onto its sheet

  var CONFIG = {
    minShowMs: 3500,   // BLOOM: never shorter than this (0.9s hold + 2.0s bloom + settle)
    minShowMsClassic: 2600, // CLASSIC: never shorter than this
    maxShowMs: 7000,   // safety: always leave after this, even if the app never signals ready
    exitMs: 420,       // fade-out duration
    wordmark: 'PackageMe',
    bloomAt: '0.9s',   // when the icon bloom (expand + glow + contract) starts
    bloomMs: 2000      // length of the bloom (swell -> hold -> tilt back & re-sharpen)
  };

  var t0 = Date.now();
  var root = document.documentElement;

  /* ---------- theme (read the same keys app.js uses: "packageme.theme") ---------- */
  function ls(k, d) {
    try {
      var v = localStorage.getItem('packageme.' + k);
      return v === null ? d : JSON.parse(v);
    } catch (e) { return d; }
  }
  var theme = ls('theme', 'material');
  var T = {
    light: { bg: '#F2F2F2', text: '#191919', sub: '#767676', glow: 'rgba(27,110,243,.30)', shadow: 'rgba(27,110,243,.35)', accent: '#1B6EF3', accent2: '#0381FE', ring: 'rgba(27,110,243,.55)' },
    dark:  { bg: '#161719', text: '#F2F2F2', sub: '#B3B3B3', glow: 'rgba(27,110,243,.38)', shadow: 'rgba(3,129,254,.45)', accent: '#1B6EF3', accent2: '#0381FE', ring: 'rgba(27,110,243,.55)' },
    pitch: { bg: '#000000', text: '#F2F2F2', sub: '#A8A8A8', glow: 'rgba(27,110,243,.40)', shadow: 'rgba(3,129,254,.50)', accent: '#1B6EF3', accent2: '#0381FE', ring: 'rgba(27,110,243,.55)' },
    /* Material 3 Expressive — sage surfaces, taken from InstallerX */
    material: { bg: '#E9EDE2', text: '#1D2A17', sub: '#5C6B55', glow: 'rgba(76,107,47,.28)', shadow: 'rgba(76,107,47,.34)', accent: '#4C6B2F', accent2: '#6E9145', ring: 'rgba(76,107,47,.45)' }
  };
  var c = T[theme] || T.material;
  /* which opening animation: 'bloom' (new, default) or 'classic' (old). Only ONE ever runs. */
  var mode = ls('splashAnim', 'bloom') === 'classic' ? 'classic' : 'bloom';
  var BLOOM = mode === 'bloom';
  /* bloom colours: top = bright tone of the icon, low = deeper tone of the icon */
  var B = theme === 'material'
    ? { top: 'rgba(182,232,108,.62)', low: 'rgba(76,107,47,.42)' }
    : { top: 'rgba(23,212,255,.58)', low: 'rgba(40,60,240,.42)' };

  /* ---------- styles ---------- */
  var cssBase = [
    '#gl-splash{position:fixed;inset:0;z-index:2147483647;display:flex;flex-direction:column;align-items:center;justify-content:center;',
    'background:' + c.bg + ';opacity:1;transition:opacity ' + CONFIG.exitMs + 'ms cubic-bezier(.4,0,.2,1);',
    'overflow:hidden;-webkit-user-select:none;user-select:none;touch-action:none}',
    '#gl-splash.gl-out{opacity:0;pointer-events:none}',
    '#gl-splash.gl-out .gl-stage{transform:scale(1.12);transition:transform ' + CONFIG.exitMs + 'ms cubic-bezier(.4,0,.2,1)}',

    '.gl-stage{position:relative;display:flex;flex-direction:column;align-items:center;transform:translateY(-4vh)}',

    '.gl-mark{position:relative;width:132px;height:132px}',
  ];
  var cssBloom = [
    /* BLOOM — everything below is driven by the icon itself:
       .gl-wash   = big soft colour field (icon's bright top tone + deep low tone) that spreads out of the icon
       .gl-aura   = blurred, enlarged, over-saturated copy of the icon (the glow)
       .gl-bloom  = the icon group: swells (~1.5x), tilts, holds, then contracts back to 1x and un-tilts
         .gl-soft      = blurred copy of the icon, dissolves away bottom -> top
         .gl-sharpwrap = the real icon: blurs with the swell, then re-generates sharp from bottom -> top */
    '.gl-wash{position:absolute;left:50%;top:50%;width:170vw;height:140vh;transform:translate(-50%,-52%) scale(.3);opacity:0;pointer-events:none;',
    'background:radial-gradient(ellipse 34% 13% at 50% 50%,' + B.top + ' 0%,transparent 100%),',
    'radial-gradient(ellipse 40% 19% at 50% 58%,' + B.low + ' 0%,transparent 100%),',
    'radial-gradient(ellipse 52% 30% at 50% 42%,' + B.top.replace(/[\d.]+\)$/, '.30)') + ' 0%,transparent 100%);',
    'animation:gl-wash ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' cubic-bezier(.2,.7,.2,1) forwards}',
    '.gl-aura{position:absolute;inset:0;opacity:0;pointer-events:none;filter:blur(30px) saturate(1.4);',
    'animation:gl-aura ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' cubic-bezier(.2,.7,.2,1) forwards}',
    '.gl-aura svg{width:100%;height:100%;display:block;overflow:visible}',

    '.gl-bloom{position:relative;display:flow-root;width:132px;height:132px;transform-origin:50% 60%;will-change:transform;',
    'animation:gl-bloom ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' linear both}',

    '.gl-soft{position:absolute;inset:-80px;padding:80px;box-sizing:border-box;opacity:0;pointer-events:none;filter:blur(5px) saturate(1.2);',
    '-webkit-mask-image:linear-gradient(to bottom,#000 0%,#000 33.3%,transparent 66.6%,transparent 100%);mask-image:linear-gradient(to bottom,#000 0%,#000 33.3%,transparent 66.6%,transparent 100%);',
    '-webkit-mask-size:100% 300%;mask-size:100% 300%;-webkit-mask-repeat:no-repeat;mask-repeat:no-repeat;-webkit-mask-position:0 0;mask-position:0 0;',
    'animation:gl-softin ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' linear forwards,gl-softmask ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' cubic-bezier(.45,0,.25,1) forwards}',
    '.gl-soft svg{width:100%;height:100%;display:block;overflow:visible}',

    '.gl-sharpwrap{position:relative;width:292px;height:292px;margin:-80px;padding:80px;box-sizing:border-box;',
    '-webkit-mask-image:linear-gradient(to bottom,transparent 0%,transparent 33.3%,#000 66.6%,#000 100%);mask-image:linear-gradient(to bottom,transparent 0%,transparent 33.3%,#000 66.6%,#000 100%);',
    '-webkit-mask-size:100% 300%;mask-size:100% 300%;-webkit-mask-repeat:no-repeat;mask-repeat:no-repeat;-webkit-mask-position:0 100%;mask-position:0 100%;',
    'animation:gl-sharpfx ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' linear forwards,gl-sharpmask ' + CONFIG.bloomMs + 'ms ' + CONFIG.bloomAt + ' cubic-bezier(.4,0,.2,1) forwards}',
    /* BLOOM logo: the finished icon simply appears (no piece-by-piece build, no float, no bob) */
    '.gl-logo{position:relative;width:132px;height:132px;opacity:0;',
    'filter:drop-shadow(0 14px 30px ' + c.shadow + ');animation:gl-logoin .45s .05s ease-out forwards}',
    '.gl-logo svg{width:100%;height:100%;display:block;overflow:visible}',
  ];
  var cssClassic = [
    /* logo tile */
    '.gl-logo{position:relative;width:132px;height:132px;opacity:0;transform:scale(.55);',
    'filter:drop-shadow(0 14px 30px ' + c.shadow + ');',
    'animation:gl-pop .8s .05s cubic-bezier(.34,1.5,.5,1) forwards,gl-float 2.6s 1.7s ease-in-out infinite}',
    '.gl-logo svg{width:100%;height:100%;display:block;overflow:visible}',

    /* logo parts: box pops in, the app cards slide in, the console tile rises out of the box, sparkles twinkle */
    '.gl-logo svg *{transform-box:fill-box;transform-origin:center}',
    '.gl-box{opacity:0;transform:translateY(34px) scale(.9);animation:gl-boxin .55s .35s cubic-bezier(.34,1.5,.5,1) forwards}',
    '.gl-cardL{opacity:0;transform:translateY(46px) scale(.6);animation:gl-flap .6s .62s cubic-bezier(.34,1.5,.5,1) forwards}',
    '.gl-cardR{opacity:0;transform:translateY(46px) scale(.6);animation:gl-flap .6s .72s cubic-bezier(.34,1.5,.5,1) forwards}',
    '.gl-app{opacity:0;transform:translateY(110px);animation:gl-rise .7s .85s cubic-bezier(.3,1.45,.5,1) forwards,gl-bob 2.4s 1.8s ease-in-out infinite}',
    '.gl-spark{opacity:0;transform:scale(0) rotate(-40deg);animation:gl-star .5s calc(1.25s + var(--i,0)*.14s) cubic-bezier(.3,1.6,.5,1) forwards,gl-twinkle 1.8s calc(1.9s + var(--i,0)*.35s) ease-in-out infinite}',

    /* light sweep across the tile */
    '.gl-shine{transform:translateX(-620px) skewX(-18deg);animation:gl-shine .85s 1.15s cubic-bezier(.4,0,.2,1) forwards}',
  ];
  var cssShared = [
    /* wordmark */
    '.gl-word{margin-top:30px;font:700 30px/1 "OneGitSans","SamsungOne","Roboto",system-ui,-apple-system,"Segoe UI",sans-serif;',
    'color:' + c.text + ';letter-spacing:.18em;opacity:0;transform:translateY(14px);padding-left:.18em;',
    'animation:gl-word .7s ' + (BLOOM ? '.4s' : '1s') + ' cubic-bezier(.2,.8,.2,1) forwards}',

    /* loading dots */
    '.gl-dots{display:flex;gap:8px;margin-top:26px;height:8px;opacity:0;animation:gl-fade .4s ' + (BLOOM ? '.7s' : '1.5s') + ' ease forwards}',
    '.gl-dots i{width:7px;height:7px;border-radius:50%;background:' + c.accent + ';display:block;animation:gl-dot 1.1s ease-in-out infinite}',
    '.gl-dots i:nth-child(2){animation-delay:.16s}.gl-dots i:nth-child(3){animation-delay:.32s}',
    '@keyframes gl-pop{0%{opacity:0;transform:scale(.55)}60%{opacity:1}100%{opacity:1;transform:scale(1)}}',
    '@keyframes gl-bloom{',
      '0%{transform:perspective(600px) translateY(0) rotateX(0) scale(1);animation-timing-function:cubic-bezier(.22,.7,.18,1)}',
      '30%{transform:perspective(600px) translateY(7px) rotateX(30deg) scale(1.38);animation-timing-function:linear}',
      '47%{transform:perspective(600px) translateY(7px) rotateX(30deg) scale(1.38);animation-timing-function:cubic-bezier(.45,.05,.25,1)}',
      '100%{transform:perspective(600px) translateY(0) rotateX(0) scale(1)}}',
    '@keyframes gl-logoin{from{opacity:0;transform:scale(.94)}to{opacity:1;transform:none}}',
    '@keyframes gl-softin{0%{opacity:0}16%{opacity:1}100%{opacity:1}}',
    '@keyframes gl-softmask{0%,48%{-webkit-mask-position:0 0;mask-position:0 0}100%{-webkit-mask-position:0 100%;mask-position:0 100%}}',
    '@keyframes gl-sharpfx{0%{opacity:1;filter:blur(0)}14%{opacity:0;filter:blur(4px)}49.9%{opacity:0;filter:blur(4px)}50%{opacity:1;filter:blur(3px)}66%{opacity:1;filter:blur(0)}100%{opacity:1;filter:blur(0)}}',
    '@keyframes gl-sharpmask{0%,49.9%{-webkit-mask-position:0 100%;mask-position:0 100%}50%{-webkit-mask-position:0 0;mask-position:0 0}100%{-webkit-mask-position:0 100%;mask-position:0 100%}}',
    '@keyframes gl-aura{0%{opacity:0;transform:scale(1)}20%{opacity:.5;transform:scale(2.1)}55%{opacity:.4;transform:scale(2.4)}100%{opacity:0;transform:translateY(-8%) scale(3.1)}}',
    '@keyframes gl-wash{0%{opacity:0;transform:translate(-50%,-52%) scale(.3)}22%{opacity:.6;transform:translate(-50%,-52%) scale(.85)}60%{opacity:.5;transform:translate(-50%,-52%) scale(1)}100%{opacity:0;transform:translate(-50%,-60%) scale(1.1)}}',
    '@keyframes gl-float{0%,100%{transform:translateY(0) scale(1)}50%{transform:translateY(-4px) scale(1.015)}}',
    '@keyframes gl-boxin{to{opacity:1;transform:none}}',
    '@keyframes gl-flap{to{opacity:1;transform:none}}',
    '@keyframes gl-rise{0%{opacity:0;transform:translateY(110px)}30%{opacity:1}100%{opacity:1;transform:none}}',
    '@keyframes gl-bob{0%,100%{transform:translateY(0) rotate(0)}50%{transform:translateY(-6px) rotate(1.2deg)}}',
    '@keyframes gl-star{to{opacity:1;transform:none}}',
    '@keyframes gl-twinkle{0%,100%{opacity:1;transform:scale(1)}50%{opacity:.45;transform:scale(.7)}}',
    '@keyframes gl-shine{to{transform:translateX(640px) skewX(-18deg)}}',
    '@keyframes gl-word{to{opacity:1;transform:translateY(0)}}',
    '@keyframes gl-fade{to{opacity:1}}',
    '@keyframes gl-dot{0%,80%,100%{transform:scale(.55);opacity:.35}40%{transform:scale(1);opacity:1}}',
    /* reduce motion: calm fade, no movement */
    '@media (prefers-reduced-motion:reduce){',
    '.gl-logo,.gl-word{animation:gl-fade .5s ease forwards!important;transform:none!important}',
    '.gl-box,.gl-cardL,.gl-cardR,.gl-app,.gl-spark{animation:none!important;opacity:1!important;transform:none!important}.gl-shine,.gl-dots i,.gl-bloom,.gl-sharpwrap{animation:none!important;filter:none!important;-webkit-mask-image:none!important;mask-image:none!important}.gl-wash,.gl-aura,.gl-soft{display:none}',
    '.gl-dots{opacity:1;animation:none}}'
  ];
  var css = cssBase.concat(BLOOM ? cssBloom : cssClassic, cssShared).join('');

  /* ---------- markup (logo comes from pm-logo.js: one vector source for icon + splash) ---------- */
  var variant = theme === 'material' ? 'material' : 'light';
  function mkLogo(anim, uid) {
    try { return window.PMLogo ? window.PMLogo.svg({ variant: variant, anim: anim, uid: uid }) : ''; } catch (e) { return ''; }
  }
  var html;
  if (BLOOM) {
    /* bloom: parts are NOT animated individually (anim:false) - the whole finished icon is what blooms */
    html =
      '<div class="gl-stage">' +
        '<div class="gl-mark">' +
          '<div class="gl-wash"></div>' +
          '<div class="gl-aura">' + mkLogo(false, 'gla') + '</div>' +
          '<div class="gl-bloom">' +
            '<div class="gl-soft">' + mkLogo(false, 'gls') + '</div>' +
            '<div class="gl-sharpwrap"><div class="gl-logo">' + mkLogo(false, 'gl') + '</div></div>' +
          '</div>' +
        '</div>' +
        '<div class="gl-word">' + CONFIG.wordmark + '</div>' +
        '<div class="gl-dots"><i></i><i></i><i></i></div>' +
      '</div>';
  } else {
    /* classic: the original build-up, nothing else */
    html =
      '<div class="gl-stage">' +
        '<div class="gl-mark"><div class="gl-logo">' + mkLogo(true, 'gl') + '</div></div>' +
        '<div class="gl-word">' + CONFIG.wordmark + '</div>' +
        '<div class="gl-dots"><i></i><i></i><i></i></div>' +
      '</div>';
  }

  /* ---------- mount immediately (before <body> exists) ---------- */
  var style = document.createElement('style');
  style.id = 'gl-splash-css';
  style.textContent = css;
  var el = document.createElement('div');
  el.id = 'gl-splash';
  el.setAttribute('role', 'presentation');
  el.innerHTML = html;

  /* paint the page background right away too, so nothing grey shows through */
  root.style.background = c.bg;
  (document.head || root).appendChild(style);
  root.appendChild(el);

  /* ---------- hide logic ---------- */
  var hidden = false;
  function reallyHide() {
    if (hidden) return;
    hidden = true;
    el.classList.add('gl-out');
    setTimeout(function () {
      if (el.parentNode) el.parentNode.removeChild(el);
      if (style.parentNode) style.parentNode.removeChild(style);
      root.style.background = '';
    }, CONFIG.exitMs + 60);
  }
  function hide() {
    var wait = (BLOOM ? CONFIG.minShowMs : CONFIG.minShowMsClassic) - (Date.now() - t0);
    if (wait > 0) setTimeout(reallyHide, wait); else reallyHide();
  }
  function appVisible() {
    var a = document.getElementById('app'), l = document.getElementById('login');
    return !!((a && !a.hidden) || (l && !l.hidden));
  }
  function check() { if (!hidden && appVisible()) { hide(); return true; } return false; }

  function watch() {
    if (check()) return;
    try {
      var mo = new MutationObserver(function () { if (check()) mo.disconnect(); });
      mo.observe(document.documentElement, { attributes: true, subtree: true, attributeFilter: ['hidden', 'class', 'style'] });
    } catch (e) { /* fall through to the timer */ }
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', watch);
  else watch();

  setTimeout(hide, CONFIG.maxShowMs);

  window.PackageMeSplash = { hide: hide, mode: mode };
})();

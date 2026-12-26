/*!
 * PackageMe logo — single source of truth (pm-logo.js)
 * ------------------------------------------------------------------
 * Concept: an OPEN PACKAGE BOX (package manager / installer) holding app cards
 * (app grid, verified) with a glossy console APP TILE rising out of it. The tile carries a
 * shell prompt  >_  (works with Root, Shizuku/ADB or the plain system
 * installer) and little sparkles say "clean / debloated".
 * Design language: vivid blue squircle, frosted-glass white objects,
 * soft gradients, chunky rounded forms, cyan accents.
 *
 * window.PMLogo.svg(opts) -> '<svg ...>' string
 *   variant : 'light' | 'dark' | 'iosLight' | 'iosDark' | 'glyph' | 'glyphDark' | 'material'
 *   anim    : true adds classes (gl-*) that splash.js animates
 *   uid     : unique id prefix for gradients (needed when several logos share a page)
 *   tile    : false = glyph only (no squircle)
 *   palette : optional overrides
 */
(function (root) {
  'use strict';

  function mk(o) {
    var r = {
      box: ['#FFFFFF', '#C9DAFF'], flap: ['#FFFFFF', '#DCE7FF'], flapIn: ['#A9C4FF', '#7FA3F5'],
      inside: ['#1C57E8', '#0A2AB0'], app: ['#62F2FF', '#1480FF'], appRim: 'rgba(255,255,255,.85)',
      spark: '#FFFFFF', ink: ['#8FB0FA', '#3E7BFF'], tileStroke: null, tileGlow: 'rgba(255,255,255,.28)', glow: '#17D4FF'
    };
    for (var k in o) r[k] = o[k]; return r;
  }
  var P = {
    light: mk({ tile: ['#22A0FF', '#0A1DEF'], shadow: '#001390' }),
    dark: mk({ tile: ['#171C2C', '#05070D'], tileGlow: 'rgba(80,130,255,.16)', shadow: '#000000' }),
    iosLight: mk({ tile: ['#FFFFFF', '#EDF2FF'], tileGlow: 'rgba(255,255,255,0)', tileStroke: 'rgba(40,70,160,.10)', shadow: '#1B3FBF',
      box: ['#FFFFFF', '#BFD2FB'], flap: ['#F4F8FF', '#CBDAFB'], spark: '#7FA6F7', appRim: 'rgba(255,255,255,.9)' }),
    iosDark: mk({ tile: ['#2B3245', '#0F131E'], tileGlow: 'rgba(255,255,255,.07)', tileStroke: 'rgba(255,255,255,.16)', shadow: '#000000' }),
    glyph: mk({ tile: null, shadow: '#0A2BB0', box: ['#FFFFFF', '#BFD2FB'], spark: '#5FA0FF' }),
    glyphDark: mk({ tile: null, shadow: '#000000' }),
    /* Material 3 expressive sage, used when the app theme is "material" */
    material: mk({ tile: ['#7FA655', '#3F5E25'], shadow: '#20350F',
      box: ['#FFFFFF', '#D3E4BD'], flap: ['#FFFFFF', '#E4EFD6'], flapIn: ['#B4CF93', '#86AB5C'],
      inside: ['#4C6B2F', '#2B4416'], ink: ['#9CC174', '#4C6B2F'], app: ['#D2F79A', '#5E8E32'], glow: '#B6E86C' })
  };

  /* smooth "continuous corner" squircle path on a 512 grid (superellipse, n = 5) */
  function squircle(n) {
    var pts = [], N = 160, i, t, c, s, x, y, e = 2 / n;
    for (i = 0; i < N; i++) {
      t = i / N * Math.PI * 2; c = Math.cos(t); s = Math.sin(t);
      x = 256 + 256 * (c < 0 ? -1 : 1) * Math.pow(Math.abs(c), e);
      y = 256 + 256 * (s < 0 ? -1 : 1) * Math.pow(Math.abs(s), e);
      pts.push((i ? 'L' : 'M') + x.toFixed(1) + ' ' + y.toFixed(1));
    }
    return pts.join('') + 'Z';
  }
  var TILE = squircle(5);

  function star(cx, cy, r) {            /* soft 4-point sparkle */
    var k = r * 0.22;
    return 'M' + cx + ' ' + (cy - r) + 'Q' + (cx + k) + ' ' + (cy - k) + ' ' + (cx + r) + ' ' + cy +
      'Q' + (cx + k) + ' ' + (cy + k) + ' ' + cx + ' ' + (cy + r) +
      'Q' + (cx - k) + ' ' + (cy + k) + ' ' + (cx - r) + ' ' + cy +
      'Q' + (cx - k) + ' ' + (cy - k) + ' ' + cx + ' ' + (cy - r) + 'Z';
  }

  function svg(o) {
    o = o || {};
    var p = P[o.variant || 'light'], k, u = (o.uid || 'pm') + '-', a = !!o.anim, tile = o.tile !== false;
    if (o.palette) { p = JSON.parse(JSON.stringify(p)); for (k in o.palette) p[k] = o.palette[k]; }
    if (!p.tile) tile = false;
    var cl = function (n) { return a ? ' class="gl-' + n + '"' : ''; };
    var g = function (id, x1, y1, x2, y2, s0, s1) {
      return '<linearGradient id="' + u + id + '" x1="' + x1 + '" y1="' + y1 + '" x2="' + x2 + '" y2="' + y2 + '"><stop offset="0" stop-color="' + s0 + '"/><stop offset="1" stop-color="' + s1 + '"/></linearGradient>';
    };

    var defs = '<defs>' +
      (tile ? g('tile', 0.15, 0, 0.6, 1, p.tile[0], p.tile[1]) +
        '<radialGradient id="' + u + 'glow" cx="0.28" cy="0.12" r="0.75"><stop offset="0" stop-color="' + p.tileGlow + '"/><stop offset="1" stop-color="rgba(255,255,255,0)"/></radialGradient>' +
        '<clipPath id="' + u + 'tc"><path d="' + TILE + '"/></clipPath>' +
        '<linearGradient id="' + u + 'sh" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".5" stop-color="#fff" stop-opacity=".4"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>' : '') +
      g('box', 0, 0, 0.15, 1, p.box[0], p.box[1]) +
      g('flap', 0, 0, 0, 1, p.flap[0], p.flap[1]) +
      g('flapin', 0, 0, 0, 1, p.flapIn[0], p.flapIn[1]) +
      g('in', 0, 0, 0, 1, p.inside[0], p.inside[1]) +
      g('app', 0.1, 0, 0.5, 1, p.app[0], p.app[1]) +
      '<linearGradient id="' + u + 'gloss" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".55"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>' +
      '<radialGradient id="' + u + 'up" cx=".5" cy="1" r=".9"><stop offset="0" stop-color="' + p.glow + '" stop-opacity=".75"/><stop offset="1" stop-color="' + p.glow + '" stop-opacity="0"/></radialGradient>' +
      '<filter id="' + u + 'ds" x="-30%" y="-30%" width="160%" height="170%"><feDropShadow dx="0" dy="14" stdDeviation="13" flood-color="' + p.shadow + '" flood-opacity=".40"/></filter>' +
      '<filter id="' + u + 'ds2" x="-30%" y="-30%" width="160%" height="170%"><feDropShadow dx="0" dy="9" stdDeviation="8" flood-color="' + p.shadow + '" flood-opacity=".38"/></filter>' +
      '</defs>';

    /* rounded polygon: fill + same-paint stroke with round joins */
    var rp = function (pts, fill, w) {
      return '<path d="M' + pts.map(function (q) { return q.join(' '); }).join('L') + 'Z" fill="' + fill + '" stroke="' + fill + '" stroke-width="' + (w || 16) + '" stroke-linejoin="round"/>';
    };

    /* two app cards (app grid) fanned out behind the console tile, standing in the box */
    var card = function (cls, rot, cx, cy, glyph, n) {
      return '<g' + cl(cls) + ' style="' + (a ? '--i:' + n : '') + '"><g transform="translate(' + cx + ' ' + cy + ') rotate(' + rot + ')" filter="url(#' + u + 'ds2)">' +
        '<rect x="-60" y="-60" width="120" height="120" rx="34" fill="url(#' + u + 'flap)"/>' +
        '<rect x="-56" y="-56" width="112" height="112" rx="31" fill="none" stroke="#fff" stroke-opacity=".8" stroke-width="3"/>' + glyph + '</g></g>';
    };
    var gridG = '<g fill="' + p.ink[0] + '"><rect x="-32" y="-32" width="28" height="28" rx="9"/><rect x="4" y="-32" width="28" height="28" rx="9"/><rect x="-32" y="4" width="28" height="28" rx="9"/><rect x="4" y="4" width="28" height="28" rx="9" fill="' + p.ink[1] + '"/></g>';
    var flaps = card('cardL', -15, 128, 206, gridG, 0) + card('cardR', 15, 384, 206, gridG, 1);

    var opening = '<ellipse cx="256" cy="268" rx="136" ry="36" fill="url(#' + u + 'in)"/>' +
      '<ellipse cx="256" cy="268" rx="136" ry="36" fill="url(#' + u + 'up)"/>';

    /* the app tile rising out of the box (clipped by the front wall) */
    var app = '<g' + cl('app') + '><g transform="translate(256 188) rotate(-7)" filter="url(#' + u + 'ds2)">' +
      '<rect x="-88" y="-88" width="176" height="176" rx="46" fill="url(#' + u + 'app)"/>' +
      '<rect x="-84" y="-84" width="168" height="168" rx="42" fill="none" stroke="' + p.appRim + '" stroke-width="5" opacity=".7"/>' +
      '<rect x="-80" y="-82" width="160" height="78" rx="38" fill="url(#' + u + 'gloss)"/>' +
      '<g fill="none" stroke="#fff" stroke-width="24" stroke-linecap="round" stroke-linejoin="round">' +
        '<path d="M-44 -48L-12 -16L-44 16"/><path d="M8 20H50"/></g></g></g>';

    var front = '<g' + cl('box') + ' filter="url(#' + u + 'ds)">' +
      '<path d="M112 270Q256 340 400 270L386 396Q383 434 346 434H166Q129 434 126 396Z" fill="url(#' + u + 'box)" stroke="url(#' + u + 'box)" stroke-width="8" stroke-linejoin="round"/>' +
      '<path d="M222 304Q256 312 290 304V372Q256 380 222 372Z" fill="url(#' + u + 'flapin)" opacity=".55" stroke="url(#' + u + 'flapin)" stroke-width="10" stroke-linejoin="round"/>' +
      '<path d="M118 272Q256 338 394 272" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round" opacity=".85"/></g>';

    var sp = '<g fill="' + p.spark + '">' +
      '<path' + cl('spark') + ' style="' + (a ? '--i:0' : '') + '" d="' + star(414, 94, 30) + '"/>' +
      '<path' + cl('spark') + ' style="' + (a ? '--i:1' : '') + '" d="' + star(454, 150, 15) + '" opacity=".8"/>' +
      '<path' + cl('spark') + ' style="' + (a ? '--i:2' : '') + '" d="' + star(92, 96, 17) + '" opacity=".85"/></g>';

    var glyph = '<g transform="translate(256 256) scale(' + (o.scale || 1.04) + ') translate(-256 -270)">' +
      flaps + opening + app + front + sp + '</g>';

    var bg = '';
    if (tile) {
      bg = '<path d="' + TILE + '" fill="url(#' + u + 'tile)"' + cl('tile') + '/>' +
        '<path d="' + TILE + '" fill="url(#' + u + 'glow)"/>' +
        (p.tileStroke ? '<path d="' + TILE + '" fill="none" stroke="' + p.tileStroke + '" stroke-width="3"/>' : '');
    }
    var shine = (tile && a) ? '<g clip-path="url(#' + u + 'tc)"><rect class="gl-shine" x="0" y="-40" width="170" height="600" fill="url(#' + u + 'sh)"/></g>' : '';

    return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" aria-hidden="true">' + defs + bg + glyph + shine + '</svg>';
  }

  root.PMLogo = { svg: svg, palettes: P, tilePath: TILE };
})(typeof window !== 'undefined' ? window : this);

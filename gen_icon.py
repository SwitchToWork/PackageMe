#!/usr/bin/env python3
"""Generate the PackageMe launcher icons from the single vector source assets/www/pm-logo.js.

Needs Python Playwright + Chromium (only used to rasterise the SVG; nothing is sent anywhere):
    pip install playwright && playwright install chromium

Writes:
    res/mipmap-*/ic_launcher.png      legacy squircle launcher icons
    assets/www/logo.png               512px squircle used inside the web UI
    icon/*.png / *.svg                master artwork: light, dark, iOS light, iOS dark, transparent glyph
"""
import os, sys
from playwright.sync_api import sync_playwright

BASE = os.path.dirname(os.path.abspath(__file__))
JS = os.path.join(BASE, 'assets', 'www', 'pm-logo.js')
MASTER = [('light', 'packageme-icon-light'), ('dark', 'packageme-icon-dark'),
          ('iosLight', 'packageme-icon-ios-light'), ('iosDark', 'packageme-icon-ios-dark'),
          ('glyph', 'packageme-glyph'), ('glyphDark', 'packageme-glyph-dark')]
DENS = [(48, 'mdpi'), (72, 'hdpi'), (96, 'xhdpi'), (144, 'xxhdpi'), (192, 'xxxhdpi')]

def main():
    out = os.path.join(BASE, 'icon'); os.makedirs(out, exist_ok=True)
    with sync_playwright() as pw:
        b = pw.chromium.launch(); pg = b.new_page(viewport={'width': 1024, 'height': 1024})
        pg.set_content('<html><body style="margin:0;background:transparent"><div id="s"></div></body></html>')
        pg.add_script_tag(path=JS)

        def render(variant, size, path):
            svg = pg.evaluate('v=>PMLogo.svg({variant:v,uid:"r"})', variant)
            pg.set_viewport_size({'width': size, 'height': size})
            pg.evaluate('''([s,z])=>{const e=document.getElementById('s');e.innerHTML=s;const v=e.firstChild;v.setAttribute('width',z);v.setAttribute('height',z);v.style.display='block'}''', [svg, size])
            pg.locator('#s').screenshot(path=path, omit_background=True)

        for v, name in MASTER:
            render(v, 1024, os.path.join(out, name + '.png'))
            open(os.path.join(out, name + '.svg'), 'w').write(pg.evaluate('v=>PMLogo.svg({variant:v,uid:"m"})', v))
        for px, d in DENS:
            dst = os.path.join(BASE, 'res', 'mipmap-' + d); os.makedirs(dst, exist_ok=True)
            render('light', px, os.path.join(dst, 'ic_launcher.png'))
        render('light', 512, os.path.join(BASE, 'assets', 'www', 'logo.png'))
        b.close()
    print('icons written')

if __name__ == '__main__':
    sys.exit(main())

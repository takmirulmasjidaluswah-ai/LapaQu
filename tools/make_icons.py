#!/usr/bin/env python3
"""Membuat ikon peluncur Android dari logo aplikasi. Logo diperkecil menjadi 60 persen dari kanvas ikon."""
import os, sys, io
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
UKURAN_LOGO = 0.60   # logo = 60% dari lebar/tinggi kanvas ikon

def baca_props():
    p = {}
    f = os.path.join(ROOT, 'lapaqu.properties')
    if os.path.exists(f):
        for baris in io.open(f, encoding='utf-8'):
            baris = baris.strip()
            if baris and not baris.startswith('#') and '=' in baris:
                k, v = baris.split('=', 1)
                p[k.strip()] = v.strip()
    return p

def pilih_logo():
    """Logo dari aplikasi (diunduh saat build) diutamakan, lalu logo.png di repositori."""
    for f in (os.path.join(ROOT, 'build', 'logo_app.png'), os.path.join(ROOT, 'logo.png')):
        if os.path.exists(f):
            try:
                im = Image.open(f).convert('RGBA')
                if im.width >= 16 and im.height >= 16:
                    return im, f
            except Exception as e:
                print('Logo tidak terbaca (%s): %s' % (f, e))
    raise SystemExit('Tidak ada logo.png. Letakkan logo.png di folder utama.')

def pangkas(im):
    """Buang tepi transparan agar ukuran 60% dihitung dari logo sebenarnya."""
    bb = im.split()[3].getbbox()
    return im.crop(bb) if bb else im

def warna_latar(im, pengaturan):
    if pengaturan and pengaturan.lower() != 'auto':
        h = pengaturan.lstrip('#')
        if len(h) == 6:
            return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)
    # auto: bila logo punya latar penuh (tanpa transparansi) pakai warna tepinya, selain itu putih
    a = im.split()[3]
    if a.getextrema()[0] >= 250:
        px = im.load(); w, h = im.size
        pts = [px[0, 0], px[w - 1, 0], px[0, h - 1], px[w - 1, h - 1]]
        r = sum(p[0] for p in pts) // 4; g = sum(p[1] for p in pts) // 4; b = sum(p[2] for p in pts) // 4
        return (r, g, b, 255)
    return (255, 255, 255, 255)

def tempel(kanvas, logo, persen=UKURAN_LOGO):
    s = int(round(kanvas.width * persen))
    k = s / max(logo.width, logo.height)
    lw, lh = max(1, round(logo.width * k)), max(1, round(logo.height * k))
    kecil = logo.resize((lw, lh), Image.LANCZOS)
    kanvas.alpha_composite(kecil, ((kanvas.width - lw) // 2, (kanvas.height - lh) // 2))
    return kanvas

def simpan(im, jalur):
    os.makedirs(os.path.dirname(jalur), exist_ok=True)
    im.save(jalur, 'PNG', optimize=True)

def main():
    props = baca_props()
    logo, sumber = pilih_logo()
    logo = pangkas(logo)
    latar = warna_latar(logo, props.get('warna_ikon', 'auto'))
    print('Sumber logo :', os.path.relpath(sumber, ROOT))
    print('Warna latar : #%02X%02X%02X' % latar[:3])
    print('Ukuran logo : %d%% dari kanvas ikon' % round(UKURAN_LOGO * 100))
    dens = {'mdpi': 1.0, 'hdpi': 1.5, 'xhdpi': 2.0, 'xxhdpi': 3.0, 'xxxhdpi': 4.0}
    for nama, sk in dens.items():
        d = os.path.join(RES, 'mipmap-' + nama)
        # ikon adaptif (Android 8+): lapisan depan transparan 108dp, logo 60%
        fg = Image.new('RGBA', (int(108 * sk), int(108 * sk)), (0, 0, 0, 0))
        simpan(tempel(fg, logo), os.path.join(d, 'ic_launcher_foreground.png'))
        # ikon lama (Android 7): kotak membulat dan bulat, logo 60%
        s = int(48 * sk)
        kotak = Image.new('RGBA', (s, s), (0, 0, 0, 0))
        m = Image.new('L', (s, s), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, s - 1, s - 1), radius=int(s * 0.22), fill=255)
        isi = Image.new('RGBA', (s, s), latar); kotak.paste(isi, (0, 0), m)
        simpan(tempel(kotak, logo), os.path.join(d, 'ic_launcher.png'))
        bulat = Image.new('RGBA', (s, s), (0, 0, 0, 0))
        m2 = Image.new('L', (s, s), 0); ImageDraw.Draw(m2).ellipse((0, 0, s - 1, s - 1), fill=255)
        bulat.paste(Image.new('RGBA', (s, s), latar), (0, 0), m2)
        simpan(tempel(bulat, logo), os.path.join(d, 'ic_launcher_round.png'))
    # warna latar ikon adaptif
    xml = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">#%02X%02X%02X</color>\n</resources>\n' % latar[:3]
    io.open(os.path.join(RES, 'values', 'ikon.xml'), 'w', encoding='utf-8').write(xml)
    # ikon kecil notifikasi (putih, dari bentuk logo)
    sil = Image.new('RGBA', (96, 96), (0, 0, 0, 0))
    kecil = tempel(Image.new('RGBA', (96, 96), (0, 0, 0, 0)), logo, 0.9)
    alfa = kecil.split()[3]
    putih = Image.new('RGBA', (96, 96), (255, 255, 255, 0)); putih.putalpha(alfa)
    for nama, sz in {'mdpi': 24, 'hdpi': 36, 'xhdpi': 48, 'xxhdpi': 72, 'xxxhdpi': 96}.items():
        simpan(putih.resize((sz, sz), Image.LANCZOS), os.path.join(RES, 'drawable-' + nama, 'ic_stat.png'))
    print('Ikon dibuat.')

if __name__ == '__main__':
    main()

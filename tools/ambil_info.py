#!/usr/bin/env python3
"""Mengambil nama, versi, dan logo dari aplikasi LapaQu (alamat /exec) agar APK memakai logo aplikasi yang sama."""
import os, io, json, base64, sys, urllib.request, urllib.error

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def props():
    p = {}
    f = os.path.join(ROOT, 'lapaqu.properties')
    for baris in io.open(f, encoding='utf-8'):
        baris = baris.strip()
        if baris and not baris.startswith('#') and '=' in baris:
            k, v = baris.split('=', 1)
            p[k.strip()] = v.strip()
    return p

def main():
    p = props()
    url = p.get('url', '').strip()
    os.makedirs(os.path.join(ROOT, 'build'), exist_ok=True)
    for f in ('info.json', 'logo_app.png'):
        j = os.path.join(ROOT, 'build', f)
        if os.path.exists(j):
            os.remove(j)
    if not url:
        print('Alamat aplikasi (url) belum diisi: memakai nama, versi, dan logo.png dari repositori.')
        return
    if p.get('ambil_dari_aplikasi', 'ya').lower() == 'tidak':
        print('ambil_dari_aplikasi=tidak: memakai pengaturan repositori.')
        return
    if not url.startswith('https://'):
        print('PERINGATAN: url harus diawali https://')
        return
    alamat = url + ('&' if '?' in url else '?') + 'aksi=info'
    try:
        req = urllib.request.Request(alamat, headers={'User-Agent': 'LapaQu-Build'})
        with urllib.request.urlopen(req, timeout=60) as r:
            data = json.loads(r.read().decode('utf-8'))
    except Exception as e:
        print('PERINGATAN: info aplikasi tidak dapat diambil (%s). Memakai logo.png dan nama dari repositori.' % e)
        return
    if not data.get('ok'):
        print('PERINGATAN: jawaban aplikasi tidak sesuai. Memakai pengaturan repositori.')
        return
    info = {'appNama': data.get('appNama') or p.get('nama', 'LapaQu Digital'), 'versi': data.get('versi') or p.get('versi', '1.0.0'), 'build': int(data.get('build') or p.get('build', '1') or 1)}
    json.dump(info, io.open(os.path.join(ROOT, 'build', 'info.json'), 'w', encoding='utf-8'), ensure_ascii=False)
    print('Nama aplikasi :', info['appNama'])
    print('Versi         : %s (build %s)' % (info['versi'], info['build']))
    logo = data.get('logo')
    if logo and logo.get('b64'):
        try:
            from PIL import Image
            im = Image.open(io.BytesIO(base64.b64decode(logo['b64']))).convert('RGBA')
            im.save(os.path.join(ROOT, 'build', 'logo_app.png'), 'PNG')
            print('Logo aplikasi : diunduh (%dx%d), dipakai untuk ikon APK' % im.size)
        except Exception as e:
            print('PERINGATAN: logo tidak dapat dibaca (%s). Memakai logo.png.' % e)
    else:
        print('Logo aplikasi belum diatur di pengaturan admin: memakai logo.png dari repositori.')

if __name__ == '__main__':
    main()

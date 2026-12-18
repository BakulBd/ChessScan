"""Assemble one signed release and an offline, copy-ready Play checklist.
Run after building the app, rendering store art and taking the named ADB screenshots.
Requires ImageMagick, Pillow and Markdown. No private signing material is copied.
"""
from html import escape
from PIL import Image
from markdown import markdown
import hashlib
import re
import shutil
import subprocess
import sys
import zipfile

from release import root, build, out, name as package_name, version, code, captures
play = out/'Google-Play'
art = play/'03-Graphics'
copy = play/'02-Listing'/'en-US'
setup = play/'04-Setup'
bundle = play/'01-Bundle'
for folder in (art, copy, setup, bundle):
    folder.mkdir(exist_ok=True, parents=True)

screens = {
    'Phone': ((1080,1920), [
        ('phone','Practice'),('smallHint','Board-scanner'),('smallMenu','Scan-controls'),
        ('smallWhy','Explanation'),('phoneReview','Game-review'),('phoneBot','Bot-practice')]),
    'Tablet-7-inch': ((1440,2560), [
        ('tab7','Practice'),('tab7Review','Game-review'),('tab7Bot','Bot-practice')]),
    'Tablet-10-inch': ((1440,2560), [
        ('tab10','Practice'),('tab10Review','Game-review'),('tab10Bot','Bot-practice')]),
    'Chromebook': ((2560,1440), [
        ('laptop','Practice'),('laptopReview','Game-review'),('laptopBot','Bot-practice')]),
    'Foldable': ((1800,1800), [
        ('fold','Square-practice'),('foldWide','Wide-inner'),('foldOuter','Outer-screen'),
        ('foldBot','Bot-practice'),('foldReview','Game-review')])
}

def check_image(path, size, kind='RGB'):
    with Image.open(path) as image:
        assert image.size==size and image.mode==kind and image.format=='PNG', path
        image.verify()
    assert path.stat().st_size <= (1024*1024 if kind=='RGBA' else 8*1024*1024), path

def export_screen(src, dest, size):
    source = captures/(src+'.png')
    subprocess.run(['convert',str(source),'-alpha','off','-strip','PNG24:'+str(dest)],check=True)
    check_image(dest,size)

def write(dest, value):
    dest.write_text(value.strip()+'\n', encoding='utf-8')

def sha(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream,'sha256').hexdigest()

subprocess.run([sys.executable, str(root/'publishing/overlay.py')],check=True)
aab=package_name+'.aab'
shutil.copyfile(build/'apk'/aab,bundle/aab)
for src, name, size, mode in [('icon','App-icon',(512,512),'RGBA'),('feature','Feature-graphic',(1024,500),'RGB')]:
    path=art/(name+'.png')
    shutil.copyfile(build/'store'/(src+'.png'),path)
    check_image(path,size,mode)

gallery=''
for label,(size,items) in screens.items():
    folder=art/label
    folder.mkdir(exist_ok=True)
    assert 3<=len(items)<=8
    cards=[]
    for n,(src,title) in enumerate(items,1):
        dest=folder/f'{n:02}-{title}.png'
        dimensions={'foldWide':(1920,1440),'foldOuter':(1200,1920)}.get(src,size)
        export_screen(src,dest,dimensions)
        url=dest.relative_to(play)
        cards.append(f'<a href="{url}"><img loading="lazy" alt="{title}" src="{url}">{n} · {title.replace("-"," ")}</a>')
    format_label='Square, wide inner and outer displays' if label=='Foldable' else f'{size[0]} × {size[1]}'
    gallery+=f'<h3>{label.replace("-"," ")} · {format_label}</h3><div class="grid">{"".join(cards)}</div>'
def sections(path):
    return dict(h.split('\n',1) for h in re.split('^## ',path.read_text(),flags=re.M)[1:])

listing=sections(root/'store/LISTING.md')
fields=''
for n,(name,limit) in enumerate([('App name',30),('Short description',80),('Full description',4000),('Release notes',500)],1):
    value=listing[name].strip()
    assert 0<len(value)<=limit
    write(copy/f'{n:02}-{name.replace(" ","-")}.txt',value)
    fields+=f'<article><button onclick="copyField(this)">Copy</button><h3>{name} · {len(value)} / {limit}</h3><pre>{escape(value)}</pre></article>'
for name in ['PLAY-CONSOLE.md','LISTING.md']:
    shutil.copyfile(root/'store'/name,setup/name)
for name in ['PRIVACY.md','SECURITY.md']:
    shutil.copyfile(root.parent/name,setup/name)
write(setup/'Contact-and-links.txt',"""ChessScan: Move Analyzer
Bakul Ahmed
that.bakul@gmail.com
https://bakul.tech/
https://github.com/BakulBd/ChessScan/blob/main/PRIVACY.md
https://github.com/BakulBd/ChessScan/blob/main/SECURITY.md

Created by Benozir Ahmed Hridoy.""")

answers=sections(setup/'PLAY-CONSOLE.md')
items=''
for title,value in answers.items():
    text=markdown(value, extensions=['sane_lists'])
    text=re.sub(r'(?<!["(])(https://(?:github.com/BakulBd/ChessScan/blob/main/\w+.md|bakul.tech/))',r'<a href="\1">\1</a>',text)
    items+=f'<details><summary>{escape(title)}</summary>{text}</details>'
play_page='''<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>ChessScan · Google Play release @version@</title>
<style>
*{box-sizing:border-box}body{margin:auto;padding:24px 5%;max-width:1160px;background:#0d191e;color:#f4f8f6;font:16px/1.55 system-ui;overflow-wrap:anywhere}
header,nav{display:flex;align-items:center;gap:20px;flex-wrap:wrap}header img{border-radius:19px}
h1,h2,h3,p{margin:8px 0}h2{margin-top:34px}h3{font-size:17px}
span{color:#a8bbc1;font-size:14px}a,summary{color:#60e5b4}nav{margin:18px 0}summary{cursor:pointer;font-weight:600}
details,article{border-radius:14px;margin:8px 0;background:#162930;padding:14px 18px}
button{float:right;border:0;background:#60e5b4;color:#08271e;font:bold 14px system-ui;padding:9px 14px;border-radius:9px;cursor:pointer}
pre{white-space:pre-wrap;font:inherit;color:#d6e5e5;clear:both}
.grid{display:flex;gap:14px;overflow:auto;padding-bottom:14px;margin-bottom:15px}
.grid a{flex:none;text-decoration:none;font-size:13px}
.grid img{display:block;height:240px;max-width:78vw;object-fit:contain;margin-bottom:6px}
.banner{width:min(100%,600px);border-radius:12px}li{margin-bottom:8px}
</style>
<header><img alt="ChessScan knight" width="72" height="72" src="03-Graphics/App-icon.png">
<div><h1>ChessScan: Move Analyzer</h1><span>Version @version@ (@code@) · app.boardlight · English (US)</span></div></header>
<nav><a href="#setup">Console answers</a><a href="#listing">Listing</a><a href="#graphics">Graphics</a>
<a href="https://play.google.com/console/">Open Play Console ↗</a></nav>
<article><h3>Ready for publisher review</h3>
<p>Check the account, package name and upload key. Submit the <a href="01-Bundle/ChessScan-Move-Analyzer-@version@.aab">signed Play bundle</a> to internal testing first. The ZIP is for transport. Extract it before uploading the individual files.</p>
<p>This build includes screen sharing and optional public game checks. Review the updated privacy, data safety, foreground service and Families declarations. No declaration has been filed. Confirm the age groups, trader status, privacy details and rating questionnaire in Console.</p></article>
<h2 id="setup">Console answers</h2>'''+items+'''
<h2 id="listing">Listing copy</h2>'''+fields+'''
<h2 id="graphics">Graphics</h2><p><a href="03-Graphics/App-icon.png">App icon · 512 × 512</a> &nbsp; <a href="03-Graphics/Feature-graphic.png">Feature graphic · 1024 × 500</a></p>
<img class="banner" alt="ChessScan feature graphic" src="03-Graphics/Feature-graphic.png">
<p>Choose the numbered PNGs in each device folder. These are captures from Android using simulated display sizes. Use optional device categories only when Console offers them.</p>'''+gallery+'''
<p>Created by Benozir Ahmed Hridoy · Support from Bakul Ahmed at <a href="mailto:that.bakul@gmail.com">that.bakul@gmail.com</a></p>
<script>
async function copyField(button){
 const pre=button.parentElement.querySelector('pre');
 try{await navigator.clipboard.writeText(pre.textContent);button.textContent='Copied'}
 catch(e){const range=document.createRange();range.selectNodeContents(pre);const selection=getSelection();selection.removeAllRanges();selection.addRange(range);button.textContent='Use Ctrl/Cmd+C'}
 setTimeout(()=>button.textContent='Copy',3500)
}
</script></html>'''
write(play/'START-HERE.html',play_page.replace('@version@',version).replace('@code@',code))
write(out/'START-HERE.txt',f"""ChessScan: Move Analyzer {version}
Install {package_name}.apk. Open START-HERE.html for the illustrated guide.
Open Google-Play/START-HERE.html for the store listing and draft declarations.
The store bundle and test APK contain the same features. This package is for review. No submission has been made.
The separate previous Overlay app has its own data. Keep it if you still need those saved reviews.""")
with zipfile.ZipFile(out/f'ChessScan-Play-Submission-{version}.zip','w',zipfile.ZIP_DEFLATED) as archive:
    for f in sorted(play.rglob('*')):
        if f.is_file():
            assert f.suffix in {'.aab','.md','.html','.png','.txt'},f
            archive.write(f,f.relative_to(out),compress_type=zipfile.ZIP_STORED if f.suffix=='.aab' else zipfile.ZIP_DEFLATED)
write(out/'SHA256SUMS', '\n'.join(f'{sha(f)}  {f.relative_to(out)}' for f in sorted(out.rglob('*')) if f.is_file() and f.name!='SHA256SUMS'))
print(out, sum(len(x[1]) for x in screens.values()), 'Play screenshots')

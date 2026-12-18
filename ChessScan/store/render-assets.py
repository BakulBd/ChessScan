"""Export the Android vector logo and feature art."""
from pathlib import Path
from xml.etree import ElementTree
import subprocess
import cairosvg

root = Path(__file__).resolve().parent.parent
out = root / 'build/store'
out.mkdir(exist_ok=True, parents=True)
vector = ElementTree.parse(root / 'app/src/main/res/drawable/logo.xml')
ns = '{http://schemas.android.com/apk/res/android}'
paths = []
for node in vector.findall('path'):
    d, fill, line, width = [node.attrib[ns+s] for s in ('pathData','fillColor','strokeColor','strokeWidth')]
    if fill == '#00000000':
        fill = 'none'
    paths.append(f'<path d="{d}" fill="{fill}" stroke="{line}" stroke-width="{width}"/>')
knight = ''.join(paths[1:])

def art(name, viewbox, width, height, body, fmt):
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{viewbox}" stroke-linejoin="round" stroke-linecap="round">{body}</svg>'
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=width, output_height=height)
    path = out / (name+'.png')
    subprocess.run(['convert','png:-','-strip',fmt+':'+str(path)],input=png,check=True)
    return path

icon = art('icon','0 0 48 48',512,512,paths[0]+'<g transform="translate(4.32 4.32) scale(.82)">'+knight+'</g>','PNG32')
squares = ''.join(f'<rect x="{x*108}" y="{y*108}" width="108" height="108" fill="{("#25444A" if (x+y)%2 else "#193338")}"/>' for x in range(6) for y in range(8))
feature = art('feature','0 0 1024 500',1024,500,f"""
<defs>
  <linearGradient id="veil">
    <stop offset="0.48" stop-color="#0D191E"/>
    <stop offset="0.73" stop-color="#0D191E" stop-opacity=".08"/>
    <stop offset="1" stop-color="#0D191E" stop-opacity="0"/>
  </linearGradient>
</defs>
<rect width="1024" height="500" fill="#0D191E"/>
<g transform="translate(470 -122) rotate(-12 300 340)">
  {squares}
  <rect x="216" y="216" width="216" height="216" rx="22" fill="#60E5B4"/>
  <g transform="translate(232 232) scale(3.84)">{knight}</g>
  <g fill="none" stroke="#60E5B4" stroke-width="5">
    <circle cx="162" cy="486" r="18"/><path d="M182 486 H486 V186 M466 206 L486 186 L506 206"/>
  </g>
</g>
<rect width="1024" height="500" fill="url(#veil)"/>
<g font-family="Lato">
  <text x="73" y="249" font-weight="bold" font-size="92" fill="#F4F8F6">ChessScan</text>
  <text x="77" y="314" font-size="37" fill="#60E5B4">Explore the next move</text>
</g>""",'PNG24')

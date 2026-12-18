"""Test data only. Render private fixtures from our vector pieces and python-chess SVGs."""
from pathlib import Path
from io import BytesIO
import xml.etree.ElementTree as ET
import chess, chess.svg, cairosvg
from PIL import Image, ImageDraw
from functools import lru_cache
root=Path(__file__).resolve().parent.parent
dest=root/'build/fixtures'
dest.mkdir(parents=True,exist_ok=True)

@lru_cache(None)
def piece(symbol,size,style):
    if style=='svg':
        data=chess.svg.piece(chess.Piece.from_symbol(symbol),size=size)
    else:
        xml=root/('app/src/main/res/drawable/'+('b' if symbol.islower() else 'w')+symbol.lower()+'.xml')
        data='<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48">'
        for path in ET.parse(xml).getroot():
            a={n.split('}')[-1]:v for n,v in path.attrib.items()}
            color=a['fillColor'].replace('#00000000','none')
            data+=f'<path d="{a["pathData"]}" fill="{color}" stroke="{a["strokeColor"]}" stroke-width="{a["strokeWidth"]}" stroke-linecap="round" stroke-linejoin="round"/>'
        data+='</svg>'
    return Image.open(BytesIO(cairosvg.svg2png(bytestring=data.encode(),output_width=size,output_height=size))).convert('RGBA')


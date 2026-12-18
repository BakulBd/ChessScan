"""Render only synthetic training examples. No device images or screen captures are used."""
from fixtures import Image, ImageDraw, piece, dest
types="KQRBNPkqrbnp"
for style in ("own","svg"):
    for scale in (80,91,100,107):
        cell=96
        bitmap=Image.new("RGBA",(cell*8,cell*8))
        pen=ImageDraw.Draw(bitmap)
        for k,pc in enumerate(types):
            for parity,color in enumerate(("#f0edcf","#769359")):
                i=2*k+parity
                x=(i%8)*cell;y=(i//8)*cell
                size=round(cell*scale/100)
                layer=Image.new("RGBA",(cell,cell),color)
                layer.alpha_composite(piece(pc,size,style),((cell-size)//2,)*2)
                bitmap.paste(layer,(x,y))
        bitmap.save(dest/("train-%s-%d.png"%(style,scale)))

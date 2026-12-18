from pathlib import Path
from fixtures import chess,Image,ImageDraw,piece,dest

def render(b,theme,flipped,offset):
    style,light,dark,width=theme
    image=Image.new('RGBA',(width+53,width+91),'#111820')
    painter=ImageDraw.Draw(image)
    focus=[] if not b.move_stack else [b.peek().from_square,b.peek().to_square]
    for i in range(64):
        f=i%8;r=i//8
        sq=i^56 if not flipped else i^7
        x=round(f*width/8)+17; y=round(r*width/8)+39
        right=round((f+1)*width/8)+17; bottom=round((r+1)*width/8)+39
        bg=dark if (f+r)%2 else light
        if sq in focus:bg='#c9be60' if (f+r)%2 else '#f6f79a'
        painter.rectangle((x,y,right-1,bottom-1),fill=bg)
        pc=b.piece_at(sq)
        if pc:
            size=round((right-x)*(.94 if style=='own' else 1))
            tile=piece(pc.symbol(),size,style)
            image.alpha_composite(tile,(x+(right-x-size)//2,y+(bottom-y-size)//2))
        if not f:painter.text((x+1,y+1),str(chess.square_rank(sq)+1),fill=light if (f+r)%2 else dark)
    image.save(dest/(str(index[0])+'.png'))
    flat=''.join(b.piece_at(i^56).symbol() if b.piece_at(i^56) else '.' for i in range(64))
    records.append(f'{index[0]} {width} {int(flipped)} {int(not b.move_stack)} {flat} {offset}')
    index[0]+=1

records=[];index=[0]
for theme in [('own','#e4ede1','#71968c',648),('svg','#eeeed2','#769656',1080),('svg','#f0d9b5','#b58863',727),('own','#b6cfe0','#5282a4',963)]:
    for flip in (False,True):
        game=chess.Board()
        render(game,theme,flip,0)
        for move in ['e4','e5','Nf3','Nc6','Bb5','a6','Bxc6','dxc6','O-O','Qd6','d4','exd4']:
            game.push_san(move);render(game,theme,flip,0)
        render(game,theme,flip,2)
(dest/'labels.txt').write_text('\n'.join(records))

# Cold start from a still, never passing a starting diagram to recognition.
# Play different openings and middlegames with captures, checks and castling.
games=[
    "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O h3 Nb8 d4 Nbd7 c4 c6 Nc3 Bb7 a3 Re8 Ba2 Bf8 b4 exd4 Nxd4 Ne5 cxb5 axb5 f4 Nc4 Bxc4 bxc4",
    "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 h6 Bh4 b6 cxd5 Nxd5 Bxe7 Qxe7 Nxd5 exd5 Rc1 Be6 Qa4 c5 Qa3 Rc8 Bb5 a6 O-O Ra7 Be2 Nd7 dxc5 bxc5",
    "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e6 f3 b5 Qd2 Nbd7 g4 h6 O-O-O Bb7 h4 b4 Na4 Qa5 b3 d5 g5 hxg5 Bxg5 Rc8"
]
records.clear()
for j,line in enumerate(games):
    b=chess.Board()
    for num,move in enumerate(line.split(),1):
        b.push_san(move)
        if num not in (15,20,24,25,29,30,33,36,38):continue
        for flipped in (True,False):
            theme=[('own','#d6eae9','#427968',691),('svg','#e8e6c7','#6b9652',881),('svg','#f3e1c0','#ba8662',657)][j]
            render(b,theme,flipped,0)
            records[-1]+=' '+('w' if b.turn else 'b')
(dest/'mid.txt').write_text(chr(10).join(records))

# A confirmed position, followed by one or two special moves. Keep the original
# FEN so that the Java reader must preserve the actual rights and counters.
records.clear()
pairs=[]
for j,(fen,moves) in enumerate([
    ("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 5 21", "e1g1 e8c8"),
    ("7k/3p4/8/4P3/8/8/8/7K b - - 0 20", "d7d5 e5d6"),
    ("7k/8/8/8/4p3/8/3P4/7K w - - 0 20", "d2d4 e4d3"),
    ("7k/1P6/8/8/8/8/8/7K w - - 0 37", "b7b8n"),
    ("7k/8/8/8/8/8/1p6/7K b - - 0 37", "b2b1q"),
    ("r6k/1P6/8/8/8/8/8/7K w - - 0 37", "b7a8r"),
    ("7k/6p1/8/8/8/8/8/K7 b - - 4 38", "g7g5"),
    ("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "h5f7"),
    ("7k/4P3/8/8/8/8/8/K7 w - - 0 12","e7e8b"),
]):
    for flip in (False,True):
        b=chess.Board(fen)
        start=index[0]
        theme=('svg' if j%2 else 'own','#e8e6c7','#6b9652',529)
        render(b,theme,flip,0)
        for move in moves.split():
            b.push_uci(move)
            target=index[0]
            render(b,theme,flip,0)
            pairs.append(f'{start}|{target}|{int(flip)}|{fen}|{b.fen(en_passant="fen")}')
(dest/'pairs.txt').write_text('\n'.join(pairs))

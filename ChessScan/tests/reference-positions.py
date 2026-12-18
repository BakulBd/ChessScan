"""Deterministically exercise openings, captures and endgames from legal random games."""
import random, chess
rng=random.Random(51)
for game in range(36):
    b=chess.Board()
    last=''
    for ply in range(125):
        moves=list(b.legal_moves)
        print(b.fen(en_passant='fen')+'|'+' '.join(sorted(m.uci() for m in moves))+'|'+last)
        if not moves: break
        captures=[m for m in moves if b.is_capture(m)]
        move=rng.choice(captures if captures and rng.random()<0.25 else moves)
        last=move.uci();b.push(move)

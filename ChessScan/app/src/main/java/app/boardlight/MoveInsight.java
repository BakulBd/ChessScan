package app.boardlight;

/** Describe a concrete effect of a legal suggestion, independent of its source. */
final class MoveInsight {
    static String explain(Position p,String move){
        if(move.isEmpty())return "";
        Position next=p.play(move);
        if(next==null)return "";
        int from=Position.index(move.substring(0,2)),to=Position.index(move.substring(2,4));
        char piece=Character.toUpperCase(p.b[from]);
        if(next.check(next.white) && next.legal().isEmpty())return "Checkmate";
        if(move.length()==5)return "Promotes to "+pieceName(next.b[to]);
        if(piece=='K' && Math.abs(to-from)==2)return to>from?"Castles kingside":"Castles queenside";
        if(piece=='P' && to==p.ep)return "Captures en passant";
        if(next.check(next.white))return "Gives check";
        if(p.b[to]!='.')return "Takes the "+pieceName(p.b[to]);
        if(p.check(p.white))return "Gets out of check";
        if(p.attacked(from,!p.white) && !next.attacked(to,!p.white))return "Escapes attack";
        for(char target:new char[]{'Q','R','B','N','P'}){
            for(int i=0;i<64;i++){
                if(!Position.own(p.b[i],!p.white) || Character.toUpperCase(p.b[i])!=target)continue;
                if(!p.attacked(i,p.white) && next.attacked(i,p.white))
                    return "Attacks the "+pieceName(target);
            }
        }
        if((piece=='N' || piece=='B') && from/8==(p.white?7:0) && to/8!=from/8)
            return piece=='N'?"Develops the knight":"Develops the bishop";
        if((to%8==3 || to%8==4) && (to/8==3 || to/8==4))return "Occupies the center";
        if(piece=='P')return "Advances a pawn";
        for(int i=0;i<64;i++)if(i!=to && !p.attacked(i,p.white) && next.attacked(i,p.white) &&
            Position.own(p.b[i],p.white) && p.attacked(i,!p.white))return "Defends "+Position.square(i);
        for(int i:new int[]{27,28,35,36})if(!p.attacked(i,p.white) && next.attacked(i,p.white))
            return "Controls "+Position.square(i);
        return piece=='K'?"Repositions the king":"Repositions the "+pieceName(piece);
    }
    private static String pieceName(char piece){
        return new String[]{"king","queen","rook","bishop","knight","pawn"}[Position.TYPES.indexOf(piece)%6];
    }
}

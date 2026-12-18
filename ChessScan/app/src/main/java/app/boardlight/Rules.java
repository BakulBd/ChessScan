package app.boardlight;
import java.util.*;
final class Rules {
    static String repetitionKey(Position p){
        String[] f=p.fen().split(" ");
        String ep="-";
        if(p.ep!=-1)for(Position q:p.legal())if(Pgn.to(q)==p.ep && Character.toUpperCase(p.b[Pgn.from(q)])=='P'){ep=f[3];break;}
        return f[0]+" "+f[1]+" "+f[2]+" "+ep;
    }
    static boolean insufficient(Position p){
        int minor=0,knights=0,colors=0;
        for(int i=0;i<64;i++)switch(Character.toUpperCase(p.b[i])){
            case 'P':case 'R':case 'Q':return false;
            case 'N':minor++;knights++;break;
            case 'B':minor++;colors|=1<<((i+i/8)&1);break;
        }
        return minor<=1||knights==0&&colors!=3;
    }
    static String draw(List<Position> game,int index){
        Position p=game.get(index);
        if(insufficient(p))return "Insufficient material";
        if(p.half>=100)return "50-move rule";
        if(p.half>=8){
            String key=repetitionKey(p);int count=1;
            for(int i=index-2;i>=Math.max(0,index-p.half);i-=2)
                if(repetitionKey(game.get(i)).equals(key)&&++count==3)return "Threefold repetition";
        }
        return null;
    }
}

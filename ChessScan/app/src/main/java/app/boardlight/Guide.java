package app.boardlight;

import java.util.*;

/** Explanations use legal positions from the two engine continuations. All scores face the mover. */
final class Guide {
    static final String[] NAMES={"Close","Inaccuracy","Mistake","Blunder"};
    static String side(boolean white){return white?"White":"Black";}
    static String type(char c){
        switch(Character.toUpperCase(c)){
            case 'K':return "king";case 'Q':return "queen";case 'R':return "rook";
            case 'B':return "bishop";case 'N':return "knight";default:return "pawn";
        }
    }
    static int value(char c){
        switch(Character.toUpperCase(c)){
            case 'Q':return 9;case 'R':return 5;case 'B':case 'N':return 3;case 'P':return 1;default:return 0;
        }
    }
    static int material(Position p,boolean side){
        int total=0;
        for(char pc:p.b)total+=(Position.own(pc,side)?1:-1)*value(pc);
        return total;
    }
    static boolean mate(int score){return Math.abs(score)>90000;}
    static String score(int v){
        if(mate(v))return (v<0?"−":"+")+"M"+(Stockfish.MATE-Math.abs(v));
        if(v==0)return "0.00";
        return String.format(Locale.US,"%+.2f",v/100.0);
    }
    static String points(int loss){return String.format(Locale.US,"%.2f",loss/100.0);}
    static final class Grade {
        final int rank,loss,before,after;
        final boolean top;
        final String name;
        Grade(String played,Stockfish.Result a,Stockfish.Result b){
            top=played.equals(a.move);before=a.score;after=-b.score;
            loss=top?0:Math.max(0,before-after);
            int r=0;
            if(!top && before>after){
                if(before<-90000)r=0;
                else if(after<-90000)r=3;
                else if(before>90000)r=after>90000?0:after>250?1:after>=-50?2:3;
                else r=loss>=200?3:loss>=100?2:loss>=50?1:0;
            }
            rank=r;
            name=top?"Best":before>90000 && after<90001 && !top?"Missed mate":NAMES[r];
        }
    }
    static final class Path {
        final ArrayList<Position> positions=new ArrayList<>();
        final ArrayList<String> names=new ArrayList<>();
        Path(Position base,String moves){
            positions.add(base);
            for(String u:moves.trim().split(" +")){
                if(u.length()<4||names.size()>=8)break;
                Position p=last(),q=p.play(u);
                if(q==null)break;
                names.add(Pgn.san(p,q));positions.add(q);
            }
        }
        Position last(){return positions.get(positions.size()-1);}
        String text(int count){
            StringBuilder out=new StringBuilder();
            for(int i=0;i<Math.min(count,names.size());i++){
                Position p=positions.get(i);if(i>0)out.append(" ");
                if(i==0||p.white)out.append(Pgn.prefix(p));
                out.append(names.get(i));
            }
            return out.toString();
        }
    }
    static String joining(List<String> names){
        if(names.size()==1)return names.get(0);
        return names.get(0)+" and "+names.get(1);
    }
    // Geometric attack map for the moved piece alone, with all intervening blockers present.
    static boolean hits(Position p,int src,int dst){
        if(src==dst)return false;
        char pc=p.b[src];int dr=dst/8-src/8,df=dst%8-src%8,ar=Math.abs(dr),af=Math.abs(df);
        switch(Character.toUpperCase(pc)){
            case 'N':return af*ar==2;
            case 'K':return Math.max(af,ar)==1;
            case 'P':return af==1 && dr==(pc=='P'?-1:1);
            case 'R':if(ar!=0&&af!=0)return false;break;
            case 'B':if(ar!=af)return false;break;
            case 'Q':if(ar!=af&&ar!=0&&af!=0)return false;break;
            default:return false;
        }
        int step=Integer.signum(dr)*8+Integer.signum(df);
        for(int i=src+step;i!=dst;i+=step)if(p.b[i]!='.')return false;
        return true;
    }
    static String sq(int i){return Position.square(i);}
    static String target(Position p,int i){return "the "+type(p.b[i])+" on "+sq(i);}
    static int king(Position p,boolean white){return new String(p.b).indexOf(white?'K':'k');}
    static String checkLine(Position q){
        int k=king(q,q.white);
        for(int i=0;i<64;i++){
            if(!Position.own(q.b[i],!q.white)||!hits(q,i,k)||"RBQ".indexOf(Character.toUpperCase(q.b[i]))<0)continue;
            int dr=k/8-i/8,df=k%8-i%8;
            if(Math.max(Math.abs(dr),Math.abs(df))<2)continue;
            int step=8*Integer.signum(dr)+Integer.signum(df);
            StringBuilder path=new StringBuilder(sq(i));
            for(int j=i+step;j!=k;j+=step)path.append(" → ").append(sq(j));
            return " The "+type(q.b[i])+" checks along "+path+" → "+sq(k)+".";
        }
        return "";
    }
    // Is there one opposing piece between the slider and the king?
    static String pin(Position q,int src){
        if("RBQ".indexOf(Character.toUpperCase(q.b[src]))<0)return "";
        int k=king(q,q.white),dr=k/8-src/8,df=k%8-src%8;
        if(dr!=0&&df!=0&&Math.abs(dr)!=Math.abs(df))return "";
        int step=8*Integer.signum(dr)+Integer.signum(df),block=-1;
        for(int j=src+step;j!=k;j+=step)if(q.b[j]!='.'){
            if(block>=0||!Position.own(q.b[j],q.white))return "";
            block=j;
        }
        if(block<0||!hits(q,src,block))return "";
        return " It pins "+target(q,block)+" to the king on "+sq(k)+". Moving that "+type(q.b[block])+" off this line would expose the king.";
    }
    // A variation is a teaching example, never evidence that a move was played.
    static String lesson(Position before,Position choice,String line){
        String why=describe(before,choice);
        if(line==null||!line.startsWith(choice.move+" ")||choice.drawReason()!=null)return why;
        String[] moves=line.split(" ",3);
        if(moves.length<2)return why;
        Position reply=choice.play(moves[1]);
        if(reply==null)return why;
        return why+"\n"+side(choice.white)+" may reply "+Pgn.san(choice,reply)+".";
    }
    static String describe(Position before,Position q){
        int f=Pgn.from(q),t=Pgn.to(q);
        char piece=before.b[f],captured=Pgn.victim(before,q),kind=Character.toUpperCase(piece);
        String start="The "+type(piece)+" ";
        if(kind=='K'&&Math.abs(t-f)==2)return "Castling moves the king to "+sq(t)+" and brings the rook to "+sq((t+f)/2)+".";
        StringBuilder action=new StringBuilder(start);
        if(captured!='.')action.append("from ").append(sq(f)).append(" takes the ").append(type(captured)).append(" on ")
                .append(before.b[t]=='.'?sq(Pgn.to(q)+(before.white?8:-8))+" en passant":sq(t));
        else action.append("moves from ").append(sq(f)).append(" to ").append(sq(t));
        if(q.move.length()==5)action.append(" and promotes to a ").append(type(q.b[t]));
        boolean check=q.check(q.white);
        if(check&&q.legal().isEmpty()){
            action.append(", delivering checkmate. ");
            int king=king(q,q.white);
            action.append("The king on ").append(sq(king)).append(" has no legal escape, capture or block.").append(checkLine(q));
            return action.toString();
        }
        if(check)action.append(" with check");
        action.append(".");
        List<String> targets=new ArrayList<>(),guards=new ArrayList<>(),center=new ArrayList<>();
        for(int i=0;i<64;i++){
            if(!hits(q,t,i))continue;
            if(Position.own(q.b[i],q.white) && value(q.b[i])>=3)targets.add(target(q,i));
            if(Position.own(q.b[i],before.white)&&value(q.b[i])>=3&&q.attacked(i,q.white))guards.add(target(q,i));
            if(i==27||i==28||i==35||i==36)center.add(sq(i));
        }
        if(check){
            int replies=q.legal().size();
            action.append(" ").append(side(q.white)).append(replies==1?" has just one legal reply.":" must answer the check.");
            if(!targets.isEmpty())action.append(" The ").append(type(q.b[t])).append(" on ").append(sq(t)).append(" also attacks ").append(joining(targets)).append(".");
            else action.append(checkLine(q));
        }else if(targets.size()>=2)action.append(" From ").append(sq(t)).append(" it attacks both ").append(joining(targets)).append(".");
        else if(!targets.isEmpty())action.append(" From ").append(sq(t)).append(" it attacks ").append(targets.get(0)).append(".");
        else if(!guards.isEmpty())action.append(" It now guards ").append(joining(guards)).append(" under attack.");
        else if(before.check(before.white))action.append(" This gets the king out of check.");
        else if(!center.isEmpty())action.append(" From ").append(sq(t)).append(" it controls ").append(joining(center)).append(" in the center.");
        else if((kind=='N'||kind=='B')&&f/8==(before.white?7:0)&&t/8!=f/8)action.append(" This develops a piece from the back rank.");
        else if(kind=='P'&&q.move.length()!=5&&(t/8==(before.white?1:6)))action.append(" The pawn is now one rank from promotion.");
        return action.append(pin(q,t)).toString();
    }
    static String outcome(Path path){
        if(path.names.size()<2)return "";
        Position base=path.positions.get(0);
        int last=Math.min(6,path.names.size());
        Position end=path.positions.get(last);
        if(path.names.get(last-1).endsWith("#"))return last==2?"":"This line ends with "+side(!end.white)+" delivering checkmate.";
        // Avoid claiming a gain or loss at the cut-off in the middle of an exchange.
        if(end.check(end.white))return "";
        if(Pgn.victim(path.positions.get(last-1),end)!='.'){
            for(Position r:end.legal())if(Pgn.to(r)==Pgn.to(end))return "";
        }
        int delta=material(end,base.white)-material(base,base.white);
        if(delta==0)return "";
        return "Through "+path.names.get(last-1)+", "+side(base.white)+" "+(delta>0?"gains":"loses")+" "+Math.abs(delta)
            +(Math.abs(delta)==1?" point":" points")+" of material in this line.";
    }
    static String difference(Path best,Path played){
        if(best.names.isEmpty()||played.names.size()<2)return "";
        Position p=best.positions.get(0),alt=best.positions.get(1),actual=played.positions.get(1),reply=played.positions.get(2);
        int square=Pgn.to(reply),start=Pgn.from(reply);
        String replyName=played.names.get(1);
        Position response=alt.play(reply.move);
        if(response==null){
            if(alt.b[start]!=actual.b[start])return "That removes the "+type(actual.b[start])+" from "+sq(start)+" before it can play "+replyName+".";
            if(alt.check(alt.white))return "The check prevents "+replyName+" as an immediate reply.";
            return "After "+best.names.get(0)+", "+replyName+" is no longer a legal reply.";
        }
        if(Pgn.victim(actual,reply)!='.' && alt.b[square]=='.' && p.b[square]!='.')
            return "This gets the "+type(p.b[square])+" off "+sq(square)+" before it can be taken.";
        if(reply.check(p.white)&&!response.check(p.white))
            return "If "+side(alt.white)+" tries "+Pgn.san(alt,response)+" here, it no longer gives check. The king on "+sq(king(response,p.white))+" is safe from this attack.";
        if(played.names.get(1).endsWith("#") && !response.legal().isEmpty()){
            Position escape=response.legal().get(0);
            return "If "+side(alt.white)+" still tries "+Pgn.san(alt,response)+", "+side(p.white)+" can answer "+Pgn.san(response,escape)+" and avoid mate.";
        }
        if(!actual.attacked(square,p.white)&&alt.attacked(square,p.white)){
            for(Position take:response.legal())if(Pgn.to(take)==square&&Pgn.victim(response,take)!='.')
                return "This covers "+sq(square)+". If "+side(alt.white)+" still plays "+Pgn.san(alt,response)+", "+side(p.white)+" can capture with "+Pgn.san(response,take)+".";
        }
        int destination=Pgn.to(alt);
        for(int t=0;t<64;t++){
            if(!Position.own(alt.b[t],p.white)||value(alt.b[t])<3||alt.b[t]!=actual.b[t]||!actual.attacked(t,!p.white))continue;
            if(!actual.attacked(t,p.white)&&hits(alt,destination,t))
                return "This gives "+target(alt,t)+" a defender. After "+played.names.get(0)+" it is attacked and unguarded.";
            if(!alt.attacked(t,!p.white))return "The attack on "+target(alt,t)+" is gone. After "+played.names.get(0)+" this piece is still under attack.";
        }
        return "";
    }
    static String join(String a,String b){return b.isEmpty()?a:a+" "+b;}
    static String development(Path path,int i){
        if(i>=path.names.size())return "";
        Position p=path.positions.get(i),q=path.positions.get(i+1);
        return path.names.get(i)+" — "+describe(p,q);
    }
    static final class Detail {
        final Grade grade;
        final Path better,actual;
        final String why,plan,impact,advice;
        Detail(Pgn g,int n,Stockfish.Result a,Stockfish.Result b){
            Position p=g.at(n),q=g.at(n+1);
            grade=new Grade(q.move,a,b);
            better=new Path(p,a.pv);actual=new Path(p,q.move+" "+b.pv);
            String mover=side(p.white),opponent=side(!p.white);
            String first;
            if(grade.top)first="This was Stockfish’s first choice at the search depth used.";
            else if(grade.before>90000 && grade.after<90001)first="A forced mate was available. After "+g.moves.get(n)+", Stockfish no longer sees that mate.";
            else if(grade.before>=-90000 && grade.after< -90000)
                first=g.moves.get(n)+" allows "+opponent+" to force mate in "+(Stockfish.MATE+grade.after)+".";
            else if(grade.before< -90000)first="Stockfish already sees a forced mate against "+mover+" here.";
            else if(grade.before>90000 && grade.after>90000)first="Both moves keep a forced mate on the board.";
            else if(grade.rank==0)first="The two searches find no clear cost of half a pawn or more.";
            else first="The evaluation drops by "+points(grade.loss)+" pawns for "+mover+
                    (grade.before>=0&&grade.after< -50?", giving "+opponent+" the advantage.":grade.before>80&&grade.after<=50?", giving up much of the advantage.":".");
            impact=first;
            String explanation=describe(p,q);
            if(actual.names.size()>1){
                Position reply=actual.positions.get(2);
                String how=" "+opponent+" can reply "+actual.names.get(1)+". "+describe(q,reply);
                int t=Pgn.to(reply);
                if(Pgn.victim(q,reply)!='.'&&q.b[t]!='.'&&!q.attacked(t,p.white))
                    how+=" The piece on "+sq(t)+" was unguarded.";
                explanation+=how;
            }else if(q.legal().isEmpty()&&!q.check(q.white))explanation+=" This is stalemate.";
            why=join(explanation,outcome(actual));
            String alt=better.names.isEmpty()?"":describe(p,better.positions.get(1));
            if(!grade.top)alt=join(alt,difference(better,actual));
            if(better.names.size()>1){
                Position x=better.positions.get(1),y=better.positions.get(2);
                alt+=" One strong reply is "+better.names.get(1)+".";
                if(better.names.size()>2)alt+=" "+mover+" can continue "+better.names.get(2)+". "+describe(y,better.positions.get(3));
                else alt+=" "+describe(x,y);
            }
            plan=join(alt,outcome(better));
            String lesson="Compare the two lines through the first exchange and check which pieces are still defended.";
            if(grade.before>90000)lesson="Look at forcing checks first. Calculate each legal escape before choosing a quieter move.";
            else if(actual.names.size()>1){
                Position reply=actual.positions.get(2);
                if(reply.check(reply.white))lesson="Before moving, look for checks against your king. Test "+actual.names.get(1)+" and count the legal replies.";
                else if(Pgn.victim(q,reply)!='.')lesson="Before committing to "+g.moves.get(n)+", calculate the exchange after "+actual.names.get(1)+" and compare the material left on both sides.";
                else if(better.names.size()>1&&!better.names.get(1).equals(actual.names.get(1)))lesson="Before playing "+g.moves.get(n)+", test "+opponent+"’s reply "+actual.names.get(1)+". Compare what is attacked after "+better.names.get(0)+" "+better.names.get(1)+".";
                else lesson="Try "+actual.names.get(1)+" against each candidate. Check which pieces are attacked and how you could respond.";
            }
            advice=lesson;
        }
    }
}

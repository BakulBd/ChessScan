package app.boardlight;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Small independent chess search. Scores are centipawns for the side to move. */
final class LocalSearch {
    private static final int MATE=100000, INF=200000;
    private final BooleanSupplier cancelled;
    private final long deadline;
    private int nodes;
    private boolean stopped;
    private String response="",reply="";
    String reply(){return reply;}

    LocalSearch(BooleanSupplier cancelled){this(cancelled,900);}
    LocalSearch(BooleanSupplier cancelled,int milliseconds){
        this.cancelled=cancelled;
        deadline=System.nanoTime()+milliseconds*1000000L;
    }

    // Finish a complete depth before replacing the previous choice. Always
    // check every legal move for immediate mate, even on a slow device.
    String choose(Position root,List<Position> moves){
        reply="";
        if(moves.isEmpty())return "";
        order(root,moves);
        Position best=moves.get(0);
        int high=-INF;
        for(Position child:moves){
            if(cancelled.getAsBoolean())throw new CancellationException();
            List<Position> replies=child.legal();
            if(replies.isEmpty() && child.check(child.white))return child.move;
            int value=child.outcome(replies)!=null?0:-evaluate(child);
            if(value>high){best=child;high=value;}
        }
        // If the time budget expires before depth two is complete, avoid
        // walking into a one-move mate when any safe alternative exists.
        if(allowsMate(best)){
            for(Position child:moves)if(!allowsMate(child)){best=child;break;}
        }
        for(int depth=2;depth<=5;depth++){
            high=-INF;
            Position choice=best;String candidate="";
            moves.remove(best);
            moves.add(0,best);
            for(Position child:moves){
                response="";
                int value=-search(child,depth-1,1,-INF,-high);
                if(stopped)return best.move;
                if(value>high){high=value;choice=child;candidate=response;}
            }
            best=choice;reply=candidate;
            if(Math.abs(high)>MATE-100)break;
        }
        return best.move;
    }

    private boolean allowsMate(Position p){
        if(cancelled.getAsBoolean())throw new CancellationException();
        if(p.drawReason()!=null)return false;
        for(Position q:p.legal())if(q.check(q.white) && q.legal().isEmpty())return true;
        return false;
    }

    private int search(Position p,int depth,int ply,int alpha,int beta){
        if((nodes++&31)==0){
            if(cancelled.getAsBoolean())throw new CancellationException();
            if(nodes>12000 || System.nanoTime()>=deadline){stopped=true;return 0;}
        }
        List<Position> moves=p.legal();
        boolean check=p.check(p.white);
        if(moves.isEmpty())return check?-MATE+ply:0;
        if(p.drawReason()!=null)return 0;

        // At the horizon continue captures, promotions and escapes from check.
        boolean quiet=depth<=0 && !check;
        if(depth<=-3)return evaluate(p);
        if(quiet){
            alpha=Math.max(alpha,evaluate(p));
            if(alpha>=beta)return alpha;
            moves.removeIf(q->!capture(p,q) && q.move.length()!=5);
        }
        order(p,moves);
        for(Position child:moves){
            int value=-search(child,depth-1,ply+1,-beta,-alpha);
            if(stopped)return 0;
            if(ply==1 && value>alpha)response=child.move;
            alpha=Math.max(alpha,value);
            if(alpha>=beta)break;
        }
        return alpha;
    }

    private static int square(String move,int offset){
        return ('8'-move.charAt(offset+1))*8+move.charAt(offset)-'a';
    }
    private static boolean capture(Position p,Position child){
        int to=square(child.move,2);
        return p.b[to]!='.' || (to==p.ep && Character.toUpperCase(p.b[square(child.move,0)])=='P');
    }
    private static int priority(Position p,Position child){
        int to=square(child.move,2);
        int gain=child.move.length()==5?value(child.b[to])-100:0;
        if(capture(p,child))gain+=10*(to==p.ep?100:value(p.b[to]))-value(p.b[square(child.move,0)]);
        return gain;
    }
    private static void order(Position p,List<Position> moves){
        moves.sort((a,b)->Integer.compare(priority(p,b),priority(p,a)));
    }
    private static int value(char piece){
        switch(Character.toUpperCase(piece)){
            case 'Q':return 920;
            case 'R':return 500;
            case 'B':return 330;
            case 'N':return 320;
            case 'P':return 100;
            default:return 0;
        }
    }
    private static int evaluate(Position p){
        int score=0,material=0,bishopsW=0,bishopsB=0;
        for(char piece:p.b)if(piece!='.')material+=value(piece);
        for(int i=0;i<64;i++){
            char piece=p.b[i];
            if(piece=='.')continue;
            boolean white=piece<'a';
            int advance=white?7-i/8:i/8,file=i%8;
            int center=14-Math.abs(2*file-7)-Math.abs(2*advance-7);
            int points=value(piece);
            switch(Character.toUpperCase(piece)){
                case 'P':points+=advance*advance*2+center;break;
                case 'N':points+=center*4;break;
                case 'B':points+=center*2;if(white)bishopsW++;else bishopsB++;break;
                case 'R':if(advance==6)points+=22;break;
                case 'K':
                    if(material<2500)points+=center*4;
                    else if(advance==0 && (file==2 || file==6))points+=36;
                    else points-=advance*12;
                    break;
            }
            score+=white?points:-points;
        }
        score+=(bishopsW>=2?28:0)-(bishopsB>=2?28:0);
        return p.white?score:-score;
    }
}

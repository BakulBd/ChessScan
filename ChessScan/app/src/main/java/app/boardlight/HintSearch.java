package app.boardlight;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One confirmed position, one legal suggestion and a line beginning with that move. */
final class HintSearch {
    interface Native { Stockfish.Result search(Position p,int ms)throws IOException; }
    final String move,label,line;
    final Chances chances;

    private HintSearch(String move,String label,Chances chances,String line){
        this.move=move;this.label=label;this.chances=chances;this.line=line;
    }
    static HintSearch choose(Position p,boolean local,boolean quick,Native engine,BooleanSupplier stopped){
        if(stopped.getAsBoolean())throw new CancellationException();
        String issue=p.problem();
        if(issue!=null)return new HintSearch("",issue,null,"");
        List<Position> legal=p.legal();
        String end=p.outcome(legal);
        if(end!=null)return new HintSearch("",end,Chances.finished(p,end),"");
        Stockfish.Result result=null;
        if(!local){
            result=lookup(engine,p,quick?380:1100,stopped);
            if(result!=null){
                String label=result.label.isEmpty()?"Stockfish":"Stockfish · "+result.label;
                return new HintSearch(result.move,label,result.chances,result.pv);
            }
        }

        // The independent search chooses its own move before any estimate is requested.
        // A failed native search can still produce a legal hint without invented odds.
        LocalSearch search=new LocalSearch(stopped,quick?400:900);
        String move=search.choose(p,legal);
        Position next=p.play(move);
        if(next==null)throw new IllegalStateException("No legal hint.");
        boolean mate=next.check(next.white) && next.legal().isEmpty();
        String label=mate?"ChessScan · Mate in 1":"ChessScan";
        if(local && !mate)result=lookup(engine,p,quick?150:350,stopped);
        Chances estimate=mate?Chances.finished(next,"Checkmate"):result==null?null:result.chances;
        String reply=search.reply();
        String line=reply.isEmpty()?"":move+" "+reply;
        if(result!=null && result.move.equals(move) && result.pv.startsWith(move+" "))line=result.pv;
        return new HintSearch(move,label,estimate,line);
    }
    private static Stockfish.Result lookup(Native engine,Position p,int ms,BooleanSupplier stopped){
        if(stopped.getAsBoolean())throw new CancellationException();
        try{
            Stockfish.Result r=engine.search(p,ms);
            if(stopped.getAsBoolean())throw new CancellationException();
            return r!=null && r.move!=null && p.play(r.move)!=null?r:null;
        }catch(IOException unavailable){return null;}
    }
}

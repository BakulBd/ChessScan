package app.boardlight;

import java.io.*;
import java.util.*;

class CoreTest {
  static long perft(Position p,int n) {
    List<Position> l=p.legal();if(n==1)return l.size();
    long total=0;for(Position q:l)total+=perft(q,n-1);
    return total;
  }
  static void test(boolean ok,String what){if(!ok)throw new AssertionError(what);System.out.println("PASS "+what);}
  public static void main(String[] args)throws Exception{
    Position start=new Position();
    test(perft(start,4)==197281,"initial position perft(4)");
    Position tricky=Position.parse("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1");
    test(perft(tricky,3)==97862,"Kiwipete perft(3)");
    test(perft(Position.parse("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"),4)==43238,"en passant endgame perft(4)");
    test(perft(Position.parse("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"),3)==9467,"promotion perft(3)");
    Position e=start.play("e2e4").play("e7e5");
    test(start.track(e.b).fen().equals(e.fen()),"track two plies incl. en passant square");
    test(e.play("e4e6")==null,"illegal move rejected");
    test(tricky.track(tricky.play("e1g1").b).fen().equals(tricky.play("e1g1").fen()),"castling rights updated");
    String[] bad={"8/8/8/8/8/8/8/8 w - - 0 1","8/8/8/8/8/8/8/2kK4 b - - 0 1","6k1/8/8/8/8/8/8/4K3 w K - 1 2","6k1/8/8/8/8/8/8/4K3 w - e3 1 2","8/8/8/8/8/8/8/8 b - - 0 1\nquit"};
    for(String x:bad){try{Position.parse(x);throw new AssertionError(x);}catch(IllegalArgumentException expected){}}
    test(true,"invalid position inputs rejected");
    // The final move may change as time runs out. Never reuse a mate label from
    // another move or a probability from a previous position.
    String fake="while read cmd; do case \"$cmd\" in uci) echo uciok;; isready) echo readyok;; "+
        "go*) if [ -z \"$answered\" ]; then echo 'info depth 12 score mate 4 wdl 600 390 10 pv d2d4'; "+
        "echo 'info depth 13 score cp 1 lowerbound wdl 0 0 1000 pv c2c4'; answered=1; fi; echo 'bestmove e2e4';; esac; done";
    try(Stockfish stub=new Stockfish(new File("."),"/bin/sh","-c",fake)){
        Stockfish.Result r=stub.search(start,10);
        test(r.move.equals("e2e4") && r.label.isEmpty() && r.chances!=null && r.chances.white==600,
            "last complete position estimate retained after a late move change");
        test(stub.search(start,10).chances==null,"no stale estimate in a new search");
    }
    if(args.length>0)try(Stockfish fish=new Stockfish(new File(args[0]),Arrays.copyOfRange(args,1,args.length))){
        fish.ready();fish.ready();
        Position mate=Position.parse("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4");
        Stockfish.Result r=fish.search(mate,1100);
        test(r.move.equals("h5f7") && r.label.equals("Mate in 1"),"white mate in one via UCI");
        test(r.chances!=null && r.chances.white==1000,"white winning estimate");
        Stockfish.Result finished=fish.search(mate.play(r.move),300);
        test(finished.label.equals("Checkmate") && finished.chances.white==1000,"checkmate");
        Position black=start.play("f2f3").play("e7e5").play("g2g4");
        Stockfish.Result reply=fish.search(black,1100);
        test(reply.move.equals("d8h4") && reply.chances!=null && reply.chances.black==1000,"black mate in one via UCI");
        Stockfish.Result drawn=fish.search(Position.parse("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"),100);
        test(drawn.label.equals("Stalemate") && drawn.chances.draw==1000,"stalemate");
        Stockfish.Result opening=fish.search(start,350);
        test(start.play(opening.move)!=null,"legal opening recommendation");
        Chances c=opening.chances;
        test(c!=null && c.draw>0 && c.white+c.draw+c.black==1000,"opening estimate totals 100%");
        Position observed=new Position();
        HintPlan plan=new HintPlan();
        int independent=0,white=0,blackCount=0;
        long elapsed=System.nanoTime();
        for(String actual:"e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7".split(" ")){
            String fen=observed.fen();
            boolean local=plan.local(fen);
            HintSearch hint=HintSearch.choose(observed,local,true,fish::search,()->false);
            if(local)independent++;
            if(observed.white)white++;else blackCount++;
            if(local!=hint.label.startsWith("ChessScan") || observed.play(hint.move)==null)
                throw new AssertionError("wrong source or illegal hint "+hint.move);
            if(hint.chances==null || hint.chances.white+hint.chances.draw+hint.chances.black!=1000)
                throw new AssertionError("bad odds on "+fen);
            if(!hint.line.isEmpty()){
                if(!hint.line.split(" ")[0].equals(hint.move))throw new AssertionError("wrong continuation");
                Position line=observed;
                for(String move:hint.line.split(" ")){
                    line=line.play(move);
                    if(line==null)throw new AssertionError("illegal continuation "+hint.line);
                }
            }
            plan.delivered(fen);
            observed=observed.play(actual);
        }
        test(independent==1 && white==5 && blackCount==5,"ten actual turns, 9 native + 1 independent, validated lines and estimates in "+
            ((System.nanoTime()-elapsed)/1000000)+" ms");
        Position offered=start.play("e2e4").play("c7c5").play("g1f3").play("d7d6");
        String suggestion=new LocalSearch(()->false).choose(offered,offered.legal());
        test(fish.search(offered,150).chances!=null,"quick independent hint estimate");
        Position played=offered.play(suggestion.equals("d2d4")?"b1c3":"d2d4");
        Position scanned=offered.track(played.b);
        test(scanned.fen().equals(played.fen()) && scanned.play(fish.search(scanned,350).move)!=null,
            "Stockfish resumes from the actual move after a different ChessScan hint");
    }
  }
}

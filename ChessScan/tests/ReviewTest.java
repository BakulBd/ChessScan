package app.boardlight;
import java.util.*;
import java.io.*;
class ReviewTest{
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);System.out.println("PASS "+what);}
 public static void main(String[] args)throws Exception{
    String foolish="[Event \"Test\"]\n[White \"Lee\"]\n[Black \"Ada\"]\n[Result \"0-1\"]\n\n1.f3 { [%clk 0:09:58] } e5 (1... d5 (1... e6)) 2.g4?? $4 Qh4# 0-1";
    Pgn g=Pgn.parse(foolish);check(g.size()==4&&g.white.equals("Lee")&&g.moves.get(3).equals("Qh4#"),"comments, NAG, nested variations, SAN, mate");
    check(Pgn.split(foolish+"\n\n"+foolish).length==2,"multi game");
    for(String invalid:new String[]{"1.e4 e5 *","[Result \"*\"]\n1. e4 e5 1-0","1. e4 e6 2. Ke4 0-1","[Result \"1-0\"]\n1.e4 0-1","[Variant \"Chess960\"]\n1. e4 1-0"}){
        try{Pgn.parse(invalid);throw new AssertionError(invalid);}catch(IllegalArgumentException expected){}
    }
    check(true,"reject invalid, unfinished and unsupported games");
    String bare="[FEN \"7k/8/8/8/8/8/8/K7 w - - 0 1\"]\n1. Kb2 1/2-1/2";
    String last="[FEN \"7k/8/8/8/8/8/1r6/K7 w - - 0 1\"]\n1. Kxb2 ";
    for(String invalid:new String[]{bare,last+"1-0",last+"Kh7 1/2-1/2"}){
        try{Pgn.parse(invalid);throw new AssertionError(invalid);}catch(IllegalArgumentException expected){}
    }
    check(Pgn.parse(last+"1/2-1/2").size()==1,"dead position stops play and must be drawn");
    check(Pgn.parse("1. e4 a6 2.e5 d5 3. exd6 e.p. 1-0").at(5).b[Position.index("d5")]=='.',"en passant");
    check(Pgn.parse("[FEN \"7k/P7/8/8/8/8/7K/8 w - - 0 1\"]\n1.a8=Q+ 1-0").moves.get(0).equals("a8=Q+"),"FEN and promotion");
    check(Pgn.parse("1.e4 e5 2.Nf3 Nc6 3.Bb5 a6 4.Ba4 Nf6 5.O-O Be7 1-0").size()==10,"castling");
    Pgn rep=Pgn.parse("1.Nf3 Nf6 2.Ng1 Ng8 3.Nf3 Nf6 4.Ng1 Ng8 1/2-1/2");
    check(Rules.draw(rep.boards,8)!=null,"threefold repetition");
    Position pp=Position.parse("4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1");
    check(Guide.describe(pp,pp.play("f1b5")).contains("pins the knight on c6"),"bishop pins the knight to the king");
    check(Guide.checkLine(g.at(4)).contains("h4 → g3 → f2 → e1"),"line of check");
    Position opening=new Position(),e4=opening.play("e2e4");
    String idea=Guide.describe(opening,e4);
    check(Guide.lesson(opening,e4,"e2e4 c7c5 g1f3").endsWith("Black may reply c5."),"overlay includes a legal example reply");
    check(Guide.lesson(opening,e4,"d2d4 d7d5").equals(idea)&&Guide.lesson(opening,e4,"e2e4 e2e3").equals(idea),
        "overlay omits mismatched or illegal continuations");
    check(Guide.lesson(g.at(3),g.at(4),"d8h4 e1e2").equals(Guide.describe(g.at(3),g.at(4))),"no follow-up after mate");
    Stockfish.Result best=new Stockfish.Result("d2d4","",25,14,"d2d4");
    for(int loss:new int[]{49,50,99,100,199,200}){
        Stockfish.Result reply=new Stockfish.Result("e7e5","",loss-25,14,"e7e5");
        check(new Guide.Grade("e2e4",best,reply).rank==(loss<50?0:loss<100?1:loss<200?2:3),"mover's score loss "+loss);
    }
    if(args.length>1){
        File marker=File.createTempFile("engine-retry",".test");
        try{
            // Simulate one process interruption and one scoreless bestmove before running the actual engine.
            String wrapper="token=$1; shift; if [ ! -s \"$token\" ]; then echo died >\"$token\"; exit 1; fi; "+
                "if grep -q died \"$token\"; then echo retry >\"$token\"; while read line; do case \"$line\" in "+
                "uci) echo uciok;; isready) echo readyok;; go*) echo 'bestmove e2e4'; exit 0;; esac; done; fi; exec \"$@\"";
            ArrayList<String> wrapped=new ArrayList<>(Arrays.asList("/bin/sh","-c",wrapper,"test",marker.getAbsolutePath()));
            wrapped.addAll(Arrays.asList(args).subList(1,args.length));
            try(Stockfish disrupted=new Stockfish(new File(args[0]),wrapped.toArray(new String[0]))){
                Stockfish.Result recovered=disrupted.review(g.boards,0,180);
                check(recovered.depth==9&&g.at(0).play(recovered.move)!=null,"review recovers from a dead process and incomplete score");
                check(disrupted.review(g.boards,3,300).move.equals("d8h4"),"normal review continues after recovery");
            }
        }finally{marker.delete();}
    }
    if(args.length>1)try(Stockfish sf=new Stockfish(new File(args[0]),Arrays.copyOfRange(args,1,args.length))){
        Stockfish.Result a=sf.search(g.boards,2,300,20),b=sf.search(g.boards,3,300,20);
        Guide.Detail detail=new Guide.Detail(g,2,a,b);
        System.out.println(detail.grade.name+" "+detail.impact+"\n"+detail.why+"\n"+detail.plan);
        check(b.move.equals("d8h4")&&detail.grade.rank==3&&detail.why.contains("checkmate"),"correct perspective and mate in one");
        check(detail.better.positions.size()>1&&Stockfish.Result.unpack(a.pack()).move.equals(a.move),"variation and result storage");
        check(sf.search(g.boards,4,200,20).score==-Stockfish.MATE,"terminal mate");
        check(g.at(1).play(sf.search(g.boards,1,330,1).move)!=null,"adjustable bot");
    }
 }
}

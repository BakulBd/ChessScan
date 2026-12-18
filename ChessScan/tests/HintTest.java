package app.boardlight;

import java.util.*;
import java.util.concurrent.CancellationException;

final class HintTest {
    static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static String choose(Position p){
        String move=new LocalSearch(()->false).choose(p,p.legal());
        require(p.play(move)!=null,"Illegal local move "+move+" on "+p.fen());
        return move;
    }
    static void invalid(String fen){
        try{Position.parse(fen);throw new AssertionError("Accepted "+fen);}
        catch(IllegalArgumentException expected){}
    }
    static void plan(){
        HintPlan hints=new HintPlan();
        for(int game=0;game<3;game++){
            int count=0;
            for(int i=1;i<=41;i++){
                String fen="position "+i;
                boolean own=hints.local(fen);
                require(own==(i%10==5),"source at "+i);
                require(hints.local("cancelled")==own,"uncommitted search changed plan");
                hints.delivered(fen);
                hints.delivered(fen);
                if(own)count++;
                require(count==(i+5)/10,"mix at "+i);
                if(i==12){
                    HintPlan restored=new HintPlan();
                    restored.restore(hints.save());hints=restored;
                    require(hints.local("position 5") && !hints.local("position 6"),"undo after recreation");
                }
            }
            require(hints.save().size()==41,"repeat scans");
            hints.reset();
        }
        System.out.println("PASS independent per-game 90/10 schedule, retries, undo, restore and cancellation");
    }
    static void tactics(){
        Position start=new Position();
        Position white=Position.parse("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4");
        Position black=start.play("f2f3").play("e7e5").play("g2g4");
        require(choose(white).equals("h5f7"),"White mate");
        require(choose(black).equals("d8h4"),"Black mate");
        require(choose(Position.parse("6k1/8/8/3q4/3R4/8/8/6K1 w - - 0 1")).equals("d4d5"),"Free queen");
        require(choose(Position.parse("r6k/1P6/8/8/8/8/8/7K w - - 0 1")).equals("b7a8q"),"Promotion");
        require(MoveInsight.explain(start,"g1f3").contains("knight"),"development");
        require(MoveInsight.explain(black,"d8h4").equals("Checkmate"),"mate description");
        require(MoveInsight.explain(start,"e2e5").isEmpty(),"illegal suggestion");
        for(int i=0;i<4;i++)start=start.play(choose(start));
        try{new LocalSearch(()->true).choose(start,start.legal());throw new AssertionError("Ignored cancel");}
        catch(CancellationException expected){}
        System.out.println("PASS independent tactics, legal play, explanations and interrupted search");
    }
    static void rules(){
        Position ep=Position.parse("7k/8/8/3pP3/8/8/8/7K w - - 0 4");
        require(ep.enPassantOptions()==(1L<<Position.index("d6")),"valid target");
        ep.ep=Position.index("d6");
        require(MoveInsight.explain(ep,"e5d6").contains("en passant"),"en passant explanation");
        Position pinned=Position.parse("k3r3/8/8/3pP3/8/8/8/4K3 w - - 0 4");
        require(pinned.enPassantOptions()==0,"pinned en passant");
        Position black=Position.parse("k7/8/8/8/3Pp3/8/8/4K3 b - - 0 4");
        require(black.enPassantOptions()==(1L<<Position.index("d3")),"black target");
        invalid("7k/8/8/3pP3/8/8/8/7K w - d6 1 4");
        invalid("7k/8/8/8/8/8/PPPPPPPP/2B1B2K w - - 0 1");
        invalid("7k/44/8/8/8/8/8/7K w - - 0 1");
        for(String fen:new String[]{"7k/8/8/8/8/8/8/7K w - - 0 1",
            "7k/8/8/8/8/8/8/1N5K w - - 0 1","7k/8/8/8/8/8/3b4/2B4K w - - 0 1",
            "7k/8/8/8/8/8/8/R6K w - - 150 100"}){
            Position p=Position.parse(fen);
            require(p.outcome(p.legal()).startsWith("Draw"),fen);
        }
        require(Position.parse("7k/8/8/8/8/8/4b3/2B4K w - - 0 1").drawReason()==null,"Opposite bishops");
        Position mate=Position.parse("7k/6Q1/6K1/8/8/8/8/8 b - - 150 100");
        require(mate.outcome(mate.legal()).equals("Checkmate"),"Mate before 75 move draw");
        System.out.println("PASS en passant, invalid position checks and terminal outcomes");
    }
    static void chances(){
        String[] text="info depth 16 wdl 53 931 16 nodes 550000".split(" ");
        Chances w=Chances.parse(text,3,true),b=Chances.parse(text,3,false);
        require(w.white==53 && w.draw==931 && w.black==16,"white to move");
        require(b.white==16 && b.black==53 && b.draw==931,"black to move");
        require(Chances.percent(w.white).equals("5.3%") && Chances.percent(1000).equals("100%") &&
                Chances.percent(1).equals("0.1%") && Chances.percent(0).equals("0%"),"decimal percentages");
        for(String line:new String[]{"wdl -1 1000 1","wdl 22 32 58","wdl 0 1000","wdl 5 x 2","cp 5 0 995"})
            require(Chances.parse(line.split(" "),0,true)==null,"bad estimate "+line);
        require(Chances.finished(new Position(),null)==null,"unfinished game");
        require(Chances.finished(new Position(),"Draw · 75 moves").draw==1000,"completed draw");
        System.out.println("PASS win, draw and loss estimates for both turns and malformed output");
    }
    static void placement(){
        PanelFit.Page strip=PanelFit.Page.STRIP;
        require(strip.strip() && strip.fold()==PanelFit.Page.MINI && strip.fold().fold()==strip,"minimize and expand");
        require(strip.toggleMenu()==PanelFit.Page.MENU && strip.toggleMenu().toggleMenu()==strip,"Menu and Less");
        require(PanelFit.Page.ADJUST.tools() && PanelFit.Page.LESSON.tools(),"preserve teaching controls");
        require(!PanelFit.tightMenu(188,0,700) && PanelFit.tightMenu(187,285,700),"menu above board");
        require(!PanelFit.tightMenu(0,286,320) && PanelFit.tightMenu(0,286,145),"side menu in landscape");
        System.out.println("PASS compact default, Menu, Less, minimize, expand and narrow layout");
        int checked=0;
        Random random=new Random(17);
        for(int i=0;i<15000;i++){
            int l=random.nextInt(50),t=random.nextInt(100),r=l+320+random.nextInt(1800),b=t+350+random.nextInt(2100);
            int w=210+random.nextInt(100),h=45+random.nextInt(180);
            int side=180+random.nextInt(Math.min(r-l,b-t)-179);
            int x=l+random.nextInt(r-l-side+1),y=t+random.nextInt(b-t-side+1);
            PanelFit f=PanelFit.near(random.nextInt(r+200)-100,random.nextInt(b+200)-100,
                w,h,l,t,r,b,x,y,x+side,y+side,5);
            require(f.x>=l && f.x+w<=r && f.y>=t && f.y+h<=b,"panel outside insets");
            boolean room=x-l>=w || r-x-side>=w || y-t>=h || b-y-side>=h;
            if(room)require(f.x+w<=x || f.x>=x+side || f.y+h<=y || f.y>=y+side,"avoidable board overlap");
            PanelFit again=PanelFit.near(f.x,f.y,w,h,l,t,r,b,x,y,x+side,y+side,5);
            require(f.x==again.x && f.y==again.y,"unstable placement");
            checked++;
        }
        System.out.println("PASS "+checked+" panel placements with varied insets, orientations and board sizes");
    }
    static void fallback(){
        Position p=new Position();
        HintSearch suggestion=HintSearch.choose(p,false,true,(board,time)->{throw new java.io.IOException();},()->false);
        require(suggestion.label.startsWith("ChessScan") && p.play(suggestion.move)!=null && suggestion.chances==null,
            "offline fallback has no stale probabilities");
        require(suggestion.line.startsWith(suggestion.move+" ") && p.play(suggestion.move).play(suggestion.line.split(" ")[1])!=null,
            "local reply");
        Position mate=p.play("f2f3").play("e7e5").play("g2g4");
        HintSearch forced=HintSearch.choose(mate,true,true,(b,ms)->{throw new AssertionError("unnecessary engine call");},()->false);
        require(forced.move.equals("d8h4") && forced.chances.black==1000,"verified mate result");
        Position trap=p.play("f2f3").play("e7e5");
        List<Position> options=new ArrayList<>(Arrays.asList(trap.play("g2g4"),trap.play("h2h3")));
        require(new LocalSearch(()->false,0).choose(trap,options).equals("h2h3"),"avoid mate at zero search budget");
        try{HintSearch.choose(p,false,true,(b,ms)->null,()->true);throw new AssertionError("stale request");}
        catch(CancellationException expected){}
        System.out.println("PASS offline fallback, independent reply, immediate mate defense, cancellation and exact mate odds");
    }
    public static void main(String[] args){plan();rules();chances();tactics();placement();fallback();}
}

package app.boardlight;

import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.Arrays;
import static app.boardlight.AutoScan.Action.*;
import static app.boardlight.HintTest.require;

final class ScanTest {
    private static File root;
    private static Midgame detector;
    private static int[] sample(String id,int size)throws IOException{
        return VisionTest.sample(new File(root,id+".png"),17,39,size);
    }
    private static void reject(Runnable action){
        try{action.run();throw new AssertionError("Invalid image accepted");}
        catch(IllegalArgumentException expected){}
    }
    private static long mark(String name){return 1L<<Position.index(name);}
    private static void evidence()throws IOException{
        Position p=Position.parse("k7/8/8/3pP3/8/8/8/7K w - - 0 1");
        require(Midgame.setTurn(p,0)==Midgame.Turn.UNKNOWN,"ambiguous turn");
        require(Midgame.setTurn(p,mark("a1")|mark("d5"))==Midgame.Turn.UNKNOWN,"invalid move highlight");
        require(Midgame.setTurn(p,mark("d7")|mark("d5")|mark("a1"))==Midgame.Turn.UNKNOWN,"extra highlights");
        require(p.ep==-1,"spurious en passant");
        require(Midgame.setTurn(p,mark("d7")|mark("d5"))==Midgame.Turn.HIGHLIGHT &&
                p.white && p.ep==Position.index("d6"),"double pawn move");
        Position check=Position.parse("k7/8/8/8/8/8/7K/R7 b - - 1 2");
        check.white=true;
        require(Midgame.setTurn(check,0)==Midgame.Turn.CHECK && !check.white,"checked king");
        Position castle=Position.parse("2kr4/8/8/8/8/8/7K/8 w - - 1 2");
        require(Midgame.setTurn(castle,mark("e8")|mark("c8"))==Midgame.Turn.HIGHLIGHT,"queenside castle");
        int[] opening=sample("0",648);
        require(detector.read(opening,null).cleanStart(),"clean opening");
        require(detector.read(sample("14",648),null).cleanStart(),"flipped opening");
        require(!detector.read(sample("1",648),null).cleanStart(),"opening move mistaken for start");
        require(detector.read(sample("1",648),null).canJoin(),"verified opening move");
        Position middle=Position.parse("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 b - - 3 8");
        require(new Midgame.Result(middle,false,0,Midgame.Turn.HIGHLIGHT).canJoin(),"clear middle game");
        require(!new Midgame.Result(middle,false,0,Midgame.Turn.UNKNOWN).canJoin(),"unconfirmed turn");
        require(!new Midgame.Result(middle,false,1,Midgame.Turn.CHECK).canJoin(),"uncertain piece");
        require(!new Midgame.Result(new Position(),false,0,Midgame.Turn.HIGHLIGHT).canJoin(),"unknown castle history");
        require(!new Midgame.Result(castle,true,0,Midgame.Turn.HIGHLIGHT).canJoin(),"weak orientation");
        Position ep=Position.parse("r1bq1rk1/ppp2ppp/2n2n2/2bpP3/2B5/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 8");
        require(!new Midgame.Result(ep,false,0,Midgame.Turn.HIGHLIGHT).canJoin(),"unknown en passant history");
        Position start=new Position();
        Lens model=new Lens(opening,false);
        Position later=start.play("e2e4").play("e7e5").play("g1f3");
        require(detector.scan(sample("14",648),false,later,model).cleanStart(),"restart with colors swapped");
        Midgame.Result theme=detector.scan(sample("29",1080),false,start,model);
        require(theme.automatic() && theme.position.fen().equals(start.play("e2e4").fen()),"new theme and move");
        Lens replacement=new Lens(sample("29",1080),false,new String(theme.position.b));
        Midgame.Result updated=detector.scan(sample("30",1080),false,theme.position,replacement);
        require(updated.automatic() && updated.position.fen().equals(theme.position.play("e7e5").fen()),"reply with new theme");
        Midgame.Result rotated=detector.scan(sample("14",648),false,start,model);
        require(rotated.automatic() && rotated.flipped && rotated.position.fen().equals(start.fen()),"Rotation only");
        AutoScan a=new AutoScan();
        require(a.observe(start,false,rotated)==WAIT && a.observe(start,false,rotated)==ACCEPT &&
            a.observe(start,true,rotated)==UNCHANGED,"Rotate arrow once");
        Midgame.Result played=detector.scan(sample("15",648),false,start,model);
        require(played.automatic() && played.flipped &&
            played.position.fen().equals(start.play("e2e4").fen()),"Move plus rotation");
        Lens offCenter=new Lens(sample("56",727),false);
        int[] shifted=VisionTest.sample(new File(root,"70.png"),19,41,727);
        Midgame.Result agreed=detector.scan(shifted,false,start,offCenter);
        require(agreed.automatic() && agreed.flipped && agreed.position.fen().equals(start.fen()),
            "Confirm a borderline rotated piece against the complete atlas");
        int[] unclear=VisionTest.sample(new File(root,"14.png"),19,41,648);
        require(!detector.scan(unclear,false,start,model).automatic(),"Keep ambiguous squares for review");
        // A common move indicator is a small centered dot in an empty cell.
        int base=4*Lens.N*Lens.S+2*Lens.N;
        for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++)
            if(x*x+y*y<=14)opening[base+(12+y)*Lens.S+12+x]=0x495157;
        require(detector.read(opening,null).cleanStart(),"move indicator treated as piece");
        System.out.println("PASS automatic start, rotation, checked king, ambiguous turn, highlights, dots and castling");
    }
    private static void specialMoves()throws IOException{
        int count=0;
        for(String line:Files.readAllLines(new File(root,"pairs.txt").toPath())){
            String[] row=line.split("\\|");
            boolean flip=row[2].equals("1");
            Position p=Position.parse(row[3]),target=Position.parse(row[4]);
            int[] before=sample(row[0],529),after=sample(row[1],529);
            Lens learned=new Lens(before,flip,new String(p.b));
            Midgame.Result initial=detector.read(before,flip);
            require(Arrays.equals(initial.position.b,p.b),"Initial placement "+line);
            require(initial.turn==Midgame.Turn.UNKNOWN || initial.turn==Midgame.Turn.CHECK,"Unmarked turn "+line);
            Midgame.Result cold=detector.read(after,flip);
            require(Arrays.equals(cold.position.b,target.b),"Cold placement "+line);
            require(cold.turn!=Midgame.Turn.UNKNOWN && cold.position.white==target.white,"Cold turn "+line);
            for(Lens lens:new Lens[]{null,learned}){
                Midgame.Result result=detector.scan(after,flip,p,lens);
                require(result.turn==Midgame.Turn.TRACKED && result.position.fen().equals(row[4]),
                    "Tracking "+line+" found "+result.position.fen());
                count++;
            }
        }
        System.out.println("PASS "+count+" cold and learned transitions including promotions, castling, mate and en passant");
    }
    private static void automatic(){
        AutoScan a=new AutoScan();
        Position p=new Position(),one=p.play("e2e4"),two=one.play("c7c5");
        Midgame.Result idle=new Midgame.Result(p,false,0,Midgame.Turn.TRACKED);
        Midgame.Result first=new Midgame.Result(one,false,0,Midgame.Turn.TRACKED);
        Midgame.Result second=new Midgame.Result(two,false,0,Midgame.Turn.TRACKED);
        Midgame.Result unclear=new Midgame.Result(one,false,1,Midgame.Turn.TRACKED);
        Midgame.Result jump=new Midgame.Result(two,false,0,Midgame.Turn.HIGHLIGHT);
        require(a.observe(p,false,idle)==UNCHANGED,"repeat");
        require(a.observe(p,false,first)==WAIT && a.observe(p,false,idle)==UNCHANGED && a.observe(p,false,first)==WAIT,"animation");
        require(a.observe(p,false,second)==WAIT && a.observe(p,false,second)==ACCEPT,"stable reply");
        require(a.observe(p,false,unclear)==WAIT && a.failed()==WAIT && a.observe(p,false,jump)==RELOCATE &&
            a.failed()==PAUSE,"one relocation before pause");
        a.reset();
        require(a.failed()==WAIT && a.failed()==WAIT && a.failed()==RELOCATE &&
            a.observe(p,false,idle)==UNCHANGED && a.failed()==WAIT,"successful relocation clears failure count");
        a.reset();
        require(a.observe(p,false,first)==WAIT && a.failed()==WAIT && a.observe(p,false,first)==WAIT,"interrupted pair");
        require(a.observe(p,false,first)==ACCEPT && a.observe(one,false,first)==UNCHANGED,"accept once");
        Midgame.Result restart=new Midgame.Result(p,true,0,Midgame.Turn.OPENING);
        require(a.observe(two,false,restart)==WAIT && a.observe(two,false,restart)==ACCEPT,"new game");
        require(a.observe(p,false,first)==WAIT && a.retryDelay()>0 &&
            a.observe(p,false,first)==WAIT,"a missing board invalidates a pending move");
        int delay=0;
        for(int i=0;i<4;i++){
            int next=a.retryDelay();require(next>delay,"back off while another app covers the board");delay=next;
        }
        require(a.retryDelay()==0 && a.retryDelay()==0,"bounded board search");
        require(a.observe(p,false,idle)==UNCHANGED && a.retryDelay()==350,"board return resets recovery");
        a.reset();require(a.retryDelay()==350,"permission restart resets recovery");
        System.out.println("PASS temporary obstruction, bounded recovery and fresh verification");
        System.out.println("PASS auto debounce, jumps, animations, lost frames, pause and resume");
    }
    private static void recovery()throws IOException{
        Position start=new Position(),one=start.play("e2e4"),two=one.play("e7e5");
        Position three=two.play("g1f3"),four=three.play("b8c6");
        for(int base:new int[]{28,42}){
            boolean flip=base==42;
            int[] image=sample(""+(base+3),1080);
            Midgame.Result r=detector.scan(image,flip,start,null);
            require(r.automatic() && r.flipped==flip && r.position.fen().equals(three.fen()),
                "3-ply recovery from a highlighted screenshot "+r.turn);
            int[] previous=sample(flip?"28":"42",1080);
            for(Lens known:new Lens[]{null,new Lens(previous,!flip)}){
                Midgame.Result jump=detector.scan(image,!flip,start,known);
                require(jump.automatic() && jump.flipped==flip && jump.position.fen().equals(three.fen()),
                    "three plies plus a flip, learned="+(known!=null)+" "+jump.turn);
                AutoScan watcher=new AutoScan();
                require(watcher.observe(start,!flip,jump)==WAIT && watcher.observe(start,!flip,jump)==ACCEPT,
                    "confirm flipped recovery twice");
            }
            AutoScan auto=new AutoScan();
            require(auto.observe(start,flip,r)==WAIT && auto.observe(start,flip,r)==ACCEPT,
                "recovery requires two matching frames");
        }
        Position d5=two.play("d2d4").play("d7d5");
        Position found=Midgame.catchUp(start,d5);
        require(found!=null && found.fen().equals(d5.fen()),"four plies preserve en passant");
        require(Midgame.catchUp(start,four)==null,"reject different halfmove clocks");
        Position wrong=new Position(three);wrong.move="g1h3";
        require(Midgame.catchUp(start,wrong)==null,"highlight conflicts with the board");
        require(Midgame.catchUp(start,one)==null,"no speculative detour for small changes");
        AutoScan trail=new AutoScan();
        trail.remember(start,one);trail.remember(one,two);trail.remember(two,three);
        trail.reset();
        Midgame.Result back=detector.scan(sample("29",1080),false,three,null);
        Midgame.Result undo=trail.checkTakeback(back);
        require(undo.automatic() && undo.position.fen().equals(one.fen()),"rewind restores known FEN");
        Midgame.Result reversed=detector.scan(sample("43",1080),false,three,null);
        require(!reversed.automatic(),"takeback must have matching history");
        Midgame.Result restore=trail.checkTakeback(reversed);
        require(restore.automatic() && restore.flipped && restore.position.fen().equals(one.fen()),
            "rotated takeback must restore exact position");
        System.out.println("PASS simultaneous board flip and three-ply jump or verified takeback");
        Midgame.Result next=new Midgame.Result(two,false,0,Midgame.Turn.HIGHLIGHT);
        require(trail.checkTakeback(next).automatic(),"verified previous highlight");
        require(!trail.checkTakeback(new Midgame.Result(two,false,1,Midgame.Turn.HIGHLIGHT)).automatic(),"flagged takeback");
        require(!trail.checkTakeback(new Midgame.Result(two,false,0,Midgame.Turn.UNKNOWN)).automatic(),"unconfirmed turn");
        Position different=new Position(two);different.move="a7a5";
        require(!trail.checkTakeback(new Midgame.Result(different,false,0,Midgame.Turn.HIGHLIGHT)).automatic(),"wrong last move");
        trail.remember(three,one);
        require(!trail.checkTakeback(next).automatic(),"remove abandoned line");
        trail.remember(one,two);trail.clearHistory();
        require(!trail.checkTakeback(back).automatic(),"fresh game discards old positions");
        System.out.println("PASS verified three and four ply recovery, uncertainty, takebacks and branch reset");
    }
    private static void frames()throws IOException{
        int[] px=sample("0",648);
        Lens lens=new Lens(px,false);
        int[] covered=px.clone();
        Arrays.fill(covered,0,Lens.S*Lens.N,0x222222);
        reject(()->lens.read(covered,false));
        reject(()->detector.read(covered,null));
        reject(()->detector.read(new int[Lens.S*Lens.S],false));
        reject(()->new BoardFinder.Frame(ByteBuffer.allocate(6),100,100,400,4));
        for(int side:new int[]{192,321,619,720}){
            int w=side+39,h=side+173,stride=5*w+16;
            ByteBuffer screen=ByteBuffer.allocate(13+stride*h);
            screen.position(13);
            for(int y=0;y<side;y++)for(int x=0;x<side;x++){
                int col=px[(y*Lens.S/side)*Lens.S+x*Lens.S/side];
                screen.putInt(13+(173+y)*stride+(39+x)*5,(col<<8)|255);
            }
            BoardFinder.Frame frame=new BoardFinder.Frame(screen,w,h,stride,5);
            BoardFinder.Box box=BoardFinder.locate(frame);
            require(box!=null && Math.abs(box.x-39)<=3 && Math.abs(box.y-173)<=3 &&
                Math.abs(box.size-side)<=3,"bottom-right edge "+side+" found "+box);
            require(frame.crop(box).length==px.length,"padded crop");
            reject(()->frame.crop(new BoardFinder.Box(40,173,side)));
        }
        System.out.println("PASS covered grids, clipped crops, offsets, padding and screen edges");
    }
    public static void main(String[] args)throws Exception{
        root=new File(args[0]);
        try(InputStream stream=new FileInputStream(args[1])){detector=new Midgame(stream);}
        automatic();evidence();specialMoves();recovery();frames();
    }
}

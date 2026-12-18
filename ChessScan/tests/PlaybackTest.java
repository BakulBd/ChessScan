package app.boardlight;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import static app.boardlight.HintTest.require;

final class PlaybackTest {
    static void control(){
        Playback game=new Playback(new Position(),1);
        game.start(100);
        int first=game.token();
        require(game.offer(first,"e2e4",600) && game.due()==3100,"interval includes search latency");
        require(!game.advance(first,3099),"early timer");
        game.hold();
        require(!game.advance(first,4200),"timer held for human");
        require(!game.manual("e2e7",4500),"illegal override");
        require(game.manual("d2d4",4600) && game.playing(),"legal override");
        require(!game.advance(first,7000) && !game.offer(first,"e2e4",7005),"discard stale work");
        int reply=game.token();
        require(game.offer(reply,"g8f6",9000) && game.due()==9800,"slow engine leaves time to see move");
        game.hold();game.release(9700);
        require(game.due()==12700 && game.advance(reply,12700),"deselect and resume");
        Position correct=new Position().play("d2d4").play("g8f6");
        require(game.position().fen().equals(correct.fen()),"follow actual move");
        int before=game.token();
        game.manual("c2c4",12800);
        require(!game.offer(before,"c2c4",13000),"manual move during search");
        game.undo(13100);
        require(game.playing() && game.position().fen().equals(correct.fen()),"undo during playback");
        int token=game.token();
        game.offer(token,"b1c3",13200);
        game.cycleSpeed(13800);
        require(game.due()==18800 && !game.advance(token,18799),"speed change");
        game.pause();
        require(!game.advance(token,19500) && !game.playing(),"pause");
        require(game.manual("e2e4",20000) && !game.playing(),"manual during pause");
        game.restart(21000);game.start(21000);
        require(!game.canUndo() && game.playing() && game.position().fen().equals(new Position().fen()),"restart");
        System.out.println("PASS timer, selection hold, override during search, stale replies, pause, undo and restart");
    }
    static void special(){
        for(String[] item:new String[][]{
            {"r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 2 12","e1g1"},
            {"7k/8/8/3pP3/8/8/8/7K w - d6 0 4","e5d6"},
            {"8/1P6/7k/8/8/8/8/K7 w - - 0 12","b7b8n"},
            {"7K/8/8/8/8/8/6p1/k7 b - - 0 12","g2g1q"}
        }){
            Position p=Position.parse(item[0]);
            Playback g=new Playback(p,0);g.start(0);
            require(g.manual(item[1],100) && g.position().fen().equals(p.play(item[1]).fen()),item[1]);
        }
        Playback mate=new Playback(new Position(),1);mate.start(0);
        for(String m:"f2f3 e7e5 g2g4 d8h4".split(" "))require(mate.manual(m,0),m);
        require(!mate.playing() && "Checkmate".equals(mate.outcome()),"stop on mate");
        Playback draw=new Playback(new Position(),1);draw.start(0);
        for(int k=0;k<2;k++)for(String m:"g1f3 g8f6 f3g1 f6g8".split(" "))require(draw.manual(m,0),m);
        require("Draw · Repetition".equals(draw.outcome()) && !draw.playing(),"stop on third occurrence");
        draw.undo(1);require(draw.outcome()==null,"back from repetition");
        System.out.println("PASS manual castling, en passant, underpromotion, mate, repetition and undo");
    }
    static void randomTurns(){
        Random random=new Random(84351);
        int count=0;
        for(int game=0;game<24;game++){
            Position expected=new Position();
            Playback player=new Playback(expected,game%4);player.start(0);
            for(int i=0;i<90 && player.playing();i++){
                List<Position> moves=expected.legal();
                Position human=moves.get(random.nextInt(moves.size())),engine=moves.get(0);
                int token=player.token();
                long now=(i+1)*9000L;
                require(player.offer(token,engine.move,now),"offer "+count);
                if(random.nextBoolean()){
                    player.hold();require(player.manual(human.move,now+1),"manual "+count);
                    expected=human;
                }else{
                    require(player.advance(token,player.due()),"auto "+count);
                    expected=engine;
                }
                require(player.position().fen().equals(expected.fen()) && !player.advance(token,now+25000),"duplicate "+count);
                count++;
            }
        }
        System.out.println("PASS "+count+" mixed manual and automatic moves");
    }
    static void blanks(){
        int w=480,h=960,row=w*4+16;
        ByteBuffer bytes=ByteBuffer.allocate(row*h);
        BoardFinder.Frame f=new BoardFinder.Frame(bytes,w,h,row,4);
        require(f.blank(),"black frame");
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)
            bytes.putInt(row*y+4*x,y<50 || y>920?0xff3456ff:0x222222ff);
        require(f.blank(),"solid frame with system bars");
        for(int y=200;y<600;y++)for(int x=20;x<420;x++)
            if((x/50+y/50)%2==1)bytes.putInt(row*y+4*x,0x888888ff);
        require(!f.blank(),"visible board");
        int[] crop=new int[Lens.S*Lens.S];
        require(BoardFinder.blank(crop),"blank crop");
        Arrays.fill(crop,crop.length/2,crop.length,0x989898);
        require(!BoardFinder.blank(crop),"nonblank crop");
        System.out.println("PASS blank and nonblank frames and crops");
    }
    public static void main(String[] args){control();special();randomTurns();blanks();}
}

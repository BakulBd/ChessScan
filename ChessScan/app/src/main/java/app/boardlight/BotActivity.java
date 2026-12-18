package app.boardlight;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static app.boardlight.Ui.*;

/** All moves are made on this board. No capture permission or network is involved. */
public final class BotActivity extends Screen {
    private final ArrayList<Position> game=new ArrayList<>();
    private final ExecutorService engine=Executors.newSingleThreadExecutor();
    private final int[] levels={0,6,20};
    private final String[] strength={"Easy","Club","Full"};
    private Stockfish fish;
    private Board board;
    private ChanceBar chances;
    private final HintPlan hints=new HintPlan();
    private TextView status,suggestion,detail,auto,hint,undo,summary;
    private boolean human=true,automatic=true,over,active,thinking;
    private int level=1,epoch;
    private Position last(){return game.get(game.size()-1);}
    private boolean myTurn(){return last().white==human;}
    public void onCreate(Bundle state){
        super.onCreate(state);
        ScanActivity.stopSharing(this);
        hints.restore(state==null?getIntent().getStringArrayListExtra("hints"):state.getStringArrayList("hints"));
        String start=state==null?getIntent().getStringExtra("start"):state.getString("start");
        try{game.add(start==null?new Position():Position.parse(start));}catch(Exception e){game.add(new Position());}
        human=last().white;
        if(state!=null){
            level=state.getInt("level",1);human=state.getBoolean("human");automatic=state.getBoolean("auto",true);
            for(String u:state.getString("played","").split(" ")){
                if(u.isEmpty())continue;Position q=last().play(u);if(q!=null)game.add(q);
            }
        }
        setup();
        if(state==null&&getIntent().getBooleanExtra("choose",false))newGame();
    }
    protected void onSaveInstanceState(Bundle s){
        StringBuilder moves=new StringBuilder();for(int i=1;i<game.size();i++)moves.append(game.get(i).move).append(' ');
        s.putString("start",game.get(0).fen());s.putString("played",moves.toString());s.putBoolean("human",human);
        s.putStringArrayList("hints",hints.save());
        s.putInt("level",level);s.putBoolean("auto",automatic);super.onSaveInstanceState(s);
    }
    private void setup(){
        startPage("Bot practice","New game",this::newGame);
        summary=line(page,"",14,SOFT,false);gap(page,6);
        status=line(page,"",19,INK,true);gap(page,11);
        board=new Board(this,last(),!human);board.maxSide=dp(this,500);board.tap=this::tap;add(page,board);
        gap(page,11);LinearLayout buttons=strip(page);
        undo=choice(buttons,"Undo",false,.74f,this::undo);
        auto=choice(buttons,"",false,1.14f,()->{automatic=!automatic;refresh();});
        hint=choice(buttons,"Hint",true,.77f,()->search(true));
        gap(page,11);LinearLayout coaching=card(page);
        suggestion=line(coaching,"",17,GREEN,true);
        chances=new ChanceBar(this,false);add(coaching,chances);
        gap(coaching,6);detail=line(coaching,"",15,INK,false);
        gap(page,13);line(page,"Practice runs locally. Tap a piece, then its destination. New game lets you choose your side and the bot’s strength.",14,SOFT,false);
        gap(page,18);
    }
    private void newGame(){
        final int[] picked={level};
        new AlertDialog.Builder(this).setTitle("Choose bot strength").setSingleChoiceItems(new String[]{"Easy","Club","Full strength"},level,(d,i)->picked[0]=i)
            .setPositiveButton("Play White",(d,i)->start(true,picked[0])).setNegativeButton("Play Black",(d,i)->start(false,picked[0]))
            .setNeutralButton("Cancel",null).show();
    }
    private void start(boolean white,int skill){
        human=white;level=skill;game.clear();hints.reset();game.add(new Position());refresh();
    }
    private void undo(){
        if(game.size()<=1)return;
        game.remove(game.size()-1);if(!myTurn()&&game.size()>1)game.remove(game.size()-1);refresh();
    }
    private void play(String move){
        Position q=last().play(move);if(q==null)return;
        game.add(q);refresh();
    }
    private void tap(int i){
        if(!myTurn()||over||!active)return;
        Position p=last();int from=board.selected;
        if(from>=0&&(board.targets&(1L<<i))!=0){
            String u=Position.square(from)+Position.square(i);
            if(Character.toUpperCase(p.b[from])=='P'&&(i<8||i>=56)){
                new AlertDialog.Builder(this).setTitle("Promote to").setItems(new String[]{"Queen","Rook","Bishop","Knight"},(d,k)->play(u+"qrbn".charAt(k))).show();
            }else play(u);
            return;
        }
        board.selected=-1;board.targets=0;
        if(i!=from&&Position.own(p.b[i],human)){
            board.selected=i;
            for(Position q:p.legal())if(Pgn.from(q)==i)board.targets|=1L<<Pgn.to(q);
        }
        board.invalidate();
    }
    private void refresh(){
        epoch++;thinking=false;
        Position p=last();board.position=p;board.flip=!human;board.selected=-1;board.targets=0;board.hint="";board.invalidate();
        summary.setText("You play "+Guide.side(human)+"   ·   "+strength[level]+" bot   ·   Move "+p.full);
        boolean checked=p.check(p.white);
        String terminal=p.legal().isEmpty()?(checked?"Checkmate · "+Guide.side(!p.white)+" wins":"Stalemate"):Rules.draw(game,game.size()-1);
        over=terminal!=null;
        chances.show(over?Chances.finished(p,terminal.startsWith("Checkmate")?"Checkmate":"Draw"):null);
        hint.setText("Hint");hint.setOnClickListener(v->search(true));
        status.setText(over?terminal:(myTurn()?"Your move":"Bot is thinking…")+(checked?"  ·  Check":""));
        auto.setText(automatic?"Auto hints on":"Auto hints off");setChoice(auto,automatic);
        enable(auto,!over&&myTurn());enable(hint,!over&&myTurn());enable(undo,game.size()>1&&(game.size()>2||game.get(0).white==human));
        suggestion.setText(over?"Game over":myTurn()?"Your choice":"Stockfish 19");
        detail.setText(over?"Start a new game or undo a move.":myTurn()?"Tap Hint for a suggested move and a line to explore.":"Calculating the bot’s reply on this device.");
        if(active&&!over&&(!myTurn()||automatic))search(myTurn());
    }
    private void search(boolean forHuman){
        if(!active||thinking||over||myTurn()!=forHuman)return;
        thinking=true;int token=++epoch;enable(hint,false);
        ArrayList<Position> copy=new ArrayList<>(game);Position p=last();int skill=level;
        if(forHuman){suggestion.setText("Finding a move…");detail.setText("You can play while Stockfish calculates.");}
        final Stockfish local=fish;
        boolean own=forHuman&&hints.local(p.fen());
        engine.execute(()->{
            try{
                Stockfish.Result result;
                if(own){
                    String move=new LocalSearch(()->Thread.currentThread().isInterrupted(),400).choose(p,p.legal());
                    Chances estimate=null;
                    try{
                        Analysis.prepare(this);
                        estimate=local.search(copy,copy.size()-1,180,20).chances;
                    }catch(java.io.IOException unavailable){/* A local hint still works. */}
                    result=new Stockfish.Result(move,"ChessScan",0,0,move,estimate);
                }else{
                    Analysis.prepare(this);
                    result=local.search(copy,copy.size()-1,forHuman?650:480,forHuman?20:levels[skill]);
                }
                Position q=p.play(result.move);if(q==null)throw new IllegalStateException();
                String san=Pgn.san(p,q);
                String why=Guide.describe(p,q);
                Guide.Path path=new Guide.Path(p,result.pv);
                main.post(()->{
                    if(!active||token!=epoch)return;thinking=false;
                    if(!forHuman){play(result.move);return;}
                    enable(hint,true);board.hint=result.move;board.invalidate();
                    hints.delivered(p.fen());chances.show(result.chances);
                    suggestion.setText(san+"   ·   "+describe(p,result.move)+"   ·   "+(own?"ChessScan":"Stockfish"));
                    detail.setText(why+(path.names.size()>1?"\n\nTry this line\n"+path.text(5):""));
                });
            }catch(Exception e){
                main.post(()->{
                    if(token!=epoch||!active)return;thinking=false;
                    suggestion.setText("Engine unavailable");detail.setText("Check free storage and try again.");
                    if(!forHuman)status.setText("Bot paused");
                    enable(hint,true);hint.setText("Retry");hint.setOnClickListener(v->{hint.setText("Hint");hint.setOnClickListener(x->search(true));search(myTurn());});
                });
            }
        });
    }
    protected void onStart(){
        super.onStart();active=true;
        fish=new Stockfish(getNoBackupFilesDir(),getApplicationInfo().nativeLibraryDir+"/libstockfish.so");refresh();
    }
    protected void onStop(){active=false;epoch++;if(fish!=null)fish.close();super.onStop();}
    protected void onDestroy(){engine.shutdownNow();super.onDestroy();}
}

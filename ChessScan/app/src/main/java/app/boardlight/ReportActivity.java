package app.boardlight;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static app.boardlight.Ui.*;

public final class ReportActivity extends Screen {
    private String id;
    private ReviewBook book;
    private ReviewBook.Loaded data;
    private Pgn game;
    private int last=-1,selected=-1,step;
    private boolean loading,active,flipped,alternate;
    private LinearLayout panel,comments;
    private TextView progress,info,counter,verdict,prev,next,choices,played,better,caption,stepBack,stepOn,moves,eval,selectSide;
    private ProgressBar bar;
    private Board board;
    private Guide.Detail detail;
    private Guide.Grade[] grades;
    private Chart graph;
    private int filter;
    private final int[] colors={GREEN,GOLD,0xffffaf67,DANGER};
    public void onCreate(Bundle state){
        super.onCreate(state);id=getIntent().getStringExtra("id");book=ReviewBook.get(this);
        if(id==null){finish();return;}
        if(state!=null){
            selected=state.getInt("selected",-1);filter=state.getInt("filter");flipped=state.getBoolean("flipped");
        }
        startPage("Game review","",null);line(page,"Loading your review…",16,SOFT,false);
    }
    protected void onSaveInstanceState(Bundle s){s.putInt("selected",selected);s.putInt("filter",filter);s.putBoolean("flipped",flipped);super.onSaveInstanceState(s);}
    private final Runnable tick=new Runnable(){public void run(){
        if(!active)return;
        if((data==null||!data.entry.ready())&&!loading&&last!=book.revision){
            loading=true;int version=book.revision;Pgn cached=game;
            book.io.execute(()->{
                ReviewBook.Loaded loaded;
                try{loaded=book.read(id,cached);}
                catch(RuntimeException unreadable){
                    main.post(()->{
                        if(!alive())return;
                        active=false;
                        startPage("Game review","Delete",ReportActivity.this::removeGame);
                        line(page,"This review could not be opened. Check storage or import a valid game again.",15,INK,false);
                    });
                    return;
                }
                main.post(()->{
                    if(!alive())return;
                    loading=false;last=version;
                    if(loaded==null){finish();return;}
                    boolean first=data==null,changed=first||data.entry.state!=loaded.entry.state||data.entry.ms!=loaded.entry.ms;
                    data=loaded;game=data.game;
                    if(data.entry.ready()){showReport();return;}
                    if(changed)waiting();
                    updateProgress();
                });
            });
        }
        if(progress!=null&&id.equals(book.active))progress.setText(book.progress);
        main.postDelayed(this,550);
    }};
    protected void onResume(){super.onResume();active=true;tick.run();}
    protected void onPause(){active=false;main.removeCallbacks(tick);super.onPause();}
    private String players(){return shortName(game.white)+"  ·  "+shortName(game.black)+"   "+game.result;}
    private String owner(int i){return Guide.side(game.at(i).white);}
    private String number(int i){return Pgn.prefix(game.at(i))+game.moves.get(i);}
    private void waiting(){
        startPage("Game review","Delete",ReportActivity.this::removeGame);
        LinearLayout box=card(page);line(box,players(),17,INK,true);gap(box,10);
        progress=line(box,"Preparing Stockfish…",16,GREEN,true);gap(box,10);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(game.size()+1);add(box,bar);
        gap(box,9);info=line(box,"",14,SOFT,false);gap(box,12);
        boolean paused=data.entry.state<0;
        add(box,btn(this,paused?"Resume":"Pause",()->book.change(id,paused?1:-1)));
        gap(page,15);line(page,"How the review works",18,INK,true);gap(page,7);
        line(page,"Stockfish checks every move for both players. ChessScan compares the played move with the engine’s choice and saves the lines on your device.",15,SOFT,false);
        gap(page,12);line(page,"You can return to the game list. If Android interrupts the review, it resumes from a saved position when you reopen ChessScan.",14,SOFT,false);
    }
    private void updateProgress(){
        ReviewBook.Entry e=data.entry;progress.setText(e.status());bar.setProgress(e.done);
        info.setText(!e.note.isEmpty()?e.note:(e.ms==ReviewBook.DEEP?"Deep review":"Quick review")+"   ·   "+Math.max(0,e.done-1)+" / "+e.count+" moves checked");
    }
    private void removeGame(){
        new AlertDialog.Builder(this).setTitle("Delete this local review?").setMessage("The original game or file stays unchanged.")
          .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,i)->{book.change(id,3);finish();}).show();
    }
    private boolean eligible(int i){return filter==0||game.at(i).white==(filter==1);}
    private void showReport(){
        progress=null;
        grades=new Guide.Grade[game.size()];
        for(int i=0;i<game.size();i++)grades[i]=new Guide.Grade(game.at(i+1).move,data.lines.get(i),data.lines.get(i+1));
        if(selected<0){
            String user=book.user();
            if(game.black.equalsIgnoreCase(user)){filter=2;flipped=true;}
            else if(game.white.equalsIgnoreCase(user))filter=1;
            selected=worst();
        }
        startPage("Game review","Options",this::options);
        TextView names=line(page,players(),16,INK,true);names.setSingleLine(true);names.setEllipsize(android.text.TextUtils.TruncateAt.END);
        gap(page,6);
        LinearLayout stats=strip(page);
        selectSide=choice(stats,"Both",false,.88f,this::side);
        choices=choice(stats,"Issues",false,1.24f,()->listMoves(true));
        choice(stats,"All moves",false,1.05f,()->listMoves(false));gap(page,7);
        counter=line(page,"",13,SOFT,false);gap(page,7);
        graph=new Chart();page.addView(graph,new LinearLayout.LayoutParams(MATCH,dp(this,49)));gap(page,9);
        panel=column(this);add(page,panel);
        LinearLayout navigation=strip(panel);
        prev=choice(navigation,"‹",false,.5f,()->select(selected-1));prev.setTextSize(23);prev.setContentDescription("Previous game move");
        verdict=text(this,"",15,INK,true);verdict.setGravity(Gravity.CENTER);flex(navigation,verdict,2.7f);
        next=choice(navigation,"›",false,.5f,()->select(selected+1));next.setTextSize(23);next.setContentDescription("Next game move");
        gap(panel,9);
        board=new Board(this,game.at(selected),flipped);board.maxSide=dp(this,480);add(panel,board);
        gap(panel,9);
        LinearLayout compare=strip(panel);
        played=choice(compare,"Played",true,1,()->variation(false));better=choice(compare,"Suggested",false,1,()->variation(true));
        TextView why=choice(compare,"Why? ↓",false,.65f,()->scroll.smoothScrollTo(0,panel.getTop()+comments.getTop()-dp(this,12)));
        why.setTextColor(GREEN);why.setContentDescription("Show move explanation");
        gap(panel,7);eval=line(panel,"",14,SOFT,true);
        gap(panel,8);LinearLayout lineNav=strip(panel);
        stepBack=choice(lineNav,"−",false,.53f,()->{step--;drawVariation();});stepBack.setContentDescription("Step back in line");
        caption=text(this,"",14,INK,true);caption.setGravity(Gravity.CENTER);flex(lineNav,caption,2.6f);
        stepOn=choice(lineNav,"+",false,.53f,()->{step++;drawVariation();});stepOn.setContentDescription("Step forward in line");
        gap(panel,7);moves=line(panel,"",15,GREEN,true);
        gap(panel,13);comments=column(this);add(panel,comments);
        gap(panel,7);add(panel,go(this,"Practice this position",this::practice));
        gap(panel,10);line(panel,"Scores are from the moving player’s side. A plus favors that player. M indicates mate. The lines show possible replies that Stockfish found.",13,SOFT,false);
        gap(page,22);select(selected);
    }
    private int worst(){
        int best=-1;
        for(int i=0;i<game.size();i++)if(eligible(i)&&(best<0||grades[i].rank>grades[best].rank||
            grades[i].rank==grades[best].rank&&grades[i].rank>0&&grades[i].loss>grades[best].loss))best=i;
        return Math.max(0,best);
    }
    private void side(){
        new AlertDialog.Builder(this).setTitle("Focus the issue list").setItems(new String[]{"Both players","White · "+game.white,"Black · "+game.black},(d,i)->{
            filter=i;flipped=i==2;select(worst());
        }).show();
    }
    private void listMoves(boolean issuesOnly){
        List<Integer> items=new ArrayList<>();List<String> labels=new ArrayList<>();
        for(int i=0;i<game.size();i++){
            if(issuesOnly&&(grades[i].rank==0||!eligible(i)))continue;
            items.add(i);labels.add(number(i)+"   ·   "+grades[i].name);
        }
        if(items.isEmpty()){toast("No moves crossed the review thresholds for this selection.");return;}
        new AlertDialog.Builder(this).setTitle(issuesOnly?"Flagged moves":"All moves").setItems(labels.toArray(new String[0]),(d,k)->select(items.get(k))).show();
    }
    private void practice(){
        startActivity(new Intent(this,BotActivity.class).putExtra("start",game.at(selected).fen()));
    }
    private void options(){
        boolean reviewed=data.entry.ms==ReviewBook.DEEP;
        new AlertDialog.Builder(this).setTitle("Review options").setItems(new String[]{"Flip the board","How moves are scored",reviewed?"Run deep review again":"Deep review","Delete local review"},(d,k)->{
            if(k==0){flipped=!flipped;drawVariation();}
            if(k==1)new AlertDialog.Builder(this).setTitle("How to read the review")
                .setMessage("The graph shows White’s advantage above the center line and Black’s below it. Tap the graph to visit a move. Colored dots mark flagged moves.\n\nAn inaccuracy loses at least 0.50 pawns, a mistake 1.00 and a blunder 2.00. Forced mates are assessed separately. Best means the first engine choice. Close means there was no clear loss at this search depth.\n\nThe score compares two searches from the moving player’s perspective. The played line begins with the actual move and continues with engine replies. The suggested line begins with the engine’s choice. Use − and + to explore either line.\n\nStockfish 19 uses "+data.entry.ms+" ms per position in this review. A longer search may change the findings.").setPositiveButton("Done",null).show();
            if(k==2)new AlertDialog.Builder(this).setTitle("Run deeper analysis?").setMessage("This replaces the saved analysis with a 650 ms search per position and uses more battery.")
                .setNegativeButton("Cancel",null).setPositiveButton("Analyze",(x,j)->{book.change(id,2);data=null;last=-1;selected=-1;startPage("Game review","",null);line(page,"Starting deep review…",15,INK,true);}).show();
            if(k==3)removeGame();
        }).show();
    }
    private void select(int i){
        if(i<0||i>=game.size())return;
        selected=i;int[] count=new int[4];
        for(int k=0;k<game.size();k++)if(eligible(k))count[grades[k].rank]++;
        selectSide.setText(new String[]{"Both","White","Black"}[filter]+" ▾");
        choices.setText((count[1]+count[2]+count[3])+" flagged");
        counter.setText("Blunders  "+count[3]+"     Mistakes  "+count[2]+"     Inaccuracies  "+count[1]);
        detail=new Guide.Detail(game,i,data.lines.get(i),data.lines.get(i+1));
        verdict.setText(number(i)+"   ·   "+detail.grade.name);verdict.setTextColor(colors[detail.grade.rank]);
        enable(prev,i>0);enable(next,i<game.size()-1);
        played.setText("Played  "+game.moves.get(i));
        better.setText(detail.grade.top?"Best move":"Better  "+detail.better.names.get(0));
        if(detail.grade.rank==0&&!detail.grade.top)better.setText("Engine  "+detail.better.names.get(0));
        enable(better,!detail.grade.top);graph.invalidate();
        comments.removeAllViews();
        LinearLayout what=card(comments);
        line(what,detail.grade.rank==0?"Move explanation":"Why it matters",17,INK,true);gap(what,6);
        line(what,detail.impact,15,colors[detail.grade.rank],true);gap(what,8);
        line(what,detail.why,15,INK,false);
        if(!detail.grade.top){
            gap(comments,9);LinearLayout instead=card(comments);
            line(instead,"Why "+detail.better.names.get(0)+" works",17,GREEN,true);gap(instead,6);
            line(instead,detail.plan,15,INK,false);gap(instead,7);line(instead,detail.better.text(6),15,GREEN,true);
        }
        if(detail.grade.rank>0){
            gap(comments,12);line(comments,"Next time",16,GOLD,true);gap(comments,4);line(comments,detail.advice,15,SOFT,false);
        }
        gap(comments,10);
        int nextFlag=-1;
        for(int j=1;j<game.size();j++){
            int k=(i+j)%game.size();if(eligible(k)&&grades[k].rank>0){nextFlag=k;break;}
        }
        final int jump=nextFlag;
        LinearLayout readMore=strip(comments);
        choice(readMore,"Back to board",false,1,()->scroll.smoothScrollTo(0,0));
        if(jump>=0)choice(readMore,"Next issue  ›",false,1,()->select(jump));
        variation(false);
        scroll.scrollTo(0,0);
    }
    private void variation(boolean alt){
        alternate=alt;step=0;setChoice(played,!alt);setChoice(better,alt);drawVariation();
    }
    private void drawVariation(){
        Guide.Path path=alternate?detail.better:detail.actual;
        step=Math.max(0,Math.min(path.names.size(),step));
        Position p=path.positions.get(step);
        board.position=p;board.flip=flipped;board.hint=step<path.names.size()?path.positions.get(step+1).move:"";board.invalidate();
        caption.setText(step==0?owner(selected)+" to move":step+" / "+path.names.size()+"    "+path.names.get(step-1));
        enable(stepBack,step>0);enable(stepOn,step<path.names.size());
        Guide.Grade g=detail.grade;
        String after=g.after==Stockfish.MATE?"Mate":Guide.score(g.after);
        String playedName=game.moves.get(selected),bestName=detail.better.names.get(0);
        if(alternate)eval.setText(owner(selected)+"   ·   "+bestName+"  "+Guide.score(g.before)+"    Played "+playedName+"  "+after);
        else eval.setText(owner(selected)+"   ·   Before  "+Guide.score(g.before)+"    After "+playedName+"  "+after);
        moves.setText((alternate?"Suggested line\n":"Played move + engine replies\n")+path.text(8));
    }
    final class Chart extends View {
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        Chart(){super(ReportActivity.this);setContentDescription("Evaluation by move, White above center and Black below");setBackground(box(getContext(),CARD,10));}
        float x(int i){return 9+(getWidth()-18f)*(i+.5f)/game.size();}
        float y(int i){
            double v=data.lines.get(i).score*(game.at(i).white?1:-1);
            return (float)(getHeight()*(.5-.4*Math.tanh(v/350.)));
        }
        protected void onDraw(Canvas c){
            if(data==null||data.lines.size()<=game.size())return;
            brush.setColor(SKY);brush.setStrokeWidth(2);c.drawLine(0,getHeight()/2f,getWidth(),getHeight()/2f,brush);
            brush.setColor(SOFT);brush.setStrokeWidth(dp(getContext(),1.3f));
            for(int i=1;i<game.size();i++)c.drawLine(x(i-1),y(i),x(i),y(i+1),brush);
            for(int i=0;i<game.size();i++)if(grades[i].rank>0&&eligible(i)){brush.setColor(colors[grades[i].rank]);c.drawCircle(x(i),y(i+1),dp(getContext(),3),brush);}
            brush.setColor(GREEN);c.drawLine(x(selected),4,x(selected),getHeight()-4,brush);c.drawCircle(x(selected),y(selected+1),dp(getContext(),4),brush);
        }
        public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){performClick();select(Math.max(0,Math.min(game.size()-1,(int)((e.getX()-9)*game.size()/(getWidth()-18)))));}
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
}

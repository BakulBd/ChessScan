package app.boardlight;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.drawable.Icon;
import android.os.*;
import android.util.Rational;
import android.view.*;
import android.widget.*;
import java.util.Collections;
import static app.boardlight.Ui.*;

/** The only board the app moves on is this local, editable copy. No screen capture. */
public final class StudioActivity extends Activity {
    private static final String TOGGLE="app.boardlight.PLAYBACK";
    private static final String SPEED="playSpeed";
    private final Handler main=new Handler(Looper.getMainLooper());
    private Playback game;
    private Analysis analysis;
    private FrameLayout root;
    private Board board;
    private Editor editor;
    private View layout;
    private TextView title,line,source,play,undo,pace,compact;
    private ChanceBar chances;
    private ProgressBar progress;
    private String explanation="",error="";
    private Chances estimate;
    private boolean flipped,pip,visible,editingOnStart,canFloat,receiverActive;
    private boolean resumeAfterResize,coach;
    private boolean floatOnStart;
    private static final class Session {
        final Playback game;
        final boolean running;
        Session(Playback game,boolean running){this.game=game;this.running=running;}
    }
    private int width,height;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(TOGGLE.equals(intent.getAction()) && visible && pip)toggle();
        }
    };

    static Intent open(Context c,Position p,boolean flip,boolean edit,HintPlan plan){
        Intent i=new Intent(c,StudioActivity.class).putExtra("fen",p.fen())
            .putExtra("flip",flip).putExtra("edit",edit);
        if(plan!=null)i.putStringArrayListExtra("sources",plan.save());
        return i;
    }

    static Intent coach(Context c,Position p,boolean flip,HintPlan plan){
        return open(c,p,flip,true,plan).putExtra("coach",true);
    }

    @Override protected void onCreate(Bundle saved){
        coach=getIntent().getBooleanExtra("coach",false);
        super.onCreate(saved);
        ScanActivity.stopSharing(this);
        int speed=getSharedPreferences("playback",0).getInt(SPEED,1);
        Position start;
        try{start=Position.parse(saved!=null?saved.getString("fen"):getIntent().getStringExtra("fen"));}
        catch(RuntimeException bad){start=new Position();editingOnStart=true;}
        Session session=(Session)getLastNonConfigurationInstance();
        if(session!=null)game=session.game;
        else{
            game=new Playback(start,speed);
            game.plan.restore(saved==null?getIntent().getStringArrayListExtra("sources"):saved.getStringArrayList("sources"));
        }
        flipped=saved==null?getIntent().getBooleanExtra("flip",false):saved.getBoolean("flip");
        editingOnStart|=saved==null && getIntent().getBooleanExtra("edit",false);
        if(!editingOnStart && (session!=null?session.running:saved==null && !coach))game.start(now());
        canFloat=getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
        floatOnStart=canFloat && saved==null && !editingOnStart && getIntent().getBooleanExtra("floating",false);
        if(canFloat){
            IntentFilter filter=new IntentFilter(TOGGLE);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,filter,RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver,filter);
            receiverActive=true;
        }
        root=new FrameLayout(this);root.setBackgroundColor(BG);
        board=new Board(this,game.position(),flipped);board.fill=true;
        board.pressed=()->{game.hold();main.removeCallbacks(tick);board.stopAnimation();};
        board.cancelled=this::deselect;
        board.tap=this::tap;
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                v.post(this::fit);
                return insets;
            });
        }
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->v.post(this::fit));
        setContentView(root);
        if(editingOnStart)edit();
    }

    private long now(){return SystemClock.uptimeMillis();}
    private void fit(){
        if(isDestroyed())return;
        int w=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight();
        int h=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        if(w<=0 || h<=0 || (w==width && h==height))return;
        width=w;height=h;
        if(layout!=null)root.removeView(layout);
        if(board.getParent()!=null)((ViewGroup)board.getParent()).removeView(board);
        if(pip){
            LinearLayout mini=column(this);layout=mini;mini.setGravity(Gravity.CENTER);
            int side=Math.max(1,Math.min(w,h-dp(this,20)));
            mini.addView(board,new LinearLayout.LayoutParams(side,side));
            compact=text(this,"",11,GREEN,true);compact.setGravity(Gravity.CENTER);add(mini,compact);
        }else{
            boolean wide=w>h && w>=dp(this,510);
            boolean tight=h<dp(this,wide?330:660);
            LinearLayout body=wide?row(this):column(this);
            pad(body,tight?8:12,tight?4:10);body.setGravity(Gravity.CENTER);
            ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
            scroll.addView(body);layout=scroll;
            int side=wide?Math.min(h-dp(this,tight?8:20),w-dp(this,280)):
                Math.min(w-dp(this,tight?16:24),Math.max(h-dp(this,tight?270:325),h/2));
            side=Math.max(dp(this,130),Math.min(side,dp(this,680)));
            LinearLayout controls=column(this);
            LinearLayout head=row(this);
            TextView brand=text(this,"ChessScan",19,INK,true);flex(head,brand,1);
            if(canFloat){
                head.addView(small(button(this,"Float",SKY,GREEN,this::enterFloat)));gap(head,7);
            }
            TextView close=small(btn(this,"×",this::finish));close.setTextSize(22);
            close.setContentDescription(coach?"Exit local board":"Exit Auto Play");
            head.addView(close,new LinearLayout.LayoutParams(dp(this,42),dp(this,42)));
            if(wide){add(controls,head);gap(controls,tight?3:7);}
            else{add(body,head);gap(body,tight?4:10);}
            body.addView(board,new LinearLayout.LayoutParams(side,side));
            gap(body,tight?6:wide?18:12);
            if(wide)flex(body,controls,1);else add(body,controls);

            LinearLayout info=column(this);info.setBackground(box(this,CARD,17));
            pad(info,tight?8:12,tight?5:11);add(controls,info);
            title=text(this,"",tight?12:13,GREEN,true);add(info,title);gap(info,tight?1:4);
            line=text(this,"",tight?16:19,INK,true);add(info,line);gap(info,tight?1:4);
            source=text(this,"",tight?13:14,SOFT,false);add(info,source);gap(info,tight?1:6);
            chances=new ChanceBar(this,true);add(info,chances);
            progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            info.addView(progress,new LinearLayout.LayoutParams(MATCH,dp(this,9)));
            gap(controls,tight?4:10);
            LinearLayout primary=row(this);add(controls,primary);
            undo=btn(this,"Undo",this::backOne);flex(primary,undo,1);gap(primary,6);
            play=go(this,"Play",this::toggle);flex(primary,play,1.45f);gap(primary,6);
            pace=btn(this,"",this::changeSpeed);flex(primary,pace,1);
            if(tight){small(undo);small(play);small(pace);}
            LinearLayout tools=row(this);gap(controls,tight?4:7);add(controls,tools);
            flex(tools,small(btn(this,"Edit",this::edit)),1);gap(tools,6);
            flex(tools,small(btn(this,"Flip",()->{board.flip=flipped=!flipped;board.invalidate();})),1);gap(tools,6);
            flex(tools,small(btn(this,"Restart",this::restart)),1.1f);
        }
        root.addView(layout,0,new FrameLayout.LayoutParams(MATCH,MATCH));
        render();
    }

    private void render(){
        if(layout==null)return;
        boolean running=game.playing();
        getWindow().getDecorView().setKeepScreenOn(running);
        Position p=game.position();
        String side=p.white?"White":"Black";
        String result=game.outcome();
        if(pip){
            compact.setText(result!=null?result:running?"ChessScan  ·  "+side+" to move":coach?side+"  "+(board.hint.isEmpty()?"…":describe(p,board.hint)):"ChessScan  ·  Paused");
            return;
        }
        title.setText(coach && !running?"LOCAL BOARD   ·   "+(result==null?"Auto hints":"Finished"):
            "AUTO PLAY   ·   "+(running?"Move "+p.full:result==null?"Paused":"Finished"));
        progress.setVisibility(coach && !running?View.GONE:View.VISIBLE);
        String action=board.selected>=0?name(p.b[board.selected])+" "+Position.square(board.selected):
            board.hint.isEmpty()?"To move":describe(p,board.hint);
        line.setText(result!=null?result:side+"  ·  "+action);
        source.setText(!error.isEmpty()?error:result!=null?"Undo to try a different move":
            board.selected>=0?"Tap a target or tap the piece again":
            !explanation.isEmpty()?explanation:running?"Analyzing… Tap a piece to take over." :coach?"Checking the position…":"Play a move or resume both sides.");
        source.setTextColor(error.isEmpty()?SOFT:DANGER);
        chances.show(result!=null?Chances.finished(p,result):estimate);
        if(result==null && estimate==null)chances.setVisibility(View.INVISIBLE);
        progress.setProgress((int)(1000*game.fraction(now())));
        undo.setEnabled(game.canUndo());undo.setAlpha(game.canUndo()?1f:.45f);
        play.setText(result!=null?"Replay":running?"Pause":coach?"Auto Play":"Play");
        pace.setText(Playback.LABELS[game.speed()]);
        pace.setContentDescription("Move interval "+Playback.LABELS[game.speed()]+". Tap to change.");
    }
    private void clear(){
        main.removeCallbacks(tick);
        if(analysis!=null)analysis.cancel();
        error=explanation="";estimate=null;
        board.selected=-1;board.targets=0;board.hint="";
    }
    private void turn(boolean animate){
        clear();
        if(animate)board.play(game.position());
        else{board.stopAnimation();board.position=game.position();board.invalidate();}
        render();updateFloat();
        if(!visible || game.outcome()!=null || (!game.playing() && !coach))return;
        final boolean animateMoves=game.playing();
        if(analysis==null)analysis=new Analysis(this);
        int token=game.token();
        Position origin=game.position();
        analysis.search(origin,game.plan,true,(move,detail,odds)->{
            if(!visible || token!=game.token() || origin!=game.position() || animateMoves!=game.playing())return;
            boolean accepted=animateMoves?game.offer(token,move,now()):origin.play(move)!=null;
            if(!accepted){
                game.pause();error=move.isEmpty()?detail:"Move unavailable. Tap Play to retry.";
                render();updateFloat();return;
            }
            game.plan.delivered(origin.fen());
            board.hint=move;board.invalidate();estimate=odds;
            String effect=MoveInsight.explain(origin,move);
            explanation=effect.isEmpty() || detail.contains("mate") || detail.contains("Mate")?detail:
                (detail.startsWith("ChessScan")?"ChessScan":"Stockfish")+"  ·  "+effect;
            render();schedule();
        });
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!visible || !game.waiting())return;
            long time=now();
            if(game.advance(game.token(),time)){turn(true);return;}
            if(!pip && progress!=null)progress.setProgress((int)(1000*game.fraction(time)));
            main.postDelayed(this,Math.max(1,Math.min(pip?200:50,game.due()-time)));
        }
    };
    private void schedule(){
        main.removeCallbacks(tick);
        if(visible && game.waiting())main.post(tick);
    }
    private void deselect(){
        board.selected=-1;board.targets=0;board.invalidate();
        game.release(now());render();schedule();
    }
    private void tap(int target){
        if(pip || game.outcome()!=null){deselect();return;}
        Position p=game.position();
        if(board.selected>=0 && (board.targets&(1L<<target))!=0){
            String move=Position.square(board.selected)+Position.square(target);
            if(Character.toUpperCase(p.b[board.selected])=='P' && (target<8||target>=56)){
                new AlertDialog.Builder(this).setTitle("Promote to")
                    .setItems(new String[]{"Queen","Rook","Bishop","Knight"},(d,i)->{
                        if(game.position()==p)manual(move+"qrbn".charAt(i));
                    }).setOnCancelListener(d->deselect()).show();
            }else manual(move);
            return;
        }
        if(board.selected==target || !Position.own(p.b[target],p.white)){deselect();return;}
        long targets=0;
        for(Position next:p.legal())if(next.move.startsWith(Position.square(target)))
            targets|=1L<<Position.index(next.move.substring(2,4));
        if(targets==0){deselect();return;}
        board.selected=target;board.targets=targets;board.invalidate();
        game.hold();render();
    }
    private void manual(String move){if(game.manual(move,now()))turn(true);else deselect();}
    private void toggle(){
        if(game.outcome()!=null){restart();return;}
        if(game.playing())game.pause();else game.start(now());
        turn(false);
    }
    private void backOne(){game.undo(now());turn(false);}
    private void restart(){game.restart(now());if(!coach)game.start(now());turn(false);}
    private void changeSpeed(){
        game.cycleSpeed(now());
        getSharedPreferences("playback",0).edit().putInt(SPEED,game.speed()).apply();
        render();schedule();
    }
    private void edit(){
        if(editor!=null)return;
        boolean setup=editingOnStart;
        boolean resume=game.playing() || (setup && !coach);
        editingOnStart=false;game.pause();clear();render();updateFloat();
        editor=new Editor(this,game.position(),flipped,0,resume?"Check the board and turn. Apply starts Auto Play.":coach?"Enter moves here for automatic hints. Check the turn or paste FEN.":"Set the board and turn, then tap Apply.",false,(p,f)->{
            closeEditor();board.flip=flipped=f;
            Playback previous=game;
            game=new Playback(p,previous.speed());
            if(coach && previous.position().fen().equals(p.fen()))game.plan.restore(previous.plan.save());
            if(resume)game.start(now());
            turn(false);
        },()->{
            closeEditor();
            if(setup){finish();return;}
            if(visible){if(resume)game.start(now());turn(false);}
        });
        root.addView(editor,new FrameLayout.LayoutParams(MATCH,MATCH));
    }
    private void closeEditor(){if(editor!=null){root.removeView(editor);editor=null;}}
    @Override public void onBackPressed(){if(editor!=null)editor.cancel();else super.onBackPressed();}

    private PictureInPictureParams floatParams(){
        boolean run=game.playing();
        String action=run?"Pause":"Play";
        Icon icon=Icon.createWithResource(this,run?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play);
        PendingIntent pending=PendingIntent.getBroadcast(this,21,new Intent(TOGGLE).setPackage(getPackageName()),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        RemoteAction button=new RemoteAction(icon,action,action,pending);
        return new PictureInPictureParams.Builder().setAspectRatio(new Rational(9,10))
            .setActions(Collections.singletonList(button)).build();
    }
    private void updateFloat(){
        if(pip && visible)try{setPictureInPictureParams(floatParams());}catch(IllegalStateException ignored){}
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus && floatOnStart)root.post(()->{
            if(!floatOnStart || !hasWindowFocus() || !visible || isFinishing() || isDestroyed())return;
            floatOnStart=false;
            if(!pip && editor==null)enterFloat();
        });
    }
    private void enterFloat(){
        deselect();
        try{if(enterPictureInPictureMode(floatParams()))return;}
        catch(IllegalStateException|SecurityException denied){/* Keep full-screen playback usable. */}
        Toast.makeText(this,"Picture-in-picture is unavailable. Auto Play stays here.",Toast.LENGTH_LONG).show();
    }
    @Override public void onPictureInPictureModeChanged(boolean active,Configuration cfg){
        super.onPictureInPictureModeChanged(active,cfg);pip=active;width=0;root.post(this::fit);
    }
    @Override protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);
        s.putString("fen",game.position().fen());s.putBoolean("flip",flipped);
        s.putStringArrayList("sources",game.plan.save());
    }
    @Override protected void onStart(){
        super.onStart();visible=true;
        if(editor==null)turn(false);
    }
    @Override protected void onStop(){
        resumeAfterResize=isChangingConfigurations() && game.playing();
        visible=false;game.pause();clear();
        if(analysis!=null){analysis.close();analysis=null;}
        super.onStop();
    }
    @Override public Object onRetainNonConfigurationInstance(){return new Session(game,resumeAfterResize);}
    @Override protected void onDestroy(){
        main.removeCallbacksAndMessages(null);
        if(receiverActive)unregisterReceiver(receiver);
        if(analysis!=null)analysis.close();
        super.onDestroy();
    }
}

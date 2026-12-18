package app.boardlight;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.display.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.io.InputStream;
import java.nio.ByteBuffer;
import static android.view.WindowManager.LayoutParams.*;
import static app.boardlight.Ui.*;
import app.boardlight.PanelFit.Page;

/**
 * Core feature in both APK and Play builds. Keep Start overlay, the 1.7
 * Menu strip and automatic board tracking together. Float is local practice.
 * Restore the window only within the current user-approved sharing session.
 * See OVERLAY.md for the release checks and lifecycle boundaries.
 */
public final class OverlayService extends Service {
    static volatile boolean running;
    static final String SHOW="app.boardlight.SHOW_PANEL";
    private static final String CHANNEL="boardlight-session",STOP="app.boardlight.STOP";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService vision=Executors.newSingleThreadExecutor();
    private WindowManager wm;
    private Context ui;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Analysis analysis;
    private final HintPlan hints=new HintPlan();
    private final AutoScan stability=new AutoScan();
    private boolean automatic,thinking,needsReview;
    private static final class Hint {
        final String fen,move,note,line;
        final Chances chances;
        Hint(String fen,String move,String note,Chances chances,String line){
            this.fen=fen;this.move=move;this.note=note;this.chances=chances;this.line=line;
        }
    }
    private Hint pending,lastShown;
    private ChanceBar chances;
    private boolean verifying,refreshOnResume;
    private int density;
    private final Runnable resize=this::resizeDisplay;
    private TextView autoButton,toolsButton,fold,menu,quickButton,adjustButton;
    private TextView lessButton;
    private Page page=Page.STRIP;
    private boolean tightMenu,dragging;
    private int layoutVersion;
    private boolean resumeGrid;
    private final Runnable frameTimeout=()->{
        if(!this.destroyed && reader!=null)missingCapture("No screen image");
    };
    private CharSequence summary="";
    private String explanation="";
    private CharSequence fullLabel="";
    private LinearLayout gameControls,scanControls;
    private boolean unavailable;
    private LinearLayout playControls;
    private int width,height;
    private LinearLayout bar;
    private WindowManager.LayoutParams barParams;
    private View modal,arrow;
    private TextView label,scan,gridButton,editButton;
    private boolean screenReceiverActive;
    private final BroadcastReceiver screenOff=new BroadcastReceiver(){
        @Override public void onReceive(Context context, Intent i){stopSelf();}
    };
    // Count only our own activity windows. The local puzzle and the help
    // screens must not replace the board that was being followed externally.
    private final java.util.Set<Activity> ownScreens=new java.util.HashSet<>();
    private final Application.ActivityLifecycleCallbacks visibility=new Application.ActivityLifecycleCallbacks(){
        public void onActivityStarted(Activity a){
            if(a.isInMultiWindowMode() || !ownScreens.add(a) || ownScreens.size()!=1)return;
            if(automatic && modal==null){
                cancelWork();releaseSurface();stability.reset();
                refreshOnResume=true;
                tell("Return to the board");
            }
        }
        public void onActivityStopped(Activity a){
            if(ownScreens.remove(a) && ownScreens.isEmpty() && automatic)schedule(180);
        }
        public void onActivityCreated(Activity a,Bundle state){}
        public void onActivityResumed(Activity a){}
        public void onActivityPaused(Activity a){}
        public void onActivitySaveInstanceState(Activity a,Bundle state){}
        public void onActivityDestroyed(Activity a){onActivityStopped(a);}
    };
    private Rect rect;
    private boolean flipped,busy,destroyed;
    private Position position=new Position();
    private Lens lens;
    private boolean calibrated;
    private Midgame shapes; // worker thread only
    private static final int LEARN=1,SCAN=2,FIND=3,MIDDLE=4,AUTO=5,RELOCATE=6,RECOVER=7;
    private final Runnable poll=()->{if(automatic)capture(rect==null?RELOCATE:AUTO);};
    private final Runnable relocate=()->{if(automatic)capture(RELOCATE);};
    private int generation;
    private final Runnable hide=this::clearArrow;
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){stopSelf();}
        @Override public void onCapturedContentResize(int w,int h){
            if(width!=0 && (Math.abs(w-width)>4 || Math.abs(h-height)>4))queueResize();
        }
    };
    @Override public IBinder onBind(Intent intent){return null;}
    private void finishWith(String s){
        if(!destroyed)Toast.makeText(this,s,Toast.LENGTH_LONG).show();
        stopSelf();
    }
    private Notification notification(){
        NotificationManager m=getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL,"Board overlay",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,12,new Intent(this,OverlayService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent show=PendingIntent.getService(this,13,new Intent(this,OverlayService.class).setAction(SHOW),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.status)
            .setContentTitle("ChessScan: Move Analyzer · Screen sharing")
            .setContentText("Show panel brings the controls back. Stop ends sharing.")
            .setContentIntent(show)
            .addAction(new Notification.Action.Builder(null,"Show panel",show).build())
            .setColor(GREEN).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,"Stop",stop).build());
        if(Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null || STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(SHOW.equals(intent.getAction())){
            if(running && !destroyed && bar!=null)showPanel();
            else stopSelf();
            return START_NOT_STICKY;
        }
        if(running)return START_NOT_STICKY;
        try{
            Intent data=intent.getParcelableExtra("grant");
            if(data==null || !Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
            startForeground(7,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Display screen=getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            Context viewContext=createDisplayContext(screen);
            if(Build.VERSION.SDK_INT>=30)viewContext=viewContext.createWindowContext(TYPE_APPLICATION_OVERLAY,null);
            ui=new ContextThemeWrapper(viewContext,R.style.AppTheme);
            wm=ui.getSystemService(WindowManager.class);
            if(Build.VERSION.SDK_INT>=30){
                Rect bounds=wm.getMaximumWindowMetrics().getBounds();width=bounds.width();height=bounds.height();
            }else{
                DisplayMetrics dm=new DisplayMetrics();screen.getRealMetrics(dm);width=dm.widthPixels;height=dm.heightPixels;
            }
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,data);
            projection.registerCallback(callback,main);
            // The display has no output surface between captures.
            density=getResources().getConfiguration().densityDpi;
            display=projection.createVirtualDisplay("ChessScan: Move Analyzer",width,height,density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,null,null,main);
            if(display==null)throw new IllegalStateException("No display");
            IntentFilter sleep=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screenOff,sleep,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screenOff,sleep);
            screenReceiverActive=true;
            running=true;analysis=new Analysis(this);analysis.warmUp();makeBar();
            getApplication().registerActivityLifecycleCallbacks(visibility);
            ResultReceiver ready=intent.getParcelableExtra("ready");
            final int first=generation;
            if(ready!=null)bar.post(()->{
                if(!running || destroyed || !bar.isAttachedToWindow())return;
                // The activity acknowledges only an explicit Find board request
                // and only after leaving the screen. A manual action wins races.
                Bundle actions=new Bundle();
                actions.putParcelable("find",new ResultReceiver(main){
                    @Override protected void onReceiveResult(int code,Bundle ignored){
                        if(code==Activity.RESULT_OK && first==generation && !destroyed && !busy && modal==null)
                            capture(FIND,2);
                    }
                });
                ready.send(Activity.RESULT_OK,actions);
            });
        }catch(RuntimeException e){finishWith("Unable to start. Check overlay and full-screen sharing permissions.");}
        return START_NOT_STICKY;
    }
    private WindowManager.LayoutParams window(int w,int h,int flags){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;
        if((flags&FLAG_LAYOUT_IN_SCREEN)!=0){
            if(Build.VERSION.SDK_INT>=30){
                p.setFitInsetsTypes(0);
                p.layoutInDisplayCutoutMode=LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }else p.layoutInDisplayCutoutMode=LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        p.setTitle("ChessScan: Move Analyzer");return p;
    }
    private void attach(View v,WindowManager.LayoutParams p){
        try{wm.addView(v,p);}
        catch(RuntimeException ex){
            if(!Settings.canDrawOverlays(this) || v==bar){
                finishWith("Unable to show the panel. Check display permissions.");
            }else if(v==arrow){
                // The arrow is optional. Coordinates and all controls stay usable.
                arrow=null;
            }else if(v==modal){
                closeModal();tell("Couldn’t open the editor. Try again.");
            }
        }
    }
    // Reposition an existing session only. Never reacquire capture permission
    // or dismiss an in-progress edit in response to a notification tap.
    private void showPanel(){
        if(!Settings.canDrawOverlays(this)){finishWith("Allow display over other apps to use the panel.");return;}
        if(modal!=null){
            modal.setAlpha(1f);modal.setVisibility(View.VISIBLE);return;
        }
        dragging=false;
        page=Page.STRIP;
        barParams.x=Math.max(0,(width-barParams.width)/2);
        barParams.y=dp(ui,12);
        if(!busy)bar.setVisibility(View.VISIBLE);
        updateControls();
        movePanel();
    }
    private void movePanel(){
        if(destroyed || !running)return;
        if(!bar.isAttachedToWindow()){
            if(bar.getParent()==null && Settings.canDrawOverlays(this))attach(bar,barParams);
            return;
        }
        try{wm.updateViewLayout(bar,barParams);}
        catch(RuntimeException ex){
            if(!Settings.canDrawOverlays(this)){stopSelf();return;}
            // A stale window after a display change gets one fresh attachment.
            remove(bar);
            barParams.x=Math.max(0,(width-barParams.width)/2);barParams.y=dp(ui,12);
            attach(bar,barParams);
        }
    }
    private void remove(View v){
        if(v!=null && v.isAttachedToWindow())try{wm.removeViewImmediate(v);}catch(IllegalArgumentException ignored){}
    }
    private void closeModal(){remove(modal);modal=null;if(bar!=null)bar.setVisibility(View.VISIBLE);}
    private void clearArrow(){
        main.removeCallbacks(hide);
        remove(arrow);arrow=null;
    }
    private void cancelWork(){
        generation++;thinking=false;analysis.cancel();clearArrow();
        explanation="";
        pending=null;refreshOnResume=false;chances.show(null);
        main.removeCallbacks(poll);main.removeCallbacks(relocate);
    }
    private void setAuto(boolean enabled){
        page=Page.STRIP;
        automatic=enabled;stability.reset();main.removeCallbacks(poll);main.removeCallbacks(relocate);
        if(!enabled)pending=null;
        autoButton.setText(enabled?"Pause auto":"Start auto");
        autoButton.setSelected(enabled);
        autoButton.setBackground(box(ui,enabled?SKY:GREEN,11));
        autoButton.setTextColor(enabled?GREEN:DARK);
        updateControls();
        if(enabled && !thinking){
            clearArrow();
            if(needsReview){needsReview=false;tell("Checking…");}
            schedule(80);
        }
    }
    private void schedule(int delay){
        main.removeCallbacks(poll);
        if(automatic && !destroyed && !busy && modal==null)main.postDelayed(poll,delay);
    }
    private void toggleAuto(){
        if(!calibrated)return;
        if(automatic){
            cancelWork();releaseSurface();setAuto(false);tell("Paused");
        }else if(!busy){
            refreshOnResume=true;setAuto(true);
        }
    }
    private void autoResult(AutoScan.Action action,Midgame.Result next,int[] pixels){
        busy=false;bar.setVisibility(View.VISIBLE);
        if(action==AutoScan.Action.PAUSE){
            cancelWork();needsReview=true;setAuto(false);tell("Check the board");
        }else if(action==AutoScan.Action.RELOCATE){
            cancelWork();
            tell("Finding board…");
            main.postDelayed(relocate,180);
        }else if(action==AutoScan.Action.ACCEPT){
            // A newer position supersedes any search still awaiting verification.
            pending=null;
            acceptTracked(next,pixels);
        }else if(action==AutoScan.Action.WAIT && !explanation.isEmpty()){
            // Do not leave the old move or odds on an unverified position.
            // A cancelled drag may return to the same FEN on the next poll.
            explanation="";chances.show(null);refreshOnResume=true;
            tell("Checking…");schedule(125);
        }else if(action==AutoScan.Action.UNCHANGED && refreshOnResume){
            hint(true);
        }else if(action==AutoScan.Action.UNCHANGED && pending!=null){
            if(verifying)showSuggestion(pending);
            else schedule(0);
        }else schedule(action==AutoScan.Action.WAIT?125:360);
    }
    private void retryBoard(){
        int delay=stability.retryDelay();
        if(delay==0){autoResult(AutoScan.Action.PAUSE,null,null);return;}
        cancelWork();
        tell("Finding board…");
        main.postDelayed(relocate,delay);
    }
    private void scanError(int mode,String message){
        if(mode==RELOCATE)retryBoard();
        else if(mode==AUTO)autoResult(stability.failed(),null,null);
        else{setAuto(false);tell(message);}
    }
    private void missingCapture(String reason){
        cancelWork();releaseSurface();
        unavailable=true;needsReview=false;setAuto(false);tell(reason);
    }
    private void openBoard(boolean coach,boolean editFirst){
        if(destroyed)return;
        try{
            Intent demo=coach?StudioActivity.coach(this,position,flipped,hints):
                StudioActivity.open(this,position,flipped,editFirst,editFirst?null:hints);
            startActivity(demo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            cancelWork();releaseSurface();stopSelf();
        }catch(RuntimeException denied){
            missingCapture("Open Auto Play → Local board in ChessScan.");
        }
    }
    private void practiceBot(){
        if(destroyed)return;
        try{
            startActivity(new Intent(this,BotActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("start",position.fen()).putStringArrayListExtra("hints",hints.save()));
            cancelWork();releaseSurface();stopSelf();
        }catch(RuntimeException denied){
            Toast.makeText(ui,"Open Bot practice in ChessScan.",Toast.LENGTH_SHORT).show();
        }
    }
    private boolean slim(){return automatic && page.strip();}
    private boolean shortHeader(){
        return slim() || page==Page.ADJUST || (page==Page.MENU && tightMenu);
    }
    private void updateControls(){
        boolean compact=page==Page.MINI,lesson=page==Page.LESSON,adjusting=page==Page.ADJUST;
        boolean controls=!page.tools() && !slim();
        label.setMaxLines(compact || adjusting?1:lesson?7:automatic?2:4);
        if((automatic || adjusting) && !lesson){
            fitText(label,15);
        }else{
            label.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            label.setTextSize(lesson?14:15);
        }
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        refreshLabel();
        menu.setVisibility(automatic && (page==Page.STRIP || page==Page.MENU)?View.VISIBLE:View.GONE);
        menu.setText(page==Page.MENU?"Less":"Menu");
        adjustButton.setText(lesson?"Adjust":"New game");
        lessButton.setVisibility(page.tools()?View.VISIBLE:View.GONE);
        lessButton.setText(lesson?"Back":"Less");
        fold.setVisibility(slim()?View.VISIBLE:View.GONE);
        fold.setText(compact?"+":"−");
        fold.setContentDescription(compact?"Expand overlay":"Minimize overlay");
        scanControls.setVisibility(adjusting || controls?View.VISIBLE:View.GONE);
        playControls.setVisibility(!unavailable && rect!=null && (!automatic || page.tools())?View.VISIBLE:View.GONE);
        toolsButton.setVisibility(automatic || !explanation.isEmpty()?View.VISIBLE:View.GONE);
        quickButton.setVisibility(automatic && rect!=null?View.VISIBLE:View.GONE);
        chances.compact(page.tools() || compact || (page==Page.MENU && tightMenu));
        gridButton.setText(unavailable?"Local board":calibrated?"Grid":"Align board");
        gridButton.setContentDescription(unavailable?"Stop sharing and set up a local board with automatic hints":null);
        editButton.setText(unavailable?"Set position":"Edit");
        editButton.setContentDescription(unavailable?"Stop sharing and set up an Auto Play demonstration":null);
        editButton.setVisibility(rect==null && !unavailable?View.GONE:View.VISIBLE);
        autoButton.setVisibility(calibrated?View.VISIBLE:View.GONE);
        gameControls.setVisibility(controls && (calibrated || !explanation.isEmpty()) && !unavailable?View.VISIBLE:View.GONE);
        scan.setText(unavailable?"Retry":!calibrated?"Start scan":needsReview?"Review":"Scan now");
        bar.post(this::placePanel);
    }
    private void tell(CharSequence s){
        fullLabel=s;bar.setVisibility(View.VISIBLE);
        busy=false;updateControls();
        gridButton.setEnabled(true);scan.setEnabled(true);editButton.setEnabled(true);
    }
    private void refreshLabel(){
        CharSequence text=fullLabel;
        if(page==Page.LESSON && !explanation.isEmpty())text=explanation;
        else if(shortHeader() && !explanation.isEmpty())text=summary;
        int split=android.text.TextUtils.indexOf(text,'\n');
        label.setText((page==Page.MINI || page==Page.ADJUST) && split>0?text.subSequence(0,split):text);
        label.setContentDescription(shortHeader() && !explanation.isEmpty()?fullLabel:null);
    }
    private void interruptPoll(){
        if(automatic && busy){cancelWork();releaseSurface();busy=false;bar.setVisibility(View.VISIBLE);}
    }
    private void fitText(TextView text,int sp){
        float scale=ui.getResources().getConfiguration().fontScale;
        int max=Math.min(sp+4,Math.max(sp,Math.round(sp*scale)));
        text.setAutoSizeTextTypeUniformWithConfiguration(10,max,1,TypedValue.COMPLEX_UNIT_DIP);
    }
    private void makeBar(){
        dragging=tightMenu=false;
        page=Page.STRIP;
        bar=column(ui);bar.setBackground(box(ui,BG,15));bar.setElevation(dp(ui,4));pad(bar,6,4);
        LinearLayout top=row(ui);add(bar,top);
        label=text(ui,"",15,INK,true);label.setMinHeight(dp(ui,40));pad(label,5,2);flex(top,label,1);
        menu=small(button(ui,"Menu",SKY,GREEN,()->{
            page=page.toggleMenu();
            updateControls();
        }));
        menu.setMaxLines(1);fitText(menu,13);pad(menu,4,3);menu.setMinHeight(dp(ui,40));
        top.addView(menu,new LinearLayout.LayoutParams(dp(ui,52),dp(ui,40)));
        fold=small(button(ui,"−",BG,INK,()->{
            page=page.fold();updateControls();
        }));
        fold.setTextSize(TypedValue.COMPLEX_UNIT_DIP,20);
        top.addView(fold,new LinearLayout.LayoutParams(dp(ui,38),dp(ui,40)));
        TextView exit=small(button(ui,"×",BG,DANGER,this::stopSelf));exit.setTextSize(TypedValue.COMPLEX_UNIT_DIP,22);exit.setContentDescription("Stop screen sharing");
        top.addView(exit,new LinearLayout.LayoutParams(dp(ui,38),dp(ui,40)));
        chances=new ChanceBar(ui,true);add(bar,chances);
        for(int i=0;i<chances.getChildCount();i++)fitText((TextView)chances.getChildAt(i),13);
        LinearLayout row=row(ui);scanControls=row;add(bar,row);
        gridButton=small(btn(ui,"Grid",()->{if(unavailable)openBoard(true,true);else align();}));flex(row,gridButton,1);
        editButton=small(btn(ui,"Edit",()->{
            if(unavailable)openBoard(false,true);
            else edit(position,0,"Check the board and whose turn it is.");
        }));
        flex(row,editButton,1);
        ((LinearLayout.LayoutParams)gridButton.getLayoutParams()).rightMargin=dp(ui,5);
        ((LinearLayout.LayoutParams)editButton.getLayoutParams()).rightMargin=dp(ui,5);
        scan=small(go(ui,"Start scan",()->{
            if(needsReview || (unavailable && calibrated))capture(RECOVER);
            else capture(calibrated && rect!=null?SCAN:FIND);
        }));
        flex(row,scan,1);
        playControls=row(ui);add(bar,playControls);
        ((LinearLayout.LayoutParams)playControls.getLayoutParams()).topMargin=dp(ui,5);
        flex(playControls,small(button(ui,"Auto Play",CARD,GREEN,()->openBoard(false,false))),1.2f);
        gap(playControls,5);
        TextView bot=small(button(ui,"Bot",CARD,GREEN,this::practiceBot));
        bot.setContentDescription("Practice this position against a bot and end sharing");
        flex(playControls,bot,.67f);gap(playControls,5);
        adjustButton=small(btn(ui,"New game",()->{
            if(page==Page.LESSON){page=Page.ADJUST;updateControls();}
            else capture(FIND);
        }));
        flex(playControls,adjustButton,1.22f);
        lessButton=small(btn(ui,"Back",()->{page=automatic?Page.MENU:Page.STRIP;updateControls();}));
        flex(playControls,lessButton,.75f);
        ((LinearLayout.LayoutParams)lessButton.getLayoutParams()).leftMargin=dp(ui,5);
        gameControls=row(ui);add(bar,gameControls);
        ((LinearLayout.LayoutParams)gameControls.getLayoutParams()).topMargin=dp(ui,5);
        autoButton=small(btn(ui,"Start auto",this::toggleAuto));
        flex(gameControls,autoButton,1.1f);
        quickButton=small(btn(ui,"New game",()->capture(FIND)));
        flex(gameControls,quickButton,1);
        ((LinearLayout.LayoutParams)quickButton.getLayoutParams()).leftMargin=dp(ui,5);
        toolsButton=small(btn(ui,"Why & tools",()->{
            page=Page.LESSON;updateControls();
        }));
        flex(gameControls,toolsButton,1.1f);
        ((LinearLayout.LayoutParams)toolsButton.getLayoutParams()).leftMargin=dp(ui,5);
        for(LinearLayout controls:new LinearLayout[]{playControls,scanControls,gameControls}){
            for(int i=0;i<controls.getChildCount();i++){
                View child=controls.getChildAt(i);
                if(child instanceof TextView){
                    TextView key=(TextView)child;
                    key.setMinHeight(dp(ui,42));pad(key,4,5);
                    key.setMaxLines(1);fitText(key,14);
                }
            }
        }
        barParams=window(Math.min(dp(ui,288),width-dp(ui,10)),WRAP,FLAG_NOT_FOCUSABLE);
        barParams.x=(width-barParams.width)/2;barParams.y=dp(ui,12);
        label.setOnTouchListener(new View.OnTouchListener(){
            int x,y;float a,b;boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){dragging=true;x=barParams.x;y=barParams.y;a=e.getRawX();b=e.getRawY();moved=false;}
                else if(e.getAction()==MotionEvent.ACTION_MOVE){
                    int dx=(int)(e.getRawX()-a),dy=(int)(e.getRawY()-b);
                    if(Math.abs(dx)+Math.abs(dy)>dp(ui,5))moved=true;
                    if(moved){
                        barParams.x=Math.max(0,Math.min(width-bar.getWidth(),x+dx));
                        barParams.y=Math.max(0,Math.min(height-bar.getHeight()-dp(ui,40),y+dy));
                        movePanel();
                    }
                }else if(e.getAction()==MotionEvent.ACTION_UP || e.getAction()==MotionEvent.ACTION_CANCEL){
                    dragging=false;
                    bar.post(OverlayService.this::placePanel);
                    if(moved || e.getAction()==MotionEvent.ACTION_CANCEL)return true;
                    v.performClick();
                }
                return true;
            }
        });
        label.setOnClickListener(v->{
            if(arrow!=null)clearArrow();
            else if(!thinking && !explanation.isEmpty() && lastShown!=null && lastShown.fen.equals(position.fen())){
                // Recheck the board before replaying the arrow. This does not consume another hint.
                if(automatic){pending=lastShown;schedule(0);}
                else requestArrow(lastShown.move);
            }
        });
        tell("Show all 64 squares");
        bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot)v.post(this::placePanel);
        });
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){v.post(OverlayService.this::placePanel);}
            public void onViewDetachedFromWindow(View v){
                main.post(()->{
                    if(running && !destroyed && bar==v && !v.isAttachedToWindow() && modal==null
                            && Settings.canDrawOverlays(OverlayService.this))showPanel();
                });
            }
        });
        attach(bar,barParams);
    }
    private void align(){align(automatic && calibrated);}
    private void align(boolean resume){
        interruptPoll();
        if(busy)return;
        resumeGrid=resume;
        setAuto(false);cancelWork();bar.setVisibility(View.GONE);
        modal=new Alignment(ui,width,height,rect,flipped,(bounds,f,mode)->{
            closeModal();rect=bounds;flipped=f;lens=null;calibrated=needsReview=false;
            if(mode==Alignment.LEARN)capture(LEARN);
            else if(mode==Alignment.MIDGAME)capture(MIDDLE);
            else edit(position,0,"Match the position and turn, or paste FEN below. Manual hints use this grid.");
        },()->{
            closeModal();
            if(resume){setAuto(true);hint(true);}
            else tell(calibrated?"Ready to scan":"Tap Start scan or Align board");
        });
        attach(modal,window(MATCH,MATCH,FLAG_NOT_FOCUSABLE|FLAG_LAYOUT_IN_SCREEN));
    }
    private void edit(Position p,long unsure,String info){
        interruptPoll();
        edit(p,unsure,info,null,flipped,automatic?Midgame.Turn.TRACKED:null,automatic?RECOVER:0,rect);
    }
    private void edit(Position p,long unsure,String info,int[] samples,boolean orientation,
                      Midgame.Turn evidence,int mode,Rect bounds){
        if(busy)return;
        boolean resume=automatic && calibrated && samples==null;
        final int openedAt=layoutVersion;
        setAuto(false);cancelWork();bar.setVisibility(View.GONE);
        Runnable dismiss=()->{
            closeModal();
            if(resume){setAuto(true);hint(true);}
            else tell(calibrated?"Ready to scan":"Tap Start scan or Align board");
        };
        modal=new Editor(ui,p,orientation,unsure,info,true,evidence,()->{
            closeModal();
            if(openedAt!=layoutVersion)capture(calibrated?RECOVER:FIND);
            else capture(mode);
        },(q,f)->{
            if(mode==FIND || mode==LEARN)hints.reset();
            stability.clearHistory();
            if(samples==null && !java.util.Arrays.equals(q.b,position.b))lens=null;
            // Keep the editor draft across rotation, never the old pixel bounds.
            position=q;flipped=f;rect=openedAt==layoutVersion?bounds:null;closeModal();
            if(samples!=null){lens=null;calibrated=true;}
            if(samples!=null || resume)setAuto(true);
            hint();
            if(samples!=null && openedAt==layoutVersion)learn(samples);
        },dismiss);
        WindowManager.LayoutParams params=window(MATCH,MATCH,0);
        params.softInputMode=SOFT_INPUT_ADJUST_RESIZE;
        modal.setOnKeyListener((v,key,e)->{
            if(key==KeyEvent.KEYCODE_BACK && e.getAction()==KeyEvent.ACTION_UP){dismiss.run();return true;}
            return false;
        });
        attach(modal,params);
    }
    private void acceptTracked(Midgame.Result next,int[] pixels){
        boolean same=position.fen().equals(next.position.fen());
        if(next.cleanStart()){hints.reset();stability.clearHistory();}
        else stability.remember(position,next.position);
        position=next.position;flipped=next.flipped;
        hint(same && !next.cleanStart());
        // A legal transition may also switch piece style, scale or colors.
        learn(pixels);
    }
    private void learn(int[] samples){
        final String pieces=new String(position.b);
        final boolean orientation=flipped;
        final int token=generation;
        vision.execute(()->{
            try{
                Lens learned=new Lens(samples,orientation,pieces);
                main.post(()->{if(!destroyed && token==generation)lens=learned;});
            }catch(IllegalArgumentException ignored){/* Generic recognition still handles Scan. */}
        });
    }
    private void requestArrow(String move){
        if(rect==null || destroyed)return;
        arrow=new View(ui){
            private final int[] xy=new int[2];
            @Override protected void onDraw(Canvas canvas){
                getLocationOnScreen(xy);
                Ui.arrow(canvas,rect.left-xy[0],rect.top-xy[1],rect.width()/8f,flipped,move);
            }
        };
        WindowManager.LayoutParams p=window(MATCH,MATCH,FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCHABLE|FLAG_LAYOUT_IN_SCREEN);
        p.alpha=.76f;
        attach(arrow,p);main.postDelayed(hide,automatic?1350:12000);
    }
    private void hint(){hint(false);}
    private void hint(boolean reuse){
        explanation="";
        main.removeCallbacks(poll);pending=null;refreshOnResume=false;chances.show(null);
        clearArrow();int id=++generation;thinking=true;needsReview=false;
        if(automatic && reuse && lastShown!=null && lastShown.fen.equals(position.fen()) &&
            hints.local(lastShown.fen)==lastShown.note.startsWith("ChessScan")){
            // A display change should keep the same move and percentages.
            analysis.cancel();thinking=false;pending=lastShown;
            tell("Checking…");schedule(0);return;
        }
        tell((position.white?"White":"Black")+" · Analyzing…");
        bar.post(this::placePanel);
        // Keep tracking while the engine starts or searches. The analysis
        // epoch is invalidated by a new position, never by an idle poll.
        schedule(240);
        analysis.searchLine(position,hints,automatic,(move,note,estimate,line)->{
            if(id!=generation||destroyed)return;
            thinking=false;
            Hint result=new Hint(position.fen(),move,note,estimate,line);
            if(move.isEmpty() && estimate==null){showSuggestion(result);return;}
            if(automatic){
                // Verify the actual board once more before drawing anything.
                // A fast reply may already have arrived during the search.
                pending=result;schedule(0);
            }else showSuggestion(result);
        });
    }
    private void showSuggestion(Hint result){
        pending=null;
        String move=result.move,note=result.note;
        if(move.isEmpty()){
            cancelWork();releaseSurface();setAuto(false);tell(note);
            chances.show(result.chances);bar.post(this::placePanel);return;
        }
        lastShown=result;
        Position after=position.play(move);
        explanation=after==null?"":Guide.lesson(position,after,result.line);
        chances.show(result.chances);
        hints.delivered(position.fen());
        String turn=position.white?"White":"Black";
        String effect=MoveInsight.explain(position,move);
        if(!effect.isEmpty() && !note.contains("mate") && !note.contains("Mate"))
            note=(note.startsWith("Stockfish")?"Stockfish":"ChessScan")+" · "+effect;
        String detail=describe(position,move);
        int space=detail.indexOf(' ');
        String source=note.startsWith("Stockfish")?"Stockfish":"ChessScan";
        String shortMove=turn+"  "+detail.substring(space+1);
        String piece=detail.substring(0,space);
        String sub=piece+" · "+source;
        if(note.contains("Mate in") || note.contains("mate in"))
            sub=note;
        SpannableString smallText=new SpannableString(shortMove+"\n"+sub);
        smallText.setSpan(new ForegroundColorSpan(GREEN),turn.length(),shortMove.length(),0);
        smallText.setSpan(new RelativeSizeSpan(.80f),shortMove.length()+1,smallText.length(),0);
        smallText.setSpan(new ForegroundColorSpan(source.equals("Stockfish")?SOFT:GOLD),shortMove.length()+1,smallText.length(),0);
        summary=smallText;
        String moveLine=turn+" · "+detail;
        SpannableString text=new SpannableString(moveLine+"\n"+note);
        int start=moveLine.length()+1;
        text.setSpan(new RelativeSizeSpan(.87f),start,text.length(),0);
        text.setSpan(new ForegroundColorSpan(note.startsWith("ChessScan")?GOLD:GREEN),start,text.length(),0);
        tell(text);
        requestArrow(move);
        schedule(1420);
    }
    // Always use display coordinates for the grid and screen insets. Window
    // positions are relative to the usable display on some Android versions.
    private void placePanel(){
        if(destroyed || dragging || !bar.isAttachedToWindow() || bar.getVisibility()!=View.VISIBLE)return;
        int w=bar.getWidth(),h=bar.getHeight(),gap=dp(ui,5);
        if(w==0 || h==0)return;
        int[] xy=new int[2];bar.getLocationOnScreen(xy);
        Rect safe=new Rect();bar.getWindowVisibleDisplayFrame(safe);
        if(safe.isEmpty())safe.set(0,0,width,height);
        boolean compact=page==Page.MINI;
        int fit=Math.min(dp(ui,compact?222:slim() || rect==null || unavailable?288:330),safe.width()-2*gap);
        if(rect!=null && !unavailable){
            int vertical=Math.max(rect.top-safe.top,safe.bottom-rect.bottom)-gap;
            int horizontal=Math.max(rect.left-safe.left,safe.right-rect.right)-gap;
            float scale=ui.getResources().getDisplayMetrics().density;
            boolean tight=PanelFit.tightMenu((int)(vertical/scale),(int)(horizontal/scale),(int)(safe.height()/scale));
            if(tightMenu!=tight){
                tightMenu=tight;
                if(page==Page.MENU){updateControls();return;}
            }
            // Use a constant threshold when deciding whether to narrow the
            // panel. A new line of text must not cause a resize loop.
            if(vertical<dp(ui,compact?50:slim()?88:188) && horizontal>=dp(ui,compact?185:slim()?232:286))
                fit=Math.min(fit,horizontal);
        }
        if(fit<=0)return;
        if(barParams.width!=fit){
            barParams.x=Math.max(0,barParams.x+(barParams.width-fit)/2);
            barParams.width=fit;
            movePanel();bar.postOnAnimation(this::placePanel);
            return;
        }
        if(w!=fit)return;
        Rect avoid=rect==null || unavailable?new Rect():rect;
        PanelFit fitAt=PanelFit.near(xy[0],xy[1],w,h,safe.left,safe.top,safe.right,safe.bottom,
            avoid.left,avoid.top,avoid.right,avoid.bottom,gap);
        if(fitAt.x==xy[0] && fitAt.y==xy[1])return;
        barParams.x+=fitAt.x-xy[0];barParams.y+=fitAt.y-xy[1];
        movePanel();
    }
    private void releaseSurface(){
        main.removeCallbacks(frameTimeout);
        if(display!=null)try{display.setSurface(null);}catch(RuntimeException ignored){}
        if(reader!=null){reader.close();reader=null;}
    }
    private void capture(int mode){capture(mode,0);}
    private void capture(int mode,int retries){
        boolean finding=mode==FIND || mode==RELOCATE || mode==RECOVER;
        boolean background=mode==AUTO || mode==RELOCATE;
        if(background && !ownScreens.isEmpty())return;
        if(!background)interruptPoll();
        if((rect==null && !finding)||busy||modal!=null || destroyed)return;
        int[] xy=new int[2];bar.getLocationOnScreen(xy);
        boolean overlaps=rect!=null && rect.intersects(xy[0],xy[1],xy[0]+bar.getWidth(),xy[1]+bar.getHeight());
        // Do not repeatedly hide a menu under the user's finger. The grid is
        // checked again once the menu is moved or closed, before any new hint.
        if(background && (dragging || (mode==AUTO && overlaps && !page.strip()))){
            clearArrow();schedule(250);return;
        }
        if(!background){
            unavailable=false;
            page=Page.STRIP;
            cancelWork();
            if(mode==FIND){
                // A failed New game must leave Start scan searching the whole
                // display, never resume polling a crop from the old board.
                rect=null;lens=null;calibrated=needsReview=false;
            }
            if(mode==RECOVER)needsReview=true;
            if(mode!=SCAN)setAuto(false);
            stability.reset();
        }else{
            main.removeCallbacks(poll);clearArrow();
        }
        verifying=pending!=null;
        final int id=generation;
        busy=true;
        // Once the grid is known, keep the panel visible even for manual
        // scans when it is outside the crop. Only clear contaminated frames.
        boolean hidePanel=finding || overlaps;
        if(hidePanel)bar.setVisibility(View.INVISIBLE);
        if(!background){
            gridButton.setEnabled(false);scan.setEnabled(false);editButton.setEnabled(false);
        }
        // Wait for our own controls and arrow to disappear before reading one frame.
        main.postDelayed(()->{
            if(destroyed || id!=generation)return;
            try{
                ImageReader active=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
                reader=active;
                reader.setOnImageAvailableListener(src->{
                    if(destroyed || id!=generation || src!=reader)return;
                    int[] pixels=null;
                    BoardFinder.Frame screen=null;
                    try(Image image=src.acquireLatestImage()){
                        if(image==null)return;
                        Image.Plane plane=image.getPlanes()[0];
                        int stride=plane.getRowStride(),step=plane.getPixelStride();
                        ByteBuffer data=plane.getBuffer();
                        if(finding){
                            // Hold the copy only while finding or relocating the grid.
                            BoardFinder.Frame frame=new BoardFinder.Frame(data,image.getWidth(),image.getHeight(),stride,step);
                            if(frame.blank()){
                                main.post(()->{
                                    if(!destroyed && id==generation && reader==active)
                                        missingCapture("Screen hidden");
                                });
                                return;
                            }
                            Runtime runtime=Runtime.getRuntime();
                            long available=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
                            if(data.remaining()+8L*1024*1024>available){
                                main.post(()->{
                                    if(!destroyed && id==generation && reader==active)
                                        missingCapture("Low memory. Close other apps.");
                                });
                                return;
                            }
                            ByteBuffer copy=ByteBuffer.allocate(data.remaining());
                            copy.put(data);copy.rewind();
                            screen=new BoardFinder.Frame(copy,image.getWidth(),image.getHeight(),stride,step);
                        }else{
                            pixels=Lens.sample(data,stride,step,rect.left,rect.top,rect.width());
                        }
                    }catch(SecurityException ex){missingCapture("Screen unavailable");return;}
                    catch(RuntimeException ex){releaseSurface();scanError(mode,"Scan failed. Check the grid and retry.");return;}
                    releaseSurface();
                    bar.setVisibility(View.VISIBLE);
                    if(!background)label.setText(mode==FIND?"Finding board…":mode==LEARN?"Learning pieces…":"Reading board…");
                    recognize(pixels,screen,mode,id,retries);
                },main);
                display.setSurface(reader.getSurface());
                main.postDelayed(frameTimeout,hidePanel?1100:3000);
            }catch(RuntimeException ex){missingCapture("Screen unavailable");}
        },hidePanel?135:0);
    }
    private Midgame detector()throws java.io.IOException{
        if(shapes==null)try(InputStream file=getAssets().open(Midgame.ASSET)){shapes=new Midgame(file);}
        return shapes;
    }
    private void recognize(int[] crop,BoardFinder.Frame screen,int mode,int id,int retries){
        Lens known=lens; boolean f=flipped;Position before=new Position(position);
        vision.execute(()->{
            try{
                if(screen==null && BoardFinder.blank(crop)){
                    main.post(()->{
                        if(destroyed || id!=generation)return;
                        if(mode==AUTO){
                            // A relocated board may leave a blank region behind.
                            chances.show(null);autoResult(AutoScan.Action.RELOCATE,null,null);
                        }else missingCapture("Screen hidden");
                    });
                    return;
                }
                BoardFinder.Box found=screen==null?null:BoardFinder.locate(screen);
                if(screen!=null && found==null){
                    main.post(()->{
                        if(destroyed || id!=generation)return;
                        if(mode==RELOCATE){retryBoard();return;}
                        // Only the initial Find board request may retry during
                        // the Android task transition. A manual action cancels
                        // the pending attempt, and hidden frames never retry.
                        if(mode==FIND && retries>0){
                            tell("Finding board…");
                            main.postDelayed(()->{
                                if(!destroyed && id==generation && !busy && modal==null)
                                    capture(FIND,retries-1);
                            },retries==2?350:750);
                        }else tell("Show all 64 squares");
                    });
                    return;
                }
                int[] px=found==null?crop:screen.crop(found);
                if(mode==LEARN){
                    try{
                        Lens.Opening opening=Lens.opening(px);
                        if(opening==null || opening.flip!=f || !Position.START.equals(new String(opening.position.b)))
                            throw new IllegalArgumentException("Check the starting position.");
                        Lens start=opening.lens;
                        Lens.Reading r=start.read(px,f);
                        if(r.unknown==0 && Position.START.equals(new String(r.board))){
                            main.post(()->{
                                if(destroyed || id!=generation)return;
                                hints.reset();stability.clearHistory();lens=start;calibrated=true;position=new Position();setAuto(true);hint();
                            });
                            return;
                        }
                    }catch(IllegalArgumentException ignored){/* Try this as a non-starting board. */}
                }
                boolean tracking=mode==SCAN || mode==AUTO || mode==RELOCATE || mode==RECOVER;
                Midgame.Result reading=tracking?detector().scan(px,f,before,known):
                    detector().read(px,mode==FIND?null:Boolean.valueOf(f));
                if((mode==FIND || mode==MIDDLE) && reading.canJoin()){
                    Lens start=new Lens(px,reading.flipped,new String(reading.position.b));
                    main.post(()->{
                        if(destroyed || id!=generation)return;
                        if(found!=null)rect=new Rect(found.x,found.y,found.x+found.size,found.y+found.size);
                        hints.reset();stability.clearHistory();position=reading.position;flipped=reading.flipped;lens=start;
                        calibrated=true;setAuto(true);hint();
                    });
                    return;
                }
                main.post(()->{
                    if(destroyed || id!=generation)return;
                    Midgame.Result result=tracking?stability.checkTakeback(reading):reading;
                    if(mode==AUTO || mode==RELOCATE){
                        if(mode==RELOCATE){
                            if(!result.automatic() && !result.cleanStart()){
                                retryBoard();return;
                            }
                            rect=new Rect(found.x,found.y,found.x+found.size,found.y+found.size);
                            lens=null;
                            stability.reset();
                            placePanel();
                            if(result.automatic() && f==result.flipped && java.util.Arrays.equals(before.b,result.position.b)){
                                // Re-check this new crop before redisplaying a hint.
                                busy=false;acceptTracked(result,px);return;
                            }
                        }
                        autoResult(stability.observe(before,f,result),result,px);
                        return;
                    }
                    busy=false;
                    if(mode==RECOVER && (result.automatic() || result.cleanStart())){
                        rect=new Rect(found.x,found.y,found.x+found.size,found.y+found.size);
                        calibrated=true;needsReview=false;setAuto(true);acceptTracked(result,px);return;
                    }
                    if(result.automatic()){acceptTracked(result,px);return;}
                    Rect bounds=found==null?rect:new Rect(found.x,found.y,found.x+found.size,found.y+found.size);
                    String info;
                    switch(result.turn){
                        case CHECK:info="King in check. Verify the turn.";break;
                        case HIGHLIGHT:info="Turn estimated from highlights.";break;
                        case UNKNOWN:info="Choose who moves next.";break;
                        default:info="Check the turn and bottom color.";
                    }
                    if(mode==SCAN && result.turn!=Midgame.Turn.TRACKED)info="Moves did not match. "+info;
                    if(result.unsure!=0)info+=" Review orange squares.";
                    if(result.position.possibleRights()!=0)info+=" Check castling below.";
                    edit(result.position,result.unsure,info,px,result.flipped,result.turn,mode,bounds);
                });
            }catch(Exception ex){
                String msg=ex instanceof IllegalArgumentException?ex.getMessage():"Unable to read pieces. Try Align board.";
                main.post(()->{
                    if(destroyed||id!=generation)return;
                    scanError(mode,msg);
                });
            }
        });
    }
    @Override public void onConfigurationChanged(Configuration cfg){
        super.onConfigurationChanged(cfg);
        if(running)queueResize();
    }
    private void queueResize(){
        main.removeCallbacks(resize);main.postDelayed(resize,320);
    }
    private void resizeDisplay(){
        if(destroyed || display==null)return;
        DisplayMetrics metrics=new DisplayMetrics();
        getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics);
        int w=metrics.widthPixels,h=metrics.heightPixels;
        if(Build.VERSION.SDK_INT>=30){
            Rect bounds=wm.getMaximumWindowMetrics().getBounds();
            w=bounds.width();h=bounds.height();
        }
        if(w==width && h==height && density==metrics.densityDpi)return;
        if(w<=0 || h<=0)return;
        boolean follow=automatic,editing=modal instanceof Editor,aligning=modal instanceof Alignment;
        boolean hidden=unavailable;
        Page previous=page;
        layoutVersion++;
        cancelWork();setAuto(false);releaseSurface();
        if(!editing)closeModal();
        remove(bar);
        width=w;height=h;density=metrics.densityDpi;
        rect=null;busy=false;needsReview=calibrated && !follow && !hidden;
        try{
            display.resize(width,height,density);
            makeBar();
            if(editing){bar.setVisibility(View.GONE);return;}
            if(aligning){align(resumeGrid);return;}
            if(follow){
                setAuto(true);
                page=previous;
                tell("Finding board…");
            }else if(hidden)tell("Screen hidden");
            else if(calibrated)tell("Paused");
        }catch(RuntimeException denied){finishWith("Display changed. Restart screen sharing.");}
    }
    @Override public void onDestroy(){
        running=false;destroyed=true;generation++;
        getApplication().unregisterActivityLifecycleCallbacks(visibility);
        ownScreens.clear();
        if(screenReceiverActive)unregisterReceiver(screenOff);
        main.removeCallbacksAndMessages(null);vision.shutdownNow();
        if(analysis!=null)analysis.close();
        remove(arrow);remove(modal);remove(bar);
        releaseSurface();
        if(display!=null)display.release();
        if(projection!=null){projection.unregisterCallback(callback);projection.stop();}
        lens=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}

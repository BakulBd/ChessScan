package app.boardlight;

import android.app.*;
import android.content.*;
import android.graphics.Insets;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayDeque;
import java.util.concurrent.*;
import static app.boardlight.Ui.*;

public final class MainActivity extends ScanActivity {
    private static final String EXAMPLE="r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4";
    private FrameLayout root;
    private LinearLayout content,practice,options,shortcuts;
    private ScrollView sc;
    private Boolean wide;
    private TextView overlay,overlayHelp,recoverPanel,status,engineLine,undo,analyze;
    private Board board;
    private ChanceBar chances;
    private Position p=Position.parse(EXAMPLE);
    private final ArrayDeque<Position> history=new ArrayDeque<>();
    private final HintPlan hints=new HintPlan();
    private boolean flipped;
    private boolean automaticHints;
    private static final int IMAGE=71;
    private final ExecutorService images=Executors.newSingleThreadExecutor();
    private ImageView original;
    private TextView importButton;
    private boolean loading;
    private Analysis analysis;
    private Editor editor;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable updateService=new Runnable(){
        private Boolean last;
        public void run(){
            if(overlay!=null && (last==null || last!=sharing())){
                last=sharing();
                recoverPanel.setVisibility(sharing()?View.VISIBLE:View.GONE);
                overlay.setText(sharing()?"Stop overlay":"Start overlay");
                overlay.setTextColor(sharing()?DANGER:DARK);
                overlay.setBackground(box(MainActivity.this,sharing()?SKY:GREEN,14));
                overlayHelp.setText(sharing()?"Sharing is on. Switch to your practice board to scan.":"Scan a practice board in another app.");
            }
            main.postDelayed(this,650);
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        automaticHints=getPreferences(0).getBoolean("automaticHints",false);
        if(state!=null){
            try{p=Position.parse(state.getString("fen",EXAMPLE));}catch(Exception ignored){}
            flipped=state.getBoolean("flip");
            hints.restore(state.getStringArrayList("hints"));
        }
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        root=new FrameLayout(this);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{
            Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left,a.top,a.right,a.bottom);return i;
        });
        setContentView(root);home();
    }
    private void home(){
        sc=new ScrollView(this);sc.setFillViewport(true);
        root.addView(sc,new FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER_HORIZONTAL));
        LinearLayout page=column(this);sc.addView(page);pad(page,16,8);
        LinearLayout head=row(this);add(page,head);
        ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.logo);icon.setBackground(box(this,GREEN,11));icon.setClipToOutline(true);
        head.addView(icon,new LinearLayout.LayoutParams(dp(this,36),dp(this,36)));gap(head,9);
        TextView brand=text(this,"ChessScan: Move Analyzer",23,INK,true);
        brand.setMinHeight(dp(this,42));
        brand.setMaxLines(2);
        brand.setAutoSizeTextTypeUniformWithConfiguration(10,23,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        brand.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l==or-ol)return;
            boolean narrow=r-l<dp(this,182);
            brand.setMaxLines(narrow?2:1);
            brand.setText(narrow?"ChessScan:\nMove Analyzer":"ChessScan: Move Analyzer");
        });
        flex(head,brand,1);
        head.addView(small(button(this,"Guide",BG,GREEN,()->info(false))));
        head.addView(small(button(this,"About",CARD,INK,()->info(true))));
        gap(page,10);
        content=column(this);add(page,content);
        LinearLayout left=practice=column(this),right=options=column(this);
        shortcuts=column(this);
        // Live board scanning is a core entry point. Keep it separate from
        // the local Float demo and reachable in every screen layout.
        LinearLayout live=row(this);add(shortcuts,live);
        overlay=go(this,"Start overlay",this::begin);
        overlay.setMinHeight(dp(this,52));overlay.setTextSize(17);
        overlay.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.focus,0,0,0);
        pad(overlay,5,7);
        flex(live,overlay,1);
        recoverPanel=go(this,"Show panel",()->{
            if(!sharing())return;
            try{
                startService(new Intent(this,OverlayService.class).setAction(OverlayService.SHOW));
                if(isTaskRoot())moveTaskToBack(true);
            }catch(RuntimeException denied){toast("Reopen Start overlay to request a new sharing session.");}
        });
        recoverPanel.setMinHeight(dp(this,52));recoverPanel.setVisibility(View.GONE);
        flex(live,recoverPanel,1);
        ((LinearLayout.LayoutParams)recoverPanel.getLayoutParams()).leftMargin=dp(this,7);
        gap(shortcuts,5);
        overlayHelp=text(this,"Scan a practice board in another app.",14,SOFT,false);
        overlayHelp.setGravity(Gravity.CENTER);add(shortcuts,overlayHelp);gap(shortcuts,10);
        LinearLayout actions=row(this);add(shortcuts,actions);
        importButton=btn(this,"Open image",this::pick);
        importButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.focus,0,0,0);
        importButton.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(GREEN));
        importButton.setCompoundDrawablePadding(dp(this,6));pad(importButton,6,7);
        flex(actions,importButton,1.4f);gap(actions,7);
        TextView auto=btn(this,"Auto Play",this::demo);pad(auto,4,7);flex(actions,auto,1);
        gap(actions,7);
        TextView floating=button(this,"Float",CARD,GREEN,this::floatingBoard);
        floating.setContentDescription("Floating board overlay");pad(floating,4,7);flex(actions,floating,.91f);
        gap(shortcuts,7);
        LinearLayout learning=row(this);add(shortcuts,learning);
        flex(learning,btn(this,"Bot practice",this::bot),1);gap(learning,7);
        flex(learning,btn(this,"Game review",()->startActivity(new Intent(this,ReviewActivity.class))),1);
        gap(shortcuts,10);
        LinearLayout sub=row(this);add(left,sub);
        TextView practiceTitle=text(this,"Practice",19,INK,true);
        practiceTitle.setMinHeight(dp(this,38));
        practiceTitle.setMaxLines(1);practiceTitle.setAutoSizeTextTypeUniformWithConfiguration(11,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        flex(sub,practiceTitle,1);
        sub.addView(small(button(this,"Edit",CARD,GREEN,this::edit)));gap(sub,7);
        sub.addView(small(button(this,"Flip",CARD,GREEN,()->{board.flip=flipped=!flipped;board.invalidate();})));
        gap(sub,7);
        analyze=small(go(this,"Show hint",this::analyze));sub.addView(analyze);
        gap(left,6);
        board=new Board(this,p,flipped);board.tap=this::tap;
        left.addView(board,new LinearLayout.LayoutParams(MATCH,WRAP));
        gap(left,10);
        LinearLayout info=column(this);info.setBackground(box(this,CARD,16));pad(info,13,11);add(right,info);
        status=text(this,"",18,INK,true);add(info,status);gap(info,4);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        engineLine=text(this,"",14,SOFT,false);add(info,engineLine);
        chances=new ChanceBar(this,false);add(info,chances);
        gap(right,10);LinearLayout controls=row(this);add(right,controls);
        flex(controls,btn(this,"Reset",this::resetMenu),1);gap(controls,7);
        undo=btn(this,"Undo",()->{if(!history.isEmpty()){board.stopAnimation();p=history.pop();changed();}});
        flex(controls,undo,1);
        gap(right,6);
        Switch follow=new Switch(this);follow.setText("Auto hints after each move");
        follow.setMinHeight(dp(this,48));follow.setTextColor(INK);follow.setTextSize(15);
        follow.setChecked(automaticHints);
        follow.setOnCheckedChangeListener((v,on)->{
            automaticHints=on;getPreferences(0).edit().putBoolean("automaticHints",on).apply();changed();
        });
        add(right,follow);
        gap(right,5);add(right,text(this,"Choose a piece, then a highlighted square. Use Edit to paste a position code (FEN).",14,SOFT,false));
        gap(right,12);
        sc.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->arrange(r-l,b-t));
        arrange(getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);
        refresh();
    }
    // Reflow existing controls. A resize must preserve review edits, undo and the current search.
    private void arrange(int width,int height){
        boolean landscape=width>height && width>=dp(this,540);
        boolean split=landscape || (width>=dp(this,720) && width*1.2f>=height);
        int cap=split?Math.max(dp(this,204),height-dp(this,130)):
            Math.min(dp(this,1024),Math.max(dp(this,420),height-dp(this,540)));
        if(board.maxSide!=cap){board.maxSide=cap;board.requestLayout();}
        if(wide!=null && wide==split)return;
        wide=split;
        content.removeAllViews();options.removeView(shortcuts);
        if(split){
            content.setOrientation(LinearLayout.HORIZONTAL);content.setGravity(Gravity.TOP);
            flex(content,practice,1.1f);gap(content,16);flex(content,options,1);
            options.addView(shortcuts,0,new LinearLayout.LayoutParams(MATCH,WRAP));
        }else{
            content.setOrientation(LinearLayout.VERTICAL);content.setGravity(Gravity.CENTER_HORIZONTAL);
            add(content,shortcuts);add(content,practice);add(content,options);
        }
        sc.scrollTo(0,0);
    }
    private void info(boolean about){startActivity(new Intent(this,InfoActivity.class).putExtra("about",about));}
    private void bot(){
        new AlertDialog.Builder(this).setTitle("Bot practice")
            .setItems(new String[]{"New game","Use practice position"},(dialog,index)->{
                Intent intent=new Intent(this,BotActivity.class);
                if(index==0)intent.putExtra("choose",true);
                else intent.putExtra("start",p.fen()).putStringArrayListExtra("hints",hints.save());
                startActivity(intent);
            }).setNegativeButton("Cancel",null).show();
    }
    private void pick(){
        if(loading)return;
        Intent documents=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{
            if(Build.VERSION.SDK_INT>=33){
                try{startActivityForResult(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"),IMAGE);return;}
                catch(ActivityNotFoundException unavailable){/* Use Android's document picker. */}
            }
            startActivityForResult(documents,IMAGE);
        }catch(ActivityNotFoundException|SecurityException noPicker){toast("No image picker available. Try Edit to paste FEN.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=IMAGE || result!=RESULT_OK || data==null)return;
        if(analysis!=null && !analyze.isEnabled())refresh();
        loading=true;importButton.setEnabled(false);importButton.setText("Reading…");
        Uri uri=data.getData();
        images.execute(()->{
            try{
                BoardImport scan=BoardImport.read(getApplicationContext(),uri);
                main.post(()->{
                    if(!finishedImport())return;
                    Midgame.Result r=scan.result;
                    original=new ImageView(this);original.setBackgroundColor(BG);
                    original.setScaleType(ImageView.ScaleType.FIT_CENTER);original.setImageBitmap(scan.original);
                    root.addView(original,new FrameLayout.LayoutParams(MATCH,MATCH));
                    String prompt=r.turn==Midgame.Turn.UNKNOWN?"Choose the side to move. ":"Verify whose turn it is. ";
                    prompt+=r.unsure!=0?"Check orange squares and the bottom color.":"Check the bottom color and castling rights.";
                    editor=new Editor(this,r.position,r.flipped,r.unsure,prompt,false,r.turn,
                        ()->{closeEditor();pick();},(pos,f)->{
                            closeEditor();history.clear();hints.reset();p=pos;flipped=f;board.stopAnimation();sc.scrollTo(0,0);refresh();
                            if(analyze.isEnabled())analyze();
                        },this::closeEditor);
                    root.addView(editor,new FrameLayout.LayoutParams(MATCH,MATCH));
                });
            }catch(Exception|OutOfMemoryError ex){
                String reason=ex instanceof IllegalArgumentException && ex.getMessage()!=null &&
                    ex.getMessage().startsWith("No clear board")?ex.getMessage():
                    "Use a clear 2D board with all 64 squares visible. You can also use Edit to paste FEN.";
                main.post(()->{
                    if(finishedImport() && !isFinishing())
                        new AlertDialog.Builder(this).setTitle("Couldn’t read this board").setMessage(reason)
                        .setNegativeButton("Cancel",null).setNeutralButton("Edit",(d,i)->edit())
                        .setPositiveButton("Try again",(d,i)->pick()).show();
                });
            }
        });
    }
    private boolean finishedImport(){
        if(isDestroyed() || isFinishing())return false;
        loading=false;importButton.setEnabled(true);importButton.setText("Open image");return editor==null;
    }
    private void floatingBoard(){
        if(loading)return;
        boolean supported=getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE);
        String tip=supported?"Watch both sides play in a small window. Tap it to pause or expand. Expand to play your own move.":
            "Picture-in-picture is unavailable on this device. Auto Play can run full screen.";
        new AlertDialog.Builder(this).setTitle("Floating board overlay")
            .setMessage(tip+"\n\nUses a local chessboard. It can’t see other apps."+
                (sharing()?" Active screen sharing will stop.":""))
            .setPositiveButton("Use this board",(d,i)->openDemo(1,supported))
            .setNeutralButton("New game",(d,i)->openDemo(0,supported))
            .setNegativeButton("Cancel",null).show();
    }
    private void openDemo(int i,boolean floating){
        if(analysis!=null){analysis.close();analysis=null;refresh();}
        Intent play=StudioActivity.open(this,i==1?p:new Position(),i==1 && flipped,i==2,i==1?hints:null);
        startActivity(play.putExtra("floating",floating));
    }
    private void demo(){
        if(loading)return;
        AlertDialog.Builder menu=new AlertDialog.Builder(this).setTitle("Auto Play");
        menu.setItems(new String[]{"New game","Use practice position","Set up board or paste FEN","Local board with hints"},
            (d,i)->{if(i==3)startActivity(StudioActivity.coach(this,p,flipped,hints));else openDemo(i,false);}).setNegativeButton("Cancel",null).show();
    }
    private void resetMenu(){
        new AlertDialog.Builder(this).setTitle("Reset practice board").setItems(new String[]{"Starting position","Mate in one"},(d,i)->{
            board.stopAnimation();history.clear();hints.reset();p=i==0?new Position():Position.parse(EXAMPLE);changed();
        }).setNegativeButton("Cancel",null).show();
    }
    private void edit(){
        if(editor!=null)return;
        editor=new Editor(this,p,flipped,0,"Tap a piece and its destination, or use the palette below.",false,(q,f)->{
            history.push(p);p=q;flipped=f;closeEditor();board.stopAnimation();changed();
        },this::closeEditor);
        root.addView(editor,new FrameLayout.LayoutParams(MATCH,MATCH));
    }
    private void closeEditor(){
        if(editor!=null){root.removeView(editor);editor=null;}
        if(original!=null){original.setImageDrawable(null);root.removeView(original);original=null;}
    }
    @Override public void onBackPressed(){if(editor!=null)closeEditor();else super.onBackPressed();}
    private void apply(Position q){if(q==null)return;history.push(p);board.play(q);p=q;changed();}
    private void changed(){
        refresh();
        if(automaticHints && analyze.isEnabled())analyze();
    }
    private void tap(int i){
        if(p.drawReason()!=null)return;
        if(board.selected>=0 && (board.targets&(1L<<i))!=0){
            String u=Position.square(board.selected)+Position.square(i);
            if(Character.toUpperCase(p.b[board.selected])=='P' && (i<8||i>=56)){
                new AlertDialog.Builder(this).setTitle("Promote to").setItems(new String[]{"Queen","Rook","Bishop","Knight"},
                    (d,k)->apply(p.play(u+"qrbn".charAt(k)))).show();
            }else apply(p.play(u));
            return;
        }
        int before=board.selected;
        board.targets=0;board.selected=-1;board.invalidate();
        if(before!=i && Position.own(p.b[i],p.white)){
            board.selected=i;
            for(Position q:p.legal())if(q.move.startsWith(Position.square(i)))board.targets|=1L<<Position.index(q.move.substring(2,4));
            board.invalidate();
        }
    }
    private void refresh(){
        if(analysis!=null)analysis.cancel();
        undo.setEnabled(!history.isEmpty());undo.setAlpha(undo.isEnabled()?1f:.42f);
        board.position=p;board.flip=flipped;board.targets=0;board.selected=-1;board.hint="";board.invalidate();
        String outcome=p.outcome(p.legal());
        chances.show(Chances.finished(p,outcome));
        analyze.setEnabled(outcome==null);analyze.setAlpha(outcome==null?1f:.42f);
        status.setText(outcome!=null?outcome:(p.white?"White":"Black")+" to move"+(p.check(p.white)?"  ·  Check":""));
        engineLine.setText(outcome!=null?"Undo or reset to explore another line.":EXAMPLE.equals(p.fen())?"Can you find mate in one?":"Tap a piece and a highlighted square.");
    }
    private void analyze(){
        refresh();analyze.setEnabled(false);analyze.setAlpha(.6f);
        engineLine.setText("Analyzing on this device…");
        if(analysis==null)analysis=new Analysis(this);
        analysis.search(p,hints,automaticHints,(move,detail,estimate)->{
            chances.show(estimate);
            if(!move.isEmpty())hints.delivered(p.fen());
            analyze.setEnabled(true);analyze.setAlpha(1f);
            board.hint=move;board.invalidate();
            if(!move.isEmpty())status.setText((p.white?"White":"Black")+"   ·   "+describe(p,move));
            String effect=MoveInsight.explain(p,move);
            engineLine.setText(effect.isEmpty() || detail.contains("Mate in")?detail:detail+" · "+effect);
        });
    }
    @Override void beforeSharing(){if(analysis!=null){analysis.close();analysis=null;refresh();}}
    @Override protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);s.putString("fen",p.fen());s.putBoolean("flip",flipped);
        s.putStringArrayList("hints",hints.save());
    }
    @Override protected void onResume(){
        super.onResume();updateService.run();ReviewBook.get(this).foreground();
        if(!loading && automaticHints && editor==null && analysis==null && board.hint.isEmpty() &&
           analyze.isEnabled() && !sharing())analyze();
    }
    @Override protected void onPause(){main.removeCallbacks(updateService);super.onPause();}
    @Override protected void onStop(){super.onStop();if(analysis!=null){analysis.close();analysis=null;if(!analyze.isEnabled())refresh();}}
    @Override protected void onDestroy(){images.shutdownNow();main.removeCallbacksAndMessages(null);if(analysis!=null)analysis.close();super.onDestroy();}
}

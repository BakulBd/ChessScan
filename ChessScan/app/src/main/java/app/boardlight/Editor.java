package app.boardlight;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.Arrays;
import static app.boardlight.Ui.*;

/** Shared manual setup / confirmation screen for the practice board and projection. */
final class Editor extends ScrollView {
    interface Apply { void apply(Position p,boolean flip); }
    private Position p;
    private Board board;
    private TextView note,move,erase,bottom,ep;
    private final TextView[] turns=new TextView[2];
    private boolean turnKnown=true;
    private LinearLayout epControls;
    private final TextView[] rights=new TextView[4];
    private final ImageView[] palette=new ImageView[12];
    private EditText fen;
    private char tool=0;
    private boolean screenOrder;
    private final Context c;
    private final Runnable cancelAction;
    private android.window.OnBackInvokedCallback back;
    void cancel(){hideKeyboard();cancelAction.run();}
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(android.os.Build.VERSION.SDK_INT>=33 && findOnBackInvokedDispatcher()!=null){
            back=this::cancel;
            findOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
        }
    }
    @Override protected void onDetachedFromWindow(){
        if(android.os.Build.VERSION.SDK_INT>=33 && back!=null && findOnBackInvokedDispatcher()!=null)
            findOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
        back=null;super.onDetachedFromWindow();
    }
    private void message(String s,boolean error){note.setText(s);note.setTextColor(error?DANGER:SOFT);}
    private void refresh(){
        board.position=p; board.invalidate();
        for(int i=0;i<2;i++)mark(turns[i],turnKnown && (i==0)==p.white);
        if(bottom!=null)bottom.setText(board.flip?"Black below":"White below");
        refreshEp();
        for(int i=0;i<4;i++){
            boolean on=(p.castle & (1<<i))!=0;
            mark(rights[i],on);
            boolean available=(p.possibleRights()&(1<<i))!=0;
            rights[i].setEnabled(available);rights[i].setAlpha(available?1f:.4f);
        }
        fen.setText(p.fen());fen.setSelection(0);
    }
    private void mark(TextView v,boolean selected){
        v.setSelected(selected);
        v.setBackground(box(c,selected?GREEN:SKY,10));v.setTextColor(selected?DARK:INK);
    }
    private void chooseTurn(boolean white){
        if(p.white!=white){p.white=white;p.ep=-1;p.move="";}
        turnKnown=true;
        refresh();
        String problem=p.problem();
        message(problem==null?"Check the pieces and bottom color before applying.":problem,problem!=null);
    }
    private void refreshEp(){
        long options=turnKnown?p.enPassantOptions():0;
        if(p.ep>=0)options|=1L<<p.ep;
        epControls.setVisibility(options==0?GONE:VISIBLE);
        if(options==0)return;
        ep.setText(p.ep<0?"None":Position.square(p.ep));
        mark(ep,p.ep>=0);
        final long mask=options;
        ep.setOnClickListener(v->{
            long next=p.ep<0?mask:mask & (-1L<<(p.ep+1));
            p.ep=next==0?-1:Long.numberOfTrailingZeros(next);
            if(p.ep>=0)p.half=0;
            refresh();
        });
    }
    private void select(char t){
        tool=t;board.selected=-1;board.invalidate();
        for(int i=0;i<12;i++)palette[i].setBackground(box(c,Position.TYPES.charAt(i)==t?GREEN:0xff8ba6a3,9));
        move.setTextColor(t==0?GREEN:INK);erase.setTextColor(t=='.'?GREEN:INK);
        message(t==0?"Tap a piece, then a destination.":t=='.'?"Tap a square to clear it.":"Tap a square to place the "+(t<'a'?"white ":"black ")+name(t).toLowerCase()+".",false);
    }
    private void reset(Position next){
        p=next;screenOrder=false;turnKnown=true;board.unsure=0;select((char)0);refresh();
    }
    private void tap(int i){
        board.unsure&=~(1L<<i);
        if(tool!=0){
            p.b[i]=tool;p.ep=-1;p.move="";p.castle &=p.possibleRights();p.half=0;
        }else if(board.selected<0 || board.selected==i)board.selected=board.selected==i || p.b[i]=='.'?-1:i;
        else{
            int from=board.selected;board.selected=-1;
            String m=Position.square(from)+Position.square(i);
            if(Character.toUpperCase(p.b[from])=='P' && (i<8 || i>=56))m+="q";
            // Moving a misread piece during review must not play a turn.
            Position q=!screenOrder && p.problem()==null?p.play(m):null;
            if(q!=null)p=q;
            else{p.b[i]=p.b[from];p.b[from]='.';p.ep=-1;p.move="";p.half=0;p.castle &=p.possibleRights();}
        }
        refresh();
    }
    private void hideKeyboard(){
        c.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(fen.getWindowToken(),0);
    }
    private void error(String problem){message(problem,true);smoothScrollTo(0,0);}
    private void loadFen(String text){
        if(text.length()>256){error("Paste a single FEN position.");return;}
        try{
            reset(Position.parse(text));fen.clearFocus();message("Position loaded. Check the turn and board.",false);
            hideKeyboard();smoothScrollTo(0,0);
        }catch(IllegalArgumentException ex){error(ex.getMessage());}
    }
    private void pasteFen(){
        // Read text only after a tap. Do not follow content URIs or log the clipboard.
        try{
            ClipData clip=c.getSystemService(ClipboardManager.class).getPrimaryClip();
            if(clip!=null && clip.getItemCount()>0){
                CharSequence text=clip.getItemAt(0).getText();
                if(text!=null && text.length()<=256){loadFen(text.toString());return;}
            }
        }catch(SecurityException denied){/* Manual entry is still available. */}
        error("Copy a FEN first, or enter the position below.");
    }
    Editor(Context context, Position pos,boolean flipped,long unsure,String explain,boolean overlay,Apply ok,Runnable cancel){
        this(context,pos,flipped,unsure,explain,overlay,null,null,ok,cancel);
    }
    Editor(Context context, Position pos,boolean flipped,long unsure,String explain,boolean overlay,Midgame.Turn evidence,Runnable retry,Apply ok,Runnable cancel){
        super(context);
        boolean review=evidence!=null;
        cancelAction=cancel;
        turnKnown=evidence!=Midgame.Turn.UNKNOWN;
        c=context; p=new Position(pos);screenOrder=review;
        setFillViewport(true);setBackgroundColor(BG);setFocusableInTouchMode(true);
        LinearLayout col=column(c);pad(col,15,14);addView(col);
        LinearLayout head=row(c);add(col,head);
        head.addView(small(btn(c,"Cancel",()->{hideKeyboard();cancel.run();})));
        if(review || overlay){
            TextView title=text(c,review?"Check board":"Position",18,INK,true);
            title.setGravity(Gravity.CENTER);flex(head,title,1);
        }else{
            gap(head,6);flex(head,small(button(c,"Paste FEN",CARD,GREEN,this::pasteFen)),1);gap(head,6);
        }
        String submit=review?(overlay?"Start auto":"Analyze"):overlay?"Show hint":"Apply";
        Runnable apply=()->{
            hideKeyboard();
            if(!fen.getText().toString().trim().equals(p.fen())){
                try{p=Position.parse(fen.getText().toString());turnKnown=true;}catch(IllegalArgumentException e){error(e.getMessage());return;}
            }
            if(!turnKnown){error("Choose White or Black to move first.");return;}
            String problem=p.problem();if(problem!=null){error(problem);return;}
            ok.apply(p,board.flip);
        };
        head.addView(small(go(c,submit,apply)));
        gap(col,10);note=text(c,"",14,SOFT,false);add(col,note);gap(col,9);
        LinearLayout turnRow=row(c);
        android.content.res.Configuration config=c.getResources().getConfiguration();
        if(config.screenWidthDp<365 || config.fontScale>1.15f){
            add(col,text(c,"Side to move",13,SOFT,true));gap(col,5);
        }else{
            turnRow.addView(text(c,"To move",13,SOFT,true));gap(turnRow,6);
        }
        add(col,turnRow);
        turns[0]=small(btn(c,"White",()->chooseTurn(true)));
        turns[1]=small(btn(c,"Black",()->chooseTurn(false)));
        flex(turnRow,turns[0],1);gap(turnRow,5);flex(turnRow,turns[1],1);gap(turnRow,5);
        bottom=small(btn(c,"",()->{
            if(screenOrder){
                Midgame.reverseMapping(p);board.unsure=Long.reverse(board.unsure);
                board.selected=-1;
                turnKnown=false;
                message("Coordinates changed. Choose the side to move and check castling again.",false);
            }
            board.flip=!board.flip;refresh();
        }));
        flex(turnRow,bottom,1.55f);
        for(TextView side:new TextView[]{turns[0],turns[1],bottom}){
            side.setMaxLines(1);
            side.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            pad(side,3,5);
        }
        gap(col,10);board=new Board(c,p,flipped);board.tap=this::tap;board.unsure=unsure;
        board.maxSide=dp(c,config.screenWidthDp>=600?690:490);
        col.addView(board,new LinearLayout.LayoutParams(MATCH,WRAP));
        if(review){
            gap(col,8);
            LinearLayout compareRow=row(c);add(col,compareRow);
            TextView compare=small(button(c,"Hold to compare",CARD,GREEN,()->{}));
            compare.setOnTouchListener((v,e)->{
                int action=e.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){hideKeyboard();setAlpha(0f);}
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)setAlpha(1f);
                return true;
            });
            flex(compareRow,compare,1.5f);gap(compareRow,6);
            flex(compareRow,small(btn(c,overlay?"Rescan":"Replace",()->{hideKeyboard();retry.run();})),1);
        }
        gap(col,9);LinearLayout modes=row(c);add(col,modes);
        move=small(btn(c,"Move",()->select((char)0)));erase=small(btn(c,"Erase",()->select('.')));
        flex(modes,move,1);gap(modes,6);flex(modes,erase,1);gap(modes,6);
        flex(modes,small(button(c,"Clear all",SKY,DANGER,()->{
            Position blank=new Position();Arrays.fill(blank.b,'.');blank.castle=0;reset(blank);select('K');
        })),1.15f);
        for(int r=0;r<2;r++){
            gap(col,6);LinearLayout row=row(c);add(col,row);
            for(int f=0;f<6;f++){
                int k=r*6+f;char t=Position.TYPES.charAt(k);
                ImageView v=palette[k]=new ImageView(c);v.setImageResource(pieces[k]);pad(v,2,2);
                v.setContentDescription((k<6?"White ":"Black ")+name(t));
                v.setOnClickListener(x->select(t));if(f>0)gap(row,6);
                row.addView(v,new LinearLayout.LayoutParams(0,dp(c,42),1));
            }
        }
        if(!review){
            gap(col,8);add(col,small(btn(c,"Starting position",()->reset(new Position()))));
        }
        gap(col,14);add(col,text(c,"Castling rights",15,INK,true));gap(col,4);
        add(col,text(c,"Enable only if the king and that rook have never moved.",13,SOFT,false));gap(col,7);
        LinearLayout cast=row(c);add(col,cast);
        for(int i=0;i<4;i++){
            final int flag=1<<i;
            TextView right=small(btn(c,new String[]{"W short","W long","B short","B long"}[i],()->{
                p.castle^=flag;refresh();
            }));
            right.setTextSize(13);if(i>0)gap(cast,4);flex(cast,right,1);rights[i]=right;
        }
        epControls=row(c);gap(col,10);add(col,epControls);
        flex(epControls,text(c,"En passant · Tap to choose the square crossed on the last double pawn move.",13,SOFT,false),2.4f);
        gap(epControls,7);ep=small(btn(c,"None",()->{}));flex(epControls,ep,1);
        gap(col,12);add(col,go(c,submit,apply));
        gap(col,14);add(col,text(c,"Position code (FEN)",15,SOFT,true));gap(col,7);
        fen=new EditText(c);fen.setBackground(box(c,CARD,12));fen.setTextColor(INK);fen.setTextSize(14);
        fen.setHint("Paste FEN");fen.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        fen.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(257)});
        fen.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        fen.setTypeface(Typeface.MONOSPACE);fen.setMaxLines(4);pad(fen,10,10);add(col,fen);
        gap(col,8);
        add(col,btn(c,"Load FEN",()->loadFen(fen.getText().toString())));
        gap(col,40);select((char)0);refresh();message(explain,false);
        col.setFocusableInTouchMode(true);col.requestFocus();
    }
}

package app.boardlight;
import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import static app.boardlight.Ui.*;

/** Completed-game inbox. No media projection, authentication, or clipboard polling. */
abstract class ReviewPage extends Screen {
    static final int PICK=101;
    ReviewBook book;
    private LinearLayout list;
    private TextView summary;
    private int last=-1,shown;
    private boolean loading,active;
    private static final String EXAMPLE="[Event \"Short example\"]\n[White \"White\"]\n[Black \"Black\"]\n[Result \"0-1\"]\n\n1. f3 e5 2. g4 Qh4# 0-1";
    public void onCreate(Bundle state){
        super.onCreate(state);
        book=ReviewBook.get(this);layout();
        if(state==null)try{receive(getIntent());}catch(RuntimeException bad){toast("Choose a PGN file or paste a completed game.");}
    }
    private void receive(Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        if(Intent.ACTION_SEND.equals(action)){
            Parcelable item=intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if(item instanceof Uri){load((Uri)item);return;}
            CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(text!=null && text.length()<=4194304)paste(text.toString());else toast("Choose a PGN file up to 4 MB.");
        }else if(Intent.ACTION_VIEW.equals(action))load(intent.getData());
    }
    private void layout(){
        startPage("Game review","Example",()->submit(EXAMPLE));
        LinearLayout controls=strip(page);
        choice(controls,"Paste PGN",true,1,()->paste(""));
        choice(controls,"Open file",false,1,this::choose);
        gap(page,8);
        line(page,"Import a finished game. Stockfish analyzes each move on your device.",14,SOFT,false);
        addAccount();
        gap(page,17);
        LinearLayout section=strip(page);flex(section,text(this,"Your games",19,INK,true),1);
        summary=text(this,"",13,SOFT,false);section.addView(summary);
        gap(page,10);list=column(this);add(page,list);gap(page,14);
        footer();
    }
    void addAccount(){}
    void refreshAccount(){}
    void footer(){}
    private void choose(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),PICK);}catch(ActivityNotFoundException missing){toast("No file picker available. Use Paste PGN.");}
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK&&result==RESULT_OK&&data!=null)load(data.getData());
    }
    private void load(Uri uri){
        if(uri==null||!"content".equals(uri.getScheme())){toast("Choose a PGN file through Open file.");return;}
        book.io.execute(()->{
            try(InputStream stream=getContentResolver().openInputStream(uri);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                if(stream==null)throw new IOException();
                byte[] buf=new byte[16384];
                for(int n;(n=stream.read(buf))!=-1;){
                    if(bytes.size()+n>4194304)throw new IOException();
                    bytes.write(buf,0,n);
                }
                String input=bytes.toString("UTF-8");
                main.post(()->{
                    if(!alive())return;
                    new AlertDialog.Builder(this).setTitle("Import completed games?").setMessage("Read the selected file and save reviews on this device.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Import",(d,i)->submit(input)).show();
                });
            }catch(Exception e){main.post(()->{if(alive())toast("Choose a readable PGN file up to 4 MB.");});}
        });
    }
    private void paste(String start){
        LinearLayout col=column(this);pad(col,16,10);
        line(col,"Paste the game text with its moves and final result. A link alone won’t work.",14,SOFT,false);
        gap(col,12);EditText txt=new EditText(this);
        txt.setHint("1. e4 e5 2. Nf3 …");txt.setHintTextColor(SOFT);txt.setTextColor(INK);txt.setTextSize(14);
        txt.setTypeface(Typeface.MONOSPACE);txt.setBackground(box(this,BG,10));txt.setMinLines(4);txt.setMaxLines(9);
        txt.setGravity(Gravity.START|Gravity.TOP);txt.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        txt.setSaveEnabled(false);pad(txt,11,10);txt.setText(start);add(col,txt);
        gap(col,8);TextView issue=line(col,"",13,DANGER,false);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Import PGN").setView(col).setNegativeButton("Cancel",null)
            .setPositiveButton("Analyze",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String input=txt.getText().toString();issue.setText("Reading moves…");v.setEnabled(false);
            book.importText(input,(id,note)->{
                if(!alive())return;
                v.setEnabled(true);
                if(id.isEmpty()&&!note.contains(" imported")){issue.setText(note);return;}
                boolean visible=dialog.isShowing();dialog.dismiss();
                if(!id.isEmpty()&&visible)open(id);else toast(note);
            });
        });
    }
    private void submit(String input){
        book.importText(input,(id,note)->{
            if(!alive())return;if(id.isEmpty())toast(note);else if(active)open(id);
        });
    }
    private void open(String id){startActivity(new Intent(this,ReportActivity.class).putExtra("id",id));}
    final void refresh(){
        refreshAccount();
        if(list==null||loading||last==book.revision)return;
        loading=true;int version=book.revision;
        book.io.execute(()->{
            List<ReviewBook.Entry> games;
            try{games=book.entries();}
            catch(android.database.SQLException unavailable){
                main.post(()->{if(alive()){loading=false;last=version;toast("Cannot read saved games. Check free storage and reopen Game review.");}});
                return;
            }
            main.post(()->{if(!alive())return;loading=false;last=version;populate(games);});
        });
    }
    private void populate(List<ReviewBook.Entry> games){
        list.removeAllViews();summary.setText(Integer.toString(games.size()));
        if(games.isEmpty()){
            LinearLayout empty=card(list);
            line(empty,"See how a review works",16,INK,true);gap(empty,6);
            line(empty,"Try a short example. Tap Why? in the review to see how a pawn move allows checkmate.",14,SOFT,false);
            gap(empty,11);add(empty,btn(this,"Review example",()->submit(EXAMPLE)));return;
        }
        int limit=Math.min(games.size(),Math.max(20,shown));
        for(int i=0;i<limit;i++){
            ReviewBook.Entry e=games.get(i);
            LinearLayout row=card(list);row.setOnClickListener(v->open(e.id));
            LinearLayout title=strip(row);
            flex(title,text(this,shortName(e.white)+"  ·  "+shortName(e.black),16,INK,true),1);
            gap(title,6);title.addView(text(this,e.result,14,SOFT,true));gap(row,7);
            String status=e.id.equals(book.active)?book.progress:e.status();
            line(row,status,14,e.ready()?GREEN:GOLD,true);gap(row,5);
            String time=android.text.format.DateUtils.formatDateTime(this,e.created,
                    android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_SHOW_TIME);
            String who=!book.user().isEmpty()&&book.user().equalsIgnoreCase(e.white)?"White   ·   ":
                       !book.user().isEmpty()&&book.user().equalsIgnoreCase(e.black)?"Black   ·   ":"";
            line(row,who+e.origin+"   ·   "+time,12,SOFT,false);
            gap(list,8);
        }
        if(limit<games.size())add(list,btn(this,"Show more",()->{shown=limit+20;populate(games);}));
    }
    final Runnable tick=new Runnable(){public void run(){if(active){refresh();main.postDelayed(this,900);}}};
    protected void onResume(){super.onResume();active=true;last=-1;book.foreground();tick.run();}
    protected void onPause(){active=false;main.removeCallbacks(tick);super.onPause();}
}

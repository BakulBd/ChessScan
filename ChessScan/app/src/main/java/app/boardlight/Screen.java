package app.boardlight;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import static app.boardlight.Ui.*;

abstract class Screen extends Activity {
    FrameLayout root;
    ScrollView scroll;
    LinearLayout page;
    final Handler main=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        root=new FrameLayout(this);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        root.setBackgroundColor(BG);setContentView(root);
    }
    void startPage(String title,String action,Runnable runnable){
        root.removeAllViews();
        scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new FrameLayout.LayoutParams(MATCH,MATCH));
        page=column(this);scroll.addView(page);pad(page,15,13);
        LinearLayout line=row(this);add(page,line);
        TextView back=small(btn(this,"‹",this::onBackPressed));back.setTextSize(29);back.setContentDescription("Back");
        line.addView(back,new LinearLayout.LayoutParams(dp(this,42),dp(this,42)));gap(line,11);
        flex(line,text(this,title,21,INK,true),1);
        if(runnable!=null){gap(line,5);line.addView(small(button(this,action,CARD,GREEN,runnable)));}
        gap(page,14);
    }
    LinearLayout card(LinearLayout host){
        LinearLayout box=column(this);pad(box,13,13);box.setBackground(box(this,CARD,16));add(host,box);return box;
    }
    TextView line(LinearLayout host,String words,int size,int color,boolean heavy){
        TextView v=text(this,words,size,color,heavy);add(host,v);return v;
    }
    LinearLayout strip(LinearLayout host){LinearLayout row=row(this);add(host,row);return row;}
    TextView choice(LinearLayout row,String label,boolean primary,float weight,Runnable run){
        if(row.getChildCount()>0)gap(row,6);
        TextView b=small(primary?go(this,label,run):btn(this,label,run));flex(row,b,weight);return b;
    }
    void setChoice(TextView t,boolean on){
        t.setBackground(box(this,on?GREEN:SKY,11));t.setTextColor(on?DARK:INK);
    }
    void enable(View v,boolean on){v.setEnabled(on);v.setAlpha(on?1f:.4f);}
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    boolean alive(){return !isDestroyed()&&!isFinishing();}
    static String shortName(String s){return s.length()>17?s.substring(0,16)+"…":s;}
    protected void onDestroy(){main.removeCallbacksAndMessages(null);super.onDestroy();}
}

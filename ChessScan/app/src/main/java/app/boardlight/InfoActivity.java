package app.boardlight;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import static app.boardlight.Ui.*;

/** Help and contacts remain readable even without a browser or email client. */
public final class InfoActivity extends Activity {
    static final String EMAIL="that.bakul@gmail.com";
    static final String POLICY="https://github.com/BakulBd/ChessScan/blob/main/PRIVACY.md";
    static final String SECURITY="https://github.com/BakulBd/ChessScan/blob/main/SECURITY.md";
    private static final int EXPORT=17;
    private LinearLayout page;
    private String version="";
    private boolean about;
    private int guideTopics,topicIndex;
    private ScrollView scroll;
    private TextView heading,other;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(PackageManager.NameNotFoundException ignored){}
        about=(saved==null?getIntent().getBooleanExtra("about",true):saved.getBoolean("about"));
        if(saved!=null)guideTopics=saved.getInt("topics");
        LinearLayout root=column(this);setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(a.left,a.top,a.right,a.bottom);return i;
            });
        }
        LinearLayout head=row(this);pad(head,14,9);add(root,head);
        TextView back=small(btn(this,"‹  Back",this::finish));head.addView(back);gap(head,12);
        heading=text(this,"",20,INK,true);heading.setAccessibilityHeading(true);
        heading.setMaxLines(1);
        heading.setAutoSizeTextTypeUniformWithConfiguration(12,22,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        flex(head,heading,1);
        other=small(button(this,"",BG,GREEN,()->{about=!about;populate();}));head.addView(other);
        scroll=new ScrollView(this);scroll.setId(android.R.id.list);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int inset=Math.max(0,(r-l-dp(this,660))/2);
            if(inset!=v.getPaddingLeft())v.setPadding(inset,0,inset,0);
        });
        page=column(this);scroll.addView(page);pad(page,16,6);
        populate();
    }
    private void populate(){
        page.removeAllViews();heading.setText(about?"About":"Guide");other.setText(about?"Guide":"About");
        if(about)about();else guide();
        gap(page,18);scroll.scrollTo(0,0);
    }
    private LinearLayout section(String title,String body){
        LinearLayout card=column(this);card.setBackground(box(this,CARD,17));pad(card,16,15);
        add(page,card);gap(page,11);
        TextView headline=text(this,title,18,INK,true);headline.setAccessibilityHeading(true);add(card,headline);
        if(!body.isEmpty()){gap(card,6);add(card,text(this,body,15,SOFT,false));}
        return card;
    }
    private void link(LinearLayout card,String title,String uri){
        gap(card,8);
        TextView button=small(button(this,title,SKY,GREEN,()->{
            if(POLICY.equals(uri)){open(uri);return;}
            boolean email=uri.startsWith("mailto:");
            new AlertDialog.Builder(this).setTitle(email?"Open your email app?":"Open "+Uri.parse(uri).getHost()+"?")
                .setMessage("If you’re a child, ask a grown-up first. "+(email?
                    "Don’t send names, photos, passwords or private messages.":"This link takes you outside ChessScan."))
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->open(uri)).show();
        }));
        button.setMinHeight(dp(this,48));add(card,button);
    }
    private void open(String uri){
        try{startActivity(new Intent(uri.startsWith("mailto:")?Intent.ACTION_SENDTO:Intent.ACTION_VIEW,Uri.parse(uri)));}
        catch(ActivityNotFoundException|SecurityException ex){
            TextView address=text(this,uri.startsWith("mailto:")?EMAIL:uri,16,INK,false);
            pad(address,20,16);address.setTextIsSelectable(true);
            new AlertDialog.Builder(this).setTitle("Copy this address").setView(address).setPositiveButton("Close",null).show();
        }
    }
    private void about(){
        LinearLayout hero=column(this);hero.setBackground(box(this,CARD,20));pad(hero,16,18);add(page,hero);
        LinearLayout row=row(this);add(hero,row);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.logo);logo.setBackground(box(this,GREEN,15));logo.setClipToOutline(true);
        row.addView(logo,new LinearLayout.LayoutParams(dp(this,54),dp(this,54)));gap(row,13);
        LinearLayout identity=column(this);flex(row,identity,1);
        add(identity,text(this,"ChessScan: Move Analyzer",21,INK,true));gap(identity,3);
        add(identity,text(this,"Version "+version,14,GREEN,true));
        gap(hero,14);
        add(hero,text(this,"Scan a practice board, explore the next move and review a finished game.",15,SOFT,false));
        gap(hero,16);
        add(hero,text(this,"Created by",13,GREEN,true));gap(hero,4);
        add(hero,text(this,"Benozir Ahmed Hridoy",18,INK,true));gap(page,11);

        LinearLayout contact=section("Contact & support","Bakul Ahmed");
        link(contact,EMAIL,"mailto:"+EMAIL+"?subject=ChessScan%20support");
        link(contact,"Portfolio  ·  bakul.tech","https://bakul.tech/");

        LinearLayout updates=section("What’s new","The compact overlay is back. Open Menu for scan controls. If you lose the panel, tap Show panel in ChessScan or the sharing notification.");
        link(updates,"View releases","https://github.com/BakulBd/ChessScan/releases");

        LinearLayout privacy=section("Privacy & security","Screen images stay in memory during scanning. Tap × to end sharing. Reviews stay on this device until you delete them. Optional archive checks send the public username to Chess.com.");
        link(privacy,"Privacy policy",POLICY);
        link(privacy,"Report a security issue",SECURITY);

        LinearLayout license=section("How hints work","ChessScan picks the fifth new hint and every tenth after it. Stockfish 19 handles the other hints and estimates results. Both searches run on your device.");
        gap(license,10);add(license,btn(this,"Credits & GPL v3",this::license));
        gap(license,7);add(license,btn(this,"Save source code",this::export));
    }
    private void step(LinearLayout card,int number,String title,String detail){
        gap(card,14);
        LinearLayout line=row(this);line.setGravity(Gravity.TOP);add(card,line);
        TextView badge=text(this,Integer.toString(number),14,GREEN,true);
        badge.setGravity(Gravity.CENTER);badge.setBackground(box(this,SKY,14));
        line.addView(badge,new LinearLayout.LayoutParams(dp(this,28),dp(this,28)));gap(line,11);
        LinearLayout body=column(this);flex(line,body,1);
        add(body,text(this,title,16,INK,true));gap(body,4);
        add(body,text(this,detail,15,SOFT,false));
    }
    private void topic(String title,String details){
        final int flag=1<<topicIndex++;
        LinearLayout card=column(this);card.setBackground(box(this,CARD,15));add(page,card);gap(page,8);
        TextView body=text(this,details,15,SOFT,false);
        body.setPadding(dp(this,15),0,dp(this,15),dp(this,15));
        TextView toggle=button(this,"",CARD,INK,()->{});
        toggle.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        pad(toggle,14,13);toggle.setMinHeight(dp(this,52));
        add(card,toggle);add(card,body);
        Runnable render=()->{
            boolean open=(guideTopics&flag)!=0;
            toggle.setText((open?"−   ":"+   ")+title);
            toggle.setTextColor(open?GREEN:INK);
            toggle.setContentDescription(title+(open?", collapse":", expand"));
            body.setVisibility(open?View.VISIBLE:View.GONE);
        };
        toggle.setOnClickListener(v->{guideTopics^=flag;render.run();});
        render.run();
    }
    private void guide(){
        topicIndex=0;
        LinearLayout start=section("Scan another app’s board","Use a visible 2D practice board where hints are allowed.");
        step(start,1,"Open the board","Show all 64 squares. Close private content before sharing.");
        step(start,2,"Start overlay → Find board","Allow display over other apps and share the entire screen. Manual waits for Start scan.");
        step(start,3,"Follow the move","Check the turn and any orange squares. Play any legal move. ChessScan checks the new position before suggesting a reply.");
        gap(start,14);
        add(start,text(this,"Tap × or Stop in the notification to end sharing.",14,GREEN,true));
        gap(page,4);
        topic("Menu, arrows and explanations","Tap the move to replay its arrow. Drag the text to move the panel. Tap − to minimize and + to expand.\n\nMenu → Why & tools explains the move and a possible reply. Adjust shows the scan tools. Back returns to Menu. Less closes the controls.");
        topic("Find a missing panel","If sharing is still active, tap Show panel in ChessScan or its notification. Switch back to your practice board.\n\nIf sharing ended, tap Start overlay and approve it again. Some apps hide overlays. In ChessScan, use Auto Play → Local board with hints to enter the position yourself.");
        topic("Fix a scan or change boards","Wait for animations to finish. Use Menu → Grid to align the squares. Learn start uses a full starting board to learn its pieces. Edit corrects the board and turn.\n\nPause auto suspends scans. Scan now checks once while paused. Start auto resumes. Review checks an unclear position. New game looks for a different board.");
        topic("When a screen is hidden","Retry checks a visible board again. Local board ends sharing and opens a copy for hints. Set position ends sharing and opens the Auto Play editor. Check the pieces and turn, then tap Apply. Changes on a protected screen cannot be read.");
        topic("Read the estimates","White win, draw and Black win describe the current position under engine play. Their order stays the same when the board flips. Your own result may differ.");
        topic("Try the practice puzzle","On the home screen tap Show hint. Tap the white queen on h5, then the black pawn on f7 for checkmate. Undo lets you try another idea. Auto hints after each move works on your practice board.");
        topic("Open an image or paste FEN","Use Open image for a flat board with all 64 squares. Hold to compare shows the original. Check the bottom color, turn and orange squares.\n\nFEN is a text description of a position. Copy it and choose Edit → Paste FEN → Apply.");
        topic("Correct a piece or special move","Choose a piece and tap a square. Use Erase to clear it or Move to reposition a piece. Enable castling only if the king and rook have never moved. For en passant, choose the square crossed by the last two-square pawn move.");
        topic("Auto Play and Float","Auto Play moves both sides on a local board. Tap a piece to hold the timer and play your own move. The demo continues from your choice. Tap the time to change speed. Float shows a small local board on supported devices.");
        topic("Practice against a bot","Choose Bot practice → New game, pick a side and difficulty, or start from your practice position. Undo takes back your move and the reply. Menu → Why & tools → Bot starts from a scanned board and ends sharing.");
        topic("Review a finished game","Try Game review → Example or use Paste PGN or Open file. Tap Why? to explore a move. Choose Practice this position to try a different continuation.");
    }
    private void license(){
        StringBuilder s=new StringBuilder("ChessScan: Move Analyzer "+version+"\nCreated by Benozir Ahmed Hridoy\nGNU GPL v3. No warranty.\n\nStockfish 19 by the Stockfish developers\nhttps://github.com/official-stockfish/Stockfish/tree/sf_19\n\nRecognition data uses synthetic test renders of Cburnett pieces in python-chess 1.11.2 and ChessScan artwork. See the source archive for details.\n\n");
        for(String file:new String[]{"AUTHORS.txt","GPL-3.0.txt"}){
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(getAssets().open(file)))){
                for(String line;(line=reader.readLine())!=null;)s.append(line).append('\n');
            }catch(IOException ignored){}
        }
        new AlertDialog.Builder(this).setTitle("Credits & license").setMessage(s)
            .setPositiveButton("Close",null).setNeutralButton("Save source",(d,i)->export()).show();
    }
    private void export(){
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"ChessScan-Source-"+version+".zip"),EXPORT);}
        catch(ActivityNotFoundException|SecurityException e){Toast.makeText(this,"No file picker available.",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT || result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme()))return;
        new Thread(()->{
            boolean ok=false;
            try(InputStream in=getAssets().open("source.zip");OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();
                byte[] buffer=new byte[32768];
                for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
                out.flush();ok=true;
            }catch(IOException|RuntimeException failure){ok=false;}
            String message=ok?"Source code saved.":"Could not save the archive. Check storage and try again.";
            runOnUiThread(()->Toast.makeText(getApplicationContext(),message,Toast.LENGTH_LONG).show());
        },"ChessScan export").start();
    }
    @Override protected void onSaveInstanceState(Bundle s){super.onSaveInstanceState(s);s.putBoolean("about",about);s.putInt("topics",guideTopics);}
}

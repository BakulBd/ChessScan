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

public final class ReviewActivity extends ReviewPage {
    private LinearLayout account;
    private TextView sync,network;
    private EditText username;

    @Override void addAccount(){gap(page,14);account=card(page);account();}
    @Override void footer(){
        line(page,"ChessScan is independent of Chess.com.",12,SOFT,false);gap(page,14);
    }
    private void account(){
        account.removeAllViews();String user=book.user();
        if(user.isEmpty()){
            line(account,"Connect Chess.com",18,INK,true);
            gap(account,6);line(account,"Enter your public username to review your latest standard game and future games automatically. No password or screen sharing.",14,SOFT,false);
            gap(account,10);LinearLayout connect=strip(account);
            username=new EditText(this);username.setSingleLine(true);username.setHint("Username");username.setHintTextColor(SOFT);username.setTextColor(INK);
            username.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            username.setFilters(new InputFilter[]{new InputFilter.LengthFilter(50)});
            username.setBackground(box(this,BG,11));username.setTextSize(15);pad(username,10,10);flex(connect,username,1);
            gap(connect,7);connect.addView(small(go(this,"Connect",this::connect)));
            gap(account,8);
            line(account,"Uses Chess.com’s public archive over the internet. Turn off sync anytime.",12,SOFT,false);
            network=null;sync=null;
        }else{
            LinearLayout heading=strip(account);flex(heading,text(this,"Chess.com",16,INK,true),1);
            heading.addView(small(button(this,"Disconnect",CARD,DANGER,()->{
                new AlertDialog.Builder(this).setTitle("Stop automatic checks?").setMessage("Saved reviews will stay on this device.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Disconnect",(d,i)->{book.disconnect();account();}).show();
            })));
            line(account,"@"+user,16,GREEN,true);
            gap(account,7);network=line(account,"",14,SOFT,false);
            gap(account,9);sync=go(this,"Check now",()->{book.check(true,null,()->false);refresh();});add(account,sync);
            gap(account,7);
            boolean scheduled=book.prefs.getBoolean("scheduled",false);
            line(account,scheduled?"Checks periodically and when you return. Chess.com may publish games later.":"Background checks are unavailable. Open ChessScan to refresh.",12,SOFT,false);
        }
        refresh();
    }
    private void connect(){
        String u=username.getText().toString().trim().toLowerCase(Locale.US);
        if(!Archive.username(u)){username.setError("Enter a username without spaces or @.");return;}
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(username.getWindowToken(),0);
        new AlertDialog.Builder(this).setTitle("Check public games for @"+u+"?")
            .setMessage("Chess.com receives this username and your connection details when ChessScan checks for completed games, including in the background. Reviews stay on your device. Disconnect here to stop. Children should ask an adult first.")
            .setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,i)->{book.connect(u);account();}).show();
    }
    @Override void refreshAccount(){
        if(sync!=null){
            boolean waiting=book.checking.get();
            enable(sync,!waiting);sync.setText(waiting?"Checking…":"Check now");
            long checked=book.prefs.getLong("checked",0);
            long now=System.currentTimeMillis();
            String stamp=checked==0?"":"\nLast successful check · "+(now-checked<60000?"Just now":android.text.format.DateUtils.getRelativeTimeSpanString(checked,now,60000));
            network.setText((waiting?"Looking for new games…":book.message())+stamp);
        }
    }
}

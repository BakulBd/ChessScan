package app.boardlight;
import android.content.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class ReviewBook extends ReviewStore {
    final SharedPreferences prefs;
    final AtomicBoolean checking=new AtomicBoolean();
    ReviewBook(Context c){super(c);prefs=c.getSharedPreferences("archive-settings",0);}
    String user(){return prefs.getString("name","");}
    String message(){return prefs.getString("status","");}
    void message(String msg){prefs.edit().putString("status",msg).apply();revision++;}
    void connect(String name){
        if(!user().equals(name))prefs.edit().clear().putString("name",name).apply();
        boolean set=ArchiveJob.schedule(context);
        prefs.edit().putBoolean("scheduled",set).apply();
        if(!checking.get())check(true,null,()->false);else work.execute(()->check(true,null,()->false));
    }
    void disconnect(){
        ArchiveJob.cancel(context);
        prefs.edit().clear().apply();revision++;
    }
    void foreground(){
        if(!user().isEmpty()){
            if(!prefs.getBoolean("scheduled",false))prefs.edit().putBoolean("scheduled",ArchiveJob.schedule(context)).apply();
            check(false,null,()->false);
        }
        resumeQueue();
    }
    void check(boolean force,Runnable finish,Stop stop){
        if(user().isEmpty()||!force&&System.currentTimeMillis()-prefs.getLong("checked",0)<90000L||
                !checking.compareAndSet(false,true)){
            if(finish!=null)work.execute(()->main.post(finish));return;
        }
        String account=user();
        revision++;
        work.execute(()->{
            try{
                if(!stop.stopped()&&account.equals(user())){
                    message("Checking completed games…");
                    try{
                        String note=new Archive(this,account,stop).sync();
                        if(account.equals(user())&&!stop.stopped()){
                            prefs.edit().putLong("checked",System.currentTimeMillis()).apply();message(note);
                        }
                    }catch(Exception ex){
                        if(account.equals(user())&&!stop.stopped())
                            message(ex instanceof Archive.Failure?ex.getMessage():"Cannot reach the archive. Check your connection or import a PGN.");
                    }
                }
            }finally{
                checking.set(false);revision++;
                try{drain(stop);}finally{if(finish!=null)main.post(finish);}
            }
        });
    }
}

package app.boardlight;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Native engine in the package's read-only nativeLibraryDir. Only the weights go into app data. */
final class Analysis {
    private static final String MODEL="nn-1a298aa575a0.nnue";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicInteger epoch=new AtomicInteger();
    private final Context context;
    private final Stockfish fish;
    Analysis(Context c){
        context=c.getApplicationContext();
        fish=new Stockfish(context.getNoBackupFilesDir(),context.getApplicationInfo().nativeLibraryDir+"/libstockfish.so");
    }
    interface Reply { void done(String move,String label,Chances chances); }
    interface LineReply { void done(String move,String label,Chances chances,String line); }
    void warmUp(){
        worker.execute(()->{
            try{prepare(context);fish.ready();}
            catch(IOException|RuntimeException ignored){/* Search retries and reports initialization errors. */}
        });
    }
    static synchronized void prepare(Context c)throws IOException{
        File dest=new File(c.getNoBackupFilesDir(),MODEL);
        if(dest.length()==98511183L)return;
        File tmp=new File(c.getNoBackupFilesDir(),MODEL+".part");
        try(InputStream input=c.getAssets().open(MODEL); FileOutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[131072];
            for(int n;(n=input.read(buf))!=-1;)out.write(buf,0,n);
        }
        if(tmp.length()!=98511183L || !tmp.renameTo(dest))throw new IOException("Unable to prepare the offline model.");
    }
    void cancel(){epoch.incrementAndGet();}
    void search(Position p,HintPlan plan,boolean quick,Reply callback) {
        searchLine(p,plan,quick,(move,label,chances,line)->callback.done(move,label,chances));
    }
    void searchLine(Position p,HintPlan plan,boolean quick,LineReply callback) {
        int id=epoch.incrementAndGet(); Position snapshot=new Position(p);
        String key=snapshot.fen();
        boolean local=plan.local(key);
        worker.execute(()->{
            try{
                if(id!=epoch.get())return;
                HintSearch result=HintSearch.choose(snapshot,local,quick,(board,ms)->{
                    prepare(context);
                    if(id!=epoch.get())throw new CancellationException();
                    return fish.search(board,ms);
                },()->id!=epoch.get());
                main.post(()->{
                    if(id==epoch.get())callback.done(result.move,result.label,result.chances,result.line);
                });
            }catch(CancellationException ignored){
                // A new board has superseded this search.
            }catch(Exception ex){
                String reason=!local && context.getNoBackupFilesDir().getUsableSpace()<110000000L?
                    "Free up 110 MB and try again.":"Engine unavailable. Try restarting ChessScan.";
                main.post(()->{if(id==epoch.get())callback.done("",reason,null,"");});
            }
        });
    }
    void close(){cancel();fish.close();worker.shutdownNow();}
}

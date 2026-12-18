package app.boardlight;
import android.app.job.*;
import android.content.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Opt-in periodic work only. The OS may postpone it based on power and connectivity. */
public final class ArchiveJob extends JobService {
    static final int ID=7120;
    private AtomicBoolean stop;
    static boolean schedule(Context c){
        try{
            JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,ArchiveJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true)
                .setPeriodic(Math.max(15*60*1000L,JobInfo.getMinPeriodMillis())).setPersisted(true).build();
            return c.getSystemService(JobScheduler.class).schedule(job)==JobScheduler.RESULT_SUCCESS;
        }catch(RuntimeException e){return false;}
    }
    static void cancel(Context c){c.getSystemService(JobScheduler.class).cancel(ID);}
    public boolean onStartJob(JobParameters p){
        ReviewBook book=ReviewBook.get(this);String account=book.user();if(account.isEmpty())return false;
        AtomicBoolean token=stop=new AtomicBoolean();
        book.check(true,()->{if(!token.get())jobFinished(p,false);},()->token.get()||!account.equals(book.user()));
        return true;
    }
    public boolean onStopJob(JobParameters p){if(stop!=null)stop.set(true);return true;}
}

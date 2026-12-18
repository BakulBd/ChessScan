package app.boardlight;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
abstract class ScanActivity extends Activity {
    void beforeSharing(){}
    final void toast(String message){android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
    static final int DRAW=11,CAPTURE=12,NOTIFY=13;
    private boolean findBoard;
    private ResultReceiver afterExit;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        findBoard=state!=null && state.getBoolean("findBoard");
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("findBoard",findBoard);
        super.onSaveInstanceState(state);
    }
    @Override protected void onStop(){
        super.onStop();
        if(afterExit!=null){
            afterExit.send(RESULT_OK,null);
            afterExit=null;
        }
    }
    static boolean sharing(){return OverlayService.running;}
    static void stopSharing(Context c){if(sharing())c.stopService(new Intent(c,OverlayService.class));}
    final void begin(){
        if(OverlayService.running){stopService(new Intent(this,OverlayService.class));return;}
        new AlertDialog.Builder(this).setTitle("Scan another app’s board")
            .setMessage("Open a practice board first. Use hints only where allowed.\n\nFind board looks up to three times as ChessScan steps aside. Manual waits until you tap Start scan.\n\nBoth require display over other apps and sharing the entire screen. Close private content first. Auto checks the board repeatedly and can search the screen again if it moves. Images stay in memory and are discarded. Tap × to stop sharing.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Manual",(dialog,i)->{findBoard=false;allowDraw();})
            .setPositiveButton("Find board",(dialog,i)->{findBoard=true;allowDraw();}).show();
    }
    private void allowDraw(){
        if(Settings.canDrawOverlays(this)){afterDraw();return;}
        try {
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),DRAW);
        }catch(RuntimeException ex){toast("Enable Display over other apps for ChessScan: Move Analyzer in Settings.");}
    }
    private void afterDraw(){
        if(!Settings.canDrawOverlays(this)){
            new AlertDialog.Builder(this).setTitle("Allow the floating panel")
                .setMessage("In Display over other apps, choose ChessScan: Move Analyzer and enable the switch. Then go back to ChessScan: Move Analyzer.")
                .setPositiveButton("Open settings",(d,i)->allowDraw()).setNegativeButton("Cancel",null).show();
            return;
        }
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED &&
            !getPreferences(0).getBoolean("asked",false)){
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
        }else share();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==NOTIFY)share();
    }
    private void share(){
        MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
        try{
            Intent req=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
            startActivityForResult(req,CAPTURE);
        }catch(RuntimeException e){toast("Screen sharing is unavailable on this device.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==DRAW)afterDraw();
        if(request==CAPTURE && !OverlayService.running){
            if(result!=RESULT_OK || data==null){toast("Screen sharing was cancelled. Tap Start overlay to try again.");return;}
            beforeSharing();
            // Return to the practice app only after the panel is attached. Never
            // take the activity away on a permission denial or startup failure.
            ResultReceiver ready=new ResultReceiver(new Handler(Looper.getMainLooper())){
                @Override protected void onReceiveResult(int code,Bundle values){
                    if(code==RESULT_OK && sharing() && !isFinishing() && !isDestroyed() && isTaskRoot()){
                        if(findBoard && values!=null)afterExit=values.getParcelable("find");
                        if(!moveTaskToBack(true))afterExit=null;
                    }
                }
            };
            try{startForegroundService(new Intent(this,OverlayService.class).putExtra("grant",data).putExtra("ready",ready));}
            catch(RuntimeException e){toast("Could not start sharing. Return to ChessScan: Move Analyzer and try again.");}
        }
    }
}

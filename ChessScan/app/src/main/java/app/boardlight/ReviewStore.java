package app.boardlight;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Private, resumable queue. Game text and engine lines stay in the app's database. */
abstract class ReviewStore extends SQLiteOpenHelper {
    static final int QUICK=180,DEEP=650;
    private static ReviewBook instance;
    static synchronized ReviewBook get(Context c){
        if(instance==null||instance.context!=c.getApplicationContext())instance=new ReviewBook(c.getApplicationContext());
        return instance;
    }
    final Context context;
    final ExecutorService io=Executors.newSingleThreadExecutor(),work=Executors.newSingleThreadExecutor();
    final Handler main=new Handler(Looper.getMainLooper());
    volatile int revision;
    volatile String active="",progress="";
    interface Feedback{void done(String id,String note);}
    interface Stop{boolean stopped();}
    ReviewStore(Context c){
        super(c,"chess-reviews.db",null,1);context=c;
        setWriteAheadLoggingEnabled(true);
    }
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE reviews(id TEXT PRIMARY KEY,playerW TEXT,playerB TEXT,result TEXT,origin TEXT,raw TEXT,n INTEGER,done INTEGER DEFAULT 0,scores TEXT DEFAULT '',issues INTEGER DEFAULT 0,millis INTEGER DEFAULT 180,state INTEGER DEFAULT 1,created INTEGER,note TEXT DEFAULT '')");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldV,int newV){}
    static final class Entry{
        String id,white,black,result,origin,note;
        int count,done,issues,ms,state;
        long created;
        Entry(Cursor c){
            id=c.getString(0);white=c.getString(1);black=c.getString(2);result=c.getString(3);origin=c.getString(4);
            count=c.getInt(5);done=c.getInt(6);issues=c.getInt(7);ms=c.getInt(8);state=c.getInt(9);note=c.getString(10);created=c.getLong(11);
        }
        boolean ready(){return done>count&&state==0;}
        String status(){
            if(ready())return issues==0?"Reviewed · No major swings":issues+" flagged move"+(issues==1?"":"s");
            if(state==-1)return "Paused";
            if(state==-2)return "Retry review";
            return done==0?"Queued":"Analyzing "+Math.min(done,count)+" / "+count;
        }
    }
    static final class Loaded{
        Entry entry;Pgn game;
        final List<Stockfish.Result> lines=new ArrayList<>();
        Loaded(Cursor c,Pgn cached){
            entry=new Entry(c);game=cached==null?Pgn.parse(c.getString(12)):cached;
            if(cached!=null&&!entry.ready())return;
            String s=c.getString(13);
            if(!s.isEmpty())for(String r:s.split("\n"))lines.add(Stockfish.Result.unpack(r));
            if(lines.size()!=entry.done || game.size()!=entry.count)throw new IllegalArgumentException("Incomplete review");
            for(int i=0;i<lines.size() && i<game.size();i++){
                String move=lines.get(i).move;
                if(move.isEmpty()||game.at(i).play(move)==null)throw new IllegalArgumentException("Invalid review line");
            }
        }
    }
    private static final String FIELDS="id,playerW,playerB,result,origin,n,done,issues,millis,state,note,created";
    List<Entry> entries(){
        List<Entry> games=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+FIELDS+" FROM reviews ORDER BY created DESC, rowid DESC",null)){
            while(c.moveToNext())games.add(new Entry(c));
        }
        return games;
    }
    Loaded read(String id){return read(id,null);}
    Loaded read(String id,Pgn cached){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+FIELDS+",raw,scores FROM reviews WHERE id=?",new String[]{id})){
            return c.moveToFirst()?new Loaded(c,cached):null;
        }
    }
    boolean insert(Pgn game,String source,long when){
        ContentValues row=new ContentValues();
        row.put("id",game.id);row.put("playerW",game.white);row.put("playerB",game.black);
        row.put("result",game.result);row.put("origin",source);row.put("n",game.size());
        row.put("raw",game.raw);row.put("created",when);row.put("millis",QUICK);
        long r=getWritableDatabase().insertWithOnConflict("reviews",null,row,SQLiteDatabase.CONFLICT_IGNORE);
        revision++;return r!=-1;
    }
    void importText(String text,Feedback reply){
        io.execute(()->{
            int good=0,bad=0;String first="",warning="";
            try{
                long now=System.currentTimeMillis();
                for(String block:Pgn.split(text)){
                    try{
                        Pgn game=Pgn.parse(block);
                        insert(game,"PGN",now-good);
                        if(good++==0)first=game.id;
                    }catch(IllegalArgumentException e){bad++;warning=e.getMessage();}
                }
            }catch(Exception ex){warning=ex instanceof IllegalArgumentException?ex.getMessage():"Could not save the game. Check storage.";}
            final String id=good==1?first:"";
            final String note=good>0?good+" game"+(good==1?"":"s")+" imported"+(bad>0?". Skipped "+bad+" invalid or unfinished.":""):
                warning.isEmpty()?"Choose a PGN with a completed game.":warning;
            main.post(()->reply.done(id,note));if(good>0)resumeQueue();
        });
    }
    void change(String id,int action){
        // 1 resume, -1 pause, 2 fresh deep search, 3 delete.
        io.execute(()->{
            try{
                SQLiteDatabase db=getWritableDatabase();
                if(action==3)db.delete("reviews","id=?",new String[]{id});
                else if(action==2)db.execSQL("UPDATE reviews SET millis=?,state=1,scores='',issues=0,done=0,note='' WHERE id=?",new Object[]{DEEP,id});
                else db.execSQL("UPDATE reviews SET state=?,note='' WHERE id=? AND done<=n",new Object[]{action,id});
                revision++;if(action>0&&action!=3)resumeQueue();
            }catch(android.database.SQLException unavailable){
                main.post(()->android.widget.Toast.makeText(context,"Could not change this review. Check free storage.",android.widget.Toast.LENGTH_LONG).show());
            }
        });
    }
    String user(){return "";}
    void foreground(){resumeQueue();}
    void resumeQueue(){work.execute(()->drain(()->false));}
    private String pending(){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id FROM reviews WHERE state=1 ORDER BY rowid LIMIT 1",null)){
            return c.moveToFirst()?c.getString(0):null;
        }
    }
    private boolean valid(Entry e){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT state,millis FROM reviews WHERE id=?",new String[]{e.id})){
            return c.moveToFirst()&&c.getInt(0)==1&&c.getInt(1)==e.ms;
        }
    }
    final void drain(Stop signal){
        try{analyzeQueue(signal);}
        catch(android.database.SQLException unavailable){revision++;}
    }
    private void analyzeQueue(Stop signal){
        while(!signal.stopped()){
            String id=pending();if(id==null)return;
            active=id;progress="Preparing Stockfish…";revision++;
            try{
                Loaded data=read(id);if(data==null||data.entry.state!=1)continue;
                Entry row=data.entry;Pgn g=data.game;
                Analysis.prepare(context);
                try(Stockfish fish=new Stockfish(context.getNoBackupFilesDir(),context.getApplicationInfo().nativeLibraryDir+"/libstockfish.so")){
                    StringBuilder buf=new StringBuilder();
                    for(Stockfish.Result line:data.lines)buf.append(line.pack()).append('\n');
                    int issues=row.issues;
                    for(int i=data.lines.size();i<=g.size();i++){
                        if(signal.stopped()||!valid(row))break;
                        Position p=g.at(i);
                        Stockfish.Result result;
                        if(i==g.size()&&g.result.equals("1/2-1/2")&&Rules.draw(g.boards,i)!=null)
                            result=new Stockfish.Result("","Draw",0,0,"");
                        else result=fish.review(g.boards,i,row.ms);
                        if(i>0 && new Guide.Grade(p.move,data.lines.get(i-1),result).rank>0)issues++;
                        buf.append(result.pack()).append('\n');data.lines.add(result);
                        progress="Analyzing "+Math.min(i+1,g.size())+" / "+g.size();
                        if(i==g.size()||i%4==0||signal.stopped()){
                            ContentValues upd=new ContentValues();upd.put("scores",buf.toString());upd.put("done",i+1);
                            upd.put("issues",issues);upd.put("state",i==g.size()?0:1);
                            getWritableDatabase().update("reviews",upd,"id=? AND state=1 AND millis=?",new String[]{id,Integer.toString(row.ms)});revision++;
                        }
                    }
                }
            }catch(Exception ex){
                if(signal.stopped())return;
                String why=context.getNoBackupFilesDir().getUsableSpace()<110000000L?"Free 110 MB and retry.":"Stockfish stopped. Tap Resume to retry.";
                getWritableDatabase().execSQL("UPDATE reviews SET state=-2,note=? WHERE id=? AND state=1",new Object[]{why,id});
            }finally{active="";progress="";revision++;}
        }
    }
}

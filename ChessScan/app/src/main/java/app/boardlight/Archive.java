package app.boardlight;
import android.util.JsonReader;
import android.util.JsonToken;
import android.content.SharedPreferences;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** The only network client. Only reads a validated player's public finished-game archives. */
class Archive {
    static class Failure extends IOException{Failure(String message){super(message);}}
    private final ReviewBook book;
    private final String name;
    private final ReviewBook.Stop stop;
    private final SharedPreferences prefs;
    private final String base;
    private String etag="";
    static boolean username(String s){return s!=null&&s.matches("[a-zA-Z0-9_-]{1,50}");}
    Archive(ReviewBook b,String user,ReviewBook.Stop stop){
        if(!username(user))throw new IllegalArgumentException("Check the username.");
        name=user;book=b;this.stop=stop;prefs=b.prefs;
        base="https://api.chess.com/pub/player/"+user.toLowerCase(Locale.US)+"/games/";
    }
    static class Item {
        long end;
        String url="",pgn="",rules="";
        String key(){return Pgn.hash(url.isEmpty()?pgn:url);}
    }
    private void verify()throws InterruptedIOException{
        if(stop.stopped()||!name.equals(book.user()))throw new InterruptedIOException();
    }
    private static String string(JsonReader in)throws IOException{
        if(in.peek()==JsonToken.STRING)return in.nextString();
        in.skipValue();return "";
    }
    static List<String> index(JsonReader in)throws IOException{
        TreeSet<String> values=new TreeSet<>();
        Pattern part=Pattern.compile("/games/([0-9]{4}/(?:0[1-9]|1[0-2]))/?$");
        boolean ok=false;in.beginObject();
        while(in.hasNext()){
            if(!in.nextName().equals("archives")){in.skipValue();continue;}
            ok=true;in.beginArray();
            while(in.hasNext()){
                Matcher m=part.matcher(string(in));if(m.find())values.add(m.group(1));
            }
            in.endArray();
        }
        in.endObject();if(!ok)throw new IOException();return new ArrayList<>(values);
    }
    interface Sink{void add(Item item)throws IOException;}
    static void games(JsonReader in,Sink sink)throws IOException{
        boolean ok=false;
        in.beginObject();
        while(in.hasNext()){
            if(!in.nextName().equals("games")){in.skipValue();continue;}
            ok=true;in.beginArray();
            while(in.hasNext()){
                Item g=new Item();in.beginObject();
                while(in.hasNext()){
                    String key=in.nextName();
                    if(key.equals("url"))g.url=string(in);
                    else if(key.equals("rules"))g.rules=string(in);
                    else if(key.equals("pgn"))g.pgn=string(in);
                    else if(key.equals("end_time")&&in.peek()==JsonToken.NUMBER)g.end=in.nextLong();
                    else in.skipValue();
                }
                in.endObject();
                if(g.end>0 && "chess".equals(g.rules)&&!g.pgn.isEmpty()&&g.pgn.length()<=Pgn.MAX_GAME)sink.add(g);
            }
            in.endArray();
        }
        in.endObject();if(!ok)throw new IOException();
    }
    interface Read{void run(JsonReader in)throws IOException;}
    boolean fetch(String part,String prior,Read read)throws IOException{
        verify();
        if(!part.equals("archives")&&!part.matches("[0-9]{4}/[0-9]{2}"))throw new IOException();
        HttpsURLConnection h=(HttpsURLConnection)new URL(base+part).openConnection();
        h.setConnectTimeout(12500);h.setReadTimeout(22000);h.setInstanceFollowRedirects(false);
        h.setUseCaches(false);
        h.setRequestProperty("Accept","application/json");
        h.setRequestProperty("User-Agent","ChessScan/1.7.2 (Android; public completed game review)");
        if(!prior.isEmpty())h.setRequestProperty("If-None-Match",prior);
        try{
            int code=h.getResponseCode();
            if(code==304)return false;
            if(code==404)throw new Failure("No archive found. Check your username and try again.");
            if(code==429){
                long retry=900;
                try{retry=Math.max(retry,Long.parseLong(h.getHeaderField("Retry-After")));}catch(Exception ignored){}
                verify();prefs.edit().putLong("next",System.currentTimeMillis()+1000L*Math.min(retry,86400)).apply();
                throw new Failure("Chess.com requested a pause. Sync will retry later.");
            }
            if(code!=200)throw new Failure("Chess.com returned "+code+". Retry later or import a PGN.");
            String tag=h.getHeaderField("ETag");etag=tag==null?"":tag;
            try(JsonReader in=new JsonReader(new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8")))){
                read.run(in);
            }
            verify();return true;
        }finally{h.disconnect();}
    }
    private int added,skipped;
    private void accept(Item item){
        try{
            Pgn g=Pgn.parse(item.pgn);
            if(!g.white.equalsIgnoreCase(name)&&!g.black.equalsIgnoreCase(name)){skipped++;return;}
            if(book.insert(g,"Chess.com",item.end*1000))added++;
        }catch(IllegalArgumentException ignore){skipped++;}
    }
    String sync()throws IOException{
        if(prefs.getLong("next",0)>System.currentTimeMillis())throw new Failure("Waiting for the archive’s rate limit to reset.");
        List<String> months=new ArrayList<>();
        fetch("archives","",in->months.addAll(index(in)));
        verify();
        if(months.isEmpty()){
            prefs.edit().putBoolean("empty",true).apply();return "No published games yet. Waiting for a finished game.";
        }
        String last=prefs.getString("month","");
        boolean first=last.isEmpty()&&!prefs.getBoolean("empty",false);
        long newest=prefs.getLong("end",0);
        int start=months.size()-1;
        if(!first){
            int previous=Collections.binarySearch(months,last);
            start=Math.max(0,(previous<0?-previous-1:previous)-1);
            start=Math.min(start,months.size()-1);
        }
        // The first sync loads the newest standard game. Later syncs process every unseen finish,
        // including delayed games across a month boundary. No URLs returned by the server are opened.
        Item[] latest={null};long[] max={newest};
        int from=first?months.size()-1:start;
        for(int k=from;k>=0&&k<months.size();k+=first?-1:1){
            final String m=months.get(k);
            final Set<String> old=prefs.getStringSet("seen-"+m,Collections.emptySet());
            final boolean firstVisit=!prefs.contains("seen-"+m);
            final Set<String> seen=new HashSet<>(old);
            String tagKey="tag-"+m;
            boolean changed=fetch(m,first?"":prefs.getString(tagKey,""),in->games(in,item->{
                verify();
                String key=item.key();max[0]=Math.max(max[0],item.end);
                if(first){
                    seen.add(key);
                    if(latest[0]==null||latest[0].end<=item.end)latest[0]=item;
                }else if(seen.add(key)){
                    if(!firstVisit||m.compareTo(last)>=0||item.end>newest)accept(item);
                }
            }));
            verify();
            if(changed)prefs.edit().putStringSet("seen-"+m,seen).putString(tagKey,etag).apply();
            if(first && (latest[0]!=null||from-k>=11))break;
        }
        verify();if(first&&latest[0]!=null)accept(latest[0]);
        prefs.edit().putLong("end",max[0]).putString("month",months.get(months.size()-1)).putBoolean("empty",false).apply();
        if(added>0)return added+(added==1?" finished game added.":" finished games added.");
        if(skipped>0)return "Some games had unsupported notation. Try exporting a standard PGN.";
        return "No new standard games. Recent games may take time to appear.";
    }
}

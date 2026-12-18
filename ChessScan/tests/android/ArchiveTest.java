package app.boardlight;

import android.util.JsonReader;
import java.io.*;
import java.util.*;
import android.app.Instrumentation;
import android.os.Bundle;

/** Android instrumentation in a self-contained fixture package. No network or real player data. */
public final class ArchiveTest extends Instrumentation {
    static void assertTrue(boolean v){assertTrue("Expected true",v);}
    static void assertTrue(String message,boolean v){if(!v)throw new AssertionError(message);}
    static void assertFalse(boolean v){assertTrue("Expected false",!v);}
    static void assertEquals(Object a,Object b){assertTrue("Expected "+a+", got "+b,a.equals(b));}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle report=new Bundle();
        try{
            delayedAndOverlappingArchives();
            report.putString("status","PASS archive rollover, delayed games, duplicates, unfinished games and disconnect");
            finish(-1,report);
        }catch(Throwable e){
            report.putString("failure",android.util.Log.getStackTraceString(e));finish(0,report);
        }
    }
    static class Feed extends Archive {
        final Map<String,String> pages;
        Feed(ReviewBook book,Map<String,String> pages){super(book,"ava",()->false);this.pages=pages;}
        @Override boolean fetch(String part,String tag,Read read)throws IOException{
            assertTrue("Missing fixture "+part,pages.containsKey(part));
            try(JsonReader json=new JsonReader(new StringReader(pages.get(part)))){read.run(json);}
            return true;
        }
    }
    static String month(String... items){return "{\"games\":["+String.join(",",items)+"]}";}
    static String game(int n,String end){
        return "{\"rules\":\"chess\",\"url\":\"game/"+n+"\",\"end_time\":"+n+
            ",\"pgn\":\"[White \\\"Ava\\\"]\\n[Black \\\"Bot"+n+"\\\"]\\n\\n1. e4 e5 2. Nf3 Nc6 "+end+"\"}";
    }
    static String months(boolean january){
        return "{\"archives\":[\"https://api.chess.com/pub/player/ava/games/2026/12\""+
                (january?",\"https://api.chess.com/pub/player/ava/games/2027/01\"":"")+"]}";
    }
    public void delayedAndOverlappingArchives()throws Exception{
        android.content.Context c=getTargetContext();
        assertEquals("app.chessscan.archivefixture",c.getPackageName());
        c.deleteDatabase("chess-reviews.db");
        ReviewBook b=ReviewBook.get(c);
        b.prefs.edit().clear().putString("name","ava").commit();
        Map<String,String> pages=new HashMap<>();
        String dec="2026/12",jan="2027/01";
        String g1=game(1,"1-0"),g3=game(3,"1-0"),g4=game(4,"0-1");
        pages.put("archives",months(false));pages.put(dec,month(g1,g3));
        new Feed(b,pages).sync();assertEquals(1,b.entries().size());assertEquals("Bot3",b.entries().get(0).black);
        new Feed(b,pages).sync();assertEquals(1,b.entries().size());
        pages.put("archives",months(true));pages.put(jan,month(g4,game(6,"*")));
        new Feed(b,pages).sync();assertEquals(2,b.entries().size());
        pages.put(dec,month(g1,game(2,"1/2-1/2"),g3));pages.put(jan,month(g4,game(5,"1-0")));
        new Feed(b,pages).sync();assertEquals(4,b.entries().size());
        assertEquals("Bot5",b.entries().get(0).black);assertEquals("Bot2",b.entries().get(3).black);
        new Feed(b,pages).sync();assertEquals(4,b.entries().size());
        b.disconnect();
        assertTrue(b.user().isEmpty());assertEquals(4,b.entries().size());
        assertFalse(Archive.username("https://example.org"));assertFalse(Archive.username("../user"));
        b.close();
    }
}

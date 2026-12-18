package app.boardlight;

import java.util.ArrayList;
import java.util.LinkedHashMap;

/** Main-thread state for one game. Only a displayed move consumes a slot. */
final class HintPlan {
    private final LinkedHashMap<String,Boolean> sources=new LinkedHashMap<>();

    boolean local(String fen){
        Boolean previous=sources.get(fen);
        // Round the target to the nearest whole hint, with ties going to ChessScan.
        return previous!=null?previous:sources.size()%10==4;
    }

    void delivered(String fen){
        sources.put(fen,local(fen));
    }

    void reset(){sources.clear();}
    ArrayList<String> save(){return new ArrayList<>(sources.keySet());}
    void restore(ArrayList<String> keys){
        reset();
        if(keys!=null)for(String fen:keys)delivered(fen);
    }
}

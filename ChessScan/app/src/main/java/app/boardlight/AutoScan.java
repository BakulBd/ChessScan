package app.boardlight;

import java.util.Arrays;
import java.util.ArrayDeque;

/** Debounce animations and accept only stable, unambiguous legal transitions. */
final class AutoScan {
    enum Action { UNCHANGED, WAIT, ACCEPT, RELOCATE, PAUSE }
    private String pending;
    private int failures,misses;
    private static final int[] RETRY_MS={350,650,1100,1800};
    private final ArrayDeque<Position> history=new ArrayDeque<>();

    void reset(){pending=null;failures=0;misses=0;}

    // The history belongs to one confirmed board. A pause, rotation or
    // temporary obstruction clears debounce state but keeps the history.
    void clearHistory(){history.clear();}
    void remember(Position before,Position after){
        if(Arrays.equals(before.b,after.b))return;
        for(Position p:history)if(p.fen().equals(after.fen())){
            while(history.removeLast()!=p){/* Discard the abandoned branch. */}
            return;
        }
        if(history.size()==32)history.removeFirst();
        history.addLast(new Position(before));
    }
    Midgame.Result checkTakeback(Midgame.Result r){
        if(r.unsure!=0 || r.cleanStart() ||
            (r.turn!=Midgame.Turn.HIGHLIGHT && r.turn!=Midgame.Turn.OPENING))return r;
        Position match=null;
        for(Position p:history){
            if(!Arrays.equals(p.b,r.position.b))continue;
            if(match!=null || p.white!=r.position.white)return r;
            if(r.turn==Midgame.Turn.HIGHLIGHT &&
                (p.move.isEmpty() || !p.move.equals(r.position.move)))return r;
            match=p;
        }
        return match==null?r:new Midgame.Result(new Position(match),r.flipped,0,Midgame.Turn.TRACKED);
    }

    // A practice app can briefly cover its board with a menu or an animation.
    // Bound the number of full-display searches and insist on fresh evidence.
    int retryDelay(){
        pending=null;
        return misses<RETRY_MS.length?RETRY_MS[misses++]:0;
    }

    Action failed(){
        pending=null;
        failures++;
        if(failures>=4)return Action.PAUSE;
        return failures==3?Action.RELOCATE:Action.WAIT;
    }

    Action observe(Position previous,boolean flipped,Midgame.Result result){
        if(!result.automatic() && !result.cleanStart())return failed();
        failures=misses=0;
        if(flipped==result.flipped && Arrays.equals(previous.b,result.position.b)){
            pending=null;
            return Action.UNCHANGED;
        }
        String fen=result.position.fen()+(result.flipped?" black":" white");
        if(!fen.equals(pending)){
            pending=fen;
            return Action.WAIT;
        }
        reset();
        return Action.ACCEPT;
    }
}

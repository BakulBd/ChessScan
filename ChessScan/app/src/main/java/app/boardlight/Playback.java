package app.boardlight;

import java.util.ArrayDeque;
import java.util.List;

/** One demonstration. Computer analysis may finish after a person has moved. */
final class Playback {
    static final int[] PACES={1500,3000,5000,8000};
    static final String[] LABELS={"1.5 s","3 s","5 s","8 s"};
    final HintPlan plan=new HintPlan();
    private final ArrayDeque<Position> past=new ArrayDeque<>();
    private final Position initial;
    private Position current;
    private boolean playing,held;
    private String outcome;
    private int token;
    private int pace;
    private long started,due;
    private Position proposed;

    Playback(Position start,int speed){
        initial=new Position(start);
        current=new Position(start);
        pace=speed>=0 && speed<PACES.length?speed:1;
        checkResult();
    }
    Position position(){return current;}
    boolean playing(){return playing;}
    boolean canUndo(){return !past.isEmpty();}
    int token(){return token;}
    int speed(){return pace;}
    String outcome(){return outcome;}
    boolean waiting(){return playing && !held && proposed!=null;}
    long due(){return due;}
    float fraction(long now){
        if(!waiting())return 0;
        return Math.min(1f,Math.max(0f,(now-started)/(float)Math.max(1,due-started)));
    }
    private void clear(long now){
        token++;held=false;proposed=null;started=now;due=0;
    }
    void start(long now){
        if(outcome!=null)return;
        clear(now);playing=true;
    }
    void pause(){playing=false;clear(0);}
    void cycleSpeed(long now){
        pace=(pace+1)%PACES.length;
        started=now;
        if(waiting())due=now+PACES[pace];
    }
    void hold(){held=true;}
    void release(long now){
        if(!held)return;
        held=false;started=now;
        if(proposed!=null)due=now+PACES[pace];
    }
    boolean offer(int request,String move,long now){
        if(!playing || request!=token || proposed!=null || move==null || move.isEmpty())return false;
        proposed=current.play(move);
        if(proposed==null)return false;
        // Even after a slow first model load, show the suggestion before moving.
        due=Math.max(started+PACES[pace],now+800);
        return true;
    }
    boolean advance(int request,long now){
        if(!waiting() || request!=token || now<due)return false;
        commit(proposed,now);
        return true;
    }
    boolean manual(String move,long now){
        if(outcome!=null || move==null)return false;
        Position next=current.play(move);
        if(next==null)return false;
        commit(next,now);return true;
    }
    private void commit(Position next,long now){
        past.push(current);current=next;clear(now);checkResult();
    }
    void undo(long now){
        if(!past.isEmpty()){current=past.pop();clear(now);checkResult();}
    }
    void restart(long now){
        current=new Position(initial);past.clear();plan.reset();clear(now);checkResult();
    }
    private static String repetitionKey(Position p,List<Position> moves){
        int ep=-1;
        if(p.ep>=0)for(Position next:moves){
            int origin=Position.index(next.move.substring(0,2));
            if(Character.toUpperCase(p.b[origin])=='P' && next.move.substring(2,4).equals(Position.square(p.ep))){
                ep=p.ep;break;
            }
        }
        return new String(p.b)+p.white+"/"+p.castle+"/"+ep;
    }
    private void checkResult(){
        List<Position> moves=current.legal();
        outcome=current.outcome(moves);
        if(outcome==null && current.half>=8){
            // Claim a threefold draw in the demonstration. A FEN by itself
            // does not include earlier repetitions.
            String key=repetitionKey(current,moves);
            int same=1,left=current.half;
            for(Position prior:past){
                if(left--<=0)break;
                if(prior.white!=current.white || prior.castle!=current.castle ||
                    !java.util.Arrays.equals(current.b,prior.b))continue;
                if(key.equals(repetitionKey(prior,prior.legal())) && ++same==3){
                    outcome="Draw · Repetition";break;
                }
            }
        }
        if(outcome!=null)playing=false;
    }
}

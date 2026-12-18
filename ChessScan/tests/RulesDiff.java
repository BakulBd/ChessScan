package app.boardlight;
import java.io.*;
import java.util.*;

/** Differential check against legal moves and FEN written by an independent rule engine. */
final class RulesDiff {
    public static void main(String[] args)throws IOException{
        BufferedReader reader=new BufferedReader(new InputStreamReader(System.in));
        Position previous=null;int count=0;
        for(String line;(line=reader.readLine())!=null;){
            String[] parts=line.split("\\|",-1);Position p=Position.parse(parts[0]);
            if(previous!=null && !parts[2].isEmpty()){
                Position tracked=previous.play(parts[2]);
                if(tracked==null || !tracked.fen().equals(p.fen()))throw new AssertionError("Wrong FEN after "+parts[2]+" in "+previous.fen());
            }
            List<String> actual=new ArrayList<>();
            for(Position q:p.legal())actual.add(q.move);
            Collections.sort(actual);
            if(!String.join(" ",actual).equals(parts[1]))throw new AssertionError("Mismatch: "+line+" "+actual);
            previous=p;count++;
        }
        System.out.println("PASS legal move lists and resulting FEN for "+count+" positions");
    }
}

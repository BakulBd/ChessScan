package app.boardlight;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Single-threaded UCI process. Only validated boards and legal moves go to the engine. */
final class Stockfish implements Closeable {
    static final int MATE=100000;
    private volatile Process process;
    private BufferedReader reader;
    private PrintWriter writer;
    private final ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor();
    private final File directory;
    private final String[] command;
    private volatile boolean closed;
    private int strength=-1;
    Stockfish(File dir,String... command){directory=dir;this.command=command;}
    static final class Result {
        final String move, label,pv;
        final int score,depth;
        final Chances chances;
        Result(String move,String label,int score,int depth,String pv){
            this(move,label,score,depth,pv,null);
        }
        Result(String move,String label,int score,int depth,String pv,Chances chances){
            this.chances=chances;
            this.move=move;this.label=label;this.score=score;this.depth=depth;this.pv=pv;
        }
        String pack(){return score+"|"+depth+"|"+pv;}
        static Result unpack(String s){
            String[] f=s.split("\\|",-1);
            int score=Integer.parseInt(f[0]),depth=Integer.parseInt(f[1]);
            String pv=f[2];return new Result(pv.split(" ")[0],describe(score,depth),score,depth,pv);
        }
    }
    static String describe(int score,int depth){
        return Math.abs(score)>90000?(score>0?"Mate in ":"Facing mate in ")+(MATE-Math.abs(score)):"Depth "+depth;
    }
    private void send(String command)throws IOException{
        writer.println(command);
        if(writer.checkError())throw new IOException("Engine stopped.");
    }
    private String next()throws IOException{
        String s=reader.readLine();
        if(s==null||closed)throw new IOException("Engine stopped.");
        return s;
    }
    private void until(String line)throws IOException{while(!next().equals(line)){}}
    // On the serial analysis worker, start the process and load the model
    // while the user opens a board. No position or hint is consumed here.
    void ready() throws IOException {
        if(closed)throw new IOException("Closed.");
        if(process!=null && process.isAlive())return;
        process=new ProcessBuilder(command).directory(directory).redirectErrorStream(true).start();
        reader=new BufferedReader(new InputStreamReader(process.getInputStream(),"UTF-8"));
        writer=new PrintWriter(new OutputStreamWriter(process.getOutputStream(),"UTF-8"),true);
        strength=-1;
        Process active=process;
        if(closed){active.destroyForcibly();throw new IOException("Closed.");}
        ScheduledFuture<?> timeout=watchdog.schedule(active::destroyForcibly,30000L,TimeUnit.MILLISECONDS);
        try{
            send("uci");until("uciok");
            send("setoption name Threads value 1");send("setoption name Hash value 16");
            send("setoption name UCI_ShowWDL value true");
            send("isready");until("readyok");
        }catch(IOException|RuntimeException ex){active.destroyForcibly();process=null;throw ex;}
        finally{timeout.cancel(false);}
    }
    Result search(Position p,int ms)throws IOException{return search(Collections.singletonList(p),0,ms,20);}
    Result search(List<Position> game,int index,int ms,int skill)throws IOException{
        return search(game,index,ms,skill,0,false);
    }
    // A suspended phone can consume an entire movetime before a PV is reported.
    // Start a new process after a broken pipe. Finish with a fixed-depth search if needed.
    Result review(List<Position> game,int index,int ms)throws IOException{
        IOException prior=null;
        for(int attempt=0;attempt<3;attempt++){
            if(closed||Thread.currentThread().isInterrupted())throw new IOException("Review stopped");
            try{
                return search(game,index,attempt==0?ms:Math.max(750,ms),20,attempt==2?9:0,true);
            }catch(IOException|RuntimeException problem){
                if(closed)throw new IOException("Review stopped",problem);
                prior=new IOException("No complete score for position "+index,problem);
                Process failed=process;process=null;
                if(failed!=null)failed.destroyForcibly();
                if(attempt<2)try{Thread.sleep(attempt==0?150:450);}
                catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IOException("Review stopped",ex);}
            }
        }
        throw prior;
    }
    private Result search(List<Position> game,int index,int ms,int skill,int fixedDepth,boolean requireScore)throws IOException{
        Position p=game.get(index);
        if(p.problem()!=null)throw new IOException("Invalid board");
        List<Position> legal=p.legal();
        String outcome=p.outcome(legal);
        if(outcome!=null)return new Result("",outcome,"Checkmate".equals(outcome)?-MATE:0,0,"",Chances.finished(p,outcome));
        ready();
        Process active=process;
        ScheduledFuture<?> timeout=watchdog.schedule(active::destroyForcibly,ms+30000L,TimeUnit.MILLISECONDS);
        try{
            if(skill!=strength){send("setoption name Skill Level value "+skill);strength=skill;}
            send("isready");until("readyok");
            // Retain the reversible history so repetition matters during the search.
            int start=Math.max(0,index-p.half);
            StringBuilder fen=new StringBuilder("position fen ").append(game.get(start).fen());
            for(int i=start+1;i<=index;i++){
                String move=game.get(i).move;
                if(!move.matches("[a-h][1-8][a-h][1-8][qrbn]?"))throw new IOException("Bad move");
                fen.append(i==start+1?" moves ":" ").append(move);
            }
            send(fen.toString());send(fixedDepth>0?"go depth "+fixedDepth:"go movetime "+ms);
            Chances chances=null;
            HashMap<String,Result> lines=new HashMap<>();
            for(;;){
                String s=next();
                if(s.startsWith("info depth ")&&s.contains(" score ")&&s.contains(" pv ")&&!s.contains("bound ")){
                    String[] w=s.split(" +");
                    int score=0,depth=Integer.parseInt(w[2]);
                    for(int i=3;i+2<w.length;i++)if(w[i].equals("score")){
                        int v=Integer.parseInt(w[i+2]);
                        score=w[i+1].equals("mate")?(v>0?MATE-v:-MATE-v):v;break;
                    }
                    for(int i=3;i+3<w.length;i++)if(w[i].equals("wdl")){
                        Chances current=Chances.parse(w,i,p.white);
                        if(current!=null)chances=current;
                    }
                    String[] pv=s.substring(s.indexOf(" pv ")+4).trim().split(" +");
                    String moves=String.join(" ",Arrays.copyOf(pv,Math.min(pv.length,10)));
                    lines.put(pv[0],new Result(pv[0],describe(score,depth),score,depth,moves));
                }
                if(s.startsWith("bestmove ")){
                    String move=s.split(" ")[1];
                    for(Position q:legal)if(q.move.equals(move)){
                        Result found=lines.get(move);
                        // Odds describe the root. Only a matching move may inherit a line or mate label.
                        if(found!=null)return new Result(move,found.label,found.score,found.depth,found.pv,chances);
                        if(!requireScore)return new Result(move,skill<20?"Bot":"",0,0,move,chances);
                        throw new IOException("Incomplete engine score");
                    }
                    throw new IOException("Engine returned an invalid move");
                }
            }
        }catch(IOException|RuntimeException ex){active.destroyForcibly();process=null;throw ex;}
        finally{timeout.cancel(false);}
    }
    public void close(){
        closed=true;Process p=process;if(p!=null)p.destroyForcibly();watchdog.shutdownNow();
    }
}

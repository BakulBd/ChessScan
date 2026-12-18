package app.boardlight;

import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Parses standard chess main lines, keeping the initial FEN and every board for replay. */
final class Pgn {
    static final int MAX_PLIES=1200, MAX_GAME=524288;
    static final Pattern TAG=Pattern.compile("(?m)^[ \\t]*\\[([A-Za-z0-9_]+)\\s+\"((?:[^\"\\\\\\r\\n]++|\\\\.)*+)\"\\s*\\][ \\t]*$");
    private static final Pattern NUMBER=Pattern.compile("^\\d+\\.+");
    private static final Pattern TAIL=Pattern.compile("[+#!?‼⁇⁈⁉]+$");
    private static final Pattern RESULT=Pattern.compile("1-0|0-1|1/2-1/2|\\*");
    final List<Position> boards=new ArrayList<>();
    final List<String> moves=new ArrayList<>();
    final Map<String,String> tags=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    String white,black,result,raw,id;
    int size(){return moves.size();}
    Position at(int n){return boards.get(n);}
    String header(String key,String def){
        String t=tags.get(key);if(t==null||t.trim().isEmpty()||t.equals("?"))return def;
        String value=t.trim().replaceAll("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069]","");
        return value.substring(0,Math.min(60,value.length()));
    }
    static String[] split(String input){
        String text=input.replace("\ufeff","").replace("\r\n","\n").replace('\r','\n').trim();
        ArrayList<String> games=new ArrayList<>();
        Matcher m=Pattern.compile("(?im)^[ \\t]*\\[Event\\s+\"").matcher(text);
        int start=0;boolean seen=false;
        while(m.find()){
            if(seen)games.add(text.substring(start,m.start()).trim());
            seen=true;start=m.start();
            if(games.size()>=100)throw new IllegalArgumentException("Import up to 100 games at a time.");
        }
        games.add(text.substring(start).trim());
        return games.toArray(new String[0]);
    }
    static Pgn parse(String input){
        if(input==null||input.length()>MAX_GAME)throw new IllegalArgumentException("The PGN is too large.");
        Pgn g=new Pgn();
        g.raw=input.replace("\ufeff","").replace("\r\n","\n").replace('\r','\n').trim();
        Matcher tags=TAG.matcher(g.raw);
        StringBuffer text=new StringBuffer();
        while(tags.find()){
            String key=tags.group(1);
            if(g.tags.containsKey(key)&&key.equalsIgnoreCase("Result"))throw new IllegalArgumentException("Import one complete game per PGN section.");
            g.tags.put(key,tags.group(2).replace("\\\"","\"").replace("\\\\","\\"));
            tags.appendReplacement(text," ");
        }
        tags.appendTail(text);
        String variant=g.header("Variant","Standard");
        if(!variant.matches("(?i)standard|chess|normal|from position"))throw new IllegalArgumentException("Only standard chess is supported.");
        g.white=g.header("White","White");g.black=g.header("Black","Black");
        StringBuilder stripped=new StringBuilder();
        boolean comment=false,line=false;int nested=0;
        for(int i=0;i<text.length();i++){
            char ch=text.charAt(i);
            if(line){if(ch=='\n')line=false;continue;}
            if(comment){if(ch=='}')comment=false;continue;}
            if(ch=='{'||ch==';'||ch=='%'&&(i==0||text.charAt(i-1)=='\n')){
                stripped.append(' ');if(ch=='{')comment=true;else line=true;continue;
            }
            if(ch=='('){nested++;stripped.append(' ');continue;}
            if(ch==')'){if(--nested<0)throw new IllegalArgumentException("The PGN has an extra closing bracket.");continue;}
            if(nested==0)stripped.append(ch);
        }
        if(nested!=0||comment)throw new IllegalArgumentException("The PGN ends inside a comment or variation.");
        String main=stripped.toString().replaceAll("\\$\\d+"," ").replace("½-½","1/2-1/2").replace('\u00a0',' ').trim();
        String[] tokens=main.split("\\s+");
        String end=tokens.length==0?"":tokens[tokens.length-1],declared=g.tags.get("Result");
        if("*".equals(declared)||"*".equals(end))throw new IllegalArgumentException("This game is in progress. Import the finished PGN.");
        if(!RESULT.matcher(end).matches())end=declared;
        if(end==null||!RESULT.matcher(end).matches()||declared!=null&&!declared.equals(end))
            throw new IllegalArgumentException("A completed game with a matching result is required.");
        g.result=end;
        Position board=g.tags.containsKey("FEN")?Position.parse(g.tags.get("FEN")):new Position();
        g.boards.add(board);
        StringBuilder identity=new StringBuilder(g.white+"|"+g.black+"|"+g.header("Date","")+"|"+g.header("UTCTime","")+"|"+end+"|"+board.fen());
        boolean ended=false;
        for(String t:tokens){
            if(t.length()>100)throw new IllegalArgumentException("Invalid PGN notation.");
            t=NUMBER.matcher(t).replaceFirst("");
            if(t.isEmpty()||t.equals("...")||t.equals("e.p.")||t.equalsIgnoreCase("ep"))continue;
            if(RESULT.matcher(t).matches()){
                if(!t.equals(end)||ended)throw new IllegalArgumentException("The result in the PGN does not match.");
                ended=true;continue;
            }
            if(ended)throw new IllegalArgumentException("Unexpected text after the result.");
            if(g.moves.size()>=MAX_PLIES)throw new IllegalArgumentException("Game exceeds 1,200 half-moves.");
            String target=clean(t);
            if(target.isEmpty())continue;
            if(board.drawReason()!=null)throw new IllegalArgumentException("The game continues after a drawn position.");
            List<Position> options=board.legal();
            Position next=null;String notation=null;
            for(Position q:options){
                String candidate=shortSan(board,q,options);
                if(candidate.replace("=","").equals(target)||q.move.equalsIgnoreCase(target)){
                    if(next!=null)throw new IllegalArgumentException("Ambiguous move "+t);
                    next=q;notation=candidate;
                }
            }
            if(next==null)throw new IllegalArgumentException("Cannot read "+prefix(board)+t+". Check the moves or starting FEN.");
            if(next.check(next.white))notation+=next.legal().isEmpty()?"#":"+";
            identity.append(' ').append(next.move);
            g.moves.add(notation);g.boards.add(next);board=next;
        }
        if(g.size()==0)throw new IllegalArgumentException("No moves found. Paste the PGN text, including moves and the result.");
        String outcome=board.outcome(board.legal());
        if(outcome!=null){
            String expected=outcome.equals("Checkmate")?(board.white?"0-1":"1-0"):"1/2-1/2";
            if(!expected.equals(end))throw new IllegalArgumentException("The result conflicts with the final board.");
        }
        g.id=hash(identity.toString());return g;
    }
    static String hash(String text){
        try{
            StringBuilder h=new StringBuilder();
            for(byte n:MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)))h.append(Integer.toHexString(256+(n&255)).substring(1));
            return h.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private static String clean(String token){
        return TAIL.matcher(token).replaceAll("").replace('0','O').replace("=","").replace("e.p.","");
    }
    static int from(Position q){return Position.index(q.move.substring(0,2));}
    static int to(Position q){return Position.index(q.move.substring(2,4));}
    static char victim(Position p,Position q){
        int dst=to(q);
        if(p.b[dst]=='.' && dst==p.ep && Character.toUpperCase(p.b[from(q)])=='P')return p.white?'p':'P';
        return p.b[dst];
    }
    static String prefix(Position p){return p.full+(p.white?". ":"... ");}
    static String san(Position p,Position next){
        String s=shortSan(p,next,p.legal());
        return next.check(next.white)?s+(next.legal().isEmpty()?"#":"+"):s;
    }
    static String shortSan(Position p,Position q,List<Position> legal){
        int src=from(q),dst=to(q);char kind=Character.toUpperCase(p.b[src]);
        if(kind=='K'&&Math.abs(src-dst)==2)return dst>src?"O-O":"O-O-O";
        boolean capture=victim(p,q)!='.';
        StringBuilder name=new StringBuilder();
        if(kind!='P'){
            name.append(kind);
            boolean conflict=false,sameFile=false,sameRank=false;
            for(Position other:legal){
                int start=from(other);
                if(start==src||dst!=to(other)||p.b[start]!=p.b[src])continue;
                conflict=true;sameFile|=start%8==src%8;sameRank|=start/8==src/8;
            }
            if(conflict){
                if(!sameFile||sameRank)name.append((char)('a'+src%8));
                if(sameFile)name.append(8-src/8);
            }
        }else if(capture)name.append((char)('a'+src%8));
        if(capture)name.append('x');
        name.append(Position.square(dst));
        if(q.move.length()==5)name.append('=').append(Character.toUpperCase(q.move.charAt(4)));
        return name.toString();
    }
}

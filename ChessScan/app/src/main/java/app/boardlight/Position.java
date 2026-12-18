package app.boardlight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Orthodox chess only. Array indices run a8..h8, a7..h7, ... a1..h1. */
final class Position {
    static final String START = "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR";
    static final String TYPES = "KQRBNPkqrbnp";
    static final String RIGHTS = "KQkq";
    private static final int[] CORNERS = {63,56,7,0};
    private static final int[][] RAYS = {{-1,0},{0,1},{1,0},{0,-1},{-1,-1},{-1,1},{1,1},{1,-1}};
    private static final int[][] HOPS = {{-2,1},{-1,2},{1,2},{2,1},{2,-1},{1,-2},{-1,-2},{-2,-1}};

    char[] b=START.toCharArray();
    boolean white=true;
    int castle=15, ep=-1, half=0, full=1;
    String move="";
    Position() {}
    Position(Position p) {
        b=p.b.clone(); white=p.white; castle=p.castle; ep=p.ep;
        half=p.half; full=p.full; move=p.move;
    }
    static String square(int i) { return ""+(char)('a'+i%8)+(char)('8'-i/8); }
    static int index(String s) {
        if(s.length()!=2 || s.charAt(0)<'a' || s.charAt(0)>'h' || s.charAt(1)<'1' || s.charAt(1)>'8') return -1;
        return ('8'-s.charAt(1))*8+s.charAt(0)-'a';
    }
    static int at(int r,int c){ return r>=0 && c>=0 && r<8 && c<8 ? 8*r+c : -1; }
    static boolean own(char p,boolean w){ return p!='.' && (p<'a')==w; }
    private static void require(boolean ok,String s){ if(!ok) throw new IllegalArgumentException(s); }
    static Position parse(String fen){
        require(fen!=null && fen.length()<=256,"Enter one FEN position.");
        String[] args=fen.trim().split("\\s+");
        require(args.length==4 || args.length==6,"Use a FEN with four or six fields.");
        String[] rows=args[0].split("/",-1);
        require(rows.length==8,"FEN needs eight ranks.");
        Position p=new Position(); Arrays.fill(p.b,'.');
        for(int i=0;i<8;i++){
            int c=0;
            boolean digit=false;
            for(char x: rows[i].toCharArray()){
                if(x>='1' && x<='8'){
                    require(!digit,"Use one digit per run of empty squares.");
                    digit=true;c+=x-'0';
                }else { digit=false;require(c<8 && TYPES.indexOf(x)>=0,"Invalid FEN piece or rank."); p.b[8*i+c++]=x; }
            }
            require(c==8,"Every rank must contain eight squares.");
        }
        require(args[1].equals("w")||args[1].equals("b"),"Turn must be w or b.");
        p.white=args[1].equals("w"); p.castle=0;
        if(!args[2].equals("-")){
            require(!args[2].isEmpty(),"Missing castling rights.");
            for(char x:args[2].toCharArray()){
                int i=RIGHTS.indexOf(x);
                require(i>=0 && (p.castle & (1<<i))==0,"Invalid castling rights.");
                p.castle |= 1<<i;
            }
        }
        if(!args[3].equals("-")) { p.ep=index(args[3]); require(p.ep>=0,"Invalid en passant square."); }
        if(args.length==6) {
            require(args[4].matches("[0-9]{1,5}") && args[5].matches("[1-9][0-9]{0,4}"),"Invalid move counters.");
            p.half=Integer.parseInt(args[4]); p.full=Integer.parseInt(args[5]);
        }
        String problem=p.problem(); require(problem==null,problem);
        return p;
    }
    String fen() {
        StringBuilder s=new StringBuilder();
        for(int r=0;r<8;r++){
            int empty=0;
            if(r>0)s.append('/');
            for(int c=0;c<8;c++){
                char x=b[r*8+c];
                if(x=='.')empty++;
                else{ if(empty!=0)s.append(empty); empty=0; s.append(x); }
            }
            if(empty!=0)s.append(empty);
        }
        s.append(white?" w ":" b ");
        if(castle==0)s.append('-');
        for(int i=0;i<4;i++)if((castle&(1<<i))!=0)s.append(RIGHTS.charAt(i));
        return s.append(' ').append(ep<0?"-":square(ep)).append(' ').append(half).append(' ').append(full).toString();
    }
    int possibleRights(){
        int mask=0;
        for(int i=0;i<4;i++)if(b[CORNERS[i]]==(i<2?'R':'r') && b[i<2?60:4]==(i<2?'K':'k'))mask|=1<<i;
        return mask;
    }
    String problem(){
        int[] n=new int[12];
        for(int i=0;i<64;i++)if(b[i]!='.'){
            int t=TYPES.indexOf(b[i]); if(t<0)return "Unknown piece.";
            n[t]++;
            if(t%6==5 && (i<8 || i>=56))return "Move pawns off the first and last ranks.";
        }
        if(n[0]!=1||n[6]!=1)return "Place exactly one king of each color.";
        for(int i=0;i<=6;i+=6){
            int extra=Math.max(0,n[i+1]-1)+Math.max(0,n[i+2]-2)+Math.max(0,n[i+4]-2);
            // Each side starts with only one bishop on each color complex.
            int light=0;
            for(int j=0;j<64;j++)if(b[j]==(i==0?'B':'b') && ((j+j/8)&1)==0)light++;
            extra+=Math.max(0,light-1)+Math.max(0,n[i+3]-light-1);
            if(n[i+5]+extra>8)return "Too many pieces or pawns for one side.";
        }
        if((castle & ~possibleRights())!=0)return "Check castling rights and rook positions.";
        if(ep!=-1 && (ep<0 || ep>=64 || b[ep]!='.' || ep/8!=(white?2:5) ||
           b[ep+(white?8:-8)]!=(white?'p':'P') || b[ep+(white?-8:8)]!='.'))return "Check the en passant square.";
        if(check(true) && check(false))return "Both kings are in check. Check the pieces and king squares.";
        if(check(!white))return "The side that just moved is in check. Check the turn.";
        if(ep!=-1){
            if(half!=0)return "The halfmove clock must be zero after a pawn move.";
            Position previous=new Position(this);
            int step=white?8:-8;
            previous.b[ep-step]=previous.b[ep+step];previous.b[ep+step]='.';
            if(previous.check(white))return "That double pawn move could not have been the last move.";
        }
        return null;
    }
    // Targets the user can enable when joining midgame without a move history.
    long enPassantOptions(){
        long options=0;
        Position test=new Position(this);
        test.half=0;
        for(int i=white?16:40;i<(white?24:48);i++){
            test.ep=i;
            int pawn=i+(white?8:-8);
            if(b[pawn]!=(white?'p':'P') || test.problem()!=null)continue;
            for(Position q:test.legal())if(q.b[pawn]=='.' && q.b[i]==(white?'P':'p')){
                options|=1L<<i;break;
            }
        }
        return options;
    }
    String outcome(List<Position> moves){
        if(moves.isEmpty())return check(white)?"Checkmate":"Stalemate";
        return drawReason();
    }
    String drawReason(){
        if(half>=150)return "Draw · 75 moves";
        int knights=0,bishops=0,colors=0;
        for(int i=0;i<64;i++)switch(b[i]){
            case 'K':case 'k':case '.':break;
            case 'B':case 'b':bishops++;colors|=1<<((i+i/8)&1);break;
            case 'N':case 'n':knights++;break;
            default:return null;
        }
        if(knights+bishops<=1 || (knights==0 && colors!=3))return "Draw · Insufficient material";
        return null;
    }
    boolean check(boolean w){
        char king=w?'K':'k';
        for(int i=0;i<64;i++)if(b[i]==king)return attacked(i,!w);
        return true;
    }
    boolean attacked(int i,boolean attacker){
        int r=i/8,c=i%8;
        for(int[] d:HOPS){int j=at(r+d[0],c+d[1]); if(j!=-1 && b[j]==(attacker?'N':'n'))return true;}
        for(int k=0;k<8;k++)for(int t=1;t<=7;t++){
            int[] d=RAYS[k]; int j=at(r+d[0]*t,c+d[1]*t);
            if(j==-1)break;
            char x=b[j]; if(x=='.')continue;
            if(!own(x,attacker))break;
            char p=Character.toUpperCase(x);
            if(p=='Q' || p==(k<4?'R':'B') || (t==1 && (p=='K' || (p=='P' && k>=4 && d[0]==(attacker?1:-1)))))return true;
            break;
        }
        return false;
    }
    private void push(List<Position> out,int i,int j,char promo){
        if(j<0 || own(b[j],white) || Character.toUpperCase(b[j])=='K')return;
        char p=b[i]; boolean pawn=Character.toUpperCase(p)=='P';
        Position q=new Position(this);
        q.b[i]='.'; q.b[j]=promo==0?p:(white?Character.toUpperCase(promo):promo);
        if(pawn && j==ep)q.b[j+(white?8:-8)]='.';
        q.ep=pawn && Math.abs(j-i)==16 ? (i+j)/2 : -1;
        if(Character.toUpperCase(p)=='K'){
            q.castle &= white?12:3;
            if(Math.abs(i-j)==2){
                int rook=j>i?i+3:i-4; q.b[(i+j)/2]=b[rook]; q.b[rook]='.';
            }
        }
        for(int k=0;k<4;k++)if(i==CORNERS[k] || j==CORNERS[k])q.castle&=~(1<<k);
        if(q.check(white))return;
        q.half=(pawn || b[j]!='.')?0:half+1; q.full=full+(white?0:1);
        q.white=!white;
        q.move=square(i)+square(j)+(promo==0?"":String.valueOf(promo));
        out.add(q);
    }
    private void pawn(List<Position> out,int i,int j){
        if(j<8||j>=56){for(char x:new char[]{'q','r','b','n'})push(out,i,j,x);}
        else push(out,i,j,(char)0);
    }
    List<Position> legal(){
        List<Position> out=new ArrayList<>(44);
        for(int i=0;i<64;i++){
            if(!own(b[i],white))continue;
            int r=i/8,c=i%8; char p=Character.toUpperCase(b[i]);
            if(p=='P'){
                int dr=white?-1:1, f=at(r+dr,c);
                if(f>=0 && b[f]=='.') {
                    pawn(out,i,f);
                    if(r==(white?6:1) && b[f+8*dr]=='.')pawn(out,i,f+8*dr);
                }
                for(int dc=-1;dc<=1;dc+=2){
                    int j=at(r+dr,c+dc);
                    if(j>=0 && (j==ep || own(b[j],!white)))pawn(out,i,j);
                }
            }else if(p=='N'){
                for(int[] d:HOPS)push(out,i,at(r+d[0],c+d[1]),(char)0);
            }else{
                for(int k=p=='B'?4:0;k<(p=='R'?4:8);k++)for(int t=1;t<=(p=='K'?1:7);t++){
                    int j=at(r+RAYS[k][0]*t,c+RAYS[k][1]*t); if(j<0)break;
                    push(out,i,j,(char)0); if(b[j]!='.')break;
                }
                if(p=='K' && i==(white?60:4) && !check(white)){
                    for(int flank=0;flank<2;flank++){
                        int bit=flank+(white?0:2), step=flank==0?1:-1;
                        if((castle & (1<<bit))!=0 && b[i+step]=='.' && b[i+step*2]=='.' &&
                            (flank==0 || b[i-3]=='.') && !attacked(i+step,!white))
                            push(out,i,i+step*2,(char)0);
                    }
                }
            }
        }
        return out;
    }
    Position play(String uci){
        for(Position p:legal())if(p.move.equals(uci))return p;
        return null;
    }
    // A single scan can include both a move and an immediate reply.
    Position track(char[] observed){
        if(Arrays.equals(b,observed))return new Position(this);
        int diff=0; for(int i=0;i<64;i++)if(b[i]!=observed[i])diff++;
        if(diff>8)return null;
        List<Position> first=legal();
        for(Position p:first)if(Arrays.equals(p.b,observed))return p;
        for(Position p:first) {
            int delta=0; for(int i=0;i<64;i++)if(p.b[i]!=observed[i])delta++;
            if(delta>4)continue;
            for(Position q:p.legal())if(Arrays.equals(q.b,observed))return q;
        }
        return null;
    }
}

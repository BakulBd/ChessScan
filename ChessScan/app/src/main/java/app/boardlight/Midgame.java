package app.boardlight;

import java.io.*;
import java.util.Arrays;

/**
 * One-off recognition for a game in progress. Match shapes first in screen
 * order. Uncertain turns, orientation and game history need confirmation.
 */
final class Midgame {
    static final String ASSET="shapes.bin";
    private final Lens.Tile[][] samples;
    Midgame(InputStream stream)throws IOException{
        DataInputStream input=new DataInputStream(new BufferedInputStream(stream));
        if(input.readInt()!=0x43533131 || input.readInt()!=8)throw new IOException("Invalid shape data");
        samples=new Lens.Tile[8][24];
        for(Lens.Tile[] group:samples)for(int i=0;i<group.length;i++)group[i]=new Lens.Tile(input);
    }
    enum Turn { UNKNOWN, OPENING, CHECK, HIGHLIGHT, TRACKED }
    static final class Result {
        final Position position;
        final boolean flipped;
        final long unsure;
        final Turn turn;
        Result(Position p,boolean f,long u,Turn t){position=p;flipped=f;unsure=u;turn=t;}
        boolean automatic(){return turn==Turn.TRACKED && unsure==0;}
        boolean cleanStart(){
            return turn==Turn.OPENING && unsure==0 && position.white && position.castle==15 &&
                Position.START.equals(new String(position.b));
        }
        // A recognized opening provides the missing history. Further into a
        // game, require a clear turn, a strong orientation and no unknown rights.
        boolean canJoin(){
            if(unsure!=0 || position.problem()!=null)return false;
            if(turn==Turn.OPENING)return true;
            if(turn!=Turn.HIGHLIGHT && turn!=Turn.CHECK)return false;
            if(position.possibleRights()!=0 || (position.ep<0 && position.enPassantOptions()!=0))return false;
            int pieces=0;
            for(char piece:position.b)if(piece!='.')pieces++;
            return pieces>=6 && orientationWeight(position.b)>=36;
        }
    }

    Result scan(int[] px,boolean flip,Position before,Lens learned){
        if(learned!=null){
            try{
                Lens.Reading reading=learned.read(px,flip);
                Result match=track(before,reading.board,flip,reading.unsure);
                if(match!=null){
                    Position next=match.position;
                    // A promoted piece may be absent from the learned set, so
                    // compare it against the full atlas before trusting its type.
                    long promoted=promotions(before,next);
                    if(promoted==0 && match.unsure==0)return match;
                    Result cold=read(px,match.flipped);
                    if(promoted==0){
                        // A flip can change antialiasing at the new pixel
                        // boundaries. Require full, confident atlas agreement.
                        if(cold.unsure==0 && Arrays.equals(next.b,cold.position.b))
                            return new Result(next,match.flipped,0,Turn.TRACKED);
                        return match;
                    }
                    if(Arrays.equals(next.b,cold.position.b))
                        return new Result(next,match.flipped,cold.unsure|match.unsure,Turn.TRACKED);
                    Position alternative=before.track(cold.position.b);
                    return new Result(alternative!=null?alternative:next,match.flipped,
                        promoted|cold.unsure|match.unsure,Turn.TRACKED);
                }
            }catch(IllegalArgumentException unclear){/* Try the complete atlas. */}
        }
        Result result=read(px,flip);
        Result match=track(before,result.position.b,flip,result.unsure);
        if(match!=null)return match;
        if(result.cleanStart())return result;
        // A replay may rotate while skipping several moves or taking them
        // back. Compare placements first, then interpret highlights and
        // opening evidence in the candidate orientation. Proximity alone
        // cannot establish a move, its turn, or the right to castle.
        char[] seen=result.position.b;
        int normal=0,rotated=0;
        for(int i=0;i<64;i++){
            if(before.b[i]!=seen[i])normal++;
            if(before.b[i]!=seen[63-i])rotated++;
        }
        boolean reset=new StringBuilder(64).append(seen).reverse().toString().equals(Position.START);
        if(reset || rotated<normal){
            Result other=read(px,!flip);
            if(other.cleanStart())return other;
            if(rotated<normal && other.unsure==0 && (other.turn==Turn.OPENING || other.turn==Turn.HIGHLIGHT))
                result=other;
        }
        // Verify a unique legal continuation. A takeback still needs a
        // matching entry from AutoScan's confirmed history.
        if(result.turn==Turn.HIGHLIGHT && result.unsure==0){
            Position recovered=catchUp(before,result.position);
            if(recovered!=null)return new Result(recovered,result.flipped,0,Turn.TRACKED);
        }
        return result;
    }

    static Position catchUp(Position before,Position seen){
        if(seen.move.length()<4 || seen.problem()!=null)return null;
        int changes=0;
        for(int i=0;i<64;i++)if(before.b[i]!=seen.b[i])changes++;
        // Small differences may be a drag or a takeback. Never manufacture
        // a detour through unrelated positions to explain those frames.
        if(changes<5 || changes>12)return null;
        Recovery search=new Recovery(seen);
        search.visit(before,before.white==seen.white?4:3);
        return search.uncertain?null:search.match;
    }
    private static final class Recovery {
        final Position target;
        Position match;
        int budget=480;
        boolean uncertain;
        Recovery(Position target){this.target=target;}
        void visit(Position p,int remaining){
            if(uncertain)return;
            int w=0,b=0;
            for(int i=0;i<64;i++){
                char piece=target.b[i];
                if(piece!='.' && p.b[i]!=piece){
                    if(piece<'a')w++;else b++;
                }
            }
            // Each ply can fill one missing destination, or two for castling.
            if(w>(remaining+(p.white?1:0))/2+castleExtra(p,60,3) ||
               b>(remaining+(p.white?0:1))/2+castleExtra(p,4,12))return;
            if(--budget<0){uncertain=true;return;}
            if(remaining==1){
                Position q=p.play(target.move);
                if(q==null || !Arrays.equals(q.b,target.b))return;
                // Different legal orders may imply different rights or
                // move counters. In that case the user needs to confirm.
                if(match!=null && !match.fen().equals(q.fen()))uncertain=true;
                else match=q;
                return;
            }
            for(Position q:p.legal()){
                visit(q,remaining-1);
                if(uncertain)return;
            }
        }
        int castleExtra(Position p,int king,int rights){
            if((p.castle&rights)==0)return 0;
            char k=p.b[king];
            return target.b[king+2]==k || target.b[king-2]==k?1:0;
        }
    }

    // Some practice boards rotate after every turn. Match the old coordinates
    // first, then try a 180-degree remapping against the same legal history.
    private static Result track(Position before,char[] seen,boolean flip,long unsure){
        Position next=before.track(seen);
        if(next!=null)return new Result(next,flip,unsure,Turn.TRACKED);
        char[] reversed=new char[64];
        for(int i=0;i<64;i++)reversed[63-i]=seen[i];
        next=before.track(reversed);
        return next==null?null:new Result(next,!flip,Long.reverse(unsure),Turn.TRACKED);
    }

    private static long promotions(Position from,Position to){
        long result=0;
        for(int i=0;i<8;i++){
            if("QRBN".indexOf(to.b[i])>=0 && from.b[i]!=to.b[i] && lostPawn(from,to,8,i,'P'))result|=1L<<i;
            if("qrbn".indexOf(to.b[56+i])>=0 && from.b[56+i]!=to.b[56+i] && lostPawn(from,to,48,i,'p'))result|=1L<<(56+i);
        }
        return result;
    }
    private static boolean lostPawn(Position from,Position to,int rank,int file,char pawn){
        for(int i=rank+Math.max(0,file-1);i<=rank+Math.min(7,file+1);i++)
            if(from.b[i]==pawn && to.b[i]!=pawn)return true;
        return false;
    }
    // Use all occupied squares to prefer a consistent style and size.
    Result read(int[] px,Boolean bottom){
        Lens.Tile[] squares=new Lens.Tile[64];
        for(int i=0;i<64;i++)squares[i]=new Lens.Tile(px,i);
        long marks=Lens.highlights(squares);
        int[][][] scores=new int[64][samples.length][12];
        int[] totals=new int[samples.length];
        int count=0;
        char[] placed=new char[64];Arrays.fill(placed,'.');
        long flags=0;
        for(int i=0;i<64;i++){
            Lens.Tile tile=squares[i];
            if(tile.ink<34){
                if(tile.ink>=18)flags|=1L<<i;
                continue;
            }
            count++;
            for(int j=0;j<samples.length;j++){
                int best=1000;
                for(int k=0;k<12;k++){
                    int cost=Math.min(tile.diff(samples[j][2*k]),tile.diff(samples[j][2*k+1]));
                    scores[i][j][k]=cost;best=Math.min(best,cost);
                }
                totals[j]+=Math.min(best,48);
            }
        }
        if(count<2 || count>42)throw new IllegalArgumentException("Check the grid and show both kings.");
        int lowest=totals[0];
        for(int v:totals)lowest=Math.min(v,lowest);
        for(int i=0;i<64;i++){
            if(squares[i].ink<34)continue;
            int best=999,second=999,kind=0;
            for(int k=0;k<12;k++){
                int c=999;
                for(int j=0;j<samples.length;j++){
                    int penalty=Math.min(12,(totals[j]-lowest)/count);
                    c=Math.min(c,scores[i][j][k]+penalty);
                }
                if(c<best){second=best;best=c;kind=k;}
                else if(c<second)second=c;
            }
            if(best>29 || (best>9 && second-best<5) || squares[i].ink>435)flags|=1L<<i;
            placed[i]=Position.TYPES.charAt(kind);
        }
        flags=Outline.refine(px,squares,placed,flags,count);
        if(Long.bitCount(flags)>14)
            throw new IllegalArgumentException("Clear arrows and pop-ups, or use Grid to align the board.");
        boolean flip=bottom!=null?bottom:orientation(placed);
        Position p=mapped(placed,flip);
        Turn turn=setTurn(p,flip?Long.reverse(marks):marks);
        // In sparse endgames the kings often cross the center. A legal
        // highlighted pawn move can disambiguate the orientation.
        if(bottom==null && Long.bitCount(marks)==2 && turn!=Turn.HIGHLIGHT){
            Position other=mapped(placed,!flip);
            Turn alternate=setTurn(other,flip?marks:Long.reverse(marks));
            if(alternate==Turn.HIGHLIGHT && other.problem()==null &&
                (turn!=Turn.CHECK || p.problem()!=null)){
                flip=!flip;p=other;turn=alternate;
            }
        }
        if(flip)flags=Long.reverse(flags);
        Lens.Opening opening=count==32?Lens.opening(px):null;
        if(opening!=null && Arrays.equals(opening.position.b,p.b)){
            p=new Position(opening.position);turn=Turn.OPENING;
            // The starting layout or its first two plies agree with the
            // occupancy reader. Check any borderline piece against a clear twin.
            if(opening.flip==flip){
                long uncertain=flags;
                for(int i=0;i<64;i++)if((uncertain&(1L<<i))!=0 && p.b[i]!='.'){
                    for(int j=0;j<64;j++)if(p.b[j]==p.b[i] && (uncertain&(1L<<j))==0 &&
                        squares[flip?63-i:i].diff(squares[flip?63-j:j])<=16){
                        flags&=~(1L<<i);break;
                    }
                }
            }
        }
        int wk=0,bk=0;
        for(int i=0;i<64;i++){
            if(p.b[i]=='K')wk++;
            if(p.b[i]=='k')bk++;
            if((i<8||i>=56)&&Character.toUpperCase(p.b[i])=='P')flags|=1L<<i;
        }
        for(int i=0;i<64;i++)if((p.b[i]=='K'&&wk!=1)||(p.b[i]=='k'&&bk!=1))flags|=1L<<i;
        return new Result(p,flip,flags,turn);
    }
    private static Position mapped(char[] screen,boolean flip){
        Position p=new Position();
        for(int i=0;i<64;i++)p.b[flip?63-i:i]=screen[i];
        p.castle=0;p.white=!flip;
        return p;
    }
    private static boolean orientation(char[] screen){
        return orientationWeight(screen)<0;
    }
    private static int orientationWeight(char[] screen){
        int weight=0;
        for(int i=0;i<64;i++){
            char pc=screen[i];if(pc=='.')continue;
            char type=Character.toUpperCase(pc);
            int w=type=='K'?4:type=='P'?2:1;
            weight+=(pc<'a'?1:-1)*w*((i/8)*2-7);
        }
        return weight;
    }
    static Turn setTurn(Position p,long marks){
        if(Long.bitCount(marks)==2){
            int from=Long.numberOfTrailingZeros(marks),to=63-Long.numberOfLeadingZeros(marks);
            if(p.b[from]!='.'){int tmp=from;from=to;to=tmp;}
            if(p.b[from]=='.' && p.b[to]!='.'){
                Position last=replay(p,from,to,false);
                if(last==null && (to<8 || to>=56))last=replay(p,from,to,true);
                if(last!=null){
                    p.white=last.white;p.ep=last.ep;p.move=last.move;
                    return Turn.HIGHLIGHT;
                }
            }
        }
        boolean white=p.check(true),black=p.check(false);
        if(white!=black){
            p.white=white;p.ep=-1;
            if(p.problem()==null)return Turn.CHECK;
        }
        return Turn.UNKNOWN;
    }
    // Reconstruct a possible predecessor. The captured piece is unknown, so
    // try both a quiet move and a capture. This is evidence, never proof.
    private static Position replay(Position p,int from,int to,boolean promotion){
        char moved=p.b[to];
        boolean white=moved<'a';
        if(promotion && "QRBNqrbn".indexOf(moved)<0)return null;
        Position prior=new Position(p);
        prior.white=white;prior.castle=0;prior.ep=-1;
        prior.b[from]=promotion?(white?'P':'p'):moved;
        String move=Position.square(from)+Position.square(to);
        if(promotion)move+=Character.toLowerCase(moved);
        boolean castle=Character.toUpperCase(moved)=='K' && Math.abs(from-to)==2;
        if(castle){
            if(from!=(white?60:4))return null;
            int rook=from+(to>from?3:-4),through=(from+to)/2;
            if(p.b[rook]!='.' || p.b[through]!=(white?'R':'r'))return null;
            prior.b[rook]=p.b[through];prior.b[through]='.';
            prior.castle=prior.possibleRights();
        }
        for(int attempt=0;attempt<(castle?1:2);attempt++){
            prior.b[to]=attempt==0?'.':(white?'n':'N');
            if(prior.check(!white))continue;
            Position after=prior.play(move);
            if(after!=null && Arrays.equals(after.b,p.b) && after.problem()==null)return after;
        }
        return null;
    }
    static void reverseMapping(Position p){
        for(int i=0;i<32;i++){char temp=p.b[i];p.b[i]=p.b[63-i];p.b[63-i]=temp;}
        p.castle=0;p.ep=-1;p.move="";
    }
}

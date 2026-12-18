package app.boardlight;

import java.util.Arrays;
import java.nio.ByteBuffer;

/** A confirmed position teaches the actual piece shapes. Kept in RAM for the session only. */
final class Lens {
    static final int N=24, S=N*8, AREA=N*N;
    private final Tile[] reference=new Tile[64];
    private final String labels;
    static final class Tile {
        final int[] v=new int[AREA];
        int ink, bg;
        Tile(java.io.DataInput in)throws java.io.IOException{
            ink=in.readUnsignedShort();
            for(int j=0;j<AREA;j++)v[j]=in.readByte();
        }
        Tile(int[] pixels,int i){
            int base=(i/8)*N*S+(i%8)*N;
            int[] red=new int[64],green=new int[64],blue=new int[64];
            int n=0;
            for(int y=2;y<N-2;y++)for(int x=2;x<N-2;x++){
                if((x>3 && x<N-4) || (y>9 && y<N-10))continue;
                int rgb=pixels[base+y*S+x];
                red[n]=(rgb>>16)&255;green[n]=(rgb>>8)&255;blue[n]=rgb&255;n++;
            }
            Arrays.sort(red);Arrays.sort(green);Arrays.sort(blue);
            int r=red[n/2],g=green[n/2],b=blue[n/2];
            bg=(r<<16)|(g<<8)|b;
            int extent=0;
            for(int y=1;y<N-1;y++)for(int x=1;x<N-1;x++){
                int dx=Math.min(x,N-1-x),dy=Math.min(y,N-1-y);
                if(dx+dy<6 || (dy<3 && dx<6))continue; // rank and file labels
                int rgb=pixels[base+y*S+x];
                int a=(rgb>>16)&255,c=(rgb>>8)&255,d=rgb&255;
                int delta=Math.max(Math.max(Math.abs(a-r),Math.abs(c-g)),Math.abs(d-b));
                if(delta<21)continue;
                int bright=(a*3+c*5+d*2)/10;
                int pix=bright<120 ? -1-(120-bright)/3 : 1+(bright-120)/3;
                v[y*N+x]=pix>0?Math.min(64,pix+24):Math.max(-64,pix-24);
                int u=2*x+1-N,w=2*y+1-N;
                extent=Math.max(extent,u*u+w*w);
                ink++;
            }
            // A compact legal-destination dot has no base or upper silhouette.
            if(extent<=100){ink=0;Arrays.fill(v,0);return;}
            // Slightly blur the signed silhouette to reduce anti-aliasing and subpixel noise.
            int[] raw=v.clone();
            for(int y=1;y<N-1;y++)for(int x=1;x<N-1;x++){
                int j=y*N+x;
                v[j]=(4*raw[j]+2*(raw[j+1]+raw[j-1]+raw[j+N]+raw[j-N])
                      +raw[j+N+1]+raw[j+N-1]+raw[j-N+1]+raw[j-N-1])/16;
            }
        }
        int diff(Tile t){
            int min=Integer.MAX_VALUE;
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                int shift=dy*N+dx, score=(Math.abs(dy)+Math.abs(dx))*160;
                for(int y=1;y<N-1 && score<min;y++){
                    int end=y*N+N-1;
                    for(int j=y*N+1;j<end;j++)score+=Math.abs(v[j]-t.v[j+shift]);
                }
                min=Math.min(min,score);
            }
            return min*100/Math.max(100,(ink+t.ink)*55);
        }
    }
    static class Reading {
        final char[] board=new char[64];
        long unsure;
        int unknown;
    }
    static int colorDistance(int a,int b){
        return Math.abs((a>>16)-(b>>16))+Math.abs(((a>>8)&255)-((b>>8)&255))+Math.abs((a&255)-(b&255));
    }
    private static int reference(Tile[] squares,int parity){
        int[] channels=new int[32];int result=0;
        for(int shift=0;shift<24;shift+=8){
            int n=0;
            for(int i=0;i<64;i++)if(((i+i/8)&1)==parity)channels[n++]=(squares[i].bg>>shift)&255;
            Arrays.sort(channels);result|=channels[16]<<shift;
        }
        return result;
    }
    // Verify the entire grid even for a manually selected or previously learned
    // region. A partial board, dialog or blank frame must not become a hint.
    static long highlights(Tile[] squares){
        int[] bg={reference(squares,0),reference(squares,1)};
        int contrast=colorDistance(bg[0],bg[1]);
        int[] ranks=new int[8],files=new int[8];
        int good=0;
        long marks=0;
        for(int i=0;i<64;i++){
            int parity=(i+i/8)&1;
            int distance=colorDistance(squares[i].bg,bg[parity]);
            if(distance>=42)marks|=1L<<i;
            if(distance<Math.max(38,contrast*2/3) &&
               distance+contrast/4<colorDistance(squares[i].bg,bg[parity^1])){
                ranks[i/8]++;files[i%8]++;good++;
            }
        }
        for(int i=0;i<8;i++)if(ranks[i]<4 || files[i]<4 || good<49 || contrast<28)
            throw new IllegalArgumentException("Show all 64 squares. Clear pop-ups or adjust the grid.");
        return marks;
    }
    static final class Opening {
        final Position position;
        final boolean flip;
        final Lens lens;
        Opening(Position p,boolean f,int[] pixels) {
            position=p;flip=f;lens=new Lens(pixels,f,new String(p.b));
        }
    }
    // Infer orientation from actual light and dark ink in the two armies, then
    // identify the position using square occupancy and the rules of chess.
    static Opening opening(int[] pixels) {
        long bits=0;int[] ink=new int[64];int pieces=0;
        for(int i=0;i<64;i++){
            Tile t=new Tile(pixels,i);
            if(t.ink<42)continue;
            for(int x:t.v)ink[i]+=x;
            ink[i]/=t.ink;
            bits|=1L<<i;pieces++;
        }
        if(pieces!=32)return null;
        int upper=0,lower=0;
        for(int i=0;i<16;i++){upper+=ink[i];lower+=ink[63-i];}
        if(Math.abs(upper-lower)<125)return null;
        boolean flip=upper>lower;
        if(flip)bits=Long.reverse(bits);
        Position start=new Position(), found=null;
        if(mask(start)==bits)found=start;
        else for(Position a:start.legal()){
            if(mask(a)==bits){found=a;break;}
            for(Position b:a.legal())if(mask(b)==bits){found=b;break;}
            if(found!=null)break;
        }
        if(found==null)return null;
        try{return new Opening(found,flip,pixels);}
        catch(IllegalArgumentException bad){return null;}
    }
    static long mask(Position p){
        long m=0;for(int i=0;i<64;i++)if(p.b[i]!='.')m|=1L<<i;
        return m;
    }
    Lens(int[] pixels,boolean flip){this(pixels,flip,Position.START);}
    Lens(int[] pixels, boolean flip,String labels){
        this.labels=labels;
        for(int i=0;i<64;i++)reference[flip?63-i:i]=new Tile(pixels,i);
        highlights(reference);
        int bad=0;
        for(int i=0;i<64;i++){
            boolean empty=labels.charAt(i)=='.';
            int amount=reference[i].ink;
            if(empty && amount>34 || !empty && (amount<44 || amount>440))bad++;
            if(i%8!=0 && colorDistance(reference[i].bg,reference[i-1].bg)<18)bad++;
        }
        if(bad>3)throw new IllegalArgumentException("Line up all 64 squares, then tap Start scan.");
        for(int i=0;i<64;i++){
            char p=labels.charAt(i);
            if(p=='.')continue;
            int same=999,different=999;
            for(int j=0;j<64;j++)if(j!=i && labels.charAt(j)!='.'){
                int s=reference[i].diff(reference[j]);
                if(labels.charAt(j)==p)same=Math.min(same,s);
                else different=Math.min(different,s);
            }
            if(different<3 || (same<999 && same>38))bad++;
        }
        if(bad>3)throw new IllegalArgumentException("Pieces are unclear. Check the grid and clear selections.");
    }
    Reading read(int[] pixels, boolean flip) {
        Reading r=new Reading();
        int[] costs=new int[12];
        Tile[] squares=new Tile[64];
        for(int i=0;i<64;i++)squares[i]=new Tile(pixels,i);
        highlights(squares);
        for(int i=0;i<64;i++){
            int k=flip?63-i:i;
            Tile t=squares[i];
            if(t.ink<34){
                if(t.ink>=18){r.unsure|=1L<<k;r.unknown++;}
                r.board[k]='.'; continue;
            }
            Arrays.fill(costs,1000);
            // Most squares do not change. A strong match at the original
            // coordinates does not need a search through the entire set.
            char old=labels.charAt(k);
            if(old!='.' && t.diff(reference[k])<=2){
                r.board[k]=old;
                continue;
            }
            for(int q=0;q<64;q++){
                int type=Position.TYPES.indexOf(labels.charAt(q));
                if(type>=0)costs[type]=Math.min(costs[type],t.diff(reference[q]));
            }
            int best=0,second=1000;
            for(int a=1;a<costs.length;a++)if(costs[a]<costs[best])best=a;
            for(int a=0;a<costs.length;a++)if(a!=best)second=Math.min(costs[a],second);
            r.board[k]=Position.TYPES.charAt(best);
            if(costs[best]>34 || (costs[best]>8 && second-costs[best]<4)){
                r.unsure|=1L<<k; r.unknown++;
            }
        }
        if(r.unknown>14)throw new IllegalArgumentException("Board unclear. Clear selections or realign the grid.");
        return r;
    }

    /** Sample the chosen square only. RGBA planes can have row and pixel padding. */
    static int[] sample(ByteBuffer image,int stride,int step,int x,int y,int size){
        if(size<1 || x<0 || y<0 || step<3 || (x+(long)size-1)*step+3>stride ||
           (y+(long)size-1)*stride+(x+(long)size-1)*step+3>image.remaining())
            throw new IllegalArgumentException("Grid is outside the screen. Realign the board.");
        int[] out=new int[S*S]; int spread=Math.max(0,(size+S)/(S*4));
        int base=image.position();
        for(int j=0;j<S;j++)for(int i=0;i<S;i++){
            int row=y+(2*j+1)*size/(2*S),col=x+(2*i+1)*size/(2*S);
            int rgb=0;
            for(int k=0;k<3;k++){
                int id=base+row*stride+col*step+k;
                int a=spread*(stride+step),b=spread*(stride-step);
                int v=((image.get(id-a)&255)+(image.get(id+a)&255)+(image.get(id-b)&255)+(image.get(id+b)&255)+2)>>2;
                rgb=(rgb<<8)|v;
            }
            out[j*S+i]=rgb;
        }
        return out;
    }
}

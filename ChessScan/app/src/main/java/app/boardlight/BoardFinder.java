package app.boardlight;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Locate eight repeating ranks and files independently, then verify checkerboard parity. */
final class BoardFinder {
    static final class Box {
        final int x,y,size;
        Box(int left,int top,int side){x=left;y=top;size=side;}
        public String toString(){return x+","+y+" "+size;}
        boolean near(Box b){return b!=null && Math.abs(x-b.x)<=3 && Math.abs(y-b.y)<=3 && Math.abs(size-b.size)<=3;}
    }
    static final class Frame {
        final ByteBuffer buf;
        final int w,h,row,px,zero;
        Frame(ByteBuffer bytes,int w,int h,int stride,int step){
            buf=bytes;this.w=w;this.h=h;row=stride;px=step;zero=bytes.position();
            if(w<1 || h<1 || step<3 || stride<(long)w*step || bytes.remaining()<(h-1L)*stride+(w-1L)*step+3)
                throw new IllegalArgumentException("Incomplete screen frame");
        }
        int rgb(int x,int y){
            int i=zero+y*row+x*px;
            return (buf.get(i)&255)<<16 | (buf.get(i+1)&255)<<8 | (buf.get(i+2)&255);
        }
        // Secure surfaces can be replaced with a flat color. A blank frame
        // cannot tell us why, so offer alternatives without guessing a policy.
        boolean blank(){
            int reference=rgb(w/8,h/8),different=0;
            for(int r=0;r<40;r++)for(int c=0;c<40;c++){
                int color=rgb((c+4)*w/48,(r+4)*h/48);
                if(diff(reference,color)>12 && ++different>10)return false;
            }
            return true;
        }
        int[] crop(Box r){
            if(r==null || r.size<1 || r.x<0 || r.y<0 || r.x>w-r.size || r.y>h-r.size)
                throw new IllegalArgumentException("Grid is outside the screen.");
            return Lens.sample(buf,row,px,r.x,r.y,r.size);
        }
    }
    static int diff(int a,int b){return Lens.colorDistance(a,b);}
    static boolean blank(int[] pixels){
        int different=0;
        for(int i=0;i<pixels.length;i+=17)
            if(diff(pixels[0],pixels[i])>12 && ++different>10)return false;
        return true;
    }
    // Robust background across narrow patches that avoid labels and the center of a piece.
    static int patch(Frame f,int x,int y,int d){
        int a=f.rgb(x-d,y),b=f.rgb(x+d,y),c=f.rgb(x,y+d);
        return diff(a,b)<diff(a,c)?(diff(a,b)<diff(b,c)?a:b):(diff(a,c)<diff(b,c)?c:b);
    }
    static boolean valid(Frame f,Box box) { return quality(f,box)>=51; }
    private static int quality(Frame f,Box box) {
        if(box==null||box.size<176||box.x<0||box.y<0||box.x+box.size>f.w||box.y+box.size>f.h)return 0;
        int[] color=new int[64];
        int[] means=new int[2];
        for(int i=0;i<64;i++) {
            int x=box.x+((i%8)*100+10)*box.size/800,y=box.y+((i/8)*100+35)*box.size/800;
            color[i]=patch(f,x,y,Math.max(1,box.size/500));
        }
        int[] values=new int[32];
        for(int parity=0;parity<2;parity++)for(int shift=0;shift<24;shift+=8){
            int n=0;
            for(int i=0;i<64;i++)if(((i+i/8)&1)==parity)values[n++]=(color[i]>>shift)&255;
            Arrays.sort(values);
            means[parity]|=values[16]<<shift;
        }
        int contrast=diff(means[0],means[1]);
        if(contrast<32)return 0;
        int good=0,goodRows=0;
        for(int r=0;r<8;r++){
            int count=0;
            for(int c=0;c<8;c++){
                int p=(r+c)&1;
                int a=diff(color[8*r+c],means[p]),b=diff(color[8*r+c],means[p^1]);
                if(a<Math.max(35,contrast*2/3) && a+contrast/4<b)count++;
            }
            good+=count;if(count>=5)goodRows++;
        }
        int goodCols=0;
        for(int col=0;col<8;col++){
            int count=0;
            for(int r=0;r<8;r++)if(diff(color[8*r+col],means[(r+col)&1])<Math.max(35,contrast*2/3))count++;
            if(count>=4)goodCols++;
        }
        return goodCols==8 && goodRows>=7?good:0;
    }
    // A strong outer edge can masquerade as the first internal grid line.
    private static Box adjust(Frame f,Box b){
        int best=50; Box answer=null;
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
            Box trial=new Box(b.x+Math.round(i*b.size/8f),b.y+Math.round(j*b.size/8f),b.size);
            int score=quality(f,trial);
            if(score>best){answer=trial;best=score;}
        }
        return answer;
    }
    private static final class Axis {
        int origin,score;
        final int[] peaks;
        Axis(int[] data){
            peaks=new int[data.length];
            for(int i=1;i<data.length-1;i++)peaks[i]=Math.max(data[i],(Math.max(data[i-1],data[i+1])*3)/4);
        }
        void search(int size){
            score=0;origin=0;
            int a=(size+4)/8,b=(size*2+4)/8,c=(size*3+4)/8,d=(size+1)/2;
            for(int start=0;start+size<=peaks.length;start++){
                int end=start+size;
                int v=peaks[start+a]+peaks[start+b]+peaks[start+c]+peaks[start+d]+peaks[end-c]+peaks[end-b]+peaks[end-a];
                int min=Math.min(Math.min(peaks[start+a],peaks[end-a]),Math.min(peaks[start+b],peaks[end-b]));
                v+=min;
                if(v>score){origin=start;score=v;}
            }
        }
    }
    private static int edge(int a,int b) {return Math.min(180,Math.max(0,diff(a,b)-23));}
    private static final class Fit{
        double start,span;
        Fit(Frame f,boolean vertical,int left,int top,int len,int step){
            int[] v=new int[7];
            for(int n=1;n<=7;n++){
                int predicted=left+(len*n+4)/8, chosen=predicted, best=0;
                int radius=step*3+2;
                for(int i=predicted-radius;i<=predicted+radius;i++){
                    if(i<2 || i+1>=(vertical?f.w:f.h))continue;
                    int quality=0;
                    for(int k=0;k<8;k++)for(int sample=0;sample<4;sample++){
                        int j=top+(100*k+(sample==0?10:sample==1?26:sample==2?74:90))*len/800;
                        if(j>=(vertical?f.h:f.w))continue;
                        int a=vertical?f.rgb(i-1,j):f.rgb(j,i-1);
                        int b=vertical?f.rgb(i,j):f.rgb(j,i);
                        int z=vertical?f.rgb(i-2,j):f.rgb(j,i-2);
                        int w=vertical?f.rgb(i+1,j):f.rgb(j,i+1);
                        quality+=edge(a,b)*2+edge(z,w);
                    }
                    if(quality>best){best=quality;chosen=i;}
                }
                v[n-1]=chosen;
            }
            double[] estimates=new double[10];
            int t=0;
            for(int i=0;i<7;i++)for(int j=i+3;j<7;j++)estimates[t++]=(v[j]-v[i])*8.0/(j-i);
            Arrays.sort(estimates);span=(estimates[4]+estimates[5])/2;
            for(int i=0;i<7;i++)v[i]=v[i]*8-(int)Math.round((i+1)*span);
            Arrays.sort(v);start=v[3]/8.0;
        }
    }
    static Box locate(Frame f) {
        int shortSide=Math.min(f.w,f.h), step=Math.max(1,(shortSide+359)/360);
        int w=f.w/step,h=f.h/step,limit=Math.min(w,h);
        if(shortSide<176||w<64||h<64)return null;
        int[] cols=new int[w],rows=new int[h],prev=new int[w];
        for(int y=0;y<h;y++){
            int last=0;
            for(int x=0;x<w;x++){
                int p=f.rgb(x*step+step/2,y*step+step/2);
                if(x>0)cols[x]+=edge(p,last);
                if(y>0)rows[y]+=edge(p,prev[x]);
                prev[x]=last=p;
            }
        }
        Axis X=new Axis(cols),Y=new Axis(rows);
        int[] strengths=new int[limit+1],xs=new int[limit+1],ys=new int[limit+1];
        for(int size=Math.max(limit/4,176/step);size<=limit;size++){
            X.search(size);Y.search(size);
            strengths[size]=Math.min(X.score,Y.score)*2+X.score+Y.score;
            xs[size]=X.origin*step;ys[size]=Y.origin*step;
        }
        for(int trial=0;trial<6;trial++){
            int peak=0;
            for(int i=0;i<=limit;i++)if(strengths[i]>strengths[peak])peak=i;
            if(peak==0||strengths[peak]<peak*340)break;
            int x=xs[peak],y=ys[peak],s=peak*step;
            Fit vx=new Fit(f,true,x,y,s,step),hy=new Fit(f,false,y,x,s,step);
            int len=Math.min(shortSide,(int)Math.round((vx.span+hy.span)/2));
            if(Math.abs(len-s)<=step*6){
                int left=Math.max(0,Math.min(f.w-len,(int)Math.round(vx.start+(vx.span-len)/2)));
                int top=Math.max(0,Math.min(f.h-len,(int)Math.round(hy.start+(hy.span-len)/2)));
                Box b=new Box(left,top,len);
                Box pick=adjust(f,b); if(pick!=null)return pick;
            }
            Box rough=new Box(x,y,s);
            Box pick=adjust(f,rough); if(pick!=null)return pick;
            for(int i=Math.max(0,peak-2);i<=Math.min(peak+2,limit);i++)strengths[i]=0;
        }
        return null;
    }
}

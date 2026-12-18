package app.boardlight;

/**
 * Fallback for flat sets with fine outlines. Approximate widths at eleven
 * heights (in a 24-unit square) describe the crown, neck and base. Unlike the
 * contrast atlas this works when the white fill nearly matches the light tile.
 */
final class Outline {
    // King with cross, pointed queen, crenellated rook, bishop, knight, pawn.
    private static final int[][] WIDTH={
        {3,8,6,9,15,15,14,12,12,14,7},
        {2,4,7,11,16,13,11,10,12,14,7},
        {0,5,12,12,9,8,10,10,11,14,7},
        {1,4,5,8,11,12,12,11,11,14,7},
        {0,4,9,12,14,15,14,10,12,14,7},
        {0,0,4,6,6,8,5,6,10,12,6},
        {2,5,6,15,18,18,17,13,13,14,7},
        {4,10,13,18,18,15,13,11,12,14,7}
    };
    final char piece;
    final boolean clear;
    final int error;

    private Outline(int[] px,int i,int bg){
        int base=(i/8)*Lens.N*Lens.S+(i%8)*Lens.N;
        int[] spans=new int[Lens.N];
        int dark=0,light=0;
        for(int y=1;y<=22;y++){
            int left=23,right=0,n=0;
            for(int x=1;x<=22;x++){
                if((x<5 || x>18) && (y<=5 || y>=18))continue;
                int color=px[base+y*Lens.S+x];
                int red=color>>16,blue=color&255;
                int luminance=(blue+((color>>8)&255)+red)/3;
                // Measure the fill in the core even when its color almost
                // matches the square. Avoid colored analysis arrows.
                if(blue-red>Math.max(45,(bg&255)-(bg>>16)+25))continue;
                if(y<=7 && (x<7 || x>16) && (red-blue>75 || luminance>225) && (bg>>16)-(bg&255)>60)continue;
                if(x>=10 && x<=13 && y>=8 && y<=17){
                    if(luminance<125)dark++;
                    if(luminance>175)light++;
                }
                int contrast=Lens.colorDistance(color,bg);
                if(contrast<30 || (contrast<64 && luminance>=115 && luminance<=220))continue;
                left=Math.min(x,left);right=Math.max(x,right);n++;
            }
            // Ignore isolated background noise when measuring width.
            if(n>=2)spans[y]=right-left+1;
        }
        int[] scores={999,999,999,999,999,999};
        for(int t=0;t<WIDTH.length;t++)for(int offset=-1;offset<=1;offset++){
            int cost=Math.abs(offset)*5;
            for(int k=0;k<11;k++){
                int row=k*2+1+offset;
                int actual=(spans[row]+spans[row+1]+1)/2;
                // Limit the effect of corner labels and small review badges.
                cost+=Math.min(6,Math.abs(actual-WIDTH[t][k]));
            }
            int kind=t%6;
            scores[kind]=Math.min(scores[kind],cost);
        }
        int first=0,second=999;
        for(int k=1;k<6;k++)if(scores[k]<scores[first])first=k;
        for(int k=0;k<6;k++)if(k!=first)second=Math.min(second,scores[k]);
        error=scores[first];
        boolean black=dark>light;
        // A straight analysis arrow can cross several empty squares. Keep
        // the affected cells marked for review, including its triangular tip.
        boolean shaft=true,tip=true;
        for(int row=1;row<=15;row++){
            shaft&=spans[row]>=3 && spans[row]<=7;
            if(row<=11 && spans[row]!=0)tip=false;
        }
        piece=(shaft || tip) && error>17?'.':Position.TYPES.charAt(first+(black?6:0));
        clear=error<=17 && second-error>=4 && Math.abs(dark-light)>=18;
    }

    static long refine(int[] px,Lens.Tile[] squares,char[] placed,long flags,int count){
        if(Long.bitCount(flags)*3<count)return flags;
        Outline[] shapes=new Outline[64];
        int good=0;
        for(int i=0;i<64;i++)if(placed[i]!='.'){
            shapes[i]=new Outline(px,i,squares[i].bg);
            if(shapes[i].error<=20)good++;
        }
        // Select a style for the board as a whole, never by forcing a
        // plausible chess position out of unrelated shapes.
        if(good*3<count*2)return flags;
        for(int i=0;i<64;i++)if(shapes[i]!=null){
            placed[i]=shapes[i].piece;
            if(shapes[i].clear)flags&=~(1L<<i);
            else flags|=1L<<i;
        }
        return flags;
    }
}

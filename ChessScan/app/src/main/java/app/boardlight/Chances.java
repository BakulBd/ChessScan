package app.boardlight;

/** Absolute colors, in thousandths. UCI reports wins for the side to move first. */
final class Chances {
    final int white,draw,black;
    private Chances(int white,int draw,int black){
        this.white=white;this.draw=draw;this.black=black;
    }
    static Chances finished(Position p,String result){
        if(result==null)return null;
        if("Checkmate".equals(result))return p.white?new Chances(0,0,1000):new Chances(1000,0,0);
        if("Stalemate".equals(result) || result.startsWith("Draw"))return new Chances(0,1000,0);
        return null;
    }
    static Chances parse(String[] fields,int index,boolean whiteToMove){
        if(index<0 || index+3>=fields.length || !"wdl".equals(fields[index]))return null;
        try{
            int w=Integer.parseInt(fields[index+1]),d=Integer.parseInt(fields[index+2]),l=Integer.parseInt(fields[index+3]);
            if(w<0 || d<0 || l<0 || w>1000 || d>1000 || l>1000 || w+d+l!=1000)return null;
            return whiteToMove?new Chances(w,d,l):new Chances(l,d,w);
        }catch(NumberFormatException bad){return null;}
    }
    static String percent(int n){
        return (n/10)+(n%10==0?"":"."+n%10)+"%";
    }
}

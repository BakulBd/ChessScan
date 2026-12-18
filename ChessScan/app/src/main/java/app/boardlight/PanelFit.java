package app.boardlight;

/** Keep the panel close to its previous location, clear of the board when possible. */
final class PanelFit {
    // The 1.7 move strip is the default on every display. Size changes may
    // reflow controls, but should never close a menu or force it open.
    enum Page {
        STRIP, MINI, MENU, LESSON, ADJUST;
        boolean strip(){return this==STRIP || this==MINI;}
        boolean tools(){return this==LESSON || this==ADJUST;}
        Page toggleMenu(){return this==STRIP?MENU:this==MENU?STRIP:this;}
        Page fold(){return this==MINI?STRIP:this==STRIP?MINI:this;}
    }

    static boolean tightMenu(int verticalDp,int horizontalDp,int usableHeightDp){
        // Use a stable threshold, independent of the currently measured panel.
        return (horizontalDp>=286?usableHeightDp:verticalDp)<188;
    }

    final int x,y;
    private PanelFit(int x,int y){this.x=x;this.y=y;}
    private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(hi,x));}
    static PanelFit near(int x,int y,int w,int h,int l,int t,int r,int b,
                         int left,int top,int right,int bottom,int gap){
        x=clamp(x,l,r-w);y=clamp(y,t,b-h);
        if(x+w<=left || x>=right || y+h<=top || y>=bottom)return new PanelFit(x,y);
        // Try the four edges. If the board fills the screen, minimize overlap
        // first and distance second. Each point stays reachable after resize.
        int[] xs={x,clamp(left-w-gap,l,r-w),clamp(right+gap,l,r-w)};
        int[] ys={clamp(top-h-gap,t,b-h),clamp(bottom+gap,t,b-h),y};
        int bestX=x,bestY=y,minOverlap=Integer.MAX_VALUE,distance=Integer.MAX_VALUE;
        // Check corners in the same pass, so a second layout stays put.
        for(int px:xs)for(int py:ys){
            int overlap=Math.max(0,Math.min(px+w,right)-Math.max(px,left))*
                Math.max(0,Math.min(py+h,bottom)-Math.max(py,top));
            int dist=Math.abs(x-px)+Math.abs(y-py);
            if(overlap<minOverlap || (overlap==minOverlap && dist<distance)){
                bestX=px;bestY=py;minOverlap=overlap;distance=dist;
            }
        }
        return new PanelFit(bestX,bestY);
    }
}

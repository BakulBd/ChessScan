package app.boardlight;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import static app.boardlight.Ui.*;

/** Transparent grid with repositioning and four anchored, square-preserving resize handles. */
final class Alignment extends FrameLayout {
    static final int MANUAL=0, LEARN=1, MIDGAME=2;
    interface Confirm {void set(Rect rect,boolean flip,int mode);}
    private final int width,height;
    private final Grid grid;
    private final LinearLayout help;
    private final Rect area;
    private boolean flip;
    private final int[] loc=new int[2];
    private final TextView bottom;
    Alignment(Context c,int w,int h,Rect current,boolean reversed,Confirm confirm,Runnable cancel){
        super(c);width=w;height=h;flip=reversed;
        int size=Math.min(w,h);
        area=current==null?new Rect((w-size)/2,(h-size)/2,(w+size)/2,(h+size)/2):new Rect(current);
        grid=new Grid(c);addView(grid,new LayoutParams(MATCH,MATCH));
        help=column(c);pad(help,10,9);help.setBackground(box(c,BG,17));
        TextView instructions=text(c,"Fit all 64 squares. Drag the grid or resize from a corner.",14,SOFT,false);
        LinearLayout options=row(c);add(help,options);
        flex(options,instructions,1);gap(options,7);
        options.addView(small(button(c,"Start scan",SKY,GREEN,()->confirm.set(new Rect(area),flip,MIDGAME))));
        gap(help,7);
        LinearLayout row=row(c);add(help,row);
        bottom=small(btn(c,reversed?"Black below":"White below",this::reverse));
        flex(row,bottom,1.15f);gap(row,5);
        flex(row,small(btn(c,"Manual",()->confirm.set(new Rect(area),flip,MANUAL))),.85f);gap(row,5);
        flex(row,small(go(c,"Learn start",()->confirm.set(new Rect(area),flip,LEARN))),1.1f);
        gap(help,4);LinearLayout row2=row(c);add(help,row2);
        flex(row2,small(button(c,"Cancel",BG,DANGER,cancel)),1);
        flex(row2,small(button(c,"Full width",BG,GREEN,()->{
            int d=Math.min(w,h);int y=limit(area.centerY()-d/2,0,h-d);
            area.set((w-d)/2,y,(w+d)/2,y+d);grid.invalidate();relocate();
        })),1.2f);
        flex(row2,small(button(c,"−",SKY,INK,()->resize(-2))),.7f);gap(row2,5);
        flex(row2,small(button(c,"+",SKY,INK,()->resize(2))),.7f);
        LayoutParams params=new LayoutParams(Math.min(dp(c,368),w-dp(c,12)),WRAP,Gravity.CENTER_HORIZONTAL|Gravity.TOP);
        addView(help,params);post(this::relocate);
    }
    private void reverse(){flip=!flip;bottom.setText(flip?"Black below":"White below");grid.invalidate();}
    private int limit(int n,int lo,int hi){return Math.max(lo,Math.min(n,hi));}
    private void resize(int diff){
        int n=limit(area.width()+diff,Math.min(width,height)/3,Math.min(width,height));
        int x=limit(area.centerX()-n/2,0,width-n),y=limit(area.centerY()-n/2,0,height-n);
        area.set(x,y,x+n,y+n);grid.invalidate();relocate();
    }
    private void relocate(){
        getLocationOnScreen(loc);
        LayoutParams params=(LayoutParams)help.getLayoutParams();
        boolean top=area.top>height-area.bottom;
        int space=top?area.top-loc[1]:getHeight()-(area.bottom-loc[1]);
        int margin=Math.max(dp(getContext(),5),Math.min(dp(getContext(),42),space-help.getMeasuredHeight()-dp(getContext(),6)));
        params.gravity=Gravity.CENTER_HORIZONTAL|(top?Gravity.TOP:Gravity.BOTTOM);
        params.topMargin=top?margin:0;params.bottomMargin=top?0:margin;
        if(width>height){params.gravity=Gravity.TOP|(area.centerX()>width/2?Gravity.LEFT:Gravity.RIGHT);
            params.width=Math.min(dp(getContext(),336),width/2);params.topMargin=dp(getContext(),30);}
        help.setLayoutParams(params);
    }
    private final class Grid extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int mode,downX,downY;
        private final Rect original=new Rect();
        Grid(Context c){super(c);setContentDescription("Move or resize board grid");}
        protected void onDraw(Canvas canvas){
            getLocationOnScreen(loc);canvas.save();canvas.translate(-loc[0],-loc[1]);
            canvas.save();canvas.clipOutRect(area);canvas.drawColor(0x9f04131b);canvas.restore();
            float s=area.width()/8f;
            for(int pass=0;pass<2;pass++){
                paint.setStyle(Paint.Style.STROKE);paint.setColor(pass==0?0xaa081f20:0xce6fffd0);
                paint.setStrokeWidth(dp(getContext(),pass==0?2.2f:.85f));
                for(int i=0;i<=8;i++){
                    float x=area.left+i*s,y=area.top+i*s;
                    canvas.drawLine(x,area.top,x,area.bottom,paint);
                    canvas.drawLine(area.left,y,area.right,y,paint);
                }
            }
            for(int edge=0;edge<4;edge++){
                float x=edge%2==0?area.left:area.right,y=edge<2?area.top:area.bottom;
                paint.setStyle(Paint.Style.FILL);paint.setColor(GREEN);canvas.drawCircle(x,y,dp(getContext(),10),paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(getContext(),2));paint.setColor(DARK);
                canvas.drawCircle(x,y,dp(getContext(),10),paint);
            }
            canvas.restore();
        }
        public boolean onTouchEvent(MotionEvent event){
            int x=Math.round(event.getRawX()),y=Math.round(event.getRawY()),range=dp(getContext(),31);
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                mode=-1;original.set(area);downX=x;downY=y;
                for(int i=0;i<4;i++)if(Math.abs(x-(i%2==0?area.left:area.right))<=range &&
                    Math.abs(y-(i<2?area.top:area.bottom))<=range)mode=i;
                help.setAlpha(.62f);
            }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                int dx=x-downX,dy=y-downY;
                if(mode<0)area.offsetTo(limit(original.left+dx,0,width-area.width()),limit(original.top+dy,0,height-area.height()));
                else{
                    int sx=mode%2==0?-1:1,sy=mode<2?-1:1;
                    int anchorX=sx<0?original.right:original.left,anchorY=sy<0?original.bottom:original.top;
                    int max=Math.min(sx<0?anchorX:width-anchorX,sy<0?anchorY:height-anchorY);
                    int n=limit(original.width()+(Math.abs(dx)>Math.abs(dy)?sx*dx:sy*dy),Math.min(width,height)/3,max);
                    int l=sx<0?anchorX-n:anchorX,t=sy<0?anchorY-n:anchorY;
                    area.set(l,t,l+n,t+n);
                }
                invalidate();
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){
                help.setAlpha(1f);relocate();
            }
            return true;
        }
    }
}

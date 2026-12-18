package app.boardlight;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class Ui {
    static final int BG=0xff0d191e,CARD=0xff162930,SKY=0xff243b43,INK=0xfff4f8f6,
        SOFT=0xffb2c7ca,GREEN=0xff60e5b4,DARK=0xff08271e,DANGER=0xffffafa2,GOLD=0xffffd987;
    static final int MATCH=-1, WRAP=-2;
    static final int[] pieces={R.drawable.wk,R.drawable.wq,R.drawable.wr,R.drawable.wb,R.drawable.wn,R.drawable.wp,
        R.drawable.bk,R.drawable.bq,R.drawable.br,R.drawable.bb,R.drawable.bn,R.drawable.bp};
    static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable box(Context c,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(c,radius));d.setColor(color);return d;
    }
    static void pad(View v,int x,int y){int a=dp(v.getContext(),x),b=dp(v.getContext(),y);v.setPadding(a,b,a,b);}
    static LinearLayout column(Context c){
        LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);v.setGravity(Gravity.CENTER_HORIZONTAL);return v;
    }
    static LinearLayout row(Context c){LinearLayout r=new LinearLayout(c);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    static void add(LinearLayout holder, View child){holder.addView(child,new LinearLayout.LayoutParams(MATCH,WRAP));}
    static void flex(LinearLayout holder,View child,float weight){holder.addView(child,new LinearLayout.LayoutParams(0,WRAP,weight));}
    static void gap(LinearLayout p,int n){int d=dp(p.getContext(),n);p.addView(new Space(p.getContext()),new LinearLayout.LayoutParams(d,d));}
    static TextView text(Context c,String s,int sp,int color,boolean bold){
        TextView v=new TextView(c);v.setText(s);v.setTextSize(sp);v.setTextColor(color);
        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);v.setLineSpacing(dp(c,2),1);return v;
    }
    static TextView button(Context c,String s,int bg,int fg,Runnable action){
        TextView v=text(c,s,15,fg,true);v.setGravity(Gravity.CENTER);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(Button.class.getName());
            }
        });
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x3355d4ab),box(c,bg,13),box(c,Color.WHITE,13)));
        v.setMinHeight(dp(c,48));pad(v,10,7);v.setFocusable(true);
        v.setOnClickListener(x->action.run());return v;
    }
    static TextView btn(Context c,String s,Runnable r){return button(c,s,SKY,INK,r);}
    static TextView go(Context c,String s,Runnable r){return button(c,s,GREEN,DARK,r);}
    static TextView small(TextView t){t.setMinHeight(dp(t.getContext(),44));t.setMinWidth(dp(t.getContext(),44));pad(t,7,6);t.setTextSize(14);return t;}
    /** Keep labels in White, draw, Black order even when the board rotates. */
    static final class ChanceBar extends LinearLayout {
        private final TextView white,draw,black;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip=new Path();
        private final int y,thickness;
        private Chances current;
        ChanceBar(Context c,boolean compact){
            super(c);setWillNotDraw(false);setOrientation(HORIZONTAL);
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
            setVisibility(GONE);y=dp(c,compact?3:10);thickness=dp(c,compact?6:8);
            setPadding(0,y+thickness+dp(c,4),0,dp(c,compact?5:2));
            int size=compact?13:15;
            white=part(c,Gravity.LEFT,size,1.07f);
            draw=part(c,Gravity.CENTER,size,1f);
            black=part(c,Gravity.RIGHT,size,1.07f);
        }
        private TextView part(Context c,int gravity,int size,float weight){
            TextView v=text(c,"",size,INK,true);
            v.setMinHeight(dp(c,size+4));
            v.setGravity(gravity|Gravity.CENTER_VERTICAL);v.setMaxLines(1);
            v.setAutoSizeTextTypeUniformWithConfiguration(10,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            flex(this,v,weight);return v;
        }
        void show(Chances data){
            current=data;
            if(data==null){setVisibility(GONE);return;}
            String w=Chances.percent(data.white),d=Chances.percent(data.draw),b=Chances.percent(data.black);
            white.setText("White "+w);draw.setText("Draw "+d);black.setText("Black "+b);
            setContentDescription("White wins "+w+", draw "+d+", Black wins "+b);
            setVisibility(VISIBLE);invalidate();
        }
        void compact(boolean hide){setVisibility(hide || current==null?GONE:VISIBLE);}
        @Override protected void onDraw(Canvas canvas){
            if(current==null)return;
            int w=getWidth(),bottom=y+thickness;
            float split=w*current.white/1000f,end=w*(1000-current.black)/1000f;
            clip.reset();clip.addRoundRect(.5f,y,w-.5f,bottom,thickness/2f,thickness/2f,Path.Direction.CW);
            canvas.save();canvas.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);paint.setColor(INK);canvas.drawRect(0,y,split,bottom,paint);
            paint.setColor(0xff71939d);canvas.drawRect(split,y,end,bottom,paint);
            paint.setColor(0xff03090c);canvas.drawRect(end,y,w,bottom,paint);
            canvas.restore();paint.setColor(SOFT);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);canvas.drawPath(clip,paint);
        }
    }
    static String name(char piece){
        return new String[]{"King","Queen","Rook","Bishop","Knight","Pawn"}[Position.TYPES.indexOf(piece)%6];
    }
    static String describe(Position p,String move){
        if(move.length()<4)return "";
        int i=Position.index(move.substring(0,2)),j=Position.index(move.substring(2,4));
        String promo=move.length()==5?" = "+Character.toUpperCase(move.charAt(4)):"";
        return name(p.b[i])+" "+Position.square(i)+" → "+Position.square(j)+promo;
    }
    static void arrow(Canvas c,float x,float y,float s,boolean flip,String move){
        if(move==null||move.length()<4)return;
        int from=Position.index(move.substring(0,2)),to=Position.index(move.substring(2,4));
        if(flip){from=63-from;to=63-to;}
        float x0=x+(from%8+.5f)*s,y0=y+(from/8+.5f)*s;
        float x1=x+(to%8+.5f)*s,y1=y+(to/8+.5f)*s;
        float len=(float)Math.hypot(x1-x0,y1-y0);
        c.save();c.translate(x0,y0);c.rotate((float)Math.toDegrees(Math.atan2(y1-y0,x1-x0)));
        Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);brush.setStrokeJoin(Paint.Join.ROUND);brush.setStrokeCap(Paint.Cap.ROUND);
        Path a=new Path();float h=.39f*s,b=.23f*s;
        a.moveTo(.15f*s,-.068f*s);a.lineTo(len-h,-.068f*s);a.lineTo(len-h,-b);a.lineTo(len,0);
        a.lineTo(len-h,b);a.lineTo(len-h,.068f*s);a.lineTo(.15f*s,.068f*s);a.close();
        for(int pass=0;pass<2;pass++){
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(s*(pass==0?.12f:.057f));
            brush.setColor(pass==0?0xff083932:0xff45ffc4);
            c.drawCircle(0,0,.193f*s,brush);
            brush.setStrokeWidth(s*(pass==0?.08f:.022f));brush.setStyle(Paint.Style.FILL_AND_STROKE);c.drawPath(a,brush);
        }
        c.restore();
    }
    static class Board extends View {
        Position position;
        boolean flip;
        int selected=-1;
        String hint="";
        long unsure,targets;
        interface Tap {void on(int i);}
        Tap tap;
        Runnable pressed,cancelled;
        boolean fill;
        int maxSide=Integer.MAX_VALUE;
        private long slideStart;
        private Position from;
        void play(Position next){
            from=position;position=next;slideStart=android.os.SystemClock.uptimeMillis();
            invalidate();
        }
        void stopAnimation(){from=null;}
        private final Drawable[] icons=new Drawable[12];
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Board(Context c,Position p,boolean f){
            super(c);position=p;flip=f;
            for(int k=0;k<12;k++)icons[k]=c.getDrawable(pieces[k]);
            setContentDescription("Chessboard");setClickable(true);setFocusable(true);
            setBackground(box(c,BG,11));setClipToOutline(true);
        }
        protected void onMeasure(int w,int h){
            int side=fill?MeasureSpec.getSize(w):Math.min(MeasureSpec.getSize(w),maxSide);
            if(MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED)side=Math.min(side,MeasureSpec.getSize(h));
            setMeasuredDimension(side,side);
        }
        private void drawPiece(Canvas canvas,char piece,float x,float y,float size){
            if(piece=='.')return;
            Drawable d=icons[Position.TYPES.indexOf(piece)];int m=Math.round(.035f*size);
            d.setBounds(Math.round(x)+m,Math.round(y)+m,Math.round(x+size)-m,Math.round(y+size)-m);
            d.draw(canvas);
        }
        private void slide(Canvas canvas,int first,int last,float progress,float side){
            int a=flip?63-first:first,b=flip?63-last:last;
            float x=side*(a%8+(b%8-a%8)*progress);
            float y=side*(a/8+(b/8-a/8)*progress);
            drawPiece(canvas,from.b[first],x,y,side);
        }
        protected void onDraw(Canvas c){
            float s=getWidth()/8f;
            int last=position.move.length()<4?-1:Position.index(position.move.substring(2,4));
            int first=last<0?-1:Position.index(position.move.substring(0,2));
            float t=(android.os.SystemClock.uptimeMillis()-slideStart)/260f;
            if(t>=1 || first<0 || last<0)from=null;
            boolean castle=from!=null && Character.toUpperCase(from.b[first])=='K' && Math.abs(first-last)==2;
            int rook=castle?(last>first?first+3:first-4):-1;
            int rookTo=castle?(first+last)/2:-1;
            for(int v=0;v<64;v++){
                int i=flip?63-v:v, r=v/8,f=v%8;
                float x=f*s,y=r*s;
                boolean light=(r+f)%2==0;
                paint.setColor(light?0xffe4ede1:0xff71968c);
                c.drawRect(x,y,x+s+.5f,y+s+.5f,paint);
                if(i==selected || i==last || i==first || (unsure&(1L<<i))!=0){
                    paint.setColor((unsure&(1L<<i))!=0?0xc6ffa55d:i==selected?0xbf49eebb:0x66ffda70);c.drawRect(x,y,x+s,y+s,paint);
                }
                if(from==null || (i!=last && i!=rookTo))drawPiece(c,position.b[i],x,y,s);
                else if(t<.65f)drawPiece(c,from.b[i],x,y,s);
                if((targets&(1L<<i))!=0){paint.setColor(0xaa0f5248);c.drawCircle(x+s/2,y+s/2,s*.112f,paint);}
                paint.setColor(light?0xff365b54:0xffeffff6);paint.setTextSize(s*.208f);paint.setTypeface(Typeface.DEFAULT_BOLD);
                if(f==0)c.drawText(Position.square(i).substring(1),x+s*.04f,y+s*.23f,paint);
                if(r==7)c.drawText(Position.square(i).substring(0,1),x+s*.83f,y+s*.955f,paint);
            }
            if(from!=null){
                t=t*t*(3-2*t);
                slide(c,first,last,t,s);
                if(castle)slide(c,rook,rookTo,t,s);
                postInvalidateOnAnimation();
            }else if(selected<0)arrow(c,0,0,s,flip,hint);
        }
        public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()==MotionEvent.ACTION_DOWN && pressed!=null)pressed.run();
            if(e.getAction()==MotionEvent.ACTION_CANCEL && cancelled!=null)cancelled.run();
            if(e.getAction()==MotionEvent.ACTION_UP && tap!=null && getWidth()>0){
                if(e.getX()<0 || e.getY()<0 || e.getX()>=getWidth() || e.getY()>=getHeight()){
                    if(cancelled!=null)cancelled.run();
                    return true;
                }
                int f=(int)(e.getX()*8/getWidth()),r=(int)(e.getY()*8/getHeight()),v=Position.at(r,f);
                if(v>=0){performClick();tap.on(flip?63-v:v);}
            }
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
}

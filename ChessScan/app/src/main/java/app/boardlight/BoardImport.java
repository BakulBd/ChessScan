package app.boardlight;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.nio.ByteBuffer;

/** One read of the user-selected content URI. No persisted permission or temporary image file. */
final class BoardImport {
    final Midgame.Result result;
    final Bitmap original;
    private BoardImport(Midgame.Result r,Bitmap image){result=r;original=image;}

    static BoardImport read(Context context,Uri uri)throws IOException{
        if(uri==null || !"content".equals(uri.getScheme()))throw new IOException("Choose a local image.");
        ImageDecoder.Source src=ImageDecoder.createSource(context.getContentResolver(),uri);
        Bitmap image=ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(w<176 || h<176 || Math.max(w,h)>12L*Math.min(w,h))
                throw new IllegalArgumentException("Choose a closer view of all 64 squares.");
            double scale=Math.min(1,Math.sqrt(2900000.0/(w*(double)h)));
            decoder.setTargetSize((int)(w*scale),(int)(h*scale));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        });
        try(InputStream shapes=context.getAssets().open(Midgame.ASSET)){
            int w=image.getWidth(),h=image.getHeight();
            ByteBuffer rgba=ByteBuffer.allocate(w*h*4);
            int[] row=new int[w];
            for(int y=0;y<h;y++){
                image.getPixels(row,0,w,0,y,w,1);
                for(int color:row)rgba.putInt((color<<8)|255);
            }
            rgba.rewind();
            BoardFinder.Frame frame=new BoardFinder.Frame(rgba,w,h,w*4,4);
            BoardFinder.Box box=BoardFinder.locate(frame);
            if(box==null)throw new IllegalArgumentException("No clear board found. Crop around all 64 squares or use Edit.");
            Midgame.Result r=new Midgame(shapes).read(frame.crop(box),null);
            // Keep only the board while the user compares the original with the reading.
            int side=Math.min(900,box.size);
            Bitmap preview=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
            new Canvas(preview).drawBitmap(image,new Rect(box.x,box.y,box.x+box.size,box.y+box.size),
                new Rect(0,0,side,side),new Paint(Paint.FILTER_BITMAP_FLAG));
            return new BoardImport(r,preview);
        }finally{image.recycle();}
    }
}

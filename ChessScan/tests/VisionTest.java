package app.boardlight;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
class VisionTest {
    static int[] sample(File file,int x,int y,int size)throws IOException{
        BufferedImage image=ImageIO.read(file);
        int stride=image.getWidth()*4+28;
        ByteBuffer buf=ByteBuffer.allocate(stride*image.getHeight());
        for(int r=0;r<image.getHeight();r++){
            buf.position(r*stride);
            for(int c=0;c<image.getWidth();c++)buf.putInt((image.getRGB(c,r)<<8)|255);
        }
        buf.rewind();return Lens.sample(buf,stride,4,x,y,size);
    }
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]); Lens model=null;
        int good=0,flagged=0,errors=0;
        for(String line:Files.readAllLines(new File(root,"labels.txt").toPath())){
            String[] a=line.split(" ");
            boolean flip=a[2].equals("1"); int margin=Integer.parseInt(a[5]);
            int[] pixels=sample(new File(root,a[0]+".png"),17+margin,39+margin,Integer.parseInt(a[1]));
            if(a[3].equals("1"))model=new Lens(pixels,flip);
            Lens.Reading r=model.read(pixels,flip);String found=new String(r.board);
            if(!found.equals(a[4])){
                errors++;System.out.println("Misread frame "+a[0]+" "+found+" expected "+a[4]);
            }else good++;
            if(r.unknown>0){flagged++;System.out.println("Check "+a[0]+", flagged "+Long.toHexString(r.unsure));}
        }
        System.out.println("Exact "+good+", check "+flagged+", errors "+errors);
        if(errors!=0)throw new AssertionError("misread");
        try{new Lens(new int[Lens.S*Lens.S],false);throw new AssertionError("blank accepted");}
        catch(IllegalArgumentException expected){System.out.println("PASS blank screen rejected");}
    }
}

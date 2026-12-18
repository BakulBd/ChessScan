package app.boardlight;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

final class MidgameTest {
    static BoardFinder.Frame makeFrame(File file,int size) throws IOException{
        BufferedImage image=ImageIO.read(file);
        int width=size+16,height=width*2, stride=width*4+28;
        ByteBuffer buffer=ByteBuffer.allocate(stride*height);
        for(int r=0;r<size;r++){
            buffer.position((r+378)*stride+8*4);
            for(int c=0;c<size;c++)buffer.putInt((image.getRGB(c+17,r+39)<<8)|255);
        }
        buffer.rewind();
        return new BoardFinder.Frame(buffer,width,height,stride,4);
    }
    public static void main(String[] args)throws Exception{
        File root=new File(args[0]);
        Midgame mid;
        try(InputStream stream=new FileInputStream(args[1])){mid=new Midgame(stream);}
        int ok=0,errors=0,flags=0,mapped=0,turns=0;
        for(String list:new String[]{"labels.txt","mid.txt"}){
            for(String line:Files.readAllLines(new File(root,list).toPath())){
                String[] a=line.split(" ");
                int id=Integer.parseInt(a[0]),width=Integer.parseInt(a[1]),delta=Integer.parseInt(a[5]);
                File image=new File(root,id+".png");boolean flip=a[2].equals("1");
                boolean white=a.length>6?a[6].equals("w"):id%14==13||id%2==0;
                int[] px;
                if(a.length>6){
                    BoardFinder.Frame frame=makeFrame(image,width);
                    BoardFinder.Box b=BoardFinder.locate(frame);
                    if(b==null||Math.abs(b.y-378)>4||Math.abs(b.x-8)>4){errors++;System.out.println("Missed board "+id+" "+b);continue;}
                    px=frame.crop(b);mapped++;
                }else px=VisionTest.sample(image,17+delta,39+delta,width);
                Midgame.Result result=mid.read(px,null);
                Position p=result.position;
                if(!a[4].equals(new String(p.b))||flip!=result.flipped){
                    System.out.println("Wrong "+id+" "+new String(p.b)+" / "+a[4]+" flip "+result.flipped);errors++;
                    continue;
                }
                if(p.white!=white){System.out.println("Review turn "+id);turns++;p.white=white;p.ep=-1;}
                if(p.problem()!=null)throw new AssertionError(id+" "+p.problem());
                Position reversed=new Position(p);
                Midgame.reverseMapping(reversed);Midgame.reverseMapping(reversed);
                if(!Arrays.equals(p.b,reversed.b))throw new AssertionError("bottom swap");
                Lens lens=new Lens(px,flip,new String(p.b));
                Lens.Reading reading=lens.read(px,flip);
                if(!Arrays.equals(reading.board,p.b))throw new AssertionError("relearn "+id);
                flags+=Long.bitCount(result.unsure);ok++;
            }
        }
        if(BoardFinder.locate(new BoardFinder.Frame(ByteBuffer.allocate(720*1500*4),720,1500,2880,4))!=null)
            throw new AssertionError("blank detected");
        System.out.println("Cold scans "+ok+", incorrect "+errors+", automatic grid finds "+mapped+", turn corrections "+turns+", review squares "+flags);
        if(errors>0||mapped<38||turns>0)throw new AssertionError();
    }
}

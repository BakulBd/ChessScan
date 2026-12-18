package app.boardlight;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import static app.boardlight.HintTest.require;

/** Whole frames with changing insets, board size, orientation and row padding. */
final class LayoutTest {
    private static BoardFinder.Frame frame(BufferedImage image){
        int w=image.getWidth(),h=image.getHeight(),stride=w*4+52;
        ByteBuffer pixels=ByteBuffer.allocate(stride*h);
        for(int y=0;y<h;y++){
            pixels.position(y*stride);
            for(int x=0;x<w;x++)pixels.putInt((image.getRGB(x,y)<<8)|255);
        }
        pixels.rewind();
        return new BoardFinder.Frame(pixels,w,h,stride,4);
    }
    private static int[] layout(File root,int id,int w,int h,int x,int y,int side)throws IOException{
        BufferedImage source=ImageIO.read(new File(root,id+".png"));
        BufferedImage screen=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=screen.createGraphics();
        g.setColor(new Color(0x222326));
        g.fillRect(0,0,w,h);
        for(int i=12;i<h;i+=65){
            g.setColor(new Color(i%2==0?0x464840:0x181a1d));
            g.fillRoundRect(14,i,w-28,53,12,12);
            g.setColor(Color.WHITE);
            g.drawString("Analysis     12. Bxc6     dxc6     13. O-O",32,i+26);
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source,x,y,x+side,y+side,17,39,1097,1119,null);
        g.dispose();
        BoardFinder.Frame f=frame(screen);
        BoardFinder.Box box=BoardFinder.locate(f);
        require(box!=null && Math.abs(box.x-x)<=4 && Math.abs(box.y-y)<=4 &&
            Math.abs(box.size-side)<=4,"Expected "+x+","+y+","+side+" on "+w+"x"+h+", found "+box);
        return f.crop(box);
    }
    private static void game(File root,Midgame detector)throws IOException{
        int[][] layouts={
            {1080,2340,0,630,1080},{720,1540,0,353,720},{1920,1080,40,28,1024},
            {1440,1200,870,455,400},{480,854,0,374,480},{1536,2048,158,362,1219},
            {2560,1600,1058,0,1502},{1080,1920,18,173,1043},{1280,720,580,10,700},
            {800,1280,31,247,739},{1440,3120,0,868,1440},{2340,1080,630,0,1080},
            {720,1440,0,0,720}
        };
        String[] moves="e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5c6 d7c6 e1g1 d8d6 d2d4 e5d4".split(" ");
        Position previous=new Position();
        Lens lens=null;
        AutoScan watcher=new AutoScan();
        boolean flipped=false;
        for(int i=0;i<layouts.length;i++){
            int[] d=layouts[i];
            boolean nextFlip=(i%3==1);
            int[] pixels=layout(root,(nextFlip?42:28)+i,d[0],d[1],d[2],d[3],d[4]);
            Position expected=i==0?previous:previous.play(moves[i-1]);
            if(i==0)require(detector.read(pixels,null).cleanStart(),"initial layout");
            else{
                Midgame.Result result=detector.scan(pixels,flipped,previous,lens);
                require(result.automatic() && result.flipped==nextFlip && result.position.fen().equals(expected.fen()),
                    "layout "+i+" found "+result.position.fen()+" flags "+Long.toHexString(result.unsure));
                require(watcher.observe(previous,flipped,result)==AutoScan.Action.WAIT &&
                    watcher.observe(previous,flipped,result)==AutoScan.Action.ACCEPT,"layout transition "+i);
            }
            flipped=nextFlip;
            previous=expected;
            lens=new Lens(pixels,flipped,new String(previous.b));
        }
        System.out.println("PASS "+layouts.length+" phone, tablet, inset, portrait and landscape layouts over one game");
    }
    // Optional local screenshot corpus. Each line is filename|bottom color|placement|side to move.
    // A single filename denotes a frame with no usable board.
    private static void screenshots(File dir,Midgame detector)throws IOException{
        int count=0,review=0,blocked=0;
        for(String line:Files.readAllLines(new File(dir,"screens.txt").toPath())){
            String[] fields=line.split("\\|");
            BoardFinder.Frame frame=frame(ImageIO.read(new File(dir,fields[0])));
            BoardFinder.Box box=BoardFinder.locate(frame);
            Midgame.Result result=null;
            if(box!=null)try{result=detector.read(frame.crop(box),null);}
            catch(IllegalArgumentException invalid){if(fields.length>1)throw invalid;}
            if(fields.length==1){
                require(result==null,"unexpected board "+line);
                blocked++;continue;
            }
            require(result!=null && result.flipped==fields[1].equals("b") &&
                result.position.fen().startsWith(fields[2]+" "+fields[3]+" "),line+
                " found "+(result==null?"no board":result.position.fen()));
            if(!result.canJoin())review++;
            count++;
        }
        System.out.println("PASS "+count+" screenshots ("+review+" need confirmation), "+blocked+" obscured");
    }
    public static void main(String[] args)throws IOException{
        try(InputStream in=new FileInputStream(args[1])){
            Midgame detector=new Midgame(in);
            game(new File(args[0]),detector);
            if(args.length>2)screenshots(new File(args[2]),detector);
        }
    }
}

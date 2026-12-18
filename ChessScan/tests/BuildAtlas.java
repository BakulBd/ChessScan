package app.boardlight;
import java.io.*;
/** Generate the small signed-contrast feature bank used for a first midgame scan. */
final class BuildAtlas {
    public static void main(String[] args)throws Exception{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[1])))){
            out.writeInt(0x43533131);out.writeInt(8);
            for(String art:new String[]{"own","svg"})for(int scale:new int[]{80,91,100,107}){
                int[] px=VisionTest.sample(new File(args[0],"train-"+art+"-"+scale+".png"),0,0,768);
                for(int i=0;i<24;i++){
                    Lens.Tile tile=new Lens.Tile(px,i);
                    out.writeShort(tile.ink);
                    for(int v:tile.v)out.writeByte(v);
                }
            }
        }
    }
}

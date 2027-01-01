package colonyloom.minecraft.life;

import colonyloom.minecraft.life.net.LifePayloads.Line;

/** Work on the plot and supplies are separate quantities. No stock is reserved by opening a view. */
public record SiteBill(int placed,int total,int storage,int caravan,boolean free,int carried,int unknown) {
    public SiteBill(int placed,int total,int storage,int caravan,boolean free) {
        this(placed,total,storage,caravan,free,0,0);
    }
    public SiteBill {
        total=Math.max(0,total);
        placed=Math.clamp(placed,0,total);
        storage=Math.max(0,storage);
        caravan=Math.max(0,caravan);
        carried=Math.max(0,carried);
        unknown=Math.clamp(unknown,0,total-placed);
    }
    public int remaining() {return total-placed;}
    public int shortage() {return free?0:(int)Math.max(0L,(long)remaining()-unknown-storage-carried);}
    public int percent() {return total==0?0:(int)(100L*placed/total);}
    public Line line(String label) {
        return new Line(label,"site3,"+placed+","+total+","+storage+","+caravan+","+(free?1:0)+","+carried+","+unknown,percent());
    }
    public static SiteBill read(Line line) {
        String[] parts=line.value().split(",",-1);
        boolean legacy=parts.length==6 && parts[0].equals("site2");
        if (!legacy && (parts.length!=8 || !parts[0].equals("site3"))) return null;
        try {
            return new SiteBill(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]),Integer.parseInt(parts[4]),parts[5].equals("1"),
                    legacy?0:Integer.parseInt(parts[6]),legacy?0:Integer.parseInt(parts[7]));
        } catch (NumberFormatException malformed) {return null;}
    }
}

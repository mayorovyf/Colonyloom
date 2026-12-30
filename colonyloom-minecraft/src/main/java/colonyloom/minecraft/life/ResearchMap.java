package colonyloom.minecraft.life;

import java.util.BitSet;
import java.util.Set;
import static colonyloom.minecraft.life.ResearchTree.*;

/** Coordinates are in unscaled paper units. The same transform is used for painting and picking. */
public final class ResearchMap {
    private ResearchMap() {}
    public static final int COLUMNS=5, ROWS=5, DX=172, DY=50, CARD_W=142, CARD_H=37;
    public static final int WIDTH=DX*COLUMNS, BANNER=27, BLOCK=BANNER+ROWS*DY+4, HEIGHT=BRANCHES*BLOCK;
    public enum State { DONE, RUNNING, QUEUED, AVAILABLE, LOCKED }
    public static int left(int stage) {return 15+stage*DX;}
    public static int top(int branch,int track) {return branch*BLOCK+BANNER+track*DY+4;}
    public static int pick(int x,int y) {
        if (x<0 || x>=WIDTH || y<0 || y>=HEIGHT) return -1;
        int stage=x/DX,group=y/BLOCK;
        int track=Math.floorDiv(y%BLOCK-BANNER-4,DY);
        if (track<0 || track>=ROWS || x<left(stage) || x>=left(stage)+CARD_W || y>=top(group,track)+CARD_H) return -1;
        return group*25+track*5+stage;
    }
    public static State state(Node node,BitSet complete,Set<Integer> queue,int active) {
        if (complete.get(node.id())) return State.DONE;
        if (node.id()==active) return State.RUNNING;
        if (queue.contains(node.id())) return State.QUEUED;
        return node.needs().stream().allMatch(complete::get)?State.AVAILABLE:State.LOCKED;
    }
    public static int outside(Node n) {
        for (int id:n.needs()) if (id/25!=n.discipline()) return id;
        return -1;
    }
    public interface Paper {
        void fill(int x,int y,int w,int h,int color);
        void label(String text,int x,int y,int width,int color);
        void icon(int kind,int x,int y);
    }
    private static void route(Paper page,int x,int y,int tx,int ty,int color) {
        // Adjacent forks use different lanes. The long link to the last row gets its own outer lane.
        int join=tx-(ty==y?14:ty-y>DY?24:((y/DY)&1)==0?11:17);
        page.fill(x,y,join-x,2,color);
        page.fill(join,Math.min(y,ty),2,Math.abs(y-ty)+2,color);
        if (ty!=y) {
            page.fill(join-1,y-1,4,4,color);
            int k=ty-9;
            page.fill(join-2,k,6,1,color);
            page.fill(join-1,k+1,4,1,color);
        }
        page.fill(join,ty,tx-join-2,2,color);
        for (int j=0;j<4;j++) page.fill(tx-5+j,ty-3+j,1,8-2*j,color);
    }

    private static void badge(Paper page,State state,int x,int y) {
        int ink=0xfffff3d9;
        if (state==State.LOCKED) {
            page.fill(x+3,y+1,6,2,ink);page.fill(x+2,y+2,2,5,ink);page.fill(x+8,y+2,2,5,ink);
            page.fill(x+1,y+6,10,7,ink);page.fill(x+5,y+8,2,3,0xff534b43);
        } else if (state==State.DONE) {
            for (int i=0;i<4;i++) page.fill(x+i,y+6+i,2,2,ink);
            for (int i=0;i<8;i++) page.fill(x+4+i,y+9-i,2,2,ink);
        } else if (state==State.AVAILABLE) {
            page.fill(x+5,y+2,2,10,ink);page.fill(x+1,y+6,10,2,ink);
        } else {
            page.fill(x+1,y+1,10,2,ink);page.fill(x+1,y+11,10,2,ink);
            for(int i=0;i<4;i++) {
                page.fill(x+2+i,y+3+i,8-2*i,1,ink);
                page.fill(x+2+i,y+10-i,8-2*i,1,ink);
            }
        }
    }

    public static void paint(Paper page,int first,int last,BitSet done,Set<Integer> queue,
                             int active,int[] progress,int selected,int hover,int level) {
        int focus=hover>=0?hover:selected;
        for (int group=Math.max(0,first);group<=Math.min(BRANCHES-1,last);group++) {
            int y=group*BLOCK;
            page.fill(0,y,WIDTH,BLOCK,0xffeadbbd);
            for (int col=0;col<COLUMNS;col++) {
                int tone=col>=level?(col%2==0?0xffb5ad9e:0xffbcb6a8):(col%2==0?0xffe6d6b7:0xffeddfc5);
                page.fill(col*DX,y+BANNER-3,DX,BLOCK-BANNER+3,tone);
                page.fill(col*DX,y+BANNER-3,1,BLOCK-BANNER+3,0x33715c42);
            }
            int base=group*25,rank=mastery(done,group);
            page.fill(0,y,WIDTH,BANNER-3,0xffc7ad7d);
            page.fill(0,y+BANNER-4,WIDTH,1,0xff987746);
            page.icon(group,10,y+4);
            page.label(ALL.get(base).branch(),31,y+8,301,0xff33271b);
            int count=done.get(base,base+25).cardinality();
            page.label(count+" / 25",365,y+8,72,0xff4c3922);
            page.label("Специализация   "+rank+" / 5",465,y+8,171,0xff4c3922);
            for (int i=0;i<5;i++) page.fill(638+i*15,y+9,12,6,i<rank?0xff356044:0xff9a805a);
            page.label("Скорость +"+(rank*4)+"%",735,y+8,112,0xff46361e);
            // Draw shared elbows first, then highlight dependencies of the selected card.
            for (int pass=0;pass<2;pass++) for (int id=base;id<base+25;id++) {
                Node n=ALL.get(id);
                for (int src:n.needs()) {
                    if (src/25!=group) continue;
                    boolean highlight=id==focus || src==focus;
                    if ((pass==1)!=highlight) continue;
                    var parent=ALL.get(src);
                    route(page,left(parent.stage())+CARD_W,top(group,parent.track())+17,
                            left(n.stage()),top(group,n.track())+17,
                            highlight?0xff9a4812:done.get(src)?0xff376341:0xff816f54);
                }
            }
            for (int id=base;id<base+25;id++) {
                var node=ALL.get(id);
                int l=left(node.stage()),t=top(group,node.track());
                var status=state(node,done,queue,active);
                int color=switch(status) {
                    case DONE -> 0xff386747;
                    case RUNNING -> 0xff945420;
                    case QUEUED -> 0xff476481;
                    case AVAILABLE -> 0xff2e6261;
                    case LOCKED -> 0xff615b52;
                };
                if (id==selected || id==hover) page.fill(l-2,t-2,CARD_W+4,CARD_H+4,id==selected?0xffa05b19:0xffffebb0);
                page.fill(l+2,t+2,CARD_W,CARD_H,0x483a2b17);
                page.fill(l,t,CARD_W,CARD_H,0xff675943);
                page.fill(l+1,t+1,CARD_W-2,15,color);
                page.fill(l+1,t+16,CARD_W-2,CARD_H-17,status==State.LOCKED?0xffdbd4c6:0xfffff2d5);
                badge(page,status,l+3,t+1);
                page.label(node.name(),l+19,t+4,CARD_W-22,0xfffff9e9);
                if (status==State.DONE) {
                    page.label("Изучено",l+6,t+22,75,0xff2a593a);
                    page.label("+"+reward(id)+" ОП",l+82,t+22,54,0xff2a593a);
                } else {
                    page.icon(28+node.stage(),l+3,t+18);
                    page.label(progress[id]>0?"Оплачено":"× "+node.quantity(),l+22,t+22,52,0xff524126);
                    page.label(node.seconds()+" с",l+78,t+22,40,0xff534125);
                    if (outside(node)>=0) page.label("+1",l+119,t+22,20,0xff864210);
                    if (progress[id]>0 || id==active) {
                        page.fill(l+1,t+34,CARD_W-2,2,0xffbfa380);
                        page.fill(l+1,t+34,(CARD_W-2)*progress[id]/100,2,0xff336944);
                    }
                }
            }
        }
    }
}

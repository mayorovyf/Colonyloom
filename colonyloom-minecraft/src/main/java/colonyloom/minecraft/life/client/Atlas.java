package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import colonyloom.minecraft.life.net.LifePayloads;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import java.util.*;

final class Atlas {
    private static final int[] COLORS={0xff69c59e,0xff3ab5c2,0xffed6951,0xff7d9de5,0xffd69b58};
    private record Mark(UUID id,int minX,int minZ,int maxX,int maxZ,int kind,int x,int z,int troops,int capital,String name) {}
    private final List<Mark> marks=new ArrayList<>();
    private Mark selected,hovered,home;
    private double scale=1;
    private int x0,y0,left,top,w,h;
    private BlockPos origin;
    void read(LifePayloads.Building view) {
        marks.clear(); selected=null; hovered=null; home=null;
        if (view.lines().isEmpty() || !"atlas".equals(view.lines().getFirst().label())) return;
        origin=BlockPos.of(view.pos());
        for (var line:view.lines().subList(1,view.lines().size())) {
            var p=line.label().split(",");
            if (p.length!=10) continue;
            try {
                var m=new Mark(UUID.fromString(p[0]),Integer.parseInt(p[1]),Integer.parseInt(p[2]),Integer.parseInt(p[3]),Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),Integer.parseInt(p[6]),Integer.parseInt(p[7]),Integer.parseInt(p[8]),Integer.parseInt(p[9]),line.value());
                if (m.kind()<0 || m.kind()>=COLORS.length) continue;
                if (m.kind()==0) home=m;
                if (p[0].equals(view.lines().getFirst().value())) selected=m;
                marks.add(m);
            } catch (IllegalArgumentException ignored) {}
        }
        if (selected==null) selected=home;
    }
    boolean active() { return selected!=null && home!=null; }
    String refresh() { return "realm:view:"+selected.id(); }
    int px(int x) { return x0+(int)Math.round((x-origin.getX())*scale); }
    int py(int z) { return y0+(int)Math.round((z-origin.getZ())*scale); }
    private boolean inside(double x,double y) { return x>=left && y>=top && x<left+w && y<top+h; }
    String click(double x,double y,int button) {
        if (!active() || !inside(x,y)) return null;
        if (button==1) {
            var p=origin.offset((int)Math.round((x-x0)/scale),0,(int)Math.round((y-y0)/scale));
            return "realm:move:"+home.id()+":"+p.asLong();
        }
        if (button==0 && hovered!=null) return "realm:view:"+hovered.id();
        return null;
    }
    void render(GuiGraphics g,Font font,LifePayloads.Building view,int x,int y,int width,int height,int mx,int my) {
        left=x; top=y+11; w=width; h=height-45;
        x0=left+w/2; y0=top+h/2;
        double extent=96;
        for (var m:marks) extent=Math.max(extent,Math.max(Math.abs(m.minX()-origin.getX()),Math.abs(m.minZ()-origin.getZ()))+96);
        scale=(Math.min(w,h)-6)/(2*extent);
        g.drawString(font,font.plainSubstrByWidth(selected.troops()+" ⚔   "+selected.name(),w),x,y,0xffffe7ab,false);
        g.fill(left,top,left+w,top+h,0xff223934);
        g.enableScissor(left,top,left+w,top+h);
        for (int i=-1024;i<=1024;i+=64) {
            g.fill(px(origin.getX()+i),top,px(origin.getX()+i)+1,top+h,0x336a9280);
            g.fill(left,py(origin.getZ()+i),left+w,py(origin.getZ()+i)+1,0x336a9280);
        }
        hovered=null;
        for (var m:marks) {
            int l=px(m.minX()),r=px(m.maxX()),t=py(m.minZ()),b=py(m.maxZ()),cx=(l+r)/2,cy=(t+b)/2;
            int color=COLORS[m.kind()];
            g.fill(l,t,r+1,b+1,0x56000000|(color&0xffffff));
            g.renderOutline(l,t,Math.max(3,r-l+1),Math.max(3,b-t+1),color);
            if (inside(mx,my) && mx>=l-2 && mx<=r+2 && my>=t-2 && my<=b+2) hovered=m;
            if (m==selected) g.renderOutline(l-2,t-2,r-l+5,b-t+5,0xfffaf0c7);
            g.fill(cx-2,cy-2,cx+3,cy+3,color);
            if (m.capital()==1) g.fill(cx-2,cy-4,cx+3,cy-2,0xffffbd25);
            if (m.troops()>0) {
                int ax=px(m.x()),ay=py(m.z());
                g.fill(ax-2,ay-2,ax+3,ay+3,0xff312214);
                g.fill(ax-1,ay-1,ax+2,ay+2,0xffffeccc);
            }
        }
        g.drawString(font,"N",left+w-9,top+3,0xffdfd9b8,false);
        if (inside(mx,my)) {
            int wx=origin.getX()+(int)Math.round((mx-x0)/scale), wz=origin.getZ()+(int)Math.round((my-y0)/scale);
            g.drawString(font,wx+" / "+wz,left+3,top+h-11,0xffdfd9b8,false);
        }
        g.disableScissor();
        g.renderOutline(left,top,w,h,0xffa28555);
        var info=hovered!=null?Component.literal(hovered.name()+" · "+hovered.troops()+" ⚔"):LifeText.any(view.notice());
        int iy=top+h+3;
        for (var line:font.split(info,w)) {
            if (iy>top+h+22) break;
            g.drawString(font,line,left,iy,0xffefe6ca,false); iy+=10;
        }
    }
}

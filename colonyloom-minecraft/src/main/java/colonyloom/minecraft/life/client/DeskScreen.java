package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import colonyloom.minecraft.life.net.LifePayloads.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.*;
import java.util.*;

final class DeskScreen extends Screen {
    static final int INK=0xff252525, DEEP=0xff171717, BLUE=0xff565656, LIGHT=0xff666666,
        GOLD=0xffffffff, WHITE=0xffffffff, DIM=0xffcccccc, PAPER=0xffc6c6c6, SOFT=0xffb6b6b6,
        BROWN=0xff363636, GREEN=0xff246623, MINT=0xffc7e9bc, RED=0xff8a2222;
    private static final net.minecraft.resources.ResourceLocation BUTTON=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button");
    private static final net.minecraft.resources.ResourceLocation HOVER=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final net.minecraft.resources.ResourceLocation DISABLED=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_disabled");
    private record Hit(int x,int y,int w,int h,Runnable fn) {
        boolean inside(int a,int b) {return a>=x && b>=y && a<x+w && b<y+h;}
    }
    private final List<Hit> hits=new ArrayList<>();
    private final StudyDesk study;
    private final ProjectDesk project;
    final String mode;
    Building v;
    int w,h,mx,my;
    Font f;
    GuiGraphics g;
    private String tooltip="";
    private float scale;
    private int x0,y0;
    private int cooldown,noticeTicks;
    int scroll,maxScroll;
    static String mode(Building v) { return v.lines().isEmpty()?"":v.lines().getFirst().label(); }
    static boolean accepts(Building v) { return Set.of("ui:site","ui:plan","ui:catalog","ui:research").contains(mode(v)); }
    DeskScreen(Building v) {
        super(LifeText.any(v.title()));
        this.v=v;
        mode=mode(v);
        study=mode.equals("ui:research")?new StudyDesk(this):null;
        project=study==null?new ProjectDesk(this):null;
        receive(v);
    }
    boolean matches(Building next) {return mode.equals(mode(next)) && next.pos()==v.pos() && next.title().equals(v.title());}
    void receive(Building next) {
        v=next; noticeTicks=next.notice().isBlank()?0:90;
        if (study!=null) study.read(); else project.read();
    }
    @Override protected void init() {
        f=font;
        w=Math.clamp(width-20,458,620);
        h=Math.clamp(height-20,282,360);
        scale=Math.min(1F,Math.min((width-6f)/w,(height-6f)/h));
        x0=(int)((width-scale*w)/2); y0=(int)((height-scale*h)/2);
    }
    @Override public boolean isPauseScreen() {return false;}
    @Override public void tick() {if (cooldown>0) cooldown--;if (noticeTicks>0) noticeTicks--;}
    @Override public void onClose() {
        if (mode.equals("ui:plan")) LifeClient.building(v.pos(),"plan:cancel");
        super.onClose();
    }
    void send(String id) {
        if (cooldown>0) return;
        cooldown=5;
        LifeClient.building(v.pos(),id);
        if (id.equals("plan:place")) super.onClose();
    }
    static String text(String s) {return LifeText.any(s).getString();}
    void box(int x,int y,int width,int height,int color) {g.fill(x,y,x+width,y+height,color);}
    void border(int x,int y,int width,int height,int color) {g.renderOutline(x,y,width,height,color);}
    boolean over(int x,int y,int width,int height) {return mx>=x && mx<x+width && my>=y && my<y+height;}
    void hit(int x,int y,int width,int height,Runnable fn) {hits.add(new Hit(x,y,width,height,fn));}
    void hint(int x,int y,int width,int height,String tip) {if (over(x,y,width,height)) tooltip=tip;}
    void label(String s,int x,int y,int width,int color) {
        if (width<6) return;
        if (f.width(s)>width) {
            hint(x,y-2,width,13,s);
            s=f.plainSubstrByWidth(s,Math.max(1,width-f.width("…")))+"…";
        }
        g.drawString(f,s,x,y,color,false);
    }
    void center(String s,int x,int y,int width,int color) {
        label(s,x+Math.max(0,(width-f.width(s))/2),y,width,color);
    }
    void icon(Item item,int x,int y) {g.renderItem(item.getDefaultInstance(),x,y);}
    void bar(int x,int y,int width,int pct,int bg,int color) {
        box(x,y,width,4,bg);
        box(x,y,width*Math.clamp(pct,0,100)/100,4,color);
    }
    void row(int x,int y,int width,int height,boolean active) {
        box(x,y,width,height,active?0xff555555:over(x,y,width,height)?0xff404040:0xff242424);
        if (active) border(x,y,width,height,0xffbbbbbb);
    }
    void button(int x,int y,int width,String s,int fill,boolean enabled,Runnable fn) {
        boolean hover=enabled && over(x,y,width,19);
        g.blitSprite(!enabled?DISABLED:hover?HOVER:BUTTON,x,y,width,19);
        String shown=f.width(s)>width-8?f.plainSubstrByWidth(s,Math.max(1,width-8-f.width("…")))+"…":s;
        g.drawString(f,shown,x+Math.max(2,(width-f.width(shown))/2),y+5,enabled?WHITE:DIM,true);
        if (enabled) hit(x,y,width,19,fn);
        if (f.width(s)>width-8) hint(x,y,width,19,s);
    }
    void action(Choice c,int x,int y,int width,int color) {
        button(x,y,width,text(c.label()),color,c.enabled(),()->send(c.id()));
    }
    void scrollLimit(int total,int visible,int x,int y,int height) {
        maxScroll=Math.max(0,total-visible);
        scroll=Math.clamp(scroll,0,maxScroll);
        if (maxScroll==0) return;
        int thumb=Math.max(8,height*visible/total);
        box(x,y,3,height,0xff222222);
        box(x,y+scroll*(height-thumb)/maxScroll,3,thumb,0xff989898);
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial) {
        renderBackground(graphics,mouseX,mouseY,partial);
        g=graphics;
        mx=(int)Math.floor((mouseX-x0)/scale);my=(int)Math.floor((mouseY-y0)/scale);
        hits.clear();tooltip="";maxScroll=0;
        var pose=g.pose();pose.pushPose();pose.translate(x0,y0,0);pose.scale(scale,scale,1);
        box(0,0,w,h,0xf0181818);
        box(0,0,w,30,0xff303030);
        String heading=study!=null?"Исследования":mode.equals("ui:catalog")?"Здания":text(v.title());
        label(heading,12,13,w-156,WHITE);
        button(w-29,8,20,"×",RED,true,this::onClose);
        if (study!=null) study.render(); else project.render();
        if (noticeTicks>0 || mode.equals("ui:plan") && !v.notice().isBlank()) {
            box(7,7,w-40,20,0xff303030);
            center(text(v.notice()),11,13,w-48,WHITE);
        }
        pose.popPose();
        if (!tooltip.isBlank()) g.renderTooltip(f,f.split(Component.literal(tooltip),Math.min(218,width-32)),mouseX,mouseY);
    }
    @Override public boolean mouseClicked(double x,double y,int b) {
        if (b==1 && study!=null) {study.back();return true;}
        if (b!=0) return false;
        int a=(int)Math.floor((x-x0)/scale),c=(int)Math.floor((y-y0)/scale);
        for (int i=hits.size()-1;i>=0;i--) {
            Hit t=hits.get(i);
            if (t.inside(a,c)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,1F));
                t.fn().run();return true;
            }
        }
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        int step=dy<0?1:-1;
        if (project!=null && project.layerScroll((int)((x-x0)/scale),(int)((y-y0)/scale),step)) return true;
        scroll=Math.clamp(scroll+step,0,maxScroll);return true;
    }
    @Override public boolean charTyped(char c,int modifiers) {
        return study!=null && study.type(c) || super.charTyped(c,modifiers);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (study!=null && study.key(key)) return true;
        return super.keyPressed(key,scan,mods);
    }
}
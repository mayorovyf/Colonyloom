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
    static final int INK=0xff2e271e, DEEP=0xff172926, BLUE=0xff385451, LIGHT=0xff4c6561,
        GOLD=0xffffd78b, WHITE=0xfffff7df, DIM=0xffd0dbd2, PAPER=0xffe6d7b6, SOFT=0xffdac7a1,
        BROWN=0xff654b2c, GREEN=0xff275c42, MINT=0xffb4ecc1, RED=0xff89392c;
    private static final net.minecraft.resources.ResourceLocation BUTTON=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button");
    private static final net.minecraft.resources.ResourceLocation HOVER=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final net.minecraft.resources.ResourceLocation DISABLED=net.minecraft.resources.ResourceLocation.withDefaultNamespace("widget/button_disabled");
    private record Hit(int x,int y,int w,int h,Runnable fn) {
        boolean inside(int a,int b) {return a>=x && b>=y && a<x+w && b<y+h;}
    }
    private final List<Hit> hits=new ArrayList<>();
    private final StudyDesk study;
    private final ProjectDesk project;
    private final HallLedger ledger;
    private final Atlas atlas;
    private int atlasTicks;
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
    static boolean accepts(Building v) { return Set.of("atlas","ui:site","ui:plan","ui:catalog","ui:research","ui:hall","ui:office").contains(mode(v)); }
    DeskScreen(Building v) {
        super(LifeText.any(v.title()));
        this.v=v;
        mode=mode(v);
        study=mode.equals("ui:research")?new StudyDesk(this):null;
        ledger=mode.equals("ui:hall") || mode.equals("ui:office")?new HallLedger(this):null;
        atlas=mode.equals("atlas")?new Atlas():null;
        project=study==null && ledger==null && atlas==null?new ProjectDesk(this):null;
        receive(v);
    }
    boolean matches(Building next) {return mode.equals(mode(next)) && next.pos()==v.pos() && next.title().equals(v.title());}
    void receive(Building next) {
        if (study==null && !v.lines().getFirst().value().equals(next.lines().getFirst().value())) scroll=0;
        v=next; noticeTicks=next.notice().isBlank()?0:90;
        if (study!=null) study.read(); else if (project!=null) project.read(); else if (atlas!=null) atlas.read(next); else ledger.read();
    }
    @Override protected void init() {
        f=font;
        w=Math.clamp(width-20,458,620);
        h=Math.clamp(height-20,282,360);
        if (study!=null || atlas!=null) {
            w=Math.clamp(width-14,572,1150);
            h=Math.clamp(height-14,336,720);
        }
        scale=Math.min(1F,Math.min((width-6f)/w,(height-6f)/h));
        x0=(int)((width-scale*w)/2); y0=(int)((height-scale*h)/2);
    }
    @Override public boolean isPauseScreen() {return false;}
    @Override public void tick() {if (cooldown>0) cooldown--;if (noticeTicks>0) noticeTicks--;if(ledger!=null) ledger.tick();if(project!=null) project.tick();if(study!=null) study.tick();if (atlas!=null && atlas.active() && ++atlasTicks>=60) {atlasTicks=0; LifeClient.building(v.pos(),atlas.refresh());}}
    @Override public void onClose() {
        if (mode.equals("ui:plan")) SiteGhost.clear();
        if (mode.equals("ui:plan")) LifeClient.building(v.pos(),"plan:cancel");
        super.onClose();
    }
    void send(String id) {
        if (cooldown>0) return;
        cooldown=5;
        if (id.startsWith("card:")) {
            try { LifeClient.card(UUID.fromString(id.substring(5))); } catch (IllegalArgumentException ignored) {}
            return;
        }
        LifeClient.building(v.pos(),id);
        if (id.equals("plan:place")) { SiteGhost.clear(); super.onClose(); }
    }
    static String text(String s) {return LifeText.any(s).getString();}
    void clip(int x,int y,int width,int height) {
        g.enableScissor(x0+Math.round(x*scale),y0+Math.round(y*scale),x0+Math.round((x+width)*scale),y0+Math.round((y+height)*scale));
    }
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
        box(x,y,width,height,active?0xff4c6660:over(x,y,width,height)?0xff435c56:0xff263c39);
        if (active) border(x,y,width,height,0xffbbbbbb);
    }
    void button(int x,int y,int width,String s,int fill,boolean enabled,Runnable fn) {
        boolean hover=enabled && over(x,y,width,19);
        if (width<6) return;
        if (!enabled) g.blitSprite(DISABLED,x,y,width,19);
        else {
            box(x,y,width,19,0xff141e1d);
            box(x+1,y+1,width-2,16,hover?0xff577870:fill);
            box(x+1,y+1,width-2,1,hover?GOLD:0x5589b6aa);
            box(x+1,y+17,width-2,1,0xff132624);
        }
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
        box(-3,-3,w+6,h+6,0xff211810);
        border(-2,-2,w+4,h+4,0xffab8450);
        box(0,0,w,h,DEEP);
        box(0,0,w,30,0xff2a423e);
        box(0,29,w,1,0xffbd9a60);
        for (int xx:new int[]{0,w-4}) for (int yy:new int[]{0,h-4}) box(xx,yy,4,4,0xffd7b477);
        String heading=study!=null?"Исследования":mode.equals("ui:catalog")?"Здания":text(v.title());
        if (ledger!=null) heading=text(v.subtitle());
        if (atlas!=null) heading="Военная карта";
        label(heading,12,12,w-156,WHITE);
        button(w-29,8,20,"×",RED,true,this::onClose);
        if (study!=null) study.render(); else if (project!=null) project.render(); else if (atlas!=null) renderAtlas(); else ledger.render();
        if (noticeTicks>0 || mode.equals("ui:plan") && !v.notice().isBlank()) {
            box(7,7,w-40,20,0xff303030);
            center(text(v.notice()),11,13,w-48,WHITE);
        }
        pose.popPose();
        if (!tooltip.isBlank()) g.renderTooltip(f,f.split(Component.literal(tooltip),Math.min(218,width-32)),mouseX,mouseY);
    }
    private void renderAtlas() {
        int side=Math.clamp(w/4,156,216), x=w-side;
        if (atlas.active()) atlas.render(g,f,v,10,39,x-20,h-56,mx,my);
        else label("Нет сведений о территории",12,44,x-24,WHITE);
        box(x,31,side,h-31,0xff253d38);
        label("Приказы",x+10,41,side-20,GOLD);
        int visible=(h-66)/22;
        scrollLimit(v.choices().size(),visible,w-5,57,visible*22);
        for (int i=0;i<visible && scroll+i<v.choices().size();i++) {
            var choice=v.choices().get(scroll+i);
            action(choice,x+7,56+i*22,side-16,BLUE);
        }
        label("ЛКМ — выбрать поселение    ПКМ — отправить отряд",10,h-14,x-18,WHITE);
    }

    @Override public boolean mouseClicked(double x,double y,int b) {
        if (atlas!=null) {
            var target=atlas.click((x-x0)/scale,(y-y0)/scale,b);
            if (target!=null) {send(target);return true;}
        }
        if (b==1 && ledger!=null) {ledger.back();return true;}
        if (b==1 && study!=null) {study.back();return true;}
        if (b!=0) return false;
        int a=(int)Math.floor((x-x0)/scale),c=(int)Math.floor((y-y0)/scale);
        if (study!=null && study.press(a,c)) return true;
        for (int i=hits.size()-1;i>=0;i--) {
            Hit t=hits.get(i);
            if (t.inside(a,c)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,1F));
                t.fn().run();return true;
            }
        }
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (study!=null && button==0 && study.drag((x-x0)/scale,(y-y0)/scale)) return true;
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (study!=null && button==0 && study.release((x-x0)/scale,(y-y0)/scale)) return true;
        return super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (study!=null && study.wheel((x-x0)/scale,(y-y0)/scale,dx,dy,hasControlDown(),hasShiftDown())) return true;
        int step=dy<0?1:-1;
        if (project!=null && project.layerScroll((int)((x-x0)/scale),(int)((y-y0)/scale),step)) return true;
        scroll=Math.clamp(scroll+step,0,maxScroll);return true;
    }
    @Override public boolean charTyped(char c,int modifiers) {
        return ledger!=null && ledger.type(c) || study!=null && study.type(c) || super.charTyped(c,modifiers);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (mode.equals("ui:plan") && key==72) { SiteGhost.walk(); return true; }
        if (ledger!=null && ledger.key(key)) return true;
        if (study!=null && study.key(key)) return true;
        return super.keyPressed(key,scan,mods);
    }
}
package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import colonyloom.minecraft.life.net.LifePayloads;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import static colonyloom.minecraft.life.client.DeskScreen.*;

/** Compact resident ledger with a live portrait and a persistent return path to the town hall. */
public final class CitizenScreen extends Screen {
    private static final Item[] ICONS={Items.NAME_TAG,Items.BREAD,Items.GOLDEN_APPLE,Items.EXPERIENCE_BOTTLE,Items.POPPY,Items.WRITABLE_BOOK};
    private final LifePayloads.Card card;
    private final Screen previous;
    private int x,y,w,h,side,portrait,tab,offset,visible;
    private String tooltip="";

    public CitizenScreen(LifePayloads.Card card,Screen back) {
        super(Component.literal(card.name()));
        this.card=card;
        previous=back;
    }
    Screen back() { return previous; }

    @Override protected void init() {
        w=Math.min(500,width-12);
        h=Math.min(338,height-12);
        x=(width-w)/2;
        y=(height-h)/2;
        side=Math.clamp(w/4,95,126);
        rebuild();
    }

    private final class Entry extends Button {
        private final int section;
        Entry(int x,int y,int w,int h,Component name,int section,OnPress handler) {
            super(x,y,w,h,name,handler,DEFAULT_NARRATION);
            this.section=section;
            if (font.width(name)>w-(section<0?8:27)) setTooltip(Tooltip.create(name));
        }
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float frame) {
            int l=getX(),t=getY(),w=getWidth(),h=getHeight();
            boolean selected=section>=0 && section==tab;
            int fill=selected?0xff49675e:isHoveredOrFocused()?0xff55756e:section<0?BLUE:0xff243e38;
            g.fill(l,t,l+w,t+h,fill);
            if (selected) g.fill(l,t,l+2,t+h,GOLD);
            if (isFocused()) g.renderOutline(l,t,w,h,GOLD);
            if (section>=0 && section<ICONS.length) g.renderItem(new net.minecraft.world.item.ItemStack(ICONS[section]),l+5,t+(h-16)/2);
            String title=fit(getMessage().getString(),w-(section<0?8:27));
            g.drawString(font,title,section<0?l+(w-font.width(title))/2:l+24,t+(h-9)/2,selected?GOLD:WHITE,false);
        }
    }

    private void rebuild() {
        clearWidgets();
        int n=Math.max(1,card.tabs().size());
        int step=Math.clamp((h-112)/n,16,24);
        portrait=h-37-n*step;
        for (int i=0;i<card.tabs().size();i++) {
            int idx=i;
            addRenderableWidget(new Entry(x+6,y+portrait+6+i*step,side-8,step-1,
                    LifeText.any(card.tabs().get(i).title()),idx,b->{tab=idx;offset=0;}));
        }
        int foot=y+h-24;
        if (previous!=null) addRenderableWidget(new Entry(x+6,foot,side-8,18,
                Component.translatable("screen.colonyloom.card.back"),-1,b->minecraft.setScreen(previous)));
        if (card.inventory() && card.entityId()>=0) addRenderableWidget(new Entry(x+side+5,foot,Math.min(111,w-side-92),18,
                Component.translatable("screen.colonyloom.card.inventory"),-1,
                b->LifeClient.action(LifePayloads.Action.teen_pro_YT_INVENTORY,card.entityId(),null)));
        addRenderableWidget(new Entry(x+w-80,foot,74,18,Component.translatable("screen.colonyloom.life.close"),-1,b->onClose()));
    }

    private String fit(String s,int width) {
        return font.width(s)<=width?s:font.plainSubstrByWidth(s,Math.max(1,width-font.width("…")))+"…";
    }
    private void label(GuiGraphics g,String value,int x,int y,int width,int color,int mx,int my) {
        String shown=fit(value,width);
        if (!shown.equals(value) && mx>=x && mx<x+width && my>=y-1 && my<y+10) tooltip=value;
        g.drawString(font,shown,x,y,color,false);
    }
    private List<LifePayloads.Line> lines() {return card.tabs().isEmpty()?List.of():card.tabs().get(tab).lines();}

    @Override public void render(GuiGraphics g,int mx,int my,float frame) {
        renderBackground(g,mx,my,frame);
        tooltip="";
        g.fill(x,y,x+w,y+h,DEEP);
        g.renderOutline(x,y,w,h,0xffbb955a);
        g.fill(x+6,y+5,x+side-2,y+portrait+4,0xff324d44);
        g.renderOutline(x+6,y+5,side-8,portrait-1,0xff947947);
        Entity entity=card.entityId()<0 || minecraft.level==null?null:minecraft.level.getEntity(card.entityId());
        if (entity instanceof LivingEntity living) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+7,y+6,x+side-3,y+portrait+3,Math.min(46,portrait/3),0.0625F,mx,my,living);
        } else g.drawCenteredString(font,fit(Component.translatable("screen.colonyloom.card.far").getString(),side-15),
                x+side/2,y+portrait/2,WHITE);
        int start=x+side+5,wide=w-side-11;
        g.fill(start,y+5,start+wide,y+36,0xff2a423e);
        label(g,card.name(),start+7,y+10,wide-14,GOLD,mx,my);
        label(g,text(card.subtitle()),start+7,y+22,wide-14,DIM,mx,my);
        var lines=lines();
        int step=28,top=y+40,height=h-70;
        visible=Math.max(1,height/step);
        int limit=Math.max(0,lines.size()-visible);
        offset=Math.clamp(offset,0,limit);
        g.fill(start,top,start+wide,top+height,PAPER);
        if (lines.isEmpty()) g.drawString(font,"Нет записей",start+8,top+9,BROWN,false);
        for (int i=offset;i<Math.min(lines.size(),offset+visible);i++) {
            var line=lines.get(i);
            int t=top+(i-offset)*step;
            if (i%2==1) g.fill(start,t,start+wide,t+step,SOFT);
            int avail=wide-17;
            String value=text(line.value());
            label(g,text(line.label()),start+6,t+(value.isBlank()?8:3),avail,INK,mx,my);
            if (!value.isBlank()) label(g,value,start+6,t+13,avail,BROWN,mx,my);
            if (line.bar()>=0) {
                int pct=Math.clamp(line.bar(),0,100);
                g.fill(start+6,t+23,start+6+avail,t+26,0xffbaa889);
                g.fill(start+6,t+23,start+6+avail*pct/100,t+26,tab==2?RED:GREEN);
            }
        }
        if (limit>0) {
            int thumb=Math.max(9,visible*height/lines.size());
            int at=top+(height-thumb)*offset/limit;
            g.fill(start+wide-4,at,start+wide-1,at+thumb,BROWN);
        }
        for (var child:children()) if (child instanceof Renderable widget) widget.render(g,mx,my,frame);
        if (!tooltip.isBlank()) g.renderTooltip(font,font.split(Component.literal(tooltip),Math.min(234,width-28)),mx,my);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        offset=Math.clamp(offset+(dy<0?1:-1),0,Math.max(0,lines().size()-visible));
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key==256 && previous!=null) { minecraft.setScreen(previous);return true; }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean isPauseScreen() {return false;}
}

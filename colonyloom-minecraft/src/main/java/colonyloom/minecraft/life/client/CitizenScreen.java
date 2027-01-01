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
    private static final Item[] ICONS={Items.NAME_TAG,Items.BREAD,Items.GOLDEN_APPLE,Items.EXPERIENCE_BOTTLE,Items.POPPY,Items.WRITABLE_BOOK,Items.CLOCK,Items.BOOK};
    private LifePayloads.Card card;
    private String draft="",saved="",automatic="";
    private boolean editable;
    private int hour;
    private long sent;
    private void readDay() {
        if (card.tabs().size()<=6 || card.tabs().get(6).lines().isEmpty()) return;
        var line=card.tabs().get(6).lines().getFirst();
        if (!line.label().startsWith("day:")) return;
        automatic=line.label().substring(4);
        hour=line.bar()%24;
        editable=line.bar()>=24;
        saved=draft=line.value();
    }
    boolean update(LifePayloads.Card next) {
        if (!card.lifeId().equals(next.lifeId())) return false;
        card=next;
        sent=0;
        readDay();
        tab=Math.min(tab,Math.max(0,card.tabs().size()-1));
        rebuild();
        return true;
    }
    private final Screen previous;
    private int x,y,w,h,side,portrait,tab,offset,visible;
    private String tooltip="";

    public CitizenScreen(LifePayloads.Card card,Screen back) {
        super(Component.literal(card.name()));
        this.card=card;
        readDay();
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
            if (section>=0 && section<ICONS.length && h>=16) g.renderItem(new net.minecraft.world.item.ItemStack(ICONS[section]),l+5,t+(h-16)/2);
            String title=fit(getMessage().getString(),w-(section<0?8:27));
            g.drawString(font,title,section<0?l+(w-font.width(title))/2:h<16?l+5:l+24,t+(h-9)/2,selected?GOLD:WHITE,false);
        }
    }

    private void rebuild() {
        clearWidgets();
        int n=Math.max(1,card.tabs().size());
        int step=Math.clamp((h-85)/n,13,24);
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
        if (portrait>20 && entity instanceof LivingEntity living) {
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
        if (tab==6 && automatic.length()==24) {
            day(g,start,top,wide,height,mx,my);
        } else {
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
        }
        for (var child:children()) if (child instanceof Renderable widget) widget.render(g,mx,my,frame);
        if (!tooltip.isBlank()) g.renderTooltip(font,font.split(Component.literal(tooltip),Math.min(234,width-28)),mx,my);
    }
    private static String phase(char p) {return colonyloom.gameplay.life.DailyLife.title(p);}
    private static int tint(char p) {return p=='S'?0xff38466b:p=='W'?0xff99522b:0xff346b4f;}
    private String shownDay(){return draft.isEmpty()?automatic:draft;}
    private void day(GuiGraphics g,int left,int top,int width,int height,int mx,int my) {
        int pad=left+5,unit=(width-10)/12;
        String s=shownDay();
        int t=top+4;
        label(g,String.format("%02d:00",hour)+"   "+phase(s.charAt(hour))+"   ·   "+(draft.isEmpty()?"Авто":"Личное"),
                pad,t,width-9,INK,mx,my);
        for (int i=0;i<24;i++) {
            int l=pad+unit*(i%12),b=t+13+17*(i/12);
            g.fill(l,b,l+unit-1,b+16,tint(s.charAt(i)));
            if (i==hour) g.renderOutline(l,b,unit-1,16,0xffffda81);
            var n=Integer.toString(i);
            g.drawString(font,n,l+(unit-1-font.width(n))/2,b+4,WHITE,false);
            if (mx>=l && mx<l+unit && my>=b && my<b+16)
                tooltip=String.format("%02d:00",i)+" · "+phase(s.charAt(i))+(editable?"   ЛКМ / ПКМ — изменить":"");
        }
        int labelWidth=(width-10)/3;
        for (int i=0;i<3;i++) {
            char slot="SWL".charAt(i);
            int l=pad+i*labelWidth;
            g.fill(l,t+50,l+6,t+56,tint(slot));
            label(g,phase(slot),l+8,t+49,labelWidth-9,INK,mx,my);
        }
        if (editable) {
            String[] buttons={"День","Ночь","Выходной","Авто","Принять"};
            int cell=(width-10)/5;
            for (int i=0;i<5;i++) {
                int l=pad+cell*i,b=t+63;
                boolean hover=mx>=l && mx<l+cell && my>=b && my<b+17;
                g.fill(l,b,l+cell-1,b+17,i==4 && draft.equals(saved)?0xff786d5a:hover?0xff527b6e:BLUE);
                label(g,buttons[i],l+3,b+4,cell-5,WHITE,mx,my);
                if (hover) tooltip=buttons[i]+(i==4?" · сохранить расписание":"");
            }
        }
        int pos=t+(editable?86:65);
        int size=Math.max(0,(top+height-pos)/13);
        visible=Math.max(1,size);
        offset=Math.clamp(offset,0,Math.max(0,lines().size()-1-size));
        for (int i=1+offset;i<lines().size() && pos+10<=top+height;i++) {
            var line=lines().get(i);
            label(g,text(line.label())+"  "+text(line.value()),pad,pos,width-10,INK,mx,my);
            pos+=13;
        }
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (tab==6 && editable && automatic.length()==24) {
            int left=x+side+10,t=y+44,width=w-side-21;
            int unit=width/12,slot=width/5;
            if (mx>=left && mx<left+unit*12 && my>=t+13 && my<t+47) {
                int i=(int)((mx-left)/unit)+12*(int)((my-t-13)/17);
                var day=new StringBuilder(shownDay());
                day.setCharAt(i,"SWL".charAt(("SWL".indexOf(day.charAt(i))+(button==1?2:1))%3));
                draft=day.toString();
                return true;
            }
            if (mx>=left && mx<left+slot*5 && my>=t+63 && my<t+80 && button==0) {
                int choice=(int)((mx-left)/slot);
                switch (choice) {
                    case 0 -> draft="SSSSSSSLWWWWLWWWWWLLLLSS";
                    case 1 -> draft="WWWLWWWLLSSSSSSSSSLLWWWW";
                    case 2 -> draft="SSSSSSSSLLLLLLLLLLLLLLSS";
                    case 3 -> draft="";
                    case 4 -> {
                        long now=net.minecraft.Util.getMillis();
                        if (!draft.equals(saved) && now-sent>=400) {
                            LifeClient.timetable(card.lifeId(),saved,draft);
                            sent=now;
                        }
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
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

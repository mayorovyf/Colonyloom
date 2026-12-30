package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.net.LifePayloads.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import static colonyloom.minecraft.life.client.DeskScreen.*;

/** Town ledger. The client can select an action, never set stock counts or advance construction. */
final class HallLedger {
    private static final String[] SECTIONS={"Обзор","Жители","Здания","Здоровье","Отношения","Журнал","Оборона","Карта","Заказы","Заявки","Склад","Наука"};
    private static final Item[] ICONS={Items.BELL,Items.PLAYER_HEAD,Items.BRICKS,Items.GOLDEN_APPLE,Items.POPPY,
            Items.WRITABLE_BOOK,Items.SHIELD,Items.MAP,Items.IRON_AXE,Items.PAPER,Items.CHEST,Items.ENCHANTING_TABLE};
    private final DeskScreen d;
    private String tab="",prefix="",filter="";
    private boolean typing;
    private int page,pages,ticks;

    HallLedger(DeskScreen desk) { d=desk; }
    void read() {
        var meta=d.v.lines().getFirst().value().split(",");
        if (!tab.equals(meta[0])) {filter="";typing=false;}
        tab=meta[0]; ticks=0;
        if (!office() && d.v.tab()==1 && d.v.lines().size()>1) {
            filter=d.v.lines().get(1).value();
            typing=false;d.scroll=0;
        }
        if (meta.length!=3) return;
        page=Integer.parseInt(meta[1]); pages=Integer.parseInt(meta[2]);
        prefix="";
        if (tab.equals("recipes") || hiring()) for (var c:d.v.choices()) {
            int p=c.id().indexOf(hiring()?tab+":":"craft:");
            if (p>=0) { prefix=c.id().substring(0,p); break; }
        }
    }

    private boolean hiring() {return tab.equals("hire") || tab.equals("free");}
    private boolean office() { return d.mode.equals("ui:office"); }
    private String route(int target) {
        return hiring()?prefix+tab+":"+target:tab.equals("recipes")?prefix+"craft:"+target:"office:"+tab+":"+target;
    }
    void tick() {
        if (++ticks<80 || typing) return;
        ticks=0;
        if (office()) d.send(route(page));
        else if (d.v.tab()==0) d.send("tab:0");
    }
    void back() {
        if (typing || !filter.isBlank()) {search("");return;}
        if (tab.equals("caravan")) d.send("office:stock:0");
        else if (tab.equals("recipes") || hiring()) d.send(prefix+"open");
        else if (office() || d.v.tab()!=0) d.send("tab:0");
        else d.onClose();
    }
    private void search(String value) {
        typing=false;filter=value;d.scroll=0;
        d.send("find:0:"+value);
    }
    boolean key(int key) {
        if (key==256) {back();return true;}
        if (!typing) return false;
        if (key==259 && !filter.isEmpty()) filter=filter.substring(0,filter.length()-1);
        if (key==257 || key==335) search(filter);
        d.scroll=0;
        return true;
    }
    boolean type(char c) {
        if (!typing || Character.isISOControl(c)) return false;
        if (filter.length()<32 && (Character.isLetterOrDigit(c) || " -'".indexOf(c)>=0)) filter+=c;
        d.scroll=0;
        return true;
    }

    private static String destination(int section) {
        return switch(section) {
            case 8 -> "office:queue:0";
            case 9 -> "office:needs:0";
            case 10 -> "office:stock:0";
            case 11 -> "sci:all";
            default -> "tab:"+section;
        };
    }

    void render() {
        if (office() && hiring()) { d.label("Найм",d.w-113,12,76,GOLD);staff();return; }
        if (office() && tab.equals("recipes")) { d.label("Производство",d.w-118,12,86,GOLD);sheet(9,d.w-18); return; }
        int left=d.w<515?97:111;
        int step=Math.min(27,(d.h-39)/SECTIONS.length);
        int selected=!office()?d.v.tab():tab.equals("queue")?8:tab.equals("needs")?9:10;
        d.label(SECTIONS[selected],d.w-123,12,89,GOLD);
        d.box(4,34,left-4,d.h-38,0xff1d312e);
        for (int i=0;i<SECTIONS.length;i++) {
            int y=35+i*step;
            if (i==selected || d.over(5,y,left-6,step-1)) {
                d.box(5,y,left-6,step-1,i==selected?0xff486158:0xff304843);
                d.box(5,y,2,step-1,i==selected?GOLD:DIM);
            }
            d.icon(ICONS[i],10,y+(step-16)/2);
            d.label(SECTIONS[i],31,y+(step-9)/2,left-34,i==selected?GOLD:WHITE);
            var id=destination(i);
            d.hit(5,y,left-6,step-1,()->d.send(id));
        }
        if (office()) sheet(left+5,d.w-left-11);
        else content(left+5,d.w-left-11);
    }

    private void content(int x,int w) {
        boolean residents=d.v.tab()==1;
        var actions=new ArrayList<Choice>();
        var cards=new ArrayList<Choice>();
        for (var c:d.v.choices()) {
            if (residents && c.id().startsWith("card:")) cards.add(c);
            else if (!c.id().startsWith("office:")) actions.add(c);
        }
        int maxActions=Math.max(1,(d.h-72)/21);
        boolean many=actions.size()>maxActions;
        int right=actions.isEmpty()?0:Math.min(149,w/3);
        int width=w-right-(right==0?0:5);
        int y=37;
        if (residents) {
            d.box(x,y,width,20,0xff365049);
            String count=d.v.lines().get(1).label();
            d.label(filter.isEmpty()&&!typing?"По имени · "+count:filter+(typing?"_":""),x+6,y+6,width-78,WHITE);
            d.hit(x,y,width-72,20,()->typing=true);
            d.button(x+width-71,y,49,"Найти",GREEN,true,()->search(filter));
            d.button(x+width-20,y,20,"×",BLUE,true,()->search(""));
            y+=24;
        }
        var lines=d.v.lines();
        List<Integer> shown=new ArrayList<>();
        if (residents) {
            for (int i=0;i<cards.size();i++) shown.add(i);
        } else for (int i=1;i<lines.size();i++) shown.add(i);
        int step=32, height=d.h-y-7;
        int maxRows=height/step;
        d.box(x,y,width,height,PAPER);
        d.scrollLimit(Math.max(shown.size(),many?actions.size()-maxActions+maxRows:0),maxRows,x+width-4,y,height);
        if (shown.isEmpty()) d.label(residents?"Жители не найдены":"Записей пока нет",x+8,y+12,width-16,BROWN);
        int start=Math.min(d.scroll,Math.max(0,shown.size()-maxRows));
        for (int i=start;i<Math.min(start+maxRows,shown.size());i++) {
            int idx=shown.get(i), top=y+(i-start)*step;
            int k=residents?2+idx*2:idx;
            if (k>=lines.size()) continue;
            var line=lines.get(k);
            boolean hover=residents && d.over(x,top,width-5,step);
            d.box(x+1,top+1,width-6,step-1,hover?0xfff5e9c9:i%2==1?SOFT:PAPER);
            String title=text(line.label()), value=text(line.value());
            if (residents) {
                var choice=cards.get(idx);
                d.hit(x,top,width-5,step,()->d.send(choice.id()));
                if (k+1<lines.size()) value+="   ·   "+text(lines.get(k+1).label());
            }
            d.label(title,x+7,top+(value.isBlank()?11:5),width-16,INK);
            if (!value.isBlank()) d.label(value,x+7,top+17,width-16,BROWN);
            if (line.bar()>=0) d.bar(x+7,top+27,width-18,line.bar(),0xffbca881,GREEN);
        }
        if (right==0) return;
        int sx=x+w-right;
        d.label("Действия",sx+3,42,right-6,GOLD);
        int offset=many?Math.clamp(d.scroll,0,actions.size()-maxActions):0;
        for (int i=offset;i<Math.min(actions.size(),offset+maxActions);i++)
            d.action(actions.get(i),sx,57+(i-offset)*21,right,BLUE);
    }

    private void staff() {
        int w=d.w,x=11,h=Math.min(43,(d.h-92)/6);
        boolean free=tab.equals("free");
        d.label(free?"Свободные кандидаты":"Кандидаты",x,41,w-251,GOLD);
        d.button(w-226,35,102,"Все жители",free?BLUE:GREEN,true,()->d.send(prefix+"hire:0"));
        d.button(w-122,35,111,"Без работы",free?GREEN:BLUE,true,()->d.send(prefix+"free:0"));
        int rows=(d.v.lines().size()-1)/2;
        int offset=d.v.choices().getFirst().id().startsWith("page:")?1:0;
        for (int i=0;i<rows;i++) {
            var person=d.v.lines().get(i*2+1);
            var skill=d.v.lines().get(i*2+2);
            int y=58+i*h;
            d.box(x,y,w-22,h-1,i%2==0?PAPER:SOFT);
            d.icon(Items.PLAYER_HEAD,x+6,y+(h-16)/2);
            int col=(w-105)/2;
            d.label(text(person.label()),x+28,y+5,col-x-32,INK);
            d.label(text(person.value()),x+28,y+17,col-x-32,BROWN);
            d.label(text(skill.label())+"   "+skill.value(),col,y+6,w-col-128,INK);
            d.bar(col,y+19,w-col-128,person.bar(),0xffbba983,GREEN);
            d.action(d.v.choices().get(offset+i),w-112,y+(h-19)/2,95,BLUE);
        }
        if (rows==0) d.center("Доступных кандидатов нет",x,90,w-22,DIM);
        int y=d.h-28;
        d.button(x,y,90,"В здание",BLUE,true,()->d.send(prefix+"open"));
        d.label("По уровню навыка",x+102,y+6,w-228,DIM);
        d.button(w-130,y,23,"<",BLUE,page>0,()->d.send(route(page-1)));
        d.center((page+1)+" / "+pages,w-106,y+5,70,WHITE);
        d.button(w-34,y,23,">",BLUE,page+1<pages,()->d.send(route(page+1)));
    }

    private void sheet(int x,int w) {
        boolean queue=tab.equals("queue"), craft=tab.equals("recipes"), need=tab.equals("needs"),cargo=tab.equals("caravan");
        int count=(d.v.lines().size()-1)/2;
        String head=cargo?"Караван   /   Отдельный резерв":queue?"Строительство   /   Приоритет 0–10":need?"Общий запас / нужно для работ":
                craft?"Рецепты   /   Мастерская + склад / цель":"Снабжение   /   Остатки по предметам";
        d.label(head,x+2,41,w-85,GOLD);
        d.button(x+w-78,35,78,"Обновить",BLUE,true,()->d.send(route(page)));
        int h=Math.min(43,(d.h-92)/6);
        for (int i=0;i<count;i++) {
            int y=58+h*i;
            var data=d.v.lines().get(1+i*2);
            var details=d.v.lines().get(2+i*2);
            d.box(x,y,w,h-1,i%2==0?PAPER:SOFT);
            int offset=craft && d.v.choices().getFirst().id().startsWith("page:")?1:0;
            int ci=offset+i*4;
            int buttonWidth=queue?113:craft?157:need || cargo?86:0;
            int col=x+w-buttonWidth-4;
            int available=col-x-31;
            String name;
            if (queue) {
                var kind=ColonyBlockKind.byId(data.label());
                var block=kind==null?null:ColonyBlocks.block(kind);
                if (block!=null) d.icon(block.asItem(),x+5,y+5);
                name=text("#block.colonyloom."+data.label());
            } else {
                var key=ResourceLocation.tryParse(data.value());
                if (key!=null) d.icon(BuiltInRegistries.ITEM.get(key),x+5,y+5);
                name=text(data.label());
            }
            int valueWidth=queue?73:76;
            d.label(name,x+26,y+4,available-valueWidth,INK);
            d.label(queue?details.label():details.label().startsWith("×")?details.label():craft?details.value():details.label(),
                    col-valueWidth,y+4,valueWidth-2,queue || details.value().isBlank()?GREEN:BROWN);
            String note=queue?data.value()+"   ·   "+data.bar()+"%":craft?text(details.label()):need?details.value():"";
            d.label(note,x+26,y+15,available,BROWN);
            if(data.bar()>=0) d.bar(x+26,y+h-5,available,data.bar(),0xffbaaa8c,GREEN);
            int by=y+(h-19)/2;
            if (queue) {
                d.hit(x,y,col-x-3,h-1,()->d.send(d.v.choices().get(ci).id()));
                d.action(d.v.choices().get(ci+1),col,by,19,BLUE);
                d.center(details.value(),col+20,by+5,18,INK);
                d.action(d.v.choices().get(ci+2),col+39,by,19,BLUE);
                d.action(d.v.choices().get(ci+3),col+61,by,52,BLUE);
            } else if (craft) {
                int dx=col;
                for (int b=0;b<4;b++) {
                    int size=b<2?26:49;
                    d.action(d.v.choices().get(ci+b),dx,by,size,BLUE);
                    dx+=size+2;
                }
            } else if (cargo || need && data.bar()<100) d.action(d.v.choices().get(i),col,by,86,GREEN);
            else if (need) d.center("Есть в запасе",col,by+5,86,GREEN);
        }
        if (count==0) {
            d.box(x,58,w,d.h-94,PAPER);
            d.center(queue?"Нет заказов. Выберите здание в каталоге.":need?"Нет заявок на материалы":"Хранилища пусты",x+5,89,w-10,BROWN);
        }
        int y=d.h-28;
        if (craft) d.button(x,y,108,"В мастерскую",BLUE,true,()->d.send(prefix+"open"));
        else if (cargo) {
            d.button(x,y,78,"К складу",BLUE,true,()->d.send("office:stock:0"));
            d.label("До 64 предметов",x+85,y+6,w-194,DIM);
        } else if (tab.equals("stock") && !d.v.choices().isEmpty()) {
            d.action(d.v.choices().getFirst(),x,y,87,BLUE);
            d.label("Отдельный резерв",x+94,y+6,w-203,DIM);
        } else d.label(queue?"Нажмите на заказ для открытия":need?"Запас в сундуках и бочках":"Сундуки и бочки",x+3,y+6,w-109,DIM);
        d.button(x+w-104,y,22,"<",BLUE,page>0,()->d.send(route(page-1)));
        d.center((page+1)+" / "+pages,x+w-81,y+5,57,WHITE);
        d.button(x+w-22,y,22,">",BLUE,page+1<pages,()->d.send(route(page+1)));
    }
}

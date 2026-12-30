package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.ResearchTree;
import colonyloom.minecraft.life.ResearchMap;
import static colonyloom.minecraft.life.ResearchMap.*;
import colonyloom.minecraft.life.ResearchSnapshot;
import colonyloom.minecraft.life.ResearchTree.Node;
import net.minecraft.world.item.*;
import java.util.*;
import static colonyloom.minecraft.life.client.DeskScreen.*;
import static colonyloom.minecraft.life.ResearchTree.ALL;

final class StudyDesk {
    private static final Item[] ICONS={Items.WHEAT,Items.OAK_SAPLING,Items.COD,Items.LEATHER,Items.BREAD,Items.COOKED_CHICKEN,
            Items.MUSHROOM_STEW,Items.IRON_INGOT,Items.BRICK,Items.GLASS,Items.COBBLESTONE,Items.GRAVEL,Items.STONECUTTER,
            Items.RED_DYE,Items.ARROW,Items.COMPOSTER,Items.LIGHT_BLUE_CONCRETE,Items.ANVIL,Items.PISTON,Items.OAK_DOOR,
            Items.GOLDEN_APPLE,Items.EMERALD,Items.WRITABLE_BOOK,Items.IRON_SWORD,Items.BOW,Items.SADDLE,Items.CROSSBOW,Items.SPYGLASS};
    private static final Item[] COST={Items.PAPER,Items.BOOK,Items.LAPIS_LAZULI,Items.GOLD_INGOT,Items.AMETHYST_SHARD};
    private static final String[] JOB={"Учитель","Книжник","Алхимик","Исследователь","Книжник"};
    private final DeskScreen d;
    private final BitSet complete=new BitSet(),paid=new BitSet();
    private final LinkedHashSet<Integer> queue=new LinkedHashSet<>();
    private enum Page { MAP, LIST, QUEUE, SEARCH }
    private Page page=Page.MAP;
    private ResearchSnapshot.Details data;
    private boolean manager,searching,confirmClear,pressed,dragged,confirmRemove,started;
    private int selected=-1,focus=-1,age,xp,level;
    private String prefix="",query="";
    private float zoom=1;
    private double panX,panY,anchorX,anchorY,startX,startY;
    private static final int X=9,Y=89;
    StudyDesk(DeskScreen d) {this.d=d;}
    void read() {
        var control=d.v.choices().stream().filter(c->c.id().endsWith("sci:all")).findFirst().orElseThrow();
        prefix=ResearchSnapshot.route(control.id());
        manager=control.enabled();
        var snapshot=ResearchSnapshot.read(d.v.lines());
        complete.clear();complete.or(snapshot.complete());
        paid.clear();paid.or(snapshot.paid());
        queue.clear();queue.addAll(snapshot.queue());
        data=ResearchSnapshot.details(d.v.lines());
        xp=ResearchTree.xp(complete);level=ResearchTree.level(xp);
        age=0;
        if (!started) {started=true;if (!queue.isEmpty()) focus=queue.getFirst();}
    }
    void tick() {
        if (++age>=50 && !pressed && !searching && !confirmClear && !confirmRemove) {
            age=0;d.send(prefix+"sci:all");
        }
    }
    private void page(Page next) {
        page=next;selected=-1;searching=pressed=confirmClear=confirmRemove=false;d.scroll=0;
        if (next!=Page.SEARCH) query="";
    }
    void back() {
        if (selected>=0 || page!=Page.MAP || searching) page(Page.MAP);
        else d.send(prefix+"back");
    }
    private void select(int n) {page(Page.MAP);selected=n;focus=n;}
    private void branch(int n) {
        page(Page.MAP);focus=-1;panX=0;panY=n*BLOCK;
    }

    boolean type(char c) {
        if (!searching || Character.isISOControl(c)) return false;
        if (query.length()<40) query+=c;
        d.scroll=0;return true;
    }
    boolean key(int key) {
        if (key==256) {back();return true;}
        if (searching) {
            if (key==259 && !query.isEmpty()) {query=query.substring(0,query.length()-1);d.scroll=0;}
            if (key==257 || key==335) searching=false;
            return true;
        }
        if (page!=Page.MAP) return false;
        switch(key) {
            case 262 -> panX+=DX;
            case 263 -> panX-=DX;
            case 264 -> panY+=DY;
            case 265 -> panY-=DY;
            case 266 -> panY-=BLOCK;
            case 267 -> panY+=BLOCK;
            case 268 -> {panX=0;panY=0;}
            case 269 -> panY=HEIGHT;
            case 61,334 -> zoom(1.18,d.w/2d,d.h/2d);
            case 45,333 -> zoom(1/1.18,d.w/2d,d.h/2d);
            default -> {return false;}
        }
        return true;
    }
    private int panel() {return selected>=0?Math.clamp(d.w/3,218,285):0;}
    private int mapW() {return d.w-18-panel()-(selected<0?0:5);}
    private int mapH() {return d.h-Y-39;}
    private float ratio() {return (d.w-18f)/WIDTH*zoom;}
    private boolean inMap(double x,double y) {
        return page==Page.MAP && x>=X && x<X+mapW() && y>=Y && y<Y+mapH();
    }
    private void clampView() {
        panX=Math.clamp(panX,0d,Math.max(0,WIDTH-mapW()/ratio()));
        panY=Math.clamp(panY,0d,Math.max(0,HEIGHT-mapH()/ratio()));
    }
    private int under(double x,double y) {
        return inMap(x,y)?pick((int)(panX+(x-X)/ratio()),(int)(panY+(y-Y)/ratio())):-1;
    }
    boolean press(int x,int y) {
        if (!inMap(x,y)) return false;
        pressed=true;dragged=false;anchorX=x;anchorY=y;startX=panX;startY=panY;
        return true;
    }
    boolean drag(double x,double y) {
        if (!pressed) return false;
        if (Math.abs(x-anchorX)+Math.abs(y-anchorY)>4) dragged=true;
        if (dragged) {
            panX=startX+(anchorX-x)/ratio();panY=startY+(anchorY-y)/ratio();clampView();
        }
        return true;
    }
    boolean release(double x,double y) {
        if (!pressed) return false;
        drag(x,y);pressed=false;
        if (!dragged && inMap(x,y)) {
            int id=under(x,y);
            if (id>=0) select(id==selected?-1:id);
            else if (selected>=0) select(-1);
        }
        return true;
    }
    private void zoom(double factor,double x,double y) {
        double px=(x-X)/ratio(),py=(y-Y)/ratio();
        zoom=(float)Math.clamp(zoom*factor,1d,2.4d);
        panX+=px-(x-X)/ratio();panY+=py-(y-Y)/ratio();clampView();
    }
    boolean wheel(double x,double y,double dx,double dy,boolean ctrl,boolean shift) {
        if (!inMap(x,y)) return false;
        if (ctrl) zoom(Math.pow(1.18,dy),x,y);
        else if (shift) panX-=60*(dy==0?dx:dy);
        else {panY-=dy*DY;panX-=60*dx;}
        clampView();return true;
    }

    private boolean ready(Node n) {return n.needs().stream().allMatch(complete::get);}
    private String state(Node n) {
        if (complete.get(n.id())) return "Изучено";
        if (!queue.isEmpty() && n.id()==queue.getFirst()) return data.paused()?"На паузе":"Первое в очереди";
        if (queue.contains(n.id())) return "В очереди";
        if (!ready(n)) return "Нужны открытия";
        if (level<=n.stage()) return "Нужен уровень "+(n.stage()+1);
        return "Доступно";
    }
    private String issue(Node n) {
        int i=n.stage();
        if (data.facilities()[i]==0) return "Постройте здание";
        if (data.facilities()[i]<0) return "Нужен специалист";
        if (!paid.get(n.id()) && data.stock()[i]<n.quantity()) return "Мало ресурсов";
        return "Здание готово";
    }
    static String duration(int seconds) {
        if (seconds<60) return seconds+" с";
        return seconds/60+" мин"+(seconds%60==0?"":" "+seconds%60+" с");
    }
    private String tip(Node n) {
        var s=new StringBuilder(n.label()).append("\n").append(state(n)).append(" · ").append(n.facility())
                .append("\n").append(n.effect()).append("\nБазовое время · ").append(duration(n.seconds()));
        if (!complete.get(n.id())) {
            s.append("\n").append(paid.get(n.id())?"Оплачено":n.cost()+" × "+n.quantity()).append(" · +").append(ResearchTree.reward(n.id())).append(" опыта");
            for (int id:n.needs()) {
                var other=ALL.get(id);
                s.append("\n").append(complete.get(id)?"✓ ":"• ").append(other.name());
                if (other.discipline()!=n.discipline()) s.append(" · ").append(other.branch());
            }
        }
        return s.toString();
    }

    void render() {
        int w=d.w,h=d.h;
        String next=level==5?xp+" ОП":xp+" / "+ResearchTree.required(level)+" ОП";
        d.label("Ур. "+level+"   "+next,131,11,166,GOLD);
        int start=ResearchTree.required(level-1);
        int score=level==5?100:100*(xp-start)/(ResearchTree.required(level)-start);
        d.bar(300,13,w-464,score,LIGHT,GOLD);
        d.hint(126,5,w-280,21,"Уровень науки поселения\nСкорость исследований  +"+(5*(level-1))+"%\nЗа открытия дают от 10 до 50 опыта. Каждые пять открытий в направлении ускоряют его ещё на 4%.");
        d.label(complete.cardinality()+" / 700",w-126,11,88,MINT);
        d.hint(w-132,5,96,19,"Открыто исследований. Галочка — изучено, плюс — доступно, замок — нужны открытия. Песочные часы — в очереди. Значок +1 — связь с другой ветвью.");
        d.button(9,35,53,"Назад",BLUE,true,this::back);
        d.button(65,35,59,"Древо",page==Page.MAP?GREEN:BLUE,true,()->page(Page.MAP));
        d.button(127,35,56,"Ветви",page==Page.LIST?GREEN:BLUE,true,()->page(Page.LIST));
        d.button(186,35,95,"Очередь  "+queue.size(),page==Page.QUEUE?GREEN:BLUE,true,()->page(Page.QUEUE));
        int end=w-126;
        d.box(285,35,end-285,19,INK);d.border(285,35,end-285,19,searching?GOLD:LIGHT);
        d.label(query.isEmpty()&&!searching?"Поиск по древу":query+(searching?"_":""),291,41,end-297,searching?WHITE:DIM);
        d.hit(285,35,end-285,19,()->{page(Page.SEARCH);searching=true;});
        d.button(end+3,35,22,"−",BLUE,page==Page.MAP && zoom>1,()->zoom(1/1.18,X+mapW()/2d,Y+mapH()/2d));
        d.button(end+28,35,60,Math.round(zoom*100)+"%",BLUE,page==Page.MAP,()->{zoom=1;panX=0;clampView();});
        d.button(end+91,35,26,"+",BLUE,page==Page.MAP && zoom<2.399,()->zoom(1.18,X+mapW()/2d,Y+mapH()/2d));
        switch(page) {
            case MAP -> tree();
            case LIST -> branches();
            default -> results();
        }
        if (queue.isEmpty()) d.label("Колесо — листать    •    Ctrl + колесо — масштаб    •    ЛКМ — выбрать или тянуть",12,h-23,w-115,DIM);
        else {
            var first=ALL.get(queue.getFirst());var line=d.v.lines().get(1);
            d.icon(COST[first.stage()],10,h-29);
            d.label(first.name()+"   "+line.bar()+"%",31,h-31,w-288,GOLD);
            d.label(line.value().isBlank()?"Ожидание":line.value(),31,h-19,w-288,DIM);
            d.bar(w-239,h-26,67,line.bar(),LIGHT,MINT);
            d.hit(10,h-34,w-254,26,()->select(first.id()));
            d.button(w-166,h-31,68,data.paused()?"Пуск":"Пауза",BLUE,manager,
                    ()->d.send(prefix+(data.paused()?"sci:resume":"sci:pause")));
        }
        d.button(w-95,h-31,86,"Обновить",BLUE,true,()->d.send(prefix+"sci:all"));
    }
    private void branches() {
        int rows=(d.h-98)/23;
        d.scrollLimit(28,rows,d.w-10,60,d.h-100);
        for (int i=d.scroll;i<Math.min(28,d.scroll+rows);i++) {
            int id=i*25,y=60+(i-d.scroll)*23;
            int done=complete.get(id,id+25).cardinality();
            d.row(10,y,d.w-25,22,false);
            d.icon(ICONS[i],15,y+3);
            d.label(ALL.get(id).branch(),38,y+7,d.w-220,WHITE);
            d.bar(d.w-175,y+9,95,done*4,LIGHT,MINT);
            d.label(done+" / 25",d.w-70,y+7,49,DIM);
            d.hit(10,y,d.w-25,22,()->branch(id/25));
        }
    }
    private void results() {
        boolean queuePage=page==Page.QUEUE;
        var found=new ArrayList<Integer>();
        if (queuePage) found.addAll(queue);
        else {
            String q=query.toLowerCase(Locale.ROOT).strip().replace('ё','е');
            for (var n:ALL) if ((n.name()+" "+n.effect()+" "+n.branch()+" "+n.facility()).toLowerCase(Locale.ROOT).replace('ё','е').contains(q)
                    || Integer.toString(n.id()+1).equals(q)) found.add(n.id());
        }
        d.label((queuePage?"Очередь":"Найдено")+"   "+found.size(),12,66,d.w-188,GOLD);
        if (queuePage) d.button(d.w-162,60,150,confirmClear?"Подтвердить очистку":"Снять очередь",RED,manager&&!queue.isEmpty(),
                ()->{if (confirmClear) {d.send(prefix+"sci:clear");confirmClear=false;}else confirmClear=true;});
        int rows=(d.h-122)/24;
        d.scrollLimit(found.size(),rows,d.w-10,82,d.h-123);
        for (int i=d.scroll;i<Math.min(found.size(),d.scroll+rows);i++) {
            Node n=ALL.get(found.get(i));int y=82+(i-d.scroll)*24;
            d.box(10,y,d.w-24,22,d.over(10,y,d.w-24,22)?LIGHT:INK);
            d.icon(ICONS[n.discipline()],15,y+3);
            d.label((queuePage?(i+1)+". ":"")+n.name(),36,y+7,d.w-265,WHITE);
            d.label(n.branch(),d.w-220,y+7,111,DIM);
            d.label(state(n),d.w-104,y+7,88,GOLD);
            d.hint(10,y,d.w-24,22,tip(n));d.hit(10,y,d.w-24,22,()->select(n.id()));
        }
    }
    private final ResearchMap.Paper paper=new ResearchMap.Paper() {
        public void fill(int x,int y,int w,int h,int color) {if (w>0 && h>0) d.box(x,y,w,h,color);}
        public void label(String s,int x,int y,int w,int color) {
            String shown=d.f.width(s)<=w?s:d.f.plainSubstrByWidth(s,w-6)+"…";
            d.g.drawString(d.f,shown,x,y,color,false);
        }
        public void icon(int kind,int x,int y) {d.icon(kind<28?ICONS[kind]:COST[kind-28],x,y);}
    };
    private void tree() {
        int wide=mapW(),high=mapH();
        float k=ratio();
        if (focus>=0) {
            var n=ALL.get(focus);
            double centerX=left(n.stage())+CARD_W/2d,centerY=top(n.discipline(),n.track())+CARD_H/2d;
            if (centerX-CARD_W/2d<panX || centerX+CARD_W/2d>panX+wide/k)
                panX=centerX-wide/(2*k);
            if (centerY-CARD_H/2d<panY || centerY+CARD_H/2d>panY+high/k)
                panY=high/k>=BLOCK?n.discipline()*BLOCK:centerY-high/(2*k);
            focus=-1;
        }
        clampView();
        int hover=pressed?-1:under(d.mx,d.my);
        int active=queue.isEmpty() || data.paused() || !d.v.lines().get(1).value().equals("Идёт исследование")?-1:queue.getFirst();
        d.clip(X,Y,wide,high);
        var pose=d.g.pose();pose.pushPose();
        try {
            pose.translate(X-panX*k,Y-panY*k,0);
            pose.scale(k,k,1);
            ResearchMap.paint(paper,(int)panY/BLOCK,(int)(panY+high/k)/BLOCK,complete,queue,active,data.progress(),selected,hover,level);
        } finally {pose.popPose();d.g.disableScissor();}
        if (hover>=0) d.hint(X,Y,wide,high,tip(ALL.get(hover)));
        d.clip(X,59,wide,Y-59);
        for (int i=0;i<5;i++) {
            int l=X+Math.round((float)((i*DX-panX)*k));
            int width=Math.round(k*DX);
            if (l+width<=X || l>=X+wide) continue;
            var n=ALL.get(i);
            boolean unlock=level>i;
            int tier=data.facilities()[i];
            d.box(l,59,width-1,30,unlock?0xff354f45:0xff423f39);
            d.center("Уровень "+(i+1),l+3,63,width-6,unlock?GOLD:0xffffb29d);
            d.center(n.facility(),l+3,76,width-6,tier>0?MINT:WHITE);
            d.hint(l,59,width,30,n.facility()+" · "+JOB[i]+"\n"+(tier==0?"Здание не найдено":tier<0?"Нет специалиста":"Работает · ур. "+tier)
                    +"\n"+n.cost()+" в запасе   "+data.stock()[i]+"\nОткрывается за "+ResearchTree.required(i)+" опыта");
        }
        d.g.disableScissor();
        int sx=X+wide-3;
        d.box(sx,Y,3,high,0x44332f26);
        int thumb=Math.max(9,(int)(high*high/(HEIGHT*k)));
        d.box(sx,Y+(int)((high-thumb)*panY/Math.max(1,HEIGHT-high/k)),3,thumb,0xff48412b);
        if (wide<WIDTH*k-1) {
            int len=(int)(wide*wide/(WIDTH*k));
            d.box(X,Y+high,wide,3,LIGHT);
            d.box(X+(int)((wide-len)*panX/(WIDTH-wide/k)),Y+high,len,3,GOLD);
        }
        if (selected>=0) detail(ALL.get(selected),d.w-9-panel(),panel());
    }

    private void detail(Node n,int x,int w) {
        int bottom=d.h-39,id=n.id(),stage=n.stage();
        int rank=ResearchTree.mastery(complete,n.discipline());
        boolean finished=complete.get(id),inLine=queue.contains(id);
        d.box(x,59,w,bottom-59,PAPER);
        d.box(x,59,w,23,BLUE);
        d.label(n.name(),x+7,66,w-34,WHITE);
        d.hint(x,59,w-25,23,tip(n));
        d.button(x+w-22,61,19,"×",BLUE,true,()->select(-1));
        d.label(state(n)+"   ·   "+duration(n.seconds())+"   ·   +"+ResearchTree.reward(id)+" ОП",x+7,87,w-14,BROWN);
        d.label(n.facility()+"   ·   "+JOB[stage],x+7,100,w-14,INK);
        d.icon(COST[stage],x+5,112);
        d.label(finished || paid.get(id)?"Оплачено":n.cost()+" × "+n.quantity()+"   ·   в запасе "+data.stock()[stage],x+26,116,w-32,INK);
        int tier=data.facilities()[stage];
        int speed=ResearchTree.bonus(complete,n.discipline());
        d.label(finished?"Специализация ветви   "+rank+" / 5":issue(n)+"   ·   "+(tier>0?"ур. "+tier:""),x+7,132,w-14,
                finished || (tier>0 && (paid.get(id) || data.stock()[stage]>=n.quantity()))?GREEN:RED);
        d.label("Скорость исследований   +"+speed+"%",x+7,145,w-14,BROWN);
        if (!finished && paid.get(id)) {
            d.bar(x+7,157,w-46,data.progress()[id],0xffb7a785,GREEN);
            d.label(data.progress()[id]+"%",x+w-34,154,32,GREEN);
        }
        int y=168;
        for (var line:d.f.split(net.minecraft.network.chat.Component.literal(n.effect()),w-14)) {
            if (y>bottom-62) break;
            d.g.drawString(d.f,line,x+7,y,GREEN,false);y+=10;
        }
        d.hint(x,165,w,Math.max(14,y-164),n.effect());
        var following=ResearchTree.NEXT.get(id);
        int count=n.needs().size()+following.size();
        y+=5;
        int rows=Math.max(1,(bottom-29-y)/17);
        d.scrollLimit(count,rows,x+w-5,y,rows*17);
        if (count==0) d.label("Нет связанных открытий",x+7,y+3,w-14,BROWN);
        for (int i=d.scroll;i<Math.min(count,d.scroll+rows);i++) {
            boolean before=i<n.needs().size();
            Node req=ALL.get(before?n.needs().get(i):following.get(i-n.needs().size()));
            int yy=y+17*(i-d.scroll);
            boolean external=req.discipline()!=n.discipline();
            d.box(x+5,yy,w-13,16,d.over(x+5,yy,w-13,16)?WHITE:SOFT);
            d.label((before?"Нужно   ":"Откроет   ")+(external?"↗ ":"")+req.name(),x+8,yy+4,w-19,complete.get(req.id())?GREEN:BROWN);
            d.hint(x+5,yy,w-13,16,(before?"Требуется":"Откроет")+" · "+req.branch()+"\n"+tip(req));
            d.hit(x+5,yy,w-13,16,()->select(req.id()));
        }
        if (inLine) {
            int half=(w-13)/2;
            d.button(x+5,bottom-24,half,"В начало",GREEN,manager && queue.getFirst()!=id,()->d.send(prefix+"sci:first:"+id));
            d.button(x+8+half,bottom-24,half,confirmRemove?"Подтвердить":"Снять",RED,manager,()->{
                if (confirmRemove) {d.send(prefix+"sci:remove:"+id);confirmRemove=false;} else confirmRemove=true;
            });
            d.hint(x+8+half,bottom-24,half,19,"Убрать вместе с зависимыми проектами. Оплата и прогресс сохранятся.");
            return;
        }
        var pending=new LinkedHashSet<Integer>();
        ResearchTree.plan(id,complete,pending); pending.removeAll(queue);
        String action=finished?"Изучено":pending.size()==1?"В очередь":"Добавить цепочку ("+pending.size()+")";
        d.button(x+5,bottom-24,w-10,action,GREEN,manager && !pending.isEmpty(),()->d.send(prefix+"sci:add:"+id));
        if (d.over(x+5,bottom-24,w-10,19) && !finished) {
            int[] cost=new int[5];
            for (int p:pending) if (!paid.get(p)) cost[p%5]+=ALL.get(p).quantity();
            StringBuilder price=new StringBuilder("Включая предварительные открытия. Оплата со склада при старте.");
            for (int i=0;i<5;i++) if (cost[i]>0) price.append("\n").append(ALL.get(i).cost()).append(" × ").append(cost[i]);
            d.hint(x+5,bottom-24,w-10,19,manager?price.toString():"Нужны права управляющего");
        }
    }
}

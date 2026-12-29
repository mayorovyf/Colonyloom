package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.ResearchTree;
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
    private boolean manager,searching,queuePage,confirmClear;
    private int selected=-1;
    private String prefix="",query="";
    StudyDesk(DeskScreen d) {this.d=d;}
    void read() {
        var control=d.v.choices().stream().filter(c->c.id().endsWith("sci:all")).findFirst().orElseThrow();
        prefix=ResearchSnapshot.route(control.id());
        manager=control.enabled();
        var snapshot=ResearchSnapshot.read(d.v.lines());
        complete.clear();complete.or(snapshot.complete());
        paid.clear();paid.or(snapshot.paid());
        queue.clear();queue.addAll(snapshot.queue());
        confirmClear=false;
    }
    void back() {
        if (selected>=0) select(-1);
        else if (queuePage || !query.isEmpty() || searching) home();
        else d.send(prefix+"back");
    }
    private void home() {select(-1);query="";queuePage=false;}
    private void select(int n) {selected=n;searching=false;d.scroll=0;confirmClear=false;}
    boolean type(char c) {
        if (!searching || Character.isISOControl(c)) return false;
        if (query.length()<40) query+=c;
        d.scroll=0;return true;
    }
    boolean key(int key) {
        if (key==256) {back();return true;}
        if (!searching) return false;
        if (key==259 && !query.isEmpty()) {query=query.substring(0,query.length()-1);d.scroll=0;}
        if (key==257) searching=false;
        return true;
    }
    private boolean ready(Node n) {return n.needs().stream().allMatch(complete::get);}
    private String state(Node n) {return complete.get(n.id())?"Изучено":queue.contains(n.id())?"В очереди":ready(n)?"Доступно":"Нужны открытия";}
    private String tip(Node n) {return n.label()+"\n"+state(n)+" · "+n.facility()+"\n"+n.effect();}
    void render() {
        int w=d.w,h=d.h;
        d.label(complete.cardinality()+" / 700",w-119,10,84,MINT);
        d.bar(w-119,21,80,complete.cardinality()/7,LIGHT,MINT);
        d.button(10,36,64,"Назад",BLUE,true,this::back);
        d.button(77,36,98,"Направления",selected<0 && !queuePage && query.isEmpty()?GREEN:BLUE,true,this::home);
        d.button(178,36,97,"Очередь ("+queue.size()+")",queuePage && selected<0?GREEN:BLUE,true,()->{home();queuePage=true;});
        d.box(279,36,w-316,19,INK);d.border(279,36,w-316,19,searching?GOLD:LIGHT);
        d.label(query.isEmpty()&&!searching?"Поиск":query+(searching?"_":""),284,42,w-326,searching?WHITE:DIM);
        d.hit(279,36,w-316,19,()->{select(-1);queuePage=false;searching=true;});
        d.button(w-34,36,24,"×",BLUE,true,this::home);
        if (selected>=0) tree(); else if (queuePage || !query.isBlank()) results(); else branches();
        if (queue.isEmpty()) d.label("Очередь пуста",12,h-23,w-115,DIM);
        else {
            var first=ALL.get(queue.getFirst());var line=d.v.lines().get(1);
            d.icon(COST[first.stage()],10,h-29);
            d.label(first.name()+"   "+line.bar()+"%",31,h-31,w-218,GOLD);
            d.label(line.value().isBlank()?"Ожидание":line.value(),31,h-19,w-218,DIM);
            d.bar(w-180,h-26,74,line.bar(),LIGHT,MINT);
            d.hit(10,h-34,w-115,26,()->select(first.id()));
        }
        d.button(w-97,h-31,87,"Обновить",BLUE,true,()->d.send(prefix+"sci:all"));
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
            d.hit(10,y,d.w-25,22,()->select(Math.min(id+24,complete.nextClearBit(id))));
        }
    }
    private void results() {
        var found=new ArrayList<Integer>();
        if (queuePage) found.addAll(queue);
        else {
            String q=query.toLowerCase(Locale.ROOT).strip();
            for (var n:ALL) if ((n.name()+" "+n.effect()+" "+n.branch()+" "+n.facility()).toLowerCase(Locale.ROOT).contains(q)
                    || Integer.toString(n.id()+1).equals(q)) found.add(n.id());
        }
        d.label((queuePage?"Очередь":"Найдено")+"   "+found.size(),12,66,d.w-188,GOLD);
        if (queuePage) d.button(d.w-162,60,150,confirmClear?"Подтвердить очистку":"Снять очередь",RED,manager&&!queue.isEmpty(),
                ()->{if (confirmClear) d.send(prefix+"sci:clear");else confirmClear=true;});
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
    private void tree() {
        Node node=ALL.get(selected);
        int start=node.discipline()*25,mid=d.w*58/100,pw=d.w-mid-10;
        int cw=(mid-18)/5,rh=(d.h-148)/5;
        d.icon(ICONS[node.discipline()],12,61);
        d.label(node.branch(),34,66,mid-49,WHITE);
        for (int i=0;i<5;i++) {
            int x=10+cw*i,id=start+node.track()*5+i;
            d.button(x,82,cw-2,List.of("I","II","III","IV","V").get(i),BLUE,node.stage()!=i,()->select(id));
            d.hint(x,82,cw-2,19,ALL.get(id).facility());
        }
        for (int track=0;track<5;track++) {
            Node n=ALL.get(start+5*track+node.stage());
            int y=106+rh*track;
            d.row(10,y,mid-17,rh-1,n.id()==selected);
            d.label(n.name(),16,y+(rh-9)/2,mid-126,WHITE);
            d.label(state(n),mid-104,y+(rh-9)/2,90,complete.get(n.id())?MINT:DIM);
            d.hint(10,y,mid-17,rh-1,tip(n));
            d.hit(10,y,mid-17,rh-1,()->select(n.id()));
        }
        detail(node,mid,pw);
    }
    private void detail(Node n,int x,int w) {
        int bottom=d.h-39;
        d.box(x,60,w,bottom-60,PAPER);
        d.box(x,60,w,22,LIGHT);
        d.label(n.name(),x+6,67,w-13,WHITE);
        d.hint(x,60,w,22,tip(n));
        d.label(state(n)+"   "+n.seconds()+" с",x+7,87,w-14,BROWN);
        d.label(n.facility()+"   "+JOB[n.stage()],x+7,100,w-14,INK);
        d.icon(COST[n.stage()],x+5,111);
        d.label(complete.get(n.id()) || paid.get(n.id())?"Оплачено":n.cost()+" × "+n.quantity(),x+26,116,w-32,INK);
        int y=132;
        for (var line:d.f.split(net.minecraft.network.chat.Component.literal(n.effect()),w-14)) {
            if (y>bottom-81) break;
            d.g.drawString(d.f,line,x+7,y,GREEN,false);y+=10;
        }
        d.hint(x,129,w,Math.max(14,y-128),n.effect());
        var following=ResearchTree.NEXT.get(n.id());
        int count=n.needs().size()+following.size();
        y+=4;
        int rows=Math.max(1,(bottom-28-y)/16);
        d.scrollLimit(count,rows,x+w-5,y,rows*16);
        if (count==0) d.label("Нет связанных открытий",x+7,y+3,w-14,BROWN);
        for (int i=d.scroll;i<Math.min(count,d.scroll+rows);i++) {
            boolean before=i<n.needs().size();
            Node req=ALL.get(before?n.needs().get(i):following.get(i-n.needs().size()));
            int yy=y+16*(i-d.scroll);
            d.box(x+5,yy,w-13,15,d.over(x+5,yy,w-13,15)?WHITE:SOFT);
            d.label((before? "Требуется  ":"Откроет  ")+req.name(),x+8,yy+4,w-19,complete.get(req.id())?GREEN:BROWN);
            d.hint(x+5,yy,w-13,15,(before?"Требуется":"Откроет")+" · "+req.branch()+"\n"+tip(req));
            d.hit(x+5,yy,w-13,15,()->select(req.id()));
        }
        var pending=new LinkedHashSet<Integer>();
        ResearchTree.plan(n.id(),complete,pending); pending.removeAll(queue);
        String action=pending.isEmpty()?state(n):pending.size()==1?"Изучить":"В очередь ("+pending.size()+")";
        d.button(x+5,bottom-24,w-10,action,GREEN,manager&&!pending.isEmpty(),()->d.send(prefix+"sci:add:"+n.id()));
        if (d.over(x+5,bottom-24,w-10,19)) {
            int[] cost=new int[5];
            for (int id:pending) if (!paid.get(id)) cost[id%5]+=ALL.get(id).quantity();
            StringBuilder price=new StringBuilder("Включая предварительные открытия. Оплата со склада при старте.");
            for (int i=0;i<5;i++) if (cost[i]>0) price.append("\n").append(ALL.get(i).cost()).append(" × ").append(cost[i]);
            d.hint(x+5,bottom-24,w-10,19,manager?price.toString():"Нужны права управляющего");
        }
    }
}
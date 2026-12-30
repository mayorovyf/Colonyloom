package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.life.net.LifePayloads;
import colonyloom.minecraft.life.net.LifePayloads.Choice;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

final class Science extends SavedData {
    static final List<ColonyBlockKind> CAMPUS=List.of(SCHOOL,LIBRARY,LABORATORY,UNIVERSITY,INSTITUTE);
    private static final List<Item> COST=List.of(Items.PAPER,Items.BOOK,Items.LAPIS_LAZULI,Items.GOLD_INGOT,Items.AMETHYST_SHARD);
    static final int HOMES=19, MEDICINE=20, TRADE=21, FOREIGN=22, FOOT=23, BOW=24, HORSE=25, SIEGE=26, METHOD=27;
    // One allowance per profession and colony, even if a workshop is replaced.
    static final List<Item> SUPPLIES=List.of(Items.BONE_MEAL,Items.OAK_SAPLING,Items.STRING,Items.WHEAT,
            Items.WHEAT,Items.CARROT,Items.POTATO,Items.COAL,Items.CLAY_BALL,Items.SAND,Items.GRAVEL,
            Items.FLINT,Items.COBBLESTONE,Items.WHITE_DYE,Items.FEATHER,Items.BONE_MEAL,Items.SAND,
            Items.IRON_NUGGET,Items.REDSTONE);
    static final class Book {
        private final long[] nextSupply=new long[19];
        int notes;
        int supply(int branch,long now) {
            if (branch<0 || branch>=nextSupply.length || now<nextSupply[branch]) return 0;
            int amount=rank(branch,3);
            if (amount>0) nextSupply[branch]=now+24000;
            return amount;
        }
        boolean recordNotes(int branch,int roll) {
            if (notes>=30 || branch<0 || branch>=19 || roll>=5*rank(branch,4)) return false;
            notes=Math.min(30,notes+5);
            return true;
        }
        int spendNotes() {
            if (notes<=0 || paused || queue.isEmpty()) return 0;
            notes--;
            return 100;
        }
        final BitSet complete=new BitSet();
        final LinkedHashSet<Integer> queue=new LinkedHashSet<>();
        final int[] progress=new int[ResearchTree.SIZE];
        String status="";
        boolean paused;
        final int[] facilities=new int[5];
        void prioritize(int id) {
            if (complete.get(id)) return;
            var order=new LinkedHashSet<Integer>();
            ResearchTree.plan(id,complete,order);
            order.addAll(queue);
            queue.clear();queue.addAll(order);status="";
        }
        int remove(int id) {
            if (!queue.contains(id)) return 0;
            BitSet dropped=new BitSet();
            for (int next:queue) if (next==id || ResearchTree.ALL.get(next).needs().stream().anyMatch(dropped::get)) dropped.set(next);
            queue.removeIf(dropped::get);
            status="";
            if (queue.isEmpty()) paused=false;
            return dropped.cardinality();
        }
        void updateFacilities(ServerLevel level,List<ColonyBlockEntity> huts,Set<BlockPos> staffed) {
            Arrays.fill(facilities,0);
            for (var h:huts) {
                if (h.stage()!=ColonyBlockEntity.teen_pro_YT_DONE || !level.isPositionEntityTicking(h.getBlockPos())) continue;
                var type=ColonySites.kind(h.getBlockState());
                int stage=type==null?-1:CAMPUS.indexOf(type);
                if (stage<0) continue;
                if (staffed.contains(h.getBlockPos())) facilities[stage]=Math.max(h.tier(),facilities[stage]);
                else if (facilities[stage]==0) facilities[stage]=-1;
            }
        }
        int rank(int discipline,int track) {
            int start=discipline*25+track*5;
            return Math.min(5,complete.nextClearBit(start)-start);
        }
        CompoundTag write() {
            var n=new CompoundTag();
            n.putBoolean("Paused",paused);
            n.putLongArray("DailySupplies",nextSupply);
            n.putInt("WorkNotes",notes);
            n.putLongArray("finished",complete.toLongArray());
            n.putIntArray("queue",queue.stream().mapToInt(Integer::intValue).toArray());
            n.putIntArray("invested",progress);
            return n;
        }
        static Book read(CompoundTag n) {
            var b=new Book();
            var dates=n.getLongArray("DailySupplies");
            System.arraycopy(dates,0,b.nextSupply,0,Math.min(dates.length,b.nextSupply.length));
            b.notes=Math.clamp(n.getInt("WorkNotes"),0,30);
            b.complete.or(BitSet.valueOf(n.getLongArray("finished")).get(0,ResearchTree.SIZE));
            var p=n.getIntArray("invested");
            for (int i=0;i<Math.min(p.length,b.progress.length);i++) b.progress[i]=Math.max(0,p[i]);
            for (int id:n.getIntArray("queue")) if (id>=0 && id<ResearchTree.SIZE) ResearchTree.plan(id,b.complete,b.queue);
            b.paused=!b.queue.isEmpty() && n.getBoolean("Paused");
            return b;
        }
        boolean advance(int id,int work) {
            var node=ResearchTree.ALL.get(id);
            if (paused || work<=0 || complete.get(id) || !node.needs().stream().allMatch(complete::get)) return false;
            progress[id]+=work;
            if (progress[id]<node.seconds()*100) return false;
            complete.set(id); queue.remove(id); progress[id]=0;
            return true;
        }
    }
    private final Map<UUID,Book> books=new HashMap<>();
    private static Science load(CompoundTag data,HolderLookup.Provider provider) {
        Science s=new Science();
        for (String key:data.getAllKeys()) {
            if (key.length()==36) s.books.put(UUID.fromString(key),Book.read(data.getCompound(key)));
        }
        return s;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        books.forEach((id,b)->tag.put(id.toString(),b.write())); return tag;
    }
    static Science of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Science::new,Science::load,null),"colonyloom_science");
    }
    Book book(UUID id) { return books.computeIfAbsent(id,k->new Book()); }
    static int rank(ServerLevel l,UUID id,int d,int t) { return of(l).book(id).rank(d,t); }
    static int branch(ColonyBlockKind kind) {
        return switch(kind) {
            case FARMER,PLANTATION -> 0; case LUMBERJACK -> 1; case FISHERMAN -> 2;
            case SHEPHERD,COWBOY,SWINEHERD,CHICKEN_HERDER,RABBIT_HUTCH,STABLE -> 3;
            case BAKER -> 4; case COOK -> 5; case KITCHEN -> 6; case SMELTERY -> 7;
            case STONE_SMELTERY -> 8; case GLASSBLOWER -> 9; case CRUSHER -> 10; case SIFTER -> 11;
            case STONEMASON -> 12; case DYER -> 13; case FLETCHER -> 14; case COMPOSTER -> 15;
            case CONCRETE_MIXER -> 16; case BLACKSMITH -> 17; case MECHANIC -> 18;
            default -> -1;
        };
    }

    void tick(MinecraftLifeService s,ServerLevel l,UUID id,List<ColonyBlockEntity> huts,Set<BlockPos> staffed,boolean doctor,List<LivingEntity> people) {
        Book b=book(id);
        b.updateFacilities(l,huts,staffed);
        if (b.rank(MEDICINE,0)>0 && l.getGameTime()%(400-40*b.rank(MEDICINE,3))<20) {
            for (var h:huts) if (ColonySites.kind(h.getBlockState())==INFIRMARY && h.stage()==ColonyBlockEntity.teen_pro_YT_DONE && doctor) {
                int left=1+b.rank(MEDICINE,2);
                for (var u:people) if (u.getHealth()<u.getMaxHealth() && u.blockPosition().closerThan(h.getBlockPos(),6+2*b.rank(MEDICINE,1))) {
                    u.heal(0.5f*b.rank(MEDICINE,0)); if (--left<=0) break;
                }
                break;
            }
        }
        if (b.queue.isEmpty() && l.getGameTime()%200<20 && Campaign.npc(s,s.registry().colony(id)) && s.sites().settings().mayor()) {
            int[] priorities={19,23,26,0,24,27,1,20,21,25,4,22,17,18,3,2,5,6,7,8,9,10,11,12,13,14,15,16};
            var stock=Frontier.stores(s,l,id);
            for (int stage=0;stage<5 && b.queue.isEmpty();stage++) {
                var place=CAMPUS.get(stage);
                if (huts.stream().noneMatch(h -> ColonySites.kind(h.getBlockState())==place && staffed.contains(h.getBlockPos()))) continue;
                Item item=COST.get(stage);
                int have=ColonyStock.count(stock,i->i.is(item));
                if (have==0) continue;
                for (int d:priorities) {
                    int n=d*25+stage;
                    if (b.complete.get(n)) continue;
                    var project=ResearchTree.ALL.get(n);
                    if (project.quantity()<=have && project.needs().stream().allMatch(b.complete::get)) { b.queue.add(n); setDirty(); break; }
                }
            }
        }
        if (b.queue.isEmpty()) { b.status=""; return; }
        if (b.paused) {b.status="На паузе";return;}
        int n=b.queue.getFirst();
        var node=ResearchTree.ALL.get(n);
        int tier=b.facilities[node.stage()];
        if (tier==0) { b.status="Нужно здание · "+node.facility(); return; }
        if (tier<0) { b.status="Нужен специалист · "+node.facility(); return; }
        if (ResearchTree.xp(b.complete)<ResearchTree.required(node.stage())) {
            b.status="Требуется уровень науки "+(node.stage()+1);return;
        }
        if (!node.needs().stream().allMatch(b.complete::get)) { b.status="Нет предыдущего открытия"; return; }
        if (b.progress[n]==0 && !ColonyStock.take(Frontier.stores(s,l,id),List.of(ColonyStock.Need.of(COST.get(node.stage()),node.quantity())))) {
            b.status="На складе нужен ресурс · "+node.cost()+" × "+node.quantity(); return;
        }
        b.status="Идёт исследование";
        int extra=b.spendNotes();
        if (extra>0) b.status="Используем записи мастеров · осталось "+b.notes+" с";
        if (b.advance(n,100+extra+20*(tier-1)+10*b.rank(METHOD,node.stage())+ResearchTree.bonus(b.complete,node.discipline()))) {
            b.status="Открыто · "+node.name();
            s.life().record(id,s.gameTime(),colonyloom.core.life.state.Journal.Category.EVENT,RichText.literal(b.status),null);
        }
        setDirty();
    }

    static LifePayloads.Building screen(MinecraftLifeService service,ServerLevel level,BlockPos pos,UUID id,String action,boolean manager) {
        var science=of(level);
        var b=science.book(id);
        var lines=new ArrayList<Line>();
        var buttons=new ArrayList<Choice>();
        String[] parts=action.split(":");
        int selected=-1;
        if (parts.length==3) try { selected=Integer.parseInt(parts[2]); } catch (NumberFormatException ignored) {}
        String note="";
        String op=parts.length<2?"all":parts[1];
        if (selected>=0 && selected<ResearchTree.SIZE && manager && op.equals("add")) {
            int before=b.queue.size();
            ResearchTree.plan(selected,b.complete,b.queue);
            if (before!=b.queue.size()) { if (before==0) b.status=""; science.setDirty(); note="Добавлено в очередь · "+(b.queue.size()-before); }
            op="node";
        }
        if (manager && selected>=0 && selected<ResearchTree.SIZE && b.queue.contains(selected)) {
            if (op.equals("first")) {b.prioritize(selected);science.setDirty();note="Цепочка перенесена в начало";}
            if (op.equals("remove")) {note="Снято из очереди · "+b.remove(selected);science.setDirty();}
        }
        if (manager && !b.queue.isEmpty() && (op.equals("pause") || op.equals("resume"))) {
            b.paused=op.equals("pause");b.status="";science.setDirty();
        }
        if (manager && op.equals("clear")) {
            b.paused=false;
            b.queue.clear(); b.status=""; science.setDirty(); note="Очередь снята, прогресс сохранён"; op="all";
        }
        lines.addAll(ResearchSnapshot.encode(b.complete,b.progress,b.queue,b.paused?"На паузе":b.status));
        var stores=Frontier.stores(service,level,id);
        int[] stock=new int[5];
        for (int i=0;i<5;i++) {
            var reagent=COST.get(i);
            stock[i]=ColonyStock.count(stores,s->s.is(reagent));
        }
        lines.addAll(ResearchSnapshot.details(b.paused,b.progress,b.facilities,stock));
        buttons.add(new Choice("sci:all","Обновить",manager));
        buttons.add(new Choice("back","Назад",true));
        return new LifePayloads.Building(pos.asLong(),"Исследования","Дерево знаний",lines,buttons,note);
    }
}

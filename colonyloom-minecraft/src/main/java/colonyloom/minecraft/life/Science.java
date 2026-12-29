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
    static final class Book {
        final BitSet complete=new BitSet();
        final LinkedHashSet<Integer> queue=new LinkedHashSet<>();
        final int[] progress=new int[ResearchTree.SIZE];
        String status="";
        int rank(int discipline,int track) {
            int start=discipline*25+track*5;
            return Math.min(5,complete.nextClearBit(start)-start);
        }
        CompoundTag write() {
            var n=new CompoundTag();
            n.putLongArray("finished",complete.toLongArray());
            n.putIntArray("queue",queue.stream().mapToInt(Integer::intValue).toArray());
            n.putIntArray("invested",progress);
            return n;
        }
        static Book read(CompoundTag n) {
            var b=new Book();
            b.complete.or(BitSet.valueOf(n.getLongArray("finished")).get(0,ResearchTree.SIZE));
            var p=n.getIntArray("invested");
            for (int i=0;i<Math.min(p.length,b.progress.length);i++) b.progress[i]=Math.max(0,p[i]);
            for (int id:n.getIntArray("queue")) if (id>=0 && id<ResearchTree.SIZE) ResearchTree.plan(id,b.complete,b.queue);
            return b;
        }
        boolean advance(int id,int work) {
            var node=ResearchTree.ALL.get(id);
            if (complete.get(id) || !node.needs().stream().allMatch(complete::get)) return false;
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
            case FARMER -> 0; case LUMBERJACK -> 1; case FISHERMAN -> 2;
            case SHEPHERD,COWBOY,SWINEHERD,CHICKEN_HERDER,RABBIT_HUTCH -> 3;
            case BAKER -> 4; case COOK -> 5; case KITCHEN -> 6; case SMELTERY -> 7;
            case STONE_SMELTERY -> 8; case GLASSBLOWER -> 9; case CRUSHER -> 10; case SIFTER -> 11;
            case STONEMASON -> 12; case DYER -> 13; case FLETCHER -> 14; case COMPOSTER -> 15;
            case CONCRETE_MIXER -> 16; case BLACKSMITH -> 17; case MECHANIC -> 18;
            default -> -1;
        };
    }

    void tick(MinecraftLifeService s,ServerLevel l,UUID id,List<ColonyBlockEntity> huts,Map<String,LivingEntity> workers,List<LivingEntity> people) {
        Book b=book(id);
        if (b.rank(MEDICINE,0)>0 && l.getGameTime()%(400-40*b.rank(MEDICINE,3))<20) {
            for (var h:huts) if (ColonySites.kind(h.getBlockState())==INFIRMARY && h.stage()==ColonyBlockEntity.teen_pro_YT_DONE && workers.containsKey(INFIRMARY.profession())) {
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
                if (!workers.containsKey(place.profession()) || huts.stream().noneMatch(h -> ColonySites.kind(h.getBlockState())==place && h.stage()==ColonyBlockEntity.teen_pro_YT_DONE)) continue;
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
        int n=b.queue.getFirst();
        var node=ResearchTree.ALL.get(n);
        var place=CAMPUS.get(node.stage());
        int tier=0;
        for (var h:huts) if (ColonySites.kind(h.getBlockState())==place && h.stage()==ColonyBlockEntity.teen_pro_YT_DONE
                && l.isPositionEntityTicking(h.getBlockPos())) tier=Math.max(tier,h.tier());
        if (tier==0) { b.status="Нужно здание · "+node.facility(); return; }
        var worker=workers.get(place.profession());
        if (worker==null || !l.isPositionEntityTicking(worker.blockPosition()) || s.campaign().deployed(worker.getUUID())) {
            b.status="Нужен специалист · "+node.facility(); return;
        }
        if (!node.needs().stream().allMatch(b.complete::get)) { b.status="Нет предыдущего открытия"; return; }
        if (b.progress[n]==0 && !ColonyStock.take(Frontier.stores(s,l,id),List.of(ColonyStock.Need.of(COST.get(node.stage()),node.quantity())))) {
            b.status="На складе нужен ресурс · "+node.cost()+" × "+node.quantity(); return;
        }
        b.status="Идёт исследование";
        if (b.advance(n,100+20*(tier-1)+10*b.rank(METHOD,node.stage()))) {
            b.status="Открыто · "+node.name();
            s.life().record(id,s.gameTime(),colonyloom.core.life.state.Journal.Category.EVENT,RichText.literal(b.status),null);
        }
        setDirty();
    }

    static LifePayloads.Building screen(ServerLevel level,BlockPos pos,UUID id,String action,boolean manager) {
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
            if (before!=b.queue.size()) { science.setDirty(); note="Добавлено в очередь · "+(b.queue.size()-before); }
            op="node";
        }
        if (manager && op.equals("clear")) {
            b.queue.clear(); b.status=""; science.setDirty(); note="Очередь снята, прогресс сохранён"; op="all";
        }
        lines.addAll(ResearchSnapshot.encode(b.complete,b.progress,b.queue,b.status));
        buttons.add(new Choice("sci:all","Обновить",manager));
        buttons.add(new Choice("back","Назад",true));
        return new LifePayloads.Building(pos.asLong(),"Исследования","Дерево знаний",lines,buttons,note);
    }
}

package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.Campaign.Town;
import colonyloom.minecraft.life.net.LifePayloads.Choice;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

final class Realms extends SavedData {
    record Panel(List<Line> lines,List<Choice> choices,String notice) {}
    private final CompoundTag data;
    private final Map<UUID,UUID> unitOwners=new HashMap<>();
    UUID unitColony(CitizenEntity u) { return unitOwners.get(u.getUUID()); }
    private final Map<UUID,String> jobs=new HashMap<>();
    private Realms(CompoundTag tag) { data=tag; }
    static Realms of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(()->new Realms(new CompoundTag()),
                (tag,provider)->new Realms(tag),null), "colonyloom_realms");
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) { return tag.merge(data); }

    CompoundTag state(Town t) {
        return state(t.id());
    }
    CompoundTag state(UUID id) {
        String k=id.toString();
        if (!data.contains(k)) { data.put(k,new CompoundTag()); setDirty(); }
        return data.getCompound(k);
    }
    private static String key(String s) { return RichText.key("realm."+s); }
    private static UUID owner(Town t) { return t.realm(); }
    private static String pair(Town a,Town b) {
        return "p"+(a.id().compareTo(b.id())<0?a.id()+":"+b.id():b.id()+":"+a.id());
    }
    private CompoundTag relation(Town a,Town b) {
        String k=pair(a,b);
        Town first=a.id().compareTo(b.id())<0?a:b;
        Town second=first==a?b:a;
        var r=data.getCompound(k);
        if (!r.hasUUID("a") || !r.hasUUID("b") || !owner(first).equals(r.getUUID("a")) || !owner(second).equals(r.getUUID("b"))) {
            r=new CompoundTag(); r.putUUID("a",owner(first)); r.putUUID("b",owner(second)); data.put(k,r); setDirty();
        }
        return r;
    }
    static int reputation(int old,int delta) { return Math.clamp(old+delta,-100,100); }
    static int tax(int stock,int percent) { return Math.min(16,Math.max(0,stock-8)*Math.clamp(percent,0,30)/100); }
    private void change(CompoundTag r,int delta) { r.putInt("rep",reputation(r.getInt("rep"),delta)); setDirty(); }
    boolean protectedPair(Town a,Town b) {
        if (a.id().equals(b.id()) || owner(a).equals(owner(b))) return true;
        var r=relation(a,b);
        return r.getBoolean("ally") || r.getBoolean("trade");
    }
    static int tech(Town town,int branch,int track) { return Science.rank((ServerLevel)town.hall().getLevel(),town.id(),branch,track); }
    void declare(Town a,Town b) { var r=relation(a,b); r.remove("offer"); change(r,-25+2*tech(a,Science.FOREIGN,4)); }
    void conquer(Town a,Town b) {
        var t=state(b);
        t.remove("tax"); t.remove("due"); t.remove("paid");
        t.remove("commander"); t.remove("vassal"); t.remove("lord");
        t.putBoolean("province",true); setDirty();
    }
    int formation(Town t) { return state(t).getInt("shape"); }
    String role(CitizenEntity unit) { return jobs.getOrDefault(unit.getUUID(),"sword"); }
    CitizenEntity leader(Town t) {
        var tag=state(t);
        if (tag.hasUUID("commander")) for (var u:t.units()) if (u.citizenId().equals(tag.getUUID("commander"))) return u;
        return t.units().isEmpty()?null:t.units().getFirst();
    }
    private UUID capital(Town a) {
        String k="c"+owner(a);
        return data.hasUUID(k)?data.getUUID(k):a.id();
    }
    private void ensureCapital(Town a,MinecraftLifeService s) {
        var c=ColonyFounding.find(s.registry(),capital(a));
        String k="c"+owner(a);
        if (!data.hasUUID(k) || c==null || !owner(a).equals(c.ownerId())) {
            UUID parent=a.colony().ownerId();
            data.putUUID(k,ColonyFounding.find(s.registry(),parent)==null?a.id():parent); setDirty();
        }
    }

    void tick(MinecraftLifeService s,ServerLevel level,Map<UUID,Town> map) {
        jobs.clear(); unitOwners.clear();
        long now=level.getGameTime();
        for (var a:map.values()) {
            ensureCapital(a,s);
            s.minds().defenses(level,a,now);
            for (var unit:a.units()) {
                var citizen=s.registry().findCitizen(unit.citizenId()).orElse(null);
                if (citizen==null) continue;
                unitOwners.put(unit.getUUID(),a.id());
                String p=citizen.professionId();
                jobs.put(unit.getUUID(),ARCHERY.profession().equals(p)?"archer":GATEHOUSE.profession().equals(p)?"spear":
                        COMBAT_ACADEMY.profession().equals(p)?"knight":"sword");
            }
            if (now%200>=20) continue;
            var t=state(a);
            var cap=map.get(capital(a));
            if (Campaign.npc(s,a.colony()) && cap==a && !t.contains("tax")) { t.putInt("tax",10); setDirty(); }
            if (cap!=null && cap!=a && owner(cap).equals(owner(a)) && now>=t.getLong("due")) {
                int rate=state(cap).getInt("tax");
                var src=Frontier.stores(s,level,a.id());
                int amount=Math.min(16+2*tech(cap,Science.TRADE,2),Math.max(0,ColonyStock.count(src,i->i.is(Items.BREAD))-8)*Math.clamp(rate,0,30)/100);
                if (amount>0) {
                    var dest=Frontier.stores(s,level,cap.id());
                    int paid=ColonyStock.move(disjoint(src,dest),dest,i->i.is(Items.BREAD),amount);
                    if (paid>0) { t.putLong("due",now+24000-1200*tech(cap,Science.TRADE,3)); t.putInt("paid",paid); setDirty(); }
                }
            }
            for (var b:map.values()) {
                if (a.id().compareTo(b.id())>=0 || !data.contains(pair(a,b))) continue;
                var r=relation(a,b);
                if (!r.getBoolean("trade") || now<r.getLong("next")) continue;
                Town seller=a.id().equals(r.getUUID("seller"))?a:b;
                Town buyer=seller==a?b:a;
                var left=Frontier.stores(s,level,seller.id());
                var right=Frontier.stores(s,level,buyer.id());
                int discount=tech(seller,Science.TRADE,1);
                int price=discount>0 && level.random.nextInt(10)<discount?3:4;
                if (exchange(disjoint(left,right),disjoint(right,left),price)) {
                    if (seller.hall().mayor()!=null) s.minds().trade(seller.hall().mayor());
                    if (buyer.hall().mayor()!=null) s.minds().trade(buyer.hall().mayor());
                    var broker=seller.hall().mayor()==null?null:s.life().state(seller.hall().mayor());
                    int experience=broker==null?0:broker.experience().level(colonyloom.core.life.state.SkillTree.TRADE);
                    r.putLong("next",now+12000-50L*experience-1200*Math.max(tech(seller,Science.TRADE,0),tech(buyer,Science.TRADE,0))); change(r,5+Math.max(tech(seller,Science.TRADE,4),tech(buyer,Science.TRADE,4)));
                }
            }
        }
    }
    private static List<ColonyStock.Store> disjoint(List<ColonyStock.Store> a,List<ColonyStock.Store> b) {
        return a.stream().filter(x->b.stream().noneMatch(y->x.container()==y.container())).toList();
    }
    static boolean exchange(List<ColonyStock.Store> a,List<ColonyStock.Store> b) {
        return exchange(a,b,4);
    }
    private static boolean exchange(List<ColonyStock.Store> a,List<ColonyStock.Store> b,int price) {
        var bread=new ItemStack(Items.BREAD,price);
        var iron=new ItemStack(Items.IRON_INGOT);
        java.util.function.Predicate<ItemStack> food=i->ItemStack.isSameItemSameComponents(i,bread);
        java.util.function.Predicate<ItemStack> metal=i->ItemStack.isSameItemSameComponents(i,iron);
        if (ColonyStock.count(a,food)<price || ColonyStock.count(b,metal)<1 || ColonyStock.room(a,iron)<1 || ColonyStock.room(b,bread)<price) return false;
        return ColonyStock.move(a,b,food,price)==price && ColonyStock.move(b,a,metal,1)==1;
    }

    String action(MinecraftLifeService s,ServerLevel level,Town a,Town b,String op,ServerPlayer player) {
        var t=state(a);
        boolean ruler=owner(a).equals(player.getUUID()) || player.hasPermissions(2);
        if (op.equals("shape")) { t.putInt("shape",(formation(a)+1)%3); setDirty(); return key("shape"+formation(a)); }
        if (op.equals("leader") && !a.units().isEmpty()) {
            int i=(a.units().indexOf(leader(a))+1)%a.units().size();
            t.putUUID("commander",a.units().get(i).citizenId()); setDirty(); return key("leader");
        }
        if (a==b && Set.of("wall","ram","catapult","gate").contains(op)) return Siege.build(s,level,a,op);
        if (!ruler) return key("king");
        if (owner(a).equals(owner(b))) {
            if (op.equals("capital")) { data.putUUID("c"+owner(a),b.id()); state(b).remove("vassal"); setDirty(); return key("capital"); }
            if (op.equals("tax") && capital(a).equals(a.id())) { t.putInt("tax",(t.getInt("tax")+10)%40); setDirty(); return key("tax"); }
            if (op.equals("vassal") && !capital(a).equals(b.id())) {
                var v=state(b); v.putBoolean("vassal",!v.getBoolean("vassal")); setDirty(); return key("vassal");
            }
            return key("invalid");
        }
        if (!a.near(b) || a.hall().enemy()!=null || b.hall().enemy()!=null) return key("invalid");
        var r=relation(a,b);
        if (op.equals("gift")) {
            var dest=Frontier.stores(s,level,b.id());
            var src=disjoint(Frontier.stores(s,level,a.id()),dest);
            if (ColonyStock.move(src,dest,i->i.is(Items.EMERALD),1)==1) { change(r,15+2*tech(a,Science.FOREIGN,0)); return key("gift"); }
            return key("short");
        }
        if (op.equals("break") && protectedPair(a,b)) {
            r.remove("ally"); r.remove("trade"); r.remove("offer"); change(r,-50+4*tech(a,Science.FOREIGN,3)); return key("break");
        }
        if (op.equals("ally") || op.equals("trade")) {
            if (r.getBoolean(op)) return key("invalid");
            boolean accept=r.hasUUID("from") && b.id().equals(r.getUUID("from")) && op.equals(r.getString("offer"));
            if (Campaign.npc(s,b.colony())) {
                if (r.getInt("rep")<(op.equals("ally")?30-3*tech(a,Science.FOREIGN,2):0)) return key("low");
            } else if (!accept) {
                r.putUUID("from",a.id()); r.putString("offer",op); setDirty(); return key("sent");
            }
            if (op.equals("trade")) r.putUUID("seller",accept?b.id():a.id());
            r.putBoolean(op,true); r.remove("offer"); change(r,10+2*tech(a,Science.FOREIGN,1)); return key(op);
        }
        return key("invalid");
    }

    boolean vassal(Town a) { return state(a).getBoolean("vassal") && !capital(a).equals(a.id()); }
    boolean supports(Town a,Town b) {
        if (owner(a).equals(owner(b))) return vassal(a);
        return data.contains(pair(a,b)) && relation(a,b).getBoolean("ally");
    }
    private static Choice choice(Town t,String action,String text) {
        return new Choice("realm:"+action+":"+t.id(),key(text),true);
    }
    Panel panel(ServerLevel level,Map<UUID,Town> map,Town a,Town b,String notice) {
        List<Line> lines=new ArrayList<>();
        List<Choice> choices=new ArrayList<>();
        var t=state(a);
        lines.add(new Line("atlas",b.id().toString(),-1));
        for (var c:map.values()) {
            if (!a.near(c)) continue;
            var area=c.colony().territory();
            int type=c==a?0:owner(a).equals(owner(c))?1:c.id().equals(a.hall().enemy())?2:protectedPair(a,c)?3:4;
            int x=c.pos().getX(),z=c.pos().getZ();
            var lead=leader(c);
            if (lead!=null) { x=lead.getBlockX(); z=lead.getBlockZ(); }
            String meta=c.id()+","+area.minX()+","+area.minZ()+","+area.maxX()+","+area.maxZ()+","+type+","+x+","+z+","+c.units().size()+","+(capital(c).equals(c.id())?1:0);
            var ruler=level.getServer().getPlayerList().getPlayer(owner(c));
            String title=ruler!=null?ruler.getGameProfile().getName():map.containsKey(owner(c))?map.get(owner(c)).colony().name():"—";
            lines.add(new Line(meta,RichText.literal(c.colony().name())+" · ♛ "+RichText.literal(title),-1));
        }
        choices.add(choice(b,"view","refresh"));
        if (a==b) {
            choices.add(choice(a,"shape","shape"+formation(a)));
            choices.add(choice(a,"leader","leader"));
            choices.add(choice(a,"capital","capital"));
            if (capital(a).equals(a.id())) choices.add(new Choice("realm:tax:"+a.id(),RichText.of("realm.rate",""+t.getInt("tax")),true));
            choices.add(choice(a,"wall","wall"));
            choices.add(choice(a,"gate","gate"));
            choices.add(choice(a,"ram","ram"));
            choices.add(choice(a,"catapult","catapult"));
            var commander=leader(a);
            if (notice.isEmpty()) notice=RichText.of("realm.home",Integer.toString(a.units().size()),commander==null?"—":RichText.literal(commander.getName().getString()),
                    Integer.toString(t.getInt("wallHp")),Integer.toString(t.getInt("ram")),Integer.toString(t.getInt("catapult")));
        } else if (owner(a).equals(owner(b))) {
            choices.add(choice(b,"capital","capital"));
            if (!capital(a).equals(b.id())) choices.add(choice(b,"vassal",vassal(b)?"province":"vassal"));
            if (notice.isEmpty()) notice=RichText.of("realm.paid",key(capital(a).equals(b.id())?"seat":vassal(b)?"vassalStatus":"provinceStatus"),""+state(b).getInt("paid"));
        } else {
            var r=relation(a,b);
            choices.add(choice(b,"gift","gift"));
            for (String op:List.of("ally","trade")) if (!r.getBoolean(op)) {
                boolean accept=r.hasUUID("from") && b.id().equals(r.getUUID("from")) && op.equals(r.getString("offer"));
                choices.add(choice(b,op,accept?"accept"+op:op));
            }
            if (protectedPair(a,b)) choices.add(choice(b,"break","break"));
            else choices.add(choice(b,"attack","attack"));
            if (notice.isEmpty()) notice=RichText.of("realm.rep",""+r.getInt("rep"),r.getBoolean("ally")?"+":"−",r.getBoolean("trade")?"+":"−");
        }
        return new Panel(lines,choices,notice);
    }
}

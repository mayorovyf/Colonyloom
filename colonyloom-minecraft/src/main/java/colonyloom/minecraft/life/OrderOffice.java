package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.ColonyBuildings.Context;
import colonyloom.minecraft.life.ColonyHall.Hall;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import static colonyloom.minecraft.life.block.ColonyBlockEntity.teen_pro_YT_BUILDING;

final class OrderOffice {
    private static final int PAGE=6;
    private static final String[] TABS={"queue","needs","stock","caravan"};
    private OrderOffice() {}

    record Need(BuildMaterial material, Item exact) {
        String id() { return material!=null?material.id():ColonyMaterials.id(new ItemStack(exact)); }
        String label() { return "#"+(material!=null?ColonyMaterials.key(material):exact.getDescriptionId()); }
        boolean matches(ItemStack stack) { return material!=null?ColonyMaterials.matches(material,stack):stack.is(exact); }
        Item icon() { return exact!=null?exact:ColonyMaterials.free(material); }
    }

    static Need shortage(String missing,int tier) {
        if (missing==null) return null;
        for (int t=1;t<=4;t++) if (missing.equals("detail"+t)) return new Need(null,Renovation.block(t));
        if ("iron_ingot".equals(missing)) return new Need(null,Items.IRON_INGOT);
        if ("masonry".equals(missing) && tier>0 && tier<5) return new Need(null,Renovation.block(tier));
        for (var m:BuildMaterial.values()) if (m!=BuildMaterial.CLEAR && m.id().equals(missing)) return new Need(m,null);
        return null;
    }

    // Give exact upgrade materials first use of matching stock in the estimate.
    static Map<Need,Integer> available(Map<Need,Integer> demand,List<ColonyStock.Store> stores) {
        Map<Need,Integer> result=new LinkedHashMap<>();
        var inventory=new LinkedHashMap<Item,Integer>();
        for (var store:stores) for (int i=store.from();i<store.to();i++) {
            var s=store.container().getItem(i);
            if (!s.isEmpty()) inventory.merge(s.getItem(),s.getCount(),Integer::sum);
        }
        var keys=new ArrayList<>(demand.keySet());
        keys.sort(Comparator.comparing(n->n.exact()==null));
        for (var need:keys) {
            int amount=0;
            for (var e:inventory.entrySet()) {
                if (e.getValue()==0 || !need.matches(new ItemStack(e.getKey()))) continue;
                int used=Math.min(e.getValue(),demand.get(need)-amount);
                e.setValue(e.getValue()-used);
                amount+=used;
                if (amount==demand.get(need)) break;
            }
            result.put(need,amount);
        }
        return result;
    }

    static int page(String value) {
        try { return Math.clamp(Integer.parseInt(value),0,10000); }
        catch (NumberFormatException ignored) {return 0;}
    }

    static int compare(ColonyBlockEntity a,ColonyBlockEntity b) {
        if (a.paused()!=b.paused()) return a.paused()?1:-1;
        return ColonySites.compareOrders(a.priority(),a.ordered(),a.getBlockPos().asLong(),
                b.priority(),b.ordered(),b.getBlockPos().asLong());
    }

    private static String reason(ColonyBlockEntity h,boolean current) {
        if (h.paused()) return "На паузе";
        if (h.missing()!=null) return switch(h.missing()) {
            case "delivery","carried" -> "В пути";
            case "approach","climb" -> "В работе";
            case "occupied" -> "Место занято";
            case "unloaded" -> "Чанк выгружен";
            case "access","storage" -> "Нет прохода";
            case "support" -> "Нет опоры";
            case "height" -> "Вне высоты мира";
            case "pickaxe","tool" -> "Нет инструмента";
            case "full" -> "Сумка полна";
            case "blocked" -> "Помеха";
            default -> "Нет запаса";
        };
        return current?"В работе":"В очереди";
    }

    private static Map<Need,Integer> required(List<ColonyBlockEntity> orders,Context ctx,Hall hall) {
        var result=new LinkedHashMap<Need,Integer>();
        if (ctx.life().sites().settings().freeMaterials()) return result;
        for (var h:orders) {
            if (h.paused()) continue;
            if (h.upgrading()) {
                int needed=Renovation.missing(hall.level(),h,h.tier());
                if (needed>0) result.merge(new Need(null,Renovation.block(h.tier())),needed,Integer::sum);
                result.merge(new Need(null,Items.IRON_INGOT),h.upgradeIron(),Integer::sum);
            } else {
                if (h.repairing()) for (int t=1;t<h.tier();t++) {
                    int needed=Renovation.missing(hall.level(),h,t);
                    if (needed>0) result.merge(new Need(null,Renovation.block(t)),needed,Integer::sum);
                }
                ctx.life().sites().status(hall.level(),h,false).needed().forEach((m,n)-> {
                    if (n>0) result.merge(new Need(m,null),n,Integer::sum);
                });
            }
        }
        return result;
    }

    private static String change(String[] parts,List<ColonyBlockEntity> orders,Context ctx) {
        if (parts.length!=6) return "";
        long packed,revision;
        try { packed=Long.parseLong(parts[4]); revision=Long.parseLong(parts[5]); }
        catch (NumberFormatException invalid) {return "Неизвестный заказ";}
        for (var h:orders) {
            if (h.getBlockPos().asLong()!=packed || h.orderRevision()!=revision) continue;
            switch(parts[3]) {
                case "up" -> h.queue(h.priority()+1,h.paused());
                case "down" -> h.queue(h.priority()-1,h.paused());
                case "hold" -> h.queue(h.priority(),!h.paused());
                default -> {return "";}
            }
            ctx.life().sites().reschedule(h);
            return h.paused()?"Работы приостановлены":"Очередь обновлена";
        }
        return "Заказ уже изменился";
    }

    static int unload(List<ColonyStock.Store> from,List<ColonyStock.Store> to,String item) {
        var physical=to.stream().filter(dest->from.stream().noneMatch(src->src.container()==dest.container())).toList();
        return ColonyStock.move(from,physical,s->ColonyMaterials.id(s).equals(item),64);
    }

    static Building open(Context ctx,Hall hall,ServerPlayer player,String action) {
        var parts=action.split(":",6);
        String tab=parts.length<2 || !List.of(TABS).contains(parts[1])?"queue":parts[1];
        int page=parts.length<3?0:page(parts[2]);
        var orders=new ArrayList<>(ColonyHall.huts(hall).stream().filter(h->h.stage()==teen_pro_YT_BUILDING).toList());
        String notice="";
        var rows=new ArrayList<Line>();
        var buttons=new ArrayList<Choice>();
        int pages;
        if ("queue".equals(tab)) {
            if (hall.manager()) notice=change(parts,orders,ctx);
            orders.sort(OrderOffice::compare);
            pages=Math.max(1,(orders.size()+PAGE-1)/PAGE);
            page=Math.min(page,pages-1);
            for (int i=page*PAGE;i<Math.min(orders.size(),page*PAGE+PAGE);i++) {
                var h=orders.get(i);
                var p=h.getBlockPos();
                var kind=ColonySites.kind(h.getBlockState());
                var status=ctx.life().sites().status(hall.level(),h,false);
                int percent=Math.clamp(100*status.done()/Math.max(1,status.total()),0,100);
                rows.add(new Line(kind.id(),(h.upgrading()?"Ур. "+h.tier()+" → "+(h.tier()+1):h.repairing()?"Ремонт":"Стройка")+"   "+p.getX()+" / "+p.getZ(),percent));
                rows.add(new Line(reason(h,p.equals(ctx.life().sites().current(h.colony()))),Integer.toString(h.priority()),-1));
                String prefix="office:queue:"+page+":", suffix=":"+p.asLong()+":"+h.orderRevision();
                buttons.add(new Choice(kind==ColonyBlockKind.TOWN_HALL?"project":"hut:0:"+p.asLong()+":open","Открыть",true));
                buttons.add(new Choice(prefix+"down"+suffix,"−",hall.manager() && h.priority()>0));
                buttons.add(new Choice(prefix+"up"+suffix,"+",hall.manager() && h.priority()<10));
                buttons.add(new Choice(prefix+"hold"+suffix,h.paused()?"Пуск":"Пауза",hall.manager()));
            }
        } else {
            var physical=Frontier.stores(ctx.life(),hall.level(),hall.colony().colonyId()).stream()
                    .filter(s->s.container() instanceof net.minecraft.world.level.block.entity.BlockEntity).toList();
            var cargo=ColonySites.caravans(hall.level(),hall.colony().colonyId()).stream().map(ColonyStock.Store::of).toList();
            boolean needs=tab.equals("needs"), caravan=tab.equals("caravan");
            var stores=caravan?cargo:physical;
            var availableStock=new ArrayList<>(physical);
            if (needs) availableStock.addAll(ctx.life().sites().carriers(hall.level(),hall.colony().colonyId()));
            if (caravan && parts.length>=5 && "take".equals(parts[3]) && hall.manager() && !player.isSpectator()) {
                int moved=unload(cargo,physical,action.substring(action.indexOf(":take:")+6));
                notice=moved==0?"Проверьте свободное место в сундуках и бочках":"Разгружено на склад  × "+moved;
            }
            if (tab.equals("stock") && !cargo.isEmpty()) buttons.add(new Choice("office:caravan:0","Караван",true));
            Map<Need,Integer> demands=needs?required(orders,ctx,hall):new LinkedHashMap<>();
            if (needs && parts.length>=5 && parts[3].equals("give") && hall.manager() && !player.isSpectator()) {
                String id=action.substring(action.indexOf(":give:")+6);
                for (var e:demands.entrySet()) if (e.getKey().id().equals(id)) {
                    var req=e.getKey();
                    int missing=e.getValue()-available(demands,availableStock).get(req);
                    int moved=missing<=0?0:ColonyStock.move(List.of(ColonyStock.Store.of(player.getInventory(),0,36)),stores,req::matches,Math.min(64,missing));
                    notice=moved==0?"Проверьте сумку и свободные места на складе":"Передано на склад  × "+moved;
                    if (moved>0) {
                        ctx.life().minds().donation(hall.colony().colonyId(),player,moved);
                        player.containerMenu.broadcastChanges();
                    }
                    break;
                }
            }
            if (!needs) {
                for (var store:stores) for (int s=store.from();s<store.to();s++) {
                    var stack=store.container().getItem(s);
                    if (!stack.isEmpty()) demands.merge(new Need(null,stack.getItem()),stack.getCount(),Integer::sum);
                }
            }
            var available=needs?available(demands,availableStock):demands;
            var entries=new ArrayList<>(demands.entrySet());
            if (!needs) entries.sort(Map.Entry.<Need,Integer>comparingByValue().reversed().thenComparing(e->e.getKey().id()));
            pages=Math.max(1,(entries.size()+PAGE-1)/PAGE);
            page=Math.min(page,pages-1);
            for (int i=page*PAGE;i<Math.min(entries.size(),page*PAGE+PAGE);i++) {
                var entry=entries.get(i); var key=entry.getKey();
                int total=entry.getValue();
                int have=available.get(key);
                int deficit=Math.max(0,total-have);
                rows.add(new Line(key.label(),ColonyMaterials.id(new ItemStack(key.icon())),needs?(int)Math.min(100,100L*have/Math.max(1,total)):-1));
                rows.add(new Line(needs?have+" / "+total:"× "+have,deficit==0?"":"Нужно "+deficit,-1));
                if (caravan && key.id().length()<94)
                    buttons.add(new Choice("office:caravan:"+page+":take:"+key.id(),"Разгрузить",hall.manager() && !physical.isEmpty()));
                else if (caravan) buttons.add(new Choice("office:caravan:"+page,"Нет места",false));
                if (needs) buttons.add(new Choice("office:needs:"+page+":give:"+key.id(),"Сдать до "+Math.min(64,deficit),hall.manager() && deficit>0));
            }
        }
        rows.addFirst(new Line("ui:office",tab+","+page+","+pages,-1));
        return new Building(hall.pos().asLong(),"Ратуша",hall.colony().name(),rows,buttons,notice);
    }
}

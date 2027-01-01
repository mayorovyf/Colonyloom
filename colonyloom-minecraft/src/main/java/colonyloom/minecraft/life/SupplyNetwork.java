package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.SkillTree;
import colonyloom.core.life.work.CraftBook;
import colonyloom.core.life.work.SupplyPlan;
import colonyloom.minecraft.life.ColonyJobs.Post;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

/** Server-owned requests. An order is only a hint. Actual cargo always stays in a real inventory. */
final class SupplyNetwork {
    private record Key(UUID worker,String item) {}
    private record Order(Key key,Post to,int amount,int urgency,long created,long expires,boolean equipment) {}
    private record Source(Post post,BlockPos chest,UUID producer) {}
    private record Run(Order order,Source from,int carried,long expires) {}
    private record Tool(String suffix,int priority) {
        boolean matches(ItemStack stack) {
            if (stack.isEmpty()) return false;
            return switch (suffix) {
                case "axe" -> stack.is(net.minecraft.tags.ItemTags.AXES);
                case "pickaxe" -> stack.is(net.minecraft.tags.ItemTags.PICKAXES);
                case "shovel" -> stack.is(net.minecraft.tags.ItemTags.SHOVELS);
                case "sword" -> stack.is(net.minecraft.tags.ItemTags.SWORDS);
                case "hoe" -> stack.is(net.minecraft.tags.ItemTags.HOES);
                case "shears" -> stack.is(Items.SHEARS);
                case "bow" -> stack.is(Items.BOW);
                case "fishing_rod" -> stack.is(Items.FISHING_ROD);
                default -> false;
            };
        }
    }
    private static final List<EquipmentSlot> ARMOR=List.of(EquipmentSlot.CHEST,EquipmentSlot.HEAD,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    private static final class Town {
        final Map<Key,Order> orders=new LinkedHashMap<>();
        final Map<Key,UUID> claims=new HashMap<>();
        final Map<UUID,Run> trips=new HashMap<>();
        final Map<UUID,Long> review=new HashMap<>();
        final Map<Key,Long> postponed=new HashMap<>();
        final Map<String,List<Source>> sources=new HashMap<>();
        long refresh;
        boolean courier;
    }
    private final Map<UUID,Town> towns=new HashMap<>();
    private final ColonyJobs jobs;

    SupplyNetwork(ColonyJobs jobs) {this.jobs=jobs;}

    private Town town(WorkContext c) {
        Town t=towns.computeIfAbsent(c.post().colony(),id->new Town());
        if (c.tick()>=t.refresh) {
            t.refresh=c.tick()+60;
            t.sources.clear();
            t.orders.values().removeIf(o->o.expires()<=c.tick() || o.to()!=null && !same(o.to(),jobs.assigned(o.key().worker())));
            t.trips.entrySet().removeIf(e->e.getValue().expires()<=c.tick() || jobs.assigned(e.getKey())==null);
            t.claims.entrySet().removeIf(e->!t.trips.containsKey(e.getValue()));
            t.review.keySet().removeIf(id->jobs.assigned(id)==null);
            t.postponed.values().removeIf(deadline->deadline<=c.tick());
            t.courier=jobs.posts().values().stream().anyMatch(p->p.colony().equals(c.post().colony()) && p.kind()==COURIER_HUT);
        }
        return t;
    }

    private static boolean same(Post a,Post b) {
        return a!=null && b!=null && a.level()==b.level() && a.colony().equals(b.colony())
                && a.kind()==b.kind() && a.pos().equals(b.pos());
    }
    private static ColonyBlockEntity live(Post post) {
        if (post==null || !post.level().isLoaded(post.pos())
                || !(post.level().getBlockEntity(post.pos()) instanceof ColonyBlockEntity hut)
                || hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE || !post.colony().equals(hut.colony())
                || ColonySites.kind(hut.getBlockState())!=post.kind()) return null;
        return hut;
    }
    private static boolean matches(String key,String output) {
        return key.equals(output) || WorkItems.tag(key) && WorkItems.matches(key,WorkItems.sample(output));
    }
    private static String mc(String path) {return "minecraft:"+path;}

    private void ask(WorkContext c,String item,int count,int urgency,boolean equipment) {
        Town t=town(c);
        Key key=new Key(c.worker().citizenId(),item);
        if (count>0 && item.equals("minecraft:iron_ingot") && c.post().kind()==BLACKSMITH) {
            var book=CraftBook.workshop("blacksmith");
            int needed=0;
            for (var order:t.orders.values()) {
                if (!order.equipment() || t.claims.containsKey(order.key())) continue;
                for (int i=0;i<book.recipes().size();i++) {
                    var r=book.recipes().get(i);
                    if (r.main().id().equals(order.key().item()) && enabled(c,book,i))
                        for (var part:r.inputs()) if (part.id().equals(item)) needed+=part.count();
                }
            }
            count=Math.max(count,Math.min(16,needed)-ColonyStock.count(c.stock(),WorkItems.filter(item)));
        }
        var before=t.orders.get(key);
        if (count<=0) {t.orders.remove(key);return;}
        if (before==null && t.orders.size()>=512) return;
        if (before==null) jobs.wake(c.post().colony(),item);
        t.orders.put(key,new Order(key,c.post(),Math.min(count,64),urgency,
                before==null?c.tick():before.created(),c.tick()+1400,equipment));
        if (item.equals("#minecraft:planks") || item.equals("#minecraft:logs_that_burn")) {
            var bus=c.service().minds().bus(c.worker().colonyId());
            var topic=item.endsWith("planks")?colonyloom.gameplay.life.ai.ColonyBus.Topic.PLANKS:
                    colonyloom.gameplay.life.ai.ColonyBus.Topic.LOGS;
            if (find(c,item,c.post())==null) bus.send(topic,key.worker(),c.post().job().target(),c.service().gameTime());
        }
    }

    void toolOrder(UUID colony,UUID builder,net.minecraft.world.level.block.state.BlockState block,int tier,long tick) {
        var town=towns.computeIfAbsent(colony,id->new Town());
        String suffix=block.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL)?"shovel":
                block.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)?"axe":"pickaxe";
        for (String material:List.of("wooden","stone","iron","diamond")) {
            String name=mc(material+"_"+suffix);
            var stack=WorkItems.sample(name);
            if (WorkerGear.rank(stack)>tier || !stack.isCorrectToolForDrops(block)) continue;
            var key=new Key(builder,name);
            if (town.orders.size()>=512 && !town.orders.containsKey(key)) return;
            town.orders.put(key,new Order(key,null,1,100,tick,tick+600,true));
            jobs.wake(colony,name);
            return;
        }
    }

    private static boolean fighter(ColonyBlockKind k) {
        return switch(k) {
            case GUARD_TOWER,BARRACKS,BARRACKS_TOWER,GATEHOUSE,COMBAT_ACADEMY,ARCHERY -> true;
            default -> false;
        };
    }
    private static List<Tool> tools(ColonyBlockKind k) {
        return switch(k) {
            case FARMER,PLANTATION -> List.of(new Tool("hoe",90));
            case LUMBERJACK -> List.of(new Tool("axe",100));
            case MINER,QUARRY,NETHER_WORKER -> List.of(new Tool("pickaxe",98),new Tool("shovel",89));
            case GRAVEYARD -> List.of(new Tool("shovel",65));
            case SHEPHERD,BEEKEEPER -> List.of(new Tool("shears",78));
            case FISHERMAN -> List.of(new Tool("fishing_rod",78));
            case ARCHERY -> List.of(new Tool("bow",72));
            default -> fighter(k)?List.of(new Tool("sword",84)):List.of();
        };
    }

    private void gear(WorkContext c,String suffix,int rank,int priority,boolean armor) {
        int tier=Math.clamp(c.building().tier(),1,4);
        String[] material=armor?new String[]{"leather","golden","iron","diamond"}:
                new String[]{"wooden","stone","iron","diamond"};
        boolean plain=suffix.equals("bow") || suffix.equals("fishing_rod") || suffix.equals("shears");
        if (plain) tier=1;
        if (rank>=tier) return;
        int target=rank==0 && !armor && !fighter(c.post().kind())?1:tier;
        for (int i=tier;i>rank;i--) {
            String id=mc(plain?suffix:material[i-1]+"_"+suffix);
            if (find(c,id,c.post())!=null) {target=i;break;}
        }
        ask(c,mc(plain?suffix:material[target-1]+"_"+suffix),1,rank==0?priority:priority/3,true);
    }
    private static String slot(EquipmentSlot s) {
        return switch(s) {case HEAD->"helmet";case LEGS->"leggings";case FEET->"boots";default->"chestplate";};
    }
    private void provision(WorkContext c) {
        var t=town(c);
        UUID id=c.worker().citizenId();
        if (t.review.getOrDefault(id,0L)>c.tick()) return;
        t.review.put(id,c.tick()+90);
        var k=c.post().kind();
        var body=c.body();
        var carried=new ArrayList<>(c.stock());
        carried.add(Store.of(body.inventory()));
        t.orders.values().removeIf(o->o.key().worker().equals(id) && o.equipment() && !t.claims.containsKey(o.key())
                && (ColonyStock.count(carried,WorkItems.filter(o.key().item()))>0
                || ARMOR.stream().anyMatch(s->WorkItems.matches(o.key().item(),body.getItemBySlot(s)))));
        for (Tool tool:tools(k)) {
            int rank=0;
            for (var b:carried) for (int i=b.from();i<b.to();i++) {
                var item=b.container().getItem(i);
                if (tool.matches(item) && WorkerGear.rank(item)<=c.building().tier())
                    rank=Math.max(rank,WorkerGear.rank(item));
            }
            gear(c,tool.suffix(),rank,tool.priority(),false);
        }
        if (fighter(k) || k==MINER || k==QUARRY || k==NETHER_WORKER || k==LUMBERJACK) {
            for (var s:ARMOR) {
                var worn=body.getItemBySlot(s);
                gear(c,slot(s),worn.isEmpty()?0:WorkerGear.rank(worn),fighter(k)?60:18,true);
            }
        }
        switch(k) {
            case FARMER,PLANTATION -> {
                if (ColonyStock.count(c.stock(),WorkFarm::seed)<2) supplies(c,"wheat_seeds",6,40);
                supplies(c,"bone_meal",3,16);
            }
            case FLORIST -> supplies(c,"bone_meal",4,42);
            case BEEKEEPER -> supplies(c,"glass_bottle",2,36);
            case COWBOY -> { supplies(c,"bucket",1,35);supplies(c,"wheat",4,43); }
            case SHEPHERD -> supplies(c,"wheat",4,43);
            case SWINEHERD,RABBIT_HUTCH -> supplies(c,"carrot",4,43);
            case CHICKEN_HERDER -> supplies(c,"wheat_seeds",4,43);
            case STABLE -> supplies(c,"golden_carrot",2,35);
            case SCHOOL,LIBRARY,INSTITUTE,UNIVERSITY -> supplies(c,"paper",4,35);
            case ARCHERY -> supplies(c,"arrow",8,45);
            case INFIRMARY -> supplies(c,"honey_bottle",2,42);
            case GRAVEYARD -> supplies(c,"poppy",2,12);
            case GUARD_TOWER,BARRACKS,BARRACKS_TOWER,GATEHOUSE -> supplies(c,"torch",4,32);
            default -> {}
        }
    }
    private void supplies(WorkContext c,String material,int desired,int priority) {
        String key=mc(material);
        ask(c,key,desired-ColonyStock.count(c.stock(),WorkItems.filter(key)),priority,false);
    }
    private List<Store> bins(Source source) {
        var hut=live(source.post());
        if (hut==null) return List.of();
        if (source.chest()==null) return List.of(Store.of(hut.basket()));
        return jobs.stores(source.post().level(),List.of(source.chest()));
    }
    private List<Source> locate(WorkContext c,String item) {
        var results=new ArrayList<Source>();
        var filter=WorkItems.filter(item);
        var seen=new HashSet<BlockPos>();
        for (var depot:jobs.depots(c.post().colony())) {
            if (depot.level()!=c.level() || live(depot)==null) continue;
            for (var chest:depot.chests()) {
                var source=new Source(depot,chest,null);
                if (seen.add(chest) && ColonyStock.count(bins(source),filter)>0) results.add(source);
            }
        }
        for (var entry:jobs.posts().entrySet()) {
            Post p=entry.getValue();
            if (p.level()!=c.level() || !p.colony().equals(c.post().colony()) || p.kind().storage()) continue;
            var shop=CraftBook.workshop(p.kind().id());
            if (shop!=null && shop.products().stream().noneMatch(out->matches(item,out))) continue;
            if (shop==null && !raw(p.kind(),item)) continue;
            var basket=new Source(p,null,entry.getKey());
            if (ColonyStock.count(bins(basket),filter)>0) results.add(basket);
            for (var chest:p.chests()) {
                var source=new Source(p,chest,entry.getKey());
                if (seen.add(chest) && ColonyStock.count(bins(source),filter)>0) results.add(source);
            }
        }
        return List.copyOf(results);
    }
    private static boolean raw(ColonyBlockKind k,String item) {
        return switch(k) {
            case LUMBERJACK -> item.contains("log") || item.contains("plank") || item.endsWith("apple") || item.contains("sapling") || item.endsWith("stick");
            case FARMER,PLANTATION -> item.endsWith("wheat") || item.endsWith("potato") || item.endsWith("carrot")
                    || item.endsWith("beetroot") || item.endsWith("sugar_cane") || item.endsWith("seeds") || item.endsWith("nether_wart");
            case MINER,QUARRY,NETHER_WORKER -> !item.contains("pickaxe") && !item.endsWith("shovel") && !item.contains("ingot")
                    && !(WorkItems.item(item) instanceof ArmorItem);
            case STABLE,SHEPHERD,COWBOY,SWINEHERD,CHICKEN_HERDER,RABBIT_HUTCH -> item.contains("wool")
                    || item.endsWith("egg") || item.endsWith("rabbit") || item.endsWith("rabbit_hide") || item.endsWith("feather")
                    || item.endsWith("leather") || item.endsWith("beef") || item.endsWith("chicken") || item.endsWith("mutton")
                    || item.endsWith("porkchop") || item.endsWith("milk_bucket");
            case FLORIST -> item.endsWith("poppy") || WorkItems.sample(item).is(net.minecraft.tags.ItemTags.FLOWERS);
            case BEEKEEPER -> item.endsWith("honeycomb") || item.endsWith("honey_bottle");
            case FISHERMAN -> item.endsWith("cod") || item.endsWith("salmon") || item.endsWith("pufferfish");
            default -> false;
        };
    }
    private Source find(WorkContext c,String item,Post destination) {
        var t=town(c);
        if (t.sources.size()>=256 && !t.sources.containsKey(item)) return null;
        var candidates=t.sources.computeIfAbsent(item,id->locate(c,id));
        Source nearest=null;
        double best=Double.MAX_VALUE;
        for (var s:candidates) {
            if (same(s.post(),destination) || c.shift().avoided(s.post().door())
                    || ColonyStock.count(bins(s),WorkItems.filter(item))==0) continue;
            double distance=s.post().door().distSqr(c.body().blockPosition());
            if (distance<best) {best=distance;nearest=s;}
        }
        return nearest;
    }
    private static boolean approach(WorkContext c,Post post) {
        var destination=post.door();
        if (c.reach(destination,3.0)!=Reach.HERE) return false;
        return destination.distToCenterSqr(c.body().position())<=16
                && ResidentRoute.clear(c.body(),destination,c.body().getEyePosition());
    }
    private void stop(Town t,WorkContext c,Run run,boolean failed) {
        Key key=run.order().key();
        t.trips.remove(c.worker().citizenId());
        t.claims.remove(key,c.worker().citizenId());
        if (failed) t.postponed.put(key,c.tick()+120);
        t.sources.remove(key.item());
        c.pause(8);
    }
    private boolean advance(Town t,WorkContext c,Run run) {
        var order=run.order();
        var key=order.key();
        boolean returning=run.carried()>0;
        var post=returning?order.to():run.from().post();
        if (Boolean.getBoolean("colonyloom.traceConstruction") && c.tick()%200==0)
            System.out.println("SUPPLY_MOVE "+c.post().kind()+" item="+key.item()+" count="+run.carried()+" to="+post.door().toShortString());
        if (c.tick()>run.expires() || !same(order.to(),jobs.assigned(key.worker())) || live(post)==null
                || !returning && !t.orders.containsKey(key)) {
            stop(t,c,run,true);
            return false;
        }
        String material=key.item();
        c.busy(RichText.of("screen.colonyloom.work.fetching",WorkItems.name(material)));
        if (!approach(c,post)) {
            if (!returning && c.tick()-c.shift().since()>ColonyJobs.teen_pro_YT_GIVE_UP) {
                c.service().minds().routeFailed(c.body());
                stop(t,c,run,true);
            } else c.pause(7);
            return true;
        }
        var bag=List.of(Store.of(c.body().inventory()));
        var filter=WorkItems.filter(material);
        if (!returning) {
            int amount=ColonyStock.move(bins(run.from()),bag,filter,order.amount());
            if (amount==0) {stop(t,c,run,true);return true;}
            c.swing(post.door());
            var trip=new Run(order,run.from(),amount,c.tick()+2800);
            if (order.equipment() && key.worker().equals(c.worker().citizenId())) {
                WorkerGear.armor(c.body(),List.of(),c.building().tier());
                complete(c,t,trip);
            } else {
                t.trips.put(c.worker().citizenId(),trip);
                c.pause(6);
            }
            return true;
        }
        var to=new ArrayList<>(jobs.stores(c.level(),post.chests()));
        to.add(Store.of(live(post).basket()));
        int moved=ColonyStock.move(bag,to,filter,run.carried());
        if (moved>0) {
            c.swing(post.door());
            complete(c,t,run);
        } else stop(t,c,run,true);
        return true;
    }
    private void complete(WorkContext c,Town t,Run run) {
        var key=run.order().key();
        t.orders.remove(key);
        jobs.resumeAfterDelivery(key.worker());
        if (Boolean.getBoolean("colonyloom.traceConstruction"))
            System.out.println("SUPPLY_DONE "+c.post().kind()+" item="+key.item()+" count="+run.carried()+" for="+run.order().to().kind());
        if (!key.worker().equals(c.worker().citizenId())) c.service().minds().helped(key.worker(),c.worker());
        else if (run.from()!=null && run.from().producer()!=null) {
            var producer=c.service().life().state(run.from().producer());
            if (producer!=null && !producer.deceased()) c.service().minds().helped(key.worker(),producer);
        }
        c.learn(Skill.HAULING);
        c.service().minds().success(c.worker(),SkillTree.LOGISTICS,Skill.HAULING);
        c.service().life().changed(c.worker().citizenId());
        stop(t,c,run,false);
    }

    boolean carrying(WorkContext c) {
        var trip=town(c).trips.get(c.worker().citizenId());
        return trip!=null && trip.carried()>0;
    }
    private static boolean refit(WorkContext c) {
        var required=tools(c.post().kind());
        if (required.isEmpty() || c.tick()<c.shift().nextRefit) return false;
        var body=c.body();
        var stores=c.stock();
        int tier=c.building().tier();
        boolean armor=fighter(c.post().kind()) || WorkMine.supports(c.post().kind()) || c.post().kind()==LUMBERJACK;
        boolean useful=armor && !ColonyStock.find(stores,item->{
            if (!(item.getItem() instanceof ArmorItem a) || WorkerGear.rank(item)>tier) return false;
            var old=body.getItemBySlot(a.getEquipmentSlot());
            return old.isEmpty() || old.getItem() instanceof ArmorItem && WorkerGear.rank(old)<WorkerGear.rank(item);
        }).isEmpty();
        if (!useful && body.inventory().getItems().stream().anyMatch(ItemStack::isEmpty)) {
            for (var tool:required) {
                var held=WorkerGear.tool(body,List.of(),tool::matches,tier);
                int rank=held.isEmpty()?0:WorkerGear.rank(held);
                if (tool.matches(body.getMainHandItem())) rank=Math.max(rank,WorkerGear.rank(body.getMainHandItem()));
                int current=rank;
                if (current<tier && !ColonyStock.find(stores,s->tool.matches(s)
                        && WorkerGear.rank(s)>current && WorkerGear.rank(s)<=tier).isEmpty()) {
                    useful=true;
                    break;
                }
            }
        }
        if (!useful) {c.shift().nextRefit=c.tick()+40;return false;}
        if (!approach(c,c.post())) {
            if (c.tick()-c.shift().since()>ColonyJobs.teen_pro_YT_GIVE_UP) return false;
            c.busy("Возвращаюсь за снаряжением");
            c.pause(10);
            return true;
        }
        WorkerGear.armor(body,stores,tier);
        for (var tool:required) WorkerGear.tool(body,stores,tool::matches,tier);
        c.shift().nextRefit=c.tick()+40;
        return false;
    }

    boolean dispatch(WorkContext c) {
        var t=town(c);
        var worker=c.worker().citizenId();
        var run=t.trips.get(worker);
        if (run!=null) return advance(t,c,run);
        if (refit(c)) return true;
        provision(c);
        boolean occupied=c.shift().step()!=0;
        boolean courier=c.post().kind()==COURIER_HUT;
        Order best=null;
        Source origin=null;
        for (var o:t.orders.values()) {
            if (o.to()==null || occupied && !o.equipment() || o.expires()<=c.tick() || t.claims.containsKey(o.key()) || t.postponed.getOrDefault(o.key(),0L)>c.tick()
                    || best!=null && best.urgency()>=o.urgency()) continue;
            if (!courier && (!o.key().worker().equals(worker) || t.courier && c.tick()-o.created()<140)) continue;
            var carried=List.of(Store.of(c.body().inventory()));
            if (!o.equipment() && ColonyStock.count(carried,WorkItems.filter(o.key().item()))>0) {
                best=o;
                origin=null;
                continue;
            }
            var source=find(c,o.key().item(),o.to());
            if (source!=null) {best=o;origin=source;}
        }
        if (best==null) return false;
        int held=origin==null?Math.min(best.amount(),ColonyStock.count(List.of(Store.of(c.body().inventory())),WorkItems.filter(best.key().item()))):0;
        var trip=new Run(best,origin,held,c.tick()+1350);
        t.trips.put(worker,trip);
        t.claims.put(best.key(),worker);
        return advance(t,c,trip);
    }
    record Directive(int index,boolean waiting) {}
    Directive craft(WorkContext c,CraftBook.Workshop shop,Map<String,Integer> onHand,int builder) {
        var t=town(c);
        var wanted=new ArrayList<>(t.orders.values());
        wanted.sort(Comparator.comparingInt(Order::urgency).reversed().thenComparingLong(Order::created));
        var planner=new SupplyPlan(shop,i->enabled(c,shop,i),key->onHand.getOrDefault(key,0),key->{
            var at=find(c,key,c.post());
            return at==null?0:ColonyStock.count(bins(at),WorkItems.filter(key));
        },SupplyNetwork::matches);
        SupplyPlan.Step waiting=null;
        int urgency=0;
        int considered=0;
        if (builder>=0) {
            var goal=shop.recipes().get(builder).main().id();
            wanted.addFirst(new Order(new Key(c.worker().citizenId(),goal),null,1,86,c.tick(),c.tick()+10,false));
        }
        for (Order o:wanted) {
            if (o.expires()<=c.tick() || t.claims.containsKey(o.key()) || same(c.post(),o.to())) continue;
            String item=o.key().item();
            if (shop.products().stream().noneMatch(out->matches(item,out))) continue;
            if (o.to()!=null && find(c,item,o.to())!=null) continue;
            if (o.to()==null && (onHand.getOrDefault(item,0)>0 || find(c,item,c.post())!=null)) continue;
            if (++considered>12) break;
            var step=planner.next(item);
            if (step==null) continue;
            if (c.post().kind()==BLACKSMITH && item.startsWith("minecraft:iron_") && !step.ready()) {
                int ingots=onHand.getOrDefault(mc("iron_ingot"),0);
                if (ingots<2) ask(c,mc("iron_ingot"),2-ingots,o.urgency(),false);
            }
            if (step.ready()) {
                if (waiting!=null) issue(c,shop,waiting,urgency);
                return new Directive(step.recipe(),false);
            }
            if (waiting==null || o.urgency()==urgency && step.cost()<waiting.cost()) {
                waiting=step;urgency=o.urgency();
            }
        }
        if (waiting==null) return null;
        issue(c,shop,waiting,urgency);
        return new Directive(waiting.recipe(),true);
    }
    boolean enabled(WorkContext c,CraftBook.Workshop shop,int i) {
        var recipe=shop.recipes().get(i);
        return c.building().recipeTarget(i,recipe.limit())>0;
    }
    void missing(WorkContext c,CraftBook.Workshop shop,int preferred,Map<String,Integer> stock) {
        if (preferred<0) return;
        var r=shop.recipes().get(preferred);
        if (!enabled(c,shop,preferred) || stock.getOrDefault(r.main().id(),0)>=c.building().recipeTarget(preferred,r.limit())) return;
        var plan=new SupplyPlan(shop,i->enabled(c,shop,i),key->stock.getOrDefault(key,0),
                key->find(c,key,c.post())==null?0:64,SupplyNetwork::matches);
        var step=plan.next(r.main().id());
        if (step!=null && !step.ready()) issue(c,shop,step,20);
    }
    private void issue(WorkContext c,CraftBook.Workshop shop,SupplyPlan.Step step,int urgency) {
        if (shop.recipes().get(step.recipe()).local()) return;
        for (var need:step.shortages()) ask(c,need.key(),need.amount(),Math.min(110,urgency+1),false);
    }
    boolean requested(WorkContext c,ItemStack stack) {
        var t=town(c);
        for (var order:t.orders.values()) if (WorkItems.matches(order.key().item(),stack)) return true;
        return false;
    }
}

package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.ColonyRegistry;
import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.colony.MemberRank;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.Condition;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.storage.StorageRegistry;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads;
import colonyloom.minecraft.life.net.LifePayloads.Choice;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class ColonyBuildings {
    public static final double teen_pro_YT_REACH = 8.0D;
    static final int teen_pro_YT_SCAN = 2;
    static final int teen_pro_YT_STORAGES = 24;
    static final int teen_pro_YT_WORKERS = 10;
    static final int teen_pro_YT_PATIENTS = 10;
    static final int teen_pro_YT_CANDIDATES = 6;
    static final int teen_pro_YT_ANSWER = 300;
    static final String teen_pro_YT_HIRE = "hire";
    static final String teen_pro_YT_PICK = "pick:";
    static final String teen_pro_YT_BACK = "back";
    static final String teen_pro_YT_CONNECT = "connect";
    static final String teen_pro_YT_BUILD = "build";
    static final String teen_pro_YT_CANCEL = "cancel";
    static final String teen_pro_YT_WAREHOUSE = "warehouse";
    static final String teen_pro_YT_WORKSHOP_ROLE = "workshop";
    static final Pattern teen_pro_YT_WORKSHOP = Pattern.compile("workshop=([0-9a-fA-F-]{36})");

    public record Context(MinecraftServer server, ColonyRegistry registry, MinecraftLifeService life, ColonyFounding.Settings founding) {}

    private record Hut(ServerLevel level, BlockPos pos, ColonyBlockEntity entity, ColonyBlockKind kind, ColonyRuntime colony, boolean manager) {}

    private ColonyBuildings() {}

    public static boolean placed(Context context, ServerLevel level, BlockPos pos, ServerPlayer player, ColonyBlockKind kind) {
        if (!(level.getBlockEntity(pos) instanceof ColonyBlockEntity hut)) return true;
        ColonyRuntime here = ColonyFounding.colonyAt(context.registry(), level, pos);
        if (here == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hut.outside").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!manager(player, here)) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.foreign", here.name()).withStyle(ChatFormatting.RED));
            return false;
        }
        hut.colony(here.colonyId());
        player.sendSystemMessage(Component.translatable("screen.colonyloom.hut.placed", Component.translatable("block.colonyloom." + kind.id()), here.name()));
        ColonyBlockKind neighbour = context.life() == null ? null : context.life().sites().conflict(level, hut);
        if (neighbour != null)
            player.sendSystemMessage(Component.translatable("screen.colonyloom.site.overlap", Component.translatable("block.colonyloom." + neighbour.id())).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    public static LifePayloads.Building open(Context context, ServerLevel level, BlockPos pos, ServerPlayer player) {
        Hut hut = hut(context, level, pos, player);
        return hut == null ? null : view(context, hut, player, "");
    }

    public static LifePayloads.Building act(Context context, ServerLevel level, BlockPos pos, ServerPlayer player, String action) {
        Hut hut = hut(context, level, pos, player);
        if (hut == null) return null;
        return apply(context,hut,player,action);
    }

    static LifePayloads.Building remote(Context context, ServerLevel level, BlockPos pos, ServerPlayer player, ColonyRuntime colony, String action) {
        if (!level.isLoaded(pos) || !colony.available() || !(level.getBlockEntity(pos) instanceof ColonyBlockEntity entity)
                || !colony.colonyId().equals(entity.colony())) return null;
        var kind=ColonySites.kind(entity.getBlockState());
        if (kind==null || kind==ColonyBlockKind.TOWN_HALL) return null;
        return apply(context,new Hut(level,pos,entity,kind,colony,manager(player,colony)),player,action);
    }

    private static LifePayloads.Building apply(Context context,Hut hut,ServerPlayer player,String action) {
        ServerLevel level=hut.level();
        BlockPos pos=hut.pos();
        if ("open".equals(action)) return view(context,hut,player,"");
        if (action.startsWith("craft:") && hut.colony().available() && context.life()!=null
                && colonyloom.core.life.work.CraftBook.workshop(hut.kind().id())!=null)
            return recipes(context,hut,action);
        if (action.startsWith("sci:") && Science.CAMPUS.contains(hut.kind()) && context.life()!=null && context.life().active() && hut.colony().available())
            return Science.screen(context.life(),level,pos,hut.colony().colonyId(),action,hut.manager());
        if (teen_pro_YT_BACK.equals(action)) return view(context, hut, player, "");
        if (!hut.manager()) return view(context, hut, player, RichText.key("screen.colonyloom.hut.managers_only"));
        if ("upgrade".equals(action) || teen_pro_YT_BUILD.equals(action) || teen_pro_YT_CANCEL.equals(action)) return view(context, hut, player, construct(context, hut.level(), hut.entity(), action));
        if (WorkMine.supports(hut.kind()) && (action.equals("dig:on") || action.equals("dig:off"))
                && hut.colony().available() && hut.entity().stage()==ColonyBlockEntity.teen_pro_YT_DONE) {
            hut.entity().excavation(action.equals("dig:on"));
            return view(context,hut,player,hut.entity().excavation()?"Добыча разрешена":"Добыча остановлена");
        }
        if (hut.kind().profession() != null) {
            if (teen_pro_YT_HIRE.equals(action)) return picker(context,hut,0,false);
            if (action.startsWith("hire:") || action.startsWith("free:"))
                return picker(context,hut,OrderOffice.page(action.substring(5)),action.startsWith("free:"));
            if (action.startsWith(teen_pro_YT_PICK)) return view(context, hut, player, hire(context, hut, player, action.substring(teen_pro_YT_PICK.length())));
        }
        if (!teen_pro_YT_CONNECT.equals(action)) return view(context, hut, player, "");
        if (hut.kind().storage()) return view(context, hut, player, warehouse(context, hut, player));
        return view(context, hut, player, hut.kind() == ColonyBlockKind.CARPENTER_HUT ? workshop(context, hut, player) : "");
    }

    static String construct(Context context, ServerLevel level, ColonyBlockEntity entity, String action) {
        if (context.life() == null || !context.life().active()) return RichText.key("screen.colonyloom.site.no_life");
        if ("upgrade".equals(action)) return Frontier.upgrade(context.life(), level, entity);
        ColonySites sites = context.life().sites();
        if (teen_pro_YT_CANCEL.equals(action)) return RichText.key(sites.cancel(level, entity) ? "screen.colonyloom.site.cancelled" : "screen.colonyloom.site.not_building");
        if (entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING) return RichText.key("screen.colonyloom.site.already");
        ColonyBlockKind neighbour = sites.conflict(level, entity);
        if (neighbour != null) return RichText.of("screen.colonyloom.site.overlap", RichText.key("block.colonyloom." + neighbour.id()));
        if (!sites.order(level, entity)) return RichText.key("screen.colonyloom.site.already");
        return RichText.key(builders(context, entity.colony()) == 0 ? "screen.colonyloom.site.ordered_no_builder" : "screen.colonyloom.site.ordered");
    }

    static int builders(Context context, UUID colonyId) {
        int count = 0;
        if (colonyId != null) for (CitizenRecord citizen : context.registry().citizens(colonyId))
            if (citizen.lifecycle() == CitizenRecord.Lifecycle.ALIVE && LifeIds.teen_pro_YT_BUILDER.equals(citizen.professionId())) count++;
        return count;
    }

    static void construction(Context context, ServerLevel level, ColonyBlockEntity entity, boolean manager, List<Line> lines, List<Choice> choices) {
        if (context.life() == null) {
            lines.add(new Line(RichText.key("screen.colonyloom.site.title"), RichText.key("screen.colonyloom.site.no_life"), -1));
            return;
        }
        ColonySites.Status status = context.life().sites().status(level, entity);
        int percent = status.total() <= 0 ? 0 : Math.min(100, status.done() * 100 / status.total());
        switch (status.stage()) {
            case ColonyBlockEntity.teen_pro_YT_BUILDING -> {
                lines.add(new Line(RichText.key("screen.colonyloom.site.title"), RichText.of("screen.colonyloom.site.building", Integer.toString(percent)), percent));
                BlockPos current = context.life().sites().current(entity.colony());
                if (current != null && !current.equals(entity.getBlockPos())) lines.add(new Line(RichText.key("screen.colonyloom.site.queued"), "", -1));
                if (entity.repairing()) lines.add(new Line("Ремонт","Восстановление только в пустых местах",-1));
                lines.add(new Line("Приоритет",entity.priority()+"/10"+(entity.paused()?"   ·   Пауза":""),-1));
                int builders = builders(context, entity.colony());
                lines.add(new Line(RichText.key("screen.colonyloom.site.builders"), Integer.toString(builders), -1));
                if (builders == 0) lines.add(new Line(RichText.key("screen.colonyloom.site.need_builder"), "", -1));
                String wait=WorkerNeeds.waiting(entity.missing());
                if (!wait.isBlank()) lines.add(new Line("Сейчас",wait,-1));
                var kindNext=ColonySites.kind(entity.getBlockState());
                if (kindNext!=null && !entity.upgrading() && entity.progress()<kindNext.plan().cells().size()) {
                    var next=kindNext.plan().cells().get(entity.progress());
                    int rot=ColonySites.turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
                    var at=ColonySites.world(entity.origin(),rot,next.x(),next.y(),next.z());
                    lines.add(new Line("Место работы",at.toShortString(),-1));
                    lines.add(new Line("Следующий шаг",next.material()==colonyloom.core.life.structure.BuildMaterial.CLEAR?"Расчистка":
                            RichText.key(ColonyMaterials.key(next.material())),-1));
                }
                if (status.missing() != null) lines.add(new Line(RichText.of("screen.colonyloom.site.waiting", RichText.key(ColonyMaterials.key(status.missing()))), "", -1));
                choices.add(new Choice(teen_pro_YT_CANCEL, RichText.key("screen.colonyloom.site.cancel"), manager));
            }
            case ColonyBlockEntity.teen_pro_YT_DONE -> {
                lines.add(new Line(RichText.key("screen.colonyloom.site.title"), RichText.key("screen.colonyloom.site.done"), -1));
                lines.add(new Line(RichText.key("frontier.tier"), entity.tier() + "/5", -1));
                if (entity.tier() < 5) choices.add(new Choice("upgrade", RichText.key("frontier.upgrade"), manager));
                choices.add(new Choice(teen_pro_YT_BUILD, RichText.key("screen.colonyloom.site.repair"), manager));
            }
            default -> {
                lines.add(new Line(RichText.key("screen.colonyloom.site.title"), RichText.key("screen.colonyloom.site.idle"), -1));
                ColonyBlockKind kind = ColonySites.kind(entity.getBlockState());
                if (kind != null) {
                    BuildPlan plan = kind.plan();
                    lines.add(new Line(RichText.of("screen.colonyloom.site.plot", Integer.toString(plan.maxX() - plan.minX() + 1),
                            Integer.toString(plan.maxZ() - plan.minZ() + 1), Integer.toString(Renovation.maxY(plan) + 1)), "", -1));
                }
                lines.add(new Line(RichText.key("screen.colonyloom.site.hint"), "", -1));
                choices.add(new Choice(teen_pro_YT_BUILD, RichText.key("screen.colonyloom.site.order"), manager));
            }
        }
        if (entity.stage()==ColonyBlockEntity.teen_pro_YT_DONE || entity.upgrading()) {
            String limit=switch(entity.tier()) {
                case 1 -> "Дерево и кожа";
                case 2 -> "Камень, золото и кольчуга";
                case 3 -> "Железо";
                case 4 -> "Алмаз";
                default -> "Незерит";
            };
            var jobKind=ColonySites.kind(entity.getBlockState());
            if (jobKind.profession()!=null) lines.add(new Line("Снаряжение до уровня "+entity.tier(),limit,-1));
        }
        var carried=context.life().sites().carriers(level,entity);
        if (entity.upgrading() || entity.stage()==ColonyBlockEntity.teen_pro_YT_DONE && entity.tier()<5) {
            var plan=ColonySites.kind(entity.getBlockState()).plan();
            var masonry=Renovation.block(entity.tier());
            var cells=Renovation.work(plan,entity.tier());
            int remaining=Renovation.missing(level,entity,entity.tier());
            int turns=ColonySites.turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
            lines.add(new Line("Изменения",Renovation.change(plan,entity.tier()),-1));
            if (entity.upgrading() && "blocked".equals(entity.missing()) && entity.progress()<cells.size()) {
                var c=cells.get(entity.progress()).cell();
                var pos=ColonySites.world(entity.origin(),turns,c.x(),c.y(),c.z());
                lines.add(new Line("Помеха",pos.toShortString(),-1));
            }
            int cost=entity.upgrading()?entity.upgradeIron():Math.max(1,entity.tier()*4-Science.rank(level,entity.colony(),Science.HOMES,4));
            var stores=Frontier.stores(context.life(),level,entity.colony()).stream().filter(s->s.container() instanceof BlockEntity).toList();
            var reserve=ColonySites.caravans(level,entity.colony()).stream().map(ColonyStock.Store::of).toList();
            lines.add(new Line("Улучшение",entity.tier()+" → "+(entity.tier()+1),-1));
            if (entity.upgrading() && entity.missing()!=null) lines.add(new Line("Ожидание", switch(entity.missing()) {
                case "pickaxe" -> "Кирка по уровню мастерской";
                case "blocked" -> "Освободите место для кладки";
                case "delivery" -> "Строитель идёт за материалом";
                case "iron_ingot" -> "Железные слитки";
                default -> "Нужна кладка или место в сумке";
            },-1));
            if (context.life().sites().settings().freeMaterials()) {
                lines.add(new Line(RichText.key("screen.colonyloom.site.materials_free"),"",-1));
            } else {
                for (var item:List.of(masonry,net.minecraft.world.item.Items.IRON_INGOT)) {
                    int need=item==masonry?remaining:cost;
                    int have=ColonyStock.count(stores,s->s.is(item));
                    int bag=ColonyStock.count(carried,s->s.is(item));
                    if (have+bag<need) lines.add(new Line("Не хватает",item==masonry?"Кладка × "+(need-have-bag):"Железо × "+(need-have-bag),-1));
                    int cargo=ColonyStock.count(reserve,s->s.is(item));
                    int total=item==masonry?cells.size():cost;
                    lines.add(new SiteBill(total-need,total,have,cargo,false,bag,0).line(RichText.key(item.getDescriptionId())));
                }
                boolean yard=plan.cells().stream().noneMatch(Renovation::foundation);
                lines.add(new Line("Инструмент",yard?"Лопата или кирка":"Кирка",-1));
            }
        }
        if (!entity.upgrading() && !entity.repairing() && entity.stage()!=ColonyBlockEntity.teen_pro_YT_DONE)
            lines.add(new Line("Расчистка","Кирка, топор, лопата",-1));
        if (status.skipped() > 0) lines.add(new Line(RichText.key("screen.colonyloom.site.skipped"), Integer.toString(status.skipped()), -1));
        if (entity.upgrading() || entity.stage()==ColonyBlockEntity.teen_pro_YT_DONE) return;
        boolean free=context.life().sites().settings().freeMaterials();
        if (free) lines.add(new Line(RichText.key("screen.colonyloom.site.materials_free"),"",-1));
        var plan=ColonySites.kind(entity.getBlockState()).plan();
        if (entity.repairing() && entity.tier()>1) {
            var stores=Frontier.stores(context.life(),level,entity.colony()).stream().filter(s->s.container() instanceof BlockEntity).toList();
            for (int t=1;t<entity.tier();t++) {
                var item=Renovation.block(t);
                int need=Renovation.missing(level,entity,t);
                if (need>0) lines.add(new SiteBill(0,need,ColonyStock.count(stores,s->s.is(item)),0,free,ColonyStock.count(carried,s->s.is(item)),0)
                        .line(RichText.key(item.getDescriptionId())));
            }
        }
        for (var entry:plan.materials(0).entrySet()) {
            var key=entry.getKey();
            int total=status.placed().getOrDefault(key,0)+status.needed().getOrDefault(key,0)+status.unknown().getOrDefault(key,0);
            if (total<=0) continue;
            var bill=new SiteBill(status.placed().getOrDefault(key,0),total,
                    status.stock().getOrDefault(key,0),status.caravan().getOrDefault(key,0),free,status.carried().getOrDefault(key,0),status.unknown().getOrDefault(key,0));
            lines.add(bill.line(RichText.key(ColonyMaterials.key(key))));
        }
    }

    private static Hut hut(Context context, ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (player.level() != level || !level.isLoaded(pos) || player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > teen_pro_YT_REACH * teen_pro_YT_REACH) return null;
        if (!(level.getBlockState(pos).getBlock() instanceof ColonyBlock block) || block.kind() == ColonyBlockKind.TOWN_HALL) return null;
        if (!(level.getBlockEntity(pos) instanceof ColonyBlockEntity entity)) return null;
        ColonyRuntime colony = ColonyFounding.find(context.registry(), ColonyFounding.colonyOf(context.registry(), level, pos));
        if (colony == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hut.unbound"));
            return null;
        }
        if (colony.rank(player.getUUID()) == null && !player.hasPermissions(2)) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.life.no_access"));
            return null;
        }
        return new Hut(level, pos, entity, block.kind(), colony, manager(player, colony));
    }

    static boolean manager(ServerPlayer player, ColonyRuntime colony) {
        MemberRank rank = colony.rank(player.getUUID());
        return rank == MemberRank.OWNER || rank == MemberRank.MANAGER || player.hasPermissions(2);
    }

    static Line blueprint(ColonyBlockEntity entity) {
        var state=entity.getBlockState();
        return new Line("ui:site",ColonySites.kind(state).id()+","+ColonySites.turns(state.getValue(ColonyBlock.teen_pro_YT_FACING))
                +","+entity.tier()+","+entity.stage()+","+entity.upgrading(),-1);
    }

    private static LifePayloads.Building view(Context context, Hut hut, ServerPlayer player, String notice) {
        List<Line> lines = new ArrayList<>();
        List<Choice> choices = new ArrayList<>();
        lines.add(blueprint(hut.entity()));
        if (WorkMine.supports(hut.kind())) {
            boolean on=hut.entity().excavation();
            var center=WorkMine.center(hut.entity());
            lines.add(new Line("Центр выработки 5 × 5",point(center),-1));
            lines.add(new Line("Глубина","До "+WorkMine.depth(hut.entity().tier())+" блоков. Включайте только на свободной земле.",-1));
            choices.add(new Choice(on?"dig:off":"dig:on",on?"Остановить добычу":"Разрешить добычу",hut.manager() && hut.entity().stage()==ColonyBlockEntity.teen_pro_YT_DONE));
        }
        if (context.life()!=null && colonyloom.core.life.work.CraftBook.workshop(hut.kind().id())!=null)
            choices.add(new Choice("craft:0","Рецепты и запас",true));
        if (Science.CAMPUS.contains(hut.kind())) choices.add(new Choice("sci:all","Исследования",context.life()!=null && context.life().active()));
        String profession = hut.kind().profession();
        if (profession != null) {
            List<CitizenRecord> workers = workers(context, hut);
            lines.add(new Line(RichText.of("screen.colonyloom.hut.workers", LifeCards.profession(profession)), Integer.toString(workers.size()), -1));
            for (int i = 0; i < Math.min(teen_pro_YT_WORKERS, workers.size()); i++) lines.add(new Line(name(context, workers.get(i)), status(context, hut, workers.get(i)), -1));
            if (workers.size() > teen_pro_YT_WORKERS) lines.add(new Line(RichText.of("screen.colonyloom.hut.more", Integer.toString(workers.size() - teen_pro_YT_WORKERS)), "", -1));
            choices.add(new Choice(teen_pro_YT_HIRE, RichText.of("screen.colonyloom.hut.hire", LifeCards.profession(profession)), hut.manager() && workers.isEmpty()));
            work(hut, lines);
        }
        if (hut.kind().storage()) {
            lines.add(new Line(RichText.key("screen.colonyloom.hut.warehouses"), Integer.toString(registered(context, hut, teen_pro_YT_WAREHOUSE).size()), -1));
            lines.add(new Line(RichText.key("screen.colonyloom.hut.containers_near"), Integer.toString(containers(hut, false).size()), -1));
            lines.add(new Line(RichText.key("screen.colonyloom.hut.warehouse_hint"), "", -1));
            choices.add(new Choice(teen_pro_YT_CONNECT, RichText.key("screen.colonyloom.hut.connect_warehouse"), hut.manager()));
        }
        switch (hut.kind()) {
            case CARPENTER_HUT -> {
                StorageRegistry.Workshop workshop = workshop(context, hut);
                lines.add(new Line(RichText.key("screen.colonyloom.hut.workshop"), RichText.key(workshop == null ? "screen.colonyloom.hut.no" : "screen.colonyloom.hut.yes"), -1));
                if (workshop == null) {
                    lines.add(new Line(RichText.key("screen.colonyloom.hut.table_near"), RichText.key(table(hut) == null ? "screen.colonyloom.hut.no" : "screen.colonyloom.hut.yes"), -1));
                    lines.add(new Line(RichText.key("screen.colonyloom.hut.barrel_near"), RichText.key(containers(hut, true).isEmpty() ? "screen.colonyloom.hut.no" : "screen.colonyloom.hut.yes"), -1));
                    lines.add(new Line(RichText.key("screen.colonyloom.hut.workshop_hint"), "", -1));
                }
                choices.add(new Choice(teen_pro_YT_CONNECT, RichText.key("screen.colonyloom.hut.connect_workshop"), hut.manager() && workshop == null));
            }
            case BUILDER_HUT -> sites(context, hut, lines);
            case INFIRMARY -> patients(context, hut, lines);
            default -> {}
        }
        construction(context, hut.level(), hut.entity(), hut.manager(), lines, choices);
        if (lines.size() > LifePayloads.teen_pro_YT_BUILDING_LINES) lines = new ArrayList<>(lines.subList(0, LifePayloads.teen_pro_YT_BUILDING_LINES));
        return new LifePayloads.Building(hut.pos().asLong(), RichText.key("block.colonyloom." + hut.kind().id()), hut.colony().name(), lines, choices, notice);
    }

    private static LifePayloads.Building recipes(Context context,Hut hut,String action) {
        var recipes=colonyloom.core.life.work.CraftBook.workshop(hut.kind().id()).recipes();
        var parts=action.split(":");
        int pages=Math.max(1,(recipes.size()+5)/6);
        int page=parts.length<2?0:Math.min(pages-1,OrderOffice.page(parts[1]));
        var h=hut.entity();
        String notice="";
        if (parts.length==4 && hut.manager()) {
            int index=OrderOffice.page(parts[2]);
            if (index/6==page && index<recipes.size() && Integer.toString(index).equals(parts[2])) {
                int target=h.recipeTarget(index,recipes.get(index).limit());
                boolean preferred=index==h.preferredRecipe();
                switch (parts[3]) {
                    case "add" -> target=Math.min(256,target+8);
                    case "sub" -> target=Math.max(0,target-8);
                    case "first" -> preferred=!preferred;
                    case "toggle" -> target=target>0?0:recipes.get(index).limit();
                    default -> {return recipes(context,hut,"craft:"+page);}
                }
                h.production(index,target,preferred && target>0);
                notice="План производства обновлён";
            }
        }
        var lines=new ArrayList<Line>();
        var choices=new ArrayList<Choice>();
        lines.add(new Line("ui:office","recipes,"+page+","+pages,-1));
        var local=containers(hut,false);
        var bins=new ArrayList<>(context.life().jobs().stores(hut.level(),local));
        bins.addAll(context.life().jobs().depot(hut.level(),hut.colony().colonyId(),local));
        bins.add(ColonyStock.Store.of(h.basket()));
        for (int i=page*6;i<Math.min(page*6+6,recipes.size());i++) {
            var recipe=recipes.get(i);
            var main=recipe.main();
            int goal=h.recipeTarget(i,recipe.limit());
            int have=ColonyStock.count(bins,WorkItems.filter(main.id()));
            String actionId="craft:"+page+":"+i+":";
            lines.add(new Line(WorkCraft.output(main),main.id(),goal==0?-1:Math.min(100,have*100/goal)));
            lines.add(new Line(WorkCraft.inputs(recipe),(i==h.preferredRecipe()?"★ ":"")+have+" / "+goal,-1));
            choices.add(new Choice(actionId+"sub","−8",hut.manager() && goal>0));
            choices.add(new Choice(actionId+"add","+8",hut.manager() && goal<256));
            choices.add(new Choice(actionId+"first",h.preferredRecipe()==i?"Сброс":"Первым",hut.manager() && goal>0));
            choices.add(new Choice(actionId+"toggle",goal==0?"Пуск":"Стоп",hut.manager()));
        }
        choices.add(new Choice("craft:"+page,"Обновить",true));
        choices.add(new Choice("open","В мастерскую",true));
        return new LifePayloads.Building(hut.pos().asLong(),"Производство","#block.colonyloom."+hut.kind().id(),lines,choices,notice);
    }

    private static void sites(Context context, Hut hut, List<Line> lines) {
        BlockPos current = context.life() == null ? null : context.life().sites().current(hut.colony().colonyId());
        if (current == null || !hut.level().isLoaded(current)) {
            lines.add(new Line(RichText.key("screen.colonyloom.site.work"), RichText.key("screen.colonyloom.site.no_work"), -1));
            return;
        }
        ColonyBlockKind kind = ColonySites.kind(hut.level().getBlockState(current));
        if (kind == null || !(hut.level().getBlockEntity(current) instanceof ColonyBlockEntity entity)) return;
        ColonySites.Status status = context.life().sites().status(hut.level(), entity);
        int percent = status.total() <= 0 ? 0 : Math.min(100, status.done() * 100 / status.total());
        lines.add(new Line(RichText.key("screen.colonyloom.site.work"), RichText.key("block.colonyloom." + kind.id()), -1));
        lines.add(new Line(RichText.of("screen.colonyloom.site.at", point(current)), RichText.of("screen.colonyloom.site.percent", Integer.toString(percent)), percent));
    }

    static Skill aptitude(ColonyBlockKind kind) {
        var workshop=colonyloom.core.life.work.CraftBook.workshop(kind.id());
        if (workshop!=null) return workshop.skill();
        return switch (kind) {
            case BUILDER_HUT -> Skill.CONSTRUCTION;
            case INFIRMARY -> Skill.MEDICINE;
            case COURIER_HUT -> Skill.HAULING;
            case SCHOOL, LIBRARY, UNIVERSITY, ARCHERY, INSTITUTE, COMBAT_ACADEMY -> Skill.TEACHING;
            case LABORATORY -> Skill.MEDICINE;
            case CARPENTER_HUT -> Skill.CRAFTING;
            case LUMBERJACK, MINER, QUARRY, GUARD_TOWER, BARRACKS, BARRACKS_TOWER, GATEHOUSE, NETHER_WORKER -> Skill.ATHLETICS;
            default -> Skill.FARMING;
        };
    }

    private record Candidate(CitizenRecord citizen,int level) {}
    private static LifePayloads.Building picker(Context context,Hut hut,int page,boolean free) {
        String profession=hut.kind().profession();
        Skill skill=aptitude(hut.kind());
        List<Candidate> candidates=new ArrayList<>();
        for (var c:context.registry().citizens(hut.colony().colonyId())) {
            if (c.lifecycle()!=CitizenRecord.Lifecycle.ALIVE || free && c.professionId()!=null) continue;
            if (hut.entity().pinned(c.citizenId())) continue;
            var state=context.life()==null?null:context.life().life().byBody(c.citizenId());
            if (state!=null && (state.deceased() || state.child())) continue;
            candidates.add(new Candidate(c,state==null?0:state.level(skill)));
        }
        candidates.sort(Comparator.comparingInt(Candidate::level).reversed()
                .thenComparing(c->c.citizen().professionId()!=null).thenComparing(c->c.citizen().citizenId()));
        int perPage=teen_pro_YT_CANDIDATES;
        int pages=Math.max(1,(candidates.size()+perPage-1)/perPage);
        page=Math.clamp(page,0,pages-1);
        String tab=free?"free":"hire";
        var lines=new ArrayList<Line>();
        var choices=new ArrayList<Choice>();
        lines.add(new Line("ui:office",tab+","+page+","+pages,-1));
        for (int i=page*perPage;i<Math.min(candidates.size(),page*perPage+perPage);i++) {
            var c=candidates.get(i);
            var worker=c.citizen();
            boolean eligible=hut.entity().canAssign(worker.citizenId()) && (worker.assignedWorkId()==null || profession.equals(worker.professionId()));
            lines.add(new Line(name(context,worker),job(worker.professionId()),Math.min(100,c.level()*5)));
            lines.add(new Line("#colonyloom.skill."+skill.id(),Integer.toString(c.level()),-1));
            choices.add(new Choice(teen_pro_YT_PICK+worker.citizenId(),eligible?"Назначить":hut.entity().staff().isEmpty()?"На задании":"Место занято",eligible));
        }
        choices.add(new Choice(tab+":"+page,"Обновить",true));
        choices.add(new Choice("open","В здание",true));
        return new LifePayloads.Building(hut.pos().asLong(),"Найм","#block.colonyloom."+hut.kind().id(),lines,choices,"");
    }

    private static String hire(Context context, Hut hut, ServerPlayer player, String text) {
        UUID citizenId;
        try {
            citizenId = UUID.fromString(text);
        } catch (IllegalArgumentException malformed) {
            return RichText.key("screen.colonyloom.hut.gone");
        }
        CitizenRecord citizen = context.registry().findCitizen(citizenId).orElse(null);
        if (citizen == null || !citizen.colonyId().equals(hut.colony().colonyId()) || citizen.lifecycle() != CitizenRecord.Lifecycle.ALIVE) return RichText.key("screen.colonyloom.hut.gone");
        String profession = hut.kind().profession();
        var resident=context.life()==null?null:context.life().life().byBody(citizenId);
        if (resident!=null && (resident.deceased() || resident.child())) return "Нужен взрослый житель";
        if (!hut.entity().canAssign(citizenId)) return "Нет свободного места для назначения";
        if (citizen.assignedWorkId()!=null && !profession.equals(citizen.professionId())) return "Сначала дождитесь окончания поручения";
        List<String> answer=profession.equals(citizen.professionId()) ? List.of() : run(context,player,"colonyloom citizen assign "+citizenId+" "+profession);
        CitizenRecord after = context.registry().findCitizen(citizenId).orElse(null);
        if (after == null || !profession.equals(after.professionId())) return plain(answer);
        if (context.life()!=null) {
            if (!hut.entity().assign(citizenId,true)) return "Нет свободного места для назначения";
            for (var other:colonyloom.minecraft.life.block.ColonyBlocks.loaded(hut.level()))
                if (other!=hut.entity() && hut.colony().colonyId().equals(other.colony())) other.assign(citizenId,false);
            context.life().jobs().changed();
        }
        if (hut.kind() == ColonyBlockKind.CARPENTER_HUT) {
            StorageRegistry.Workshop workshop = workshop(context, hut);
            if (workshop == null) return RichText.of("screen.colonyloom.hut.hired_no_workshop", name(context, after));
            answer = run(context, player, "colonyloom citizen workplace " + citizenId + " " + workshop.id());
            after = context.registry().findCitizen(citizenId).orElse(null);
            if (after == null || !workshop.id().equals(after.workplaceId())) return plain(answer);
        }
        return RichText.of("screen.colonyloom.hut.hired", name(context, after), LifeCards.profession(profession));
    }

    private static String warehouse(Context context, Hut hut, ServerPlayer player) {
        List<BlockPos> found = containers(hut, false);
        if (found.isEmpty()) return RichText.key("screen.colonyloom.hut.no_containers");
        int connected = 0;
        String failure = null;
        for (BlockPos pos : found) {
            if (registration(context, hut, pos) != null) continue;
            List<String> answer = run(context, player, "colonyloom storage register " + hut.colony().colonyId() + " " + coordinates(pos) + " " + teen_pro_YT_WAREHOUSE);
            if (registration(context, hut, pos) != null) connected++;
            else if (failure == null) failure = plain(answer);
        }
        if (connected == 0 && failure != null) return failure;
        return RichText.of("screen.colonyloom.hut.connected", Integer.toString(connected));
    }

    private static String workshop(Context context, Hut hut, ServerPlayer player) {
        BlockPos table = table(hut);
        if (table == null) return RichText.key("screen.colonyloom.hut.need_table");
        List<BlockPos> barrels = containers(hut, true);
        BlockPos barrel = null;
        for (BlockPos pos : barrels) {
            StorageRegistry.Registration existing = registration(context, hut, pos);
            if (existing == null || teen_pro_YT_WORKSHOP_ROLE.equals(existing.role())) { barrel = pos; break; }
        }
        if (barrel == null) return RichText.key("screen.colonyloom.hut.need_barrel");
        if (registration(context, hut, barrel) == null) {
            List<String> answer = run(context, player, "colonyloom storage register " + hut.colony().colonyId() + " " + coordinates(barrel) + " " + teen_pro_YT_WORKSHOP_ROLE);
            if (registration(context, hut, barrel) == null) return plain(answer);
        }
        List<String> answer = run(context, player, "colonyloom building register " + hut.colony().colonyId() + " " + coordinates(table) + " " + coordinates(barrel));
        UUID workshopId = null;
        for (String line : answer) {
            Matcher matcher = teen_pro_YT_WORKSHOP.matcher(line);
            if (matcher.find()) {
                try {
                    workshopId = UUID.fromString(matcher.group(1));
                } catch (IllegalArgumentException malformed) {
                    workshopId = null;
                }
                break;
            }
        }
        if (workshopId == null) return plain(answer);
        hut.entity().workshop(workshopId);
        int placed = 0;
        for (CitizenRecord worker : workers(context, hut)) {
            if (worker.workplaceId() != null) continue;
            run(context, player, "colonyloom citizen workplace " + worker.citizenId() + " " + workshopId);
            placed++;
        }
        return RichText.of("screen.colonyloom.hut.workshop_ready", Integer.toString(placed));
    }

    private static void patients(Context context, Hut hut, List<Line> lines) {
        lines.add(new Line(RichText.key("screen.colonyloom.hut.infirmary_hint"), "", -1));
        if (context.life() == null) return;
        List<LifeState> sick = new ArrayList<>();
        for (LifeState state : context.life().life().states()) {
            if (state.deceased() || !state.colonyId().equals(hut.colony().colonyId())) continue;
            for (Condition condition : state.conditions()) if (condition.visible()) { sick.add(state); break; }
        }
        lines.add(new Line(RichText.key("screen.colonyloom.hut.patients"), Integer.toString(sick.size()), -1));
        for (int i = 0; i < Math.min(teen_pro_YT_PATIENTS, sick.size()); i++) {
            LifeState state = sick.get(i);
            int visible = 0, waiting = 0;
            for (Condition condition : state.conditions()) {
                if (!condition.visible()) continue;
                visible++;
                if (condition.needsTending()) waiting++;
            }
            lines.add(new Line(RichText.literal(state.fullName()),
                    RichText.of(waiting > 0 ? "screen.colonyloom.hut.patient_waiting" : "screen.colonyloom.hut.patient_tended", Integer.toString(visible)), -1));
        }
        if (sick.size() > teen_pro_YT_PATIENTS) lines.add(new Line(RichText.of("screen.colonyloom.hut.more", Integer.toString(sick.size() - teen_pro_YT_PATIENTS)), "", -1));
    }

    private static List<CitizenRecord> workers(Context context, Hut hut) {
        List<CitizenRecord> found = new ArrayList<>();
        for (CitizenRecord citizen : context.registry().citizens(hut.colony().colonyId())) {
            if (citizen.lifecycle()!=CitizenRecord.Lifecycle.ALIVE || !hut.kind().profession().equals(citizen.professionId())) continue;
            if (!hut.entity().pinned(citizen.citizenId())) continue;
            found.add(citizen);
        }
        found.sort(Comparator.comparing(CitizenRecord::citizenId));
        return found;
    }

    private static void work(Hut hut, List<Line> lines) {
        WorkRole role = WorkRole.of(hut.kind());
        if (role == null) return;
        if (hut.entity().stage() != ColonyBlockEntity.teen_pro_YT_DONE) lines.add(new Line(RichText.key("screen.colonyloom.work.not_built"), "", -1));
        role.describe(hut.kind(), lines);
        int carried = 0;
        for (int slot = 0; slot < hut.entity().basket().getContainerSize(); slot++) carried += hut.entity().basket().getItem(slot).getCount();
        if (carried > 0) lines.add(new Line(RichText.key("screen.colonyloom.work.basket"), Integer.toString(carried), -1));
    }

    private static String status(Context context, Hut hut, CitizenRecord citizen) {
        if (hut.kind() == ColonyBlockKind.CARPENTER_HUT && citizen.workplaceId() == null) return RichText.key("screen.colonyloom.hut.no_workplace");
        LifeState state = context.life() == null ? null : context.life().life().byBody(citizen.citizenId());
        WorkRole role = WorkRole.of(hut.kind());
        if (role != null && state != null) {
            ColonyJobs jobs = context.life().jobs();
            BlockPos place = jobs.workplace(state.citizenId());
            if (place == null) return RichText.key(hut.entity().stage() == ColonyBlockEntity.teen_pro_YT_DONE ? "screen.colonyloom.work.soon" : "screen.colonyloom.work.unbuilt");
            if (!place.equals(hut.pos())) return RichText.of("screen.colonyloom.work.elsewhere", point(place));
            if (jobs.resting(state.citizenId())) return RichText.key("screen.colonyloom.work.resting");
            if (state.activity() == null || !role.activity().equals(state.activity().activityId())) return RichText.key("screen.colonyloom.work.off");
            String status = jobs.status(state.citizenId());
            return status.isEmpty() ? RichText.key("screen.colonyloom.work.going") : status;
        }
        boolean working = citizen.assignedWorkId() != null || state != null && state.activity() != null && LifeIds.teen_pro_YT_WORK_SITE.equals(state.activity().activityId());
        return RichText.key(working ? "screen.colonyloom.hut.working" : "screen.colonyloom.hut.idle");
    }

    private static String name(Context context, CitizenRecord citizen) {
        LifeState state = context.life() == null ? null : context.life().life().byBody(citizen.citizenId());
        return state != null ? RichText.literal(state.fullName()) : citizen.citizenId().toString().substring(0, 8);
    }

    static List<String> run(Context context, ServerPlayer player, String command) {
        return LifeCitizens.run(context.server(), player.createCommandSourceStack(), command);
    }

    static String plain(List<String> answer) {
        String text = answer.isEmpty() ? "?" : String.join(" / ", answer);
        int start = 0;
        while (start < text.length() && (text.charAt(start) == '@' || text.charAt(start) == '#')) start++;
        text = text.substring(start);
        if (text.isEmpty()) return "?";
        return text.length() > teen_pro_YT_ANSWER ? text.substring(0, teen_pro_YT_ANSWER) : text;
    }

    private static WorldPosition address(ServerLevel level, BlockPos pos) {
        return new WorldPosition(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static StorageRegistry.Registration registration(Context context, Hut hut, BlockPos pos) {
        WorldPosition address = address(hut.level(), pos);
        for (StorageRegistry.Registration registration : context.registry().storage().registrations(hut.colony().colonyId())) {
            if (registration.address().equals(address) || registration.positions().contains(address)) return registration;
        }
        return null;
    }

    private static List<StorageRegistry.Registration> registered(Context context, Hut hut, String role) {
        List<StorageRegistry.Registration> found = new ArrayList<>();
        for (StorageRegistry.Registration registration : context.registry().storage().registrations(hut.colony().colonyId())) if (role.equals(registration.role())) found.add(registration);
        return found;
    }

    private static StorageRegistry.Workshop workshop(Context context, Hut hut) {
        UUID id = hut.entity().workshop();
        if (id == null) return null;
        for (StorageRegistry.Workshop workshop : context.registry().storage().workshops()) {
            if (workshop.id().equals(id) && workshop.colonyId().equals(hut.colony().colonyId())) return workshop;
        }
        return null;
    }

    private static List<BlockPos> containers(Hut hut, boolean barrelsOnly) {
        List<BlockPos> found = new ArrayList<>();
        if (hut.kind().storage() && !barrelsOnly) {
            ColonySites.storages(hut.level(), hut.entity().origin(), hut.level().getBlockState(hut.pos()), found, teen_pro_YT_STORAGES);
            found.sort(Comparator.comparingLong(BlockPos::asLong));
            return found;
        }
        for (BlockPos pos : BlockPos.betweenClosed(hut.pos().offset(-teen_pro_YT_SCAN, -teen_pro_YT_SCAN, -teen_pro_YT_SCAN), hut.pos().offset(teen_pro_YT_SCAN, teen_pro_YT_SCAN, teen_pro_YT_SCAN))) {
            if (!hut.level().isLoaded(pos)) continue;
            BlockEntity entity = hut.level().getBlockEntity(pos);
            if (entity instanceof BarrelBlockEntity || !barrelsOnly && entity instanceof ChestBlockEntity) found.add(pos.immutable());
        }
        return found;
    }

    private static BlockPos table(Hut hut) {
        for (BlockPos pos : BlockPos.betweenClosed(hut.pos().offset(-teen_pro_YT_SCAN, -teen_pro_YT_SCAN, -teen_pro_YT_SCAN), hut.pos().offset(teen_pro_YT_SCAN, teen_pro_YT_SCAN, teen_pro_YT_SCAN))) {
            if (hut.level().isLoaded(pos) && hut.level().getBlockState(pos).is(Blocks.CRAFTING_TABLE)) return pos.immutable();
        }
        return null;
    }

    private static String job(String professionId) {
        return professionId == null ? RichText.key("screen.colonyloom.hut.unemployed") : LifeCards.profession(professionId);
    }

    private static String coordinates(BlockPos pos) { return pos.getX() + " " + pos.getY() + " " + pos.getZ(); }

    private static String point(BlockPos pos) { return pos.getX() + " " + pos.getY() + " " + pos.getZ(); }
}

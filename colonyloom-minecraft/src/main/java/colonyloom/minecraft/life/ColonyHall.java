package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.life.RichText;
import colonyloom.core.life.state.Condition;
import colonyloom.core.life.state.Journal;
import colonyloom.core.life.state.LifeState;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.net.LifePayloads;
import colonyloom.minecraft.life.net.LifePayloads.Choice;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import colonyloom.minecraft.life.net.LifePayloads.Row;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class ColonyHall {
    public static final String teen_pro_YT_TAB = "tab:";
    public static final String teen_pro_YT_CARD = "card:";
    static final String teen_pro_YT_PAGE = "page:";
    static final String teen_pro_YT_MAYOR = "mayor";
    static final String teen_pro_YT_APPOINT = "appoint:";
    static final String teen_pro_YT_DISMISS = "dismiss";
    static final String teen_pro_YT_MANAGE = "manage";
    static final int teen_pro_YT_OVERVIEW = 0, teen_pro_YT_CITIZENS = 1, teen_pro_YT_BUILDINGS = 2, teen_pro_YT_HEALTH = 3, teen_pro_YT_SOCIAL = 4, teen_pro_YT_JOURNAL = 5;
    static final int teen_pro_YT_PAGE_ROWS = 25;
    static final int teen_pro_YT_PAGE_CITIZENS = 28;
    static final int teen_pro_YT_MAX_PAGE = 10_000;
    static final List<String> teen_pro_YT_TABS = List.of(RichText.key("screen.colonyloom.hall.tab.overview"), RichText.key("screen.colonyloom.hall.tab.citizens"),
            RichText.key("screen.colonyloom.hall.tab.buildings"), RichText.key("screen.colonyloom.life.tab.health"), RichText.key("screen.colonyloom.life.tab.social"),
            RichText.key("screen.colonyloom.life.tab.journal"), RichText.key("war.tab"), RichText.key("realm.map"));

    record Hall(ServerLevel level, BlockPos pos, ColonyBlockEntity entity, ColonyRuntime colony, boolean manager) {}

    private ColonyHall() {}

    public static LifePayloads.Building open(ColonyBuildings.Context context, ServerLevel level, BlockPos pos, ServerPlayer player) {
        var offer=claim(context,level,pos,player,false);
        if (offer!=null) return offer;
        Hall hall = hall(context, level, pos, player);
        return hall == null ? null : view(context, hall, teen_pro_YT_OVERVIEW, 0, "");
    }

    public static LifePayloads.Building act(ColonyBuildings.Context context, ServerLevel level, BlockPos pos, ServerPlayer player, String action) {
        if ("village:claim".equals(action)) return claim(context,level,pos,player,true);
        Hall hall = hall(context, level, pos, player);
        if (hall == null) return null;
        if (action.startsWith("find:")) {
            var fields=action.split(":",3);
            int page=fields.length>1?OrderOffice.page(fields[1]):0;
            String name=fields.length>2?query(fields[2]):"";
            return view(context,hall,teen_pro_YT_CITIZENS,page,"",name);
        }
        if (action.startsWith("office:") && context.life()!=null && context.life().active() && hall.colony().available())
            return OrderOffice.open(context,hall,player,action);
        if (action.equals("project") || action.startsWith("project:")) {
            String notice="";
            if (action.startsWith("project:") && hall.manager()) {
                String op=action.substring(8);
                if (List.of("build","cancel","upgrade").contains(op))
                    notice=ColonyBuildings.construct(context,level,hall.entity(),op);
            }
            List<Line> lines=new ArrayList<>();
            List<Choice> choices=new ArrayList<>();
            lines.add(ColonyBuildings.blueprint(hall.entity()));
            ColonyBuildings.construction(context,level,hall.entity(),hall.manager(),lines,choices);
            choices.replaceAll(c->new Choice("project:"+c.id(),c.label(),c.enabled()));
            choices.add(new Choice("tab:0","К ратуше",true));
            return new LifePayloads.Building(pos.asLong(),RichText.key("block.colonyloom.town_hall"),hall.colony().name(),lines,choices,notice);
        }
        if (action.startsWith("hut:")) {
            String[] fields=action.split(":",4);
            if (fields.length!=4) return null;
            int page=number(fields[1],teen_pro_YT_MAX_PAGE);
            BlockPos target;
            try { target=BlockPos.of(Long.parseLong(fields[2])); }
            catch (NumberFormatException invalid) { return null; }
            var detail=ColonyBuildings.remote(context,level,target,player,hall.colony(),fields[3]);
            if (detail==null) return view(context,hall,teen_pro_YT_BUILDINGS,page,RichText.key("screen.colonyloom.hall.refresh_list"));
            List<Choice> actions=new ArrayList<>();
            String prefix="hut:"+page+":"+target.asLong()+":";
            if (detail.choices().size()<LifePayloads.teen_pro_YT_CHOICES)
                actions.add(new Choice("page:2:"+page,RichText.key("screen.colonyloom.hall.tab.buildings"),true));
            for (Choice c:detail.choices()) actions.add(new Choice(prefix+c.id(),c.label(),c.enabled()));
            return new LifePayloads.Building(pos.asLong(),detail.title(),detail.subtitle(),teen_pro_YT_TABS,
                    teen_pro_YT_BUILDINGS,detail.lines(),actions,detail.notice());
        }
        if (action.startsWith(teen_pro_YT_TAB)) return view(context, hall, number(action.substring(teen_pro_YT_TAB.length()), teen_pro_YT_TABS.size() - 1), 0, "");
        if (action.startsWith(teen_pro_YT_PAGE)) {
            String[] parts = action.substring(teen_pro_YT_PAGE.length()).split(":", 2);
            return view(context, hall, number(parts[0], teen_pro_YT_TABS.size() - 1), parts.length < 2 ? 0 : number(parts[1], teen_pro_YT_MAX_PAGE), "");
        }
        if (action.startsWith("sci:") && context.life()!=null && context.life().active() && hall.colony().available())
            return Science.screen(context.life(),level,pos,hall.colony().colonyId(),action,hall.manager());
        if (teen_pro_YT_MANAGE.equals(action)) {
            List<String> answer = ColonyBuildings.run(context, player, "colonyloom ui " + hall.colony().colonyId());
            return answer.contains("UI_OPENED") ? null : view(context, hall, teen_pro_YT_OVERVIEW, 0, ColonyBuildings.plain(answer));
        }
        if (ColonyBuildings.teen_pro_YT_BACK.equals(action)) return view(context, hall, teen_pro_YT_OVERVIEW, 0, "");
        if (action.startsWith("realm:") && context.life()!=null && context.life().active()) {
            String[] args=action.split(":",4);
            var view=context.life().campaign().strategy(context.life(),level,hall.entity(),player,args);
            if (view!=null) return new LifePayloads.Building(hall.pos().asLong(),RichText.key("realm.map"),hall.colony().name(),
                    teen_pro_YT_TABS,7,view.lines(),view.choices(),view.notice());
        }
        if ("back".equals(action)) return view(context,hall,teen_pro_YT_OVERVIEW,0,"");
        if (!hall.manager()) return view(context, hall, teen_pro_YT_OVERVIEW, 0, RichText.key("screen.colonyloom.hut.managers_only"));
        if (action.startsWith("war:") && context.life()!=null && context.life().active())
            return view(context,hall,6,0,context.life().campaign().order(context.life(),level,hall.entity(),player,action));
        if ("upgrade".equals(action) || ColonyBuildings.teen_pro_YT_BUILD.equals(action) || ColonyBuildings.teen_pro_YT_CANCEL.equals(action))
            return view(context, hall, teen_pro_YT_OVERVIEW, 0, ColonyBuildings.construct(context, level, hall.entity(), action));
        if (teen_pro_YT_MAYOR.equals(action)) return picker(context, hall);
        if (teen_pro_YT_DISMISS.equals(action)) {
            hall.entity().mayor(null);
            return view(context, hall, teen_pro_YT_OVERVIEW, 0, RichText.key("screen.colonyloom.hall.mayor_dismissed"));
        }
        if (action.startsWith(teen_pro_YT_APPOINT)) return view(context, hall, teen_pro_YT_OVERVIEW, 0, appoint(context, hall, action.substring(teen_pro_YT_APPOINT.length())));
        return view(context, hall, teen_pro_YT_OVERVIEW, 0, "");
    }

    private static LifePayloads.Building claim(ColonyBuildings.Context context,ServerLevel level,BlockPos pos,ServerPlayer player,boolean confirm) {
        if (player.level()!=level || !level.isLoaded(pos) || !player.isAlive() || player.isSpectator()
                || player.distanceToSqr(pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5)>ColonyBuildings.teen_pro_YT_REACH*ColonyBuildings.teen_pro_YT_REACH
                || ColonySites.kind(level.getBlockState(pos))!=ColonyBlockKind.TOWN_HALL
                || !(level.getBlockEntity(pos) instanceof ColonyBlockEntity entity)) return null;
        var registry=context.registry();
        var town=ColonyFounding.find(registry,entity.colony());
        boolean ruin=town==null && entity.colony()==null && level==level.getServer().overworld() && Ruins.of(level).contains(pos);
        if (!ruin && (town==null || !town.available() || !WarRules.independent(town))) return null;
        var here=ColonyFounding.colonyAt(registry,level,pos);
        if (ruin ? here!=null : !town.equals(here)) return null;
        String name=ruin?Ruins.name(pos.getX(),pos.getZ()):town.name();
        String reason=registry.hasVillage(player.getUUID())?"limit":entity.enemy()!=null?"war":null;
        if (confirm && reason==null) {
            if (ruin) {
                var stack=new net.minecraft.world.item.ItemStack(level.getBlockState(pos).getBlock());
                stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(name));
                int radius=context.founding().radius();
                for (var c:registry.colonies()) {
                    var t=c.territory();
                    if (!t.dimension().equals(level.dimension().location().toString())) continue;
                    int dx=Math.max(pos.getX()-t.maxX()-1,t.minX()-pos.getX());
                    int dz=Math.max(pos.getZ()-t.maxZ()-1,t.minZ()-pos.getZ());
                    radius=Math.min(radius,Math.max(dx,dz));
                }
                var settings=new ColonyFounding.Settings(Math.max(8,radius),context.founding().starters(),context.founding().russian());
                if (!ColonyFounding.placed(level.getServer(),registry,level,pos,player,stack,settings)) return null;
                Ruins.of(level).remove(pos);
            } else {
                var changed=WarRules.captured(town,player.getUUID());
                registry.beforeMutation();
                registry.updateColony(changed);
            }
            player.sendSystemMessage(Component.translatable("village.colonyloom.yours",name));
            return open(context,level,pos,player);
        }
        return new LifePayloads.Building(pos.asLong(),RichText.literal(name),RichText.key("village.colonyloom."+(ruin?"ruin":"free")),
                List.of(new Line(RichText.key("village.colonyloom."+(reason!=null?reason:ruin?"restore":"keep")),"",-1)),
                List.of(new Choice("village:claim",RichText.key("village.colonyloom.claim"),reason==null)),"");
    }

    private static int number(String text, int max) {
        try {
            return Math.max(0, Math.min(max, Integer.parseInt(text)));
        } catch (NumberFormatException malformed) {
            return 0;
        }
    }

    private static Hall hall(ColonyBuildings.Context context, ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (player.level() != level || !level.isLoaded(pos)
                || player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > ColonyBuildings.teen_pro_YT_REACH * ColonyBuildings.teen_pro_YT_REACH) return null;
        if (!(level.getBlockState(pos).getBlock() instanceof ColonyBlock block) || block.kind() != ColonyBlockKind.TOWN_HALL) return null;
        if (!(level.getBlockEntity(pos) instanceof ColonyBlockEntity entity)) return null;
        ColonyRuntime colony = ColonyFounding.find(context.registry(), ColonyFounding.colonyOf(context.registry(), level, pos));
        if (colony == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unbound"));
            return null;
        }
        if (colony.rank(player.getUUID()) == null && !player.hasPermissions(2)) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.life.no_access"));
            return null;
        }
        return new Hall(level, pos, entity, colony, ColonyBuildings.manager(player, colony));
    }

    private static List<LifeState> residents(ColonyBuildings.Context context, Hall hall) {
        List<LifeState> residents = new ArrayList<>();
        if (context.life() == null) return residents;
        for (LifeState state : context.life().life().states()) if (!state.deceased() && state.colonyId().equals(hall.colony().colonyId())) residents.add(state);
        residents.sort(Comparator.comparing(LifeState::fullName).thenComparing(LifeState::citizenId));
        return residents;
    }

    static List<ColonyBlockEntity> huts(Hall hall) {
        List<ColonyBlockEntity> huts = new ArrayList<>();
        for (ColonyBlockEntity hut : ColonyBlocks.loaded(hall.level()))
            if (hall.colony().colonyId().equals(hut.colony()) && ColonySites.kind(hut.getBlockState()) != null) huts.add(hut);
        huts.sort(Comparator.comparingInt((ColonyBlockEntity hut) -> ColonySites.kind(hut.getBlockState()).ordinal()).thenComparingLong(hut -> hut.getBlockPos().asLong()));
        return huts;
    }

    static String query(String input) {
        StringBuilder text=new StringBuilder();
        for (int i=0;i<input.length() && text.length()<32;i++) {
            char c=input.charAt(i);
            if (Character.isLetterOrDigit(c) || " -'".indexOf(c)>=0) text.append(c);
        }
        return text.toString().strip().toLowerCase(java.util.Locale.ROOT).replace('ё','е');
    }
    private static LifePayloads.Building view(ColonyBuildings.Context context, Hall hall, int tab, int page, String notice) {
        return view(context,hall,tab,page,notice,"");
    }
    private static LifePayloads.Building view(ColonyBuildings.Context context, Hall hall, int tab, int page, String notice,String filter) {
        List<Line> lines = new ArrayList<>();
        List<Choice> choices = new ArrayList<>();
        if (context.life() == null || !context.life().active()) {
            if (notice.isEmpty()) notice = RichText.key("screen.colonyloom.life.disabled");
        }
        switch (tab) {
            case teen_pro_YT_CITIZENS -> citizens(context,hall,page,lines,choices,filter);
            case teen_pro_YT_BUILDINGS -> buildings(context, hall, page, lines, choices);
            case teen_pro_YT_HEALTH -> rows(context, hall, tab, LifeViews.teen_pro_YT_HEALTH, page, lines, choices);
            case teen_pro_YT_SOCIAL -> rows(context, hall, tab, LifeViews.teen_pro_YT_SOCIAL, page, lines, choices);
            case teen_pro_YT_JOURNAL -> rows(context, hall, tab, LifeViews.teen_pro_YT_JOURNAL, page, lines, choices);
            case 7 -> {
                if (context.life()!=null && context.life().active()) {
                    var data=context.life().campaign().strategy(context.life(),hall.level(),hall.entity(),null,new String[]{"realm","view",hall.entity().colony().toString()});
                    if (data!=null) { lines.addAll(data.lines()); choices.addAll(data.choices()); notice=data.notice(); }
                }
            }
            case 6 -> {
                if (context.life()!=null && context.life().active())
                    context.life().campaign().panel(context.life(),hall.level(),hall.entity(),hall.manager(),lines,choices);
            }
            default -> overview(context, hall, lines, choices);
        }
        if (tab!=7 && tab!=teen_pro_YT_BUILDINGS) lines.addFirst(new Line("ui:hall",Integer.toString(tab),-1));
        if (lines.size() > LifePayloads.teen_pro_YT_BUILDING_LINES) lines = new ArrayList<>(lines.subList(0, LifePayloads.teen_pro_YT_BUILDING_LINES));
        if (choices.size() > LifePayloads.teen_pro_YT_CHOICES) choices = new ArrayList<>(choices.subList(0, LifePayloads.teen_pro_YT_CHOICES));
        return new LifePayloads.Building(hall.pos().asLong(), RichText.key("block.colonyloom.town_hall"), hall.colony().name(), teen_pro_YT_TABS, tab, lines, choices, notice);
    }

    private static void overview(ColonyBuildings.Context context, Hall hall, List<Line> lines, List<Choice> choices) {
        var queue=Realms.of(hall.level()).state(hall.colony().colonyId());
        if (Pioneers.pending(queue)) {
            long seconds=Math.max(0,(queue.getLong("nextPioneer")-hall.level().getGameTime()+19)/20);
            lines.add(new Line(RichText.key("screen.colonyloom.hall.pioneers"),
                    RichText.of("screen.colonyloom.hall.pioneer_eta",Integer.toString(queue.getInt("arrived")+1),
                            Integer.toString(queue.getInt("pioneers")),Long.toString(seconds)),-1));
        }
        List<LifeState> residents = residents(context, hall);
        choices.add(new Choice("sci:all","Исследования",context.life()!=null && context.life().active()));
        lines.add(new Line(RichText.key("frontier.study"), RichText.key("frontier.tech." + hall.entity().knowledge()), -1));
        int children = 0, sick = 0;
        long mood = 0;
        for (LifeState state : residents) {
            if (state.child()) children++;
            mood += Math.max(0, Math.min(100, state.mood()));
            for (Condition condition : state.conditions()) if (condition.visible()) { sick++; break; }
        }
        var bounds=hall.colony().territory();
        lines.add(new Line("Территория",(bounds.maxX()-bounds.minX()+1)+" × "+(bounds.maxZ()-bounds.minZ()+1)+" / 128 × 128",-1));
        lines.add(new Line("Новая постройка","До 3 блоков с каждой стороны",-1));
        int population = residents.isEmpty() ? alive(context, hall) : residents.size();
        lines.add(new Line(RichText.key("screen.colonyloom.hall.population"), RichText.of("screen.colonyloom.hall.population_value", Integer.toString(population), Integer.toString(children)), -1));
        if (!residents.isEmpty()) {
            int average = (int) (mood / residents.size());
            lines.add(new Line(RichText.key("screen.colonyloom.hall.mood"), Integer.toString(average), average));
        }
        lines.add(new Line(RichText.key("screen.colonyloom.hall.sick"), Integer.toString(sick), -1));
        lines.add(new Line(RichText.key("screen.colonyloom.hall.buildings"), Integer.toString(huts(hall).size()), -1));
        lines.add(new Line(RichText.key("screen.colonyloom.site.builders"), Integer.toString(ColonyBuildings.builders(context, hall.colony().colonyId())), -1));
        LifeState mayor = hall.entity().mayor() == null || context.life() == null ? null : context.life().life().state(hall.entity().mayor());
        if (mayor != null && (mayor.deceased() || !mayor.colonyId().equals(hall.colony().colonyId()))) mayor = null;
        lines.add(new Line(RichText.key("screen.colonyloom.hall.mayor"), mayor == null ? RichText.key("screen.colonyloom.hall.mayor_none") : RichText.literal(mayor.fullName()), -1));
        if (mayor == null) {
            lines.add(new Line(RichText.key("screen.colonyloom.hall.mayor_hint"), "", -1));
        } else if (context.life() != null && !context.life().sites().settings().mayor()) {
            lines.add(new Line(RichText.key("screen.colonyloom.hall.mayor_off"), "", -1));
        } else {
            ColonyMayor.Want want = context.life() == null ? null : context.life().mayor().want(hall.colony().colonyId());
            if (want == null) lines.add(new Line(RichText.key("screen.colonyloom.hall.mayor_plan"), RichText.key("screen.colonyloom.mayor.content"), -1));
            else {
                lines.add(new Line(RichText.key("screen.colonyloom.hall.mayor_plan"), RichText.key("block.colonyloom." + want.kind().id()), -1));
                lines.add(new Line(want.reason(), "", -1));
            }
        }
        choices.add(new Choice(teen_pro_YT_MAYOR, RichText.key(mayor == null ? "screen.colonyloom.hall.appoint" : "screen.colonyloom.hall.reappoint"), hall.manager()));
        if (mayor != null) choices.add(new Choice(teen_pro_YT_DISMISS, RichText.key("screen.colonyloom.hall.dismiss"), hall.manager()));
        choices.addFirst(new Choice("project","Проект ратуши",true));
        choices.addFirst(new Choice("office:queue:0","Очередь работ",context.life()!=null && context.life().active()));
        choices.addFirst(new Choice("office:needs:0","Заявки",context.life()!=null && context.life().active()));
        choices.add(new Choice(teen_pro_YT_MANAGE, RichText.key("screen.colonyloom.hall.manage"), true));
    }

    private static int alive(ColonyBuildings.Context context, Hall hall) {
        int count = 0;
        for (CitizenRecord citizen : context.registry().citizens(hall.colony().colonyId())) if (citizen.lifecycle() == CitizenRecord.Lifecycle.ALIVE) count++;
        return count;
    }

    private static void pager(int tab, int page, int pages, List<Choice> choices) {
        if (pages <= 1) return;
        choices.add(new Choice(teen_pro_YT_PAGE + tab + ":" + Math.max(0, page - 1), RichText.of("screen.colonyloom.hall.previous", Integer.toString(page + 1), Integer.toString(pages)), page > 0));
        choices.add(new Choice(teen_pro_YT_PAGE + tab + ":" + Math.min(pages - 1, page + 1), RichText.of("screen.colonyloom.hall.next", Integer.toString(page + 1), Integer.toString(pages)), page < pages - 1));
    }

    private static void citizens(ColonyBuildings.Context context, Hall hall, int page, List<Line> lines, List<Choice> choices,String filter) {
        List<LifeState> residents = residents(context, hall);
        if (!filter.isEmpty()) residents.removeIf(person->!person.fullName().toLowerCase(java.util.Locale.ROOT).replace('ё','е').contains(filter));
        int pages = Math.max(1, (residents.size() + teen_pro_YT_PAGE_CITIZENS - 1) / teen_pro_YT_PAGE_CITIZENS);
        int shown = Math.max(0, Math.min(pages - 1, page));
        lines.add(new Line(Integer.toString(residents.size()),filter,-1));
        if (pages>1) {
            String counter=(shown+1)+" / "+pages;
            choices.add(new Choice("find:"+Math.max(0,shown-1)+":"+filter,"‹  "+counter,shown>0));
            choices.add(new Choice("find:"+Math.min(pages-1,shown+1)+":"+filter,counter+"  ›",shown+1<pages));
        }
        for (int i = shown * teen_pro_YT_PAGE_CITIZENS; i < Math.min(residents.size(), (shown + 1) * teen_pro_YT_PAGE_CITIZENS); i++) {
            LifeState state = residents.get(i);
            String name = RichText.literal(state.fullName());
            String role;
            if (state.child()) role = RichText.key("screen.colonyloom.hall.child");
            else {
                CitizenRecord citizen = context.registry().findCitizen(state.body()).orElse(null);
                role = citizen == null || citizen.professionId() == null ? RichText.key("screen.colonyloom.hut.unemployed") : LifeCards.profession(citizen.professionId());
            }
            if (state.citizenId().equals(hall.entity().mayor())) role = RichText.of("screen.colonyloom.hall.is_mayor", role);
            lines.add(new Line(name, role, -1));
            Row row = LifeViews.life(context.life(), state);
            lines.add(new Line(row.state(), row.reason(), -1));
            choices.add(new Choice(teen_pro_YT_CARD + state.citizenId(), name, true));
        }
    }

    private static void buildings(ColonyBuildings.Context context, Hall hall, int page, List<Line> lines,List<Choice> choices) {
        List<ColonyBlockEntity> huts = huts(hall);
        int pages=Math.max(1,(huts.size()+23)/24);
        page=Math.clamp(page,0,pages-1);
        pager(teen_pro_YT_BUILDINGS,page,pages,choices);
        huts=huts.subList(page*24,Math.min(huts.size(),page*24+24));
        lines.add(new Line("ui:catalog",(page+1)+" / "+pages,-1));
        for (ColonyBlockEntity hut : huts) {
            if (lines.size() >= LifePayloads.teen_pro_YT_BUILDING_LINES - 1) {
                lines.add(new Line(RichText.of("screen.colonyloom.hut.more", Integer.toString(huts.size() - huts.indexOf(hut))), "", -1));
                break;
            }
            ColonyBlockKind kind = ColonySites.kind(hut.getBlockState());
            BlockPos pos = hut.getBlockPos();
            String label = RichText.of("screen.colonyloom.hall.building_at", RichText.key("block.colonyloom." + kind.id()), pos.getX() + " " + pos.getY() + " " + pos.getZ());
            choices.add(new Choice(kind==ColonyBlockKind.TOWN_HALL ? "project" : "hut:"+page+":"+pos.asLong()+":open",label,true));
            lines.add(new Line(kind.id(),pos.getX()+"  "+pos.getY()+"  "+pos.getZ(),hut.tier()));
            if (hut.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING && context.life() != null) {
                ColonySites.Status status = context.life().sites().status(hall.level(), hut,false);
                int percent = status.total() <= 0 ? 0 : Math.min(100, status.done() * 100 / status.total());
                lines.add(new Line(label, RichText.of("screen.colonyloom.site.percent", Integer.toString(percent)), percent));
            } else {
                lines.add(new Line(label, RichText.key(hut.stage() == ColonyBlockEntity.teen_pro_YT_DONE ? "screen.colonyloom.site.done" : "screen.colonyloom.site.idle"), -1));
            }
        }
    }

    private static void rows(ColonyBuildings.Context context, Hall hall, int tab, int source, int page, List<Line> lines, List<Choice> choices) {
        if (context.life() == null) return;
        LifePayloads.View view = LifeViews.page(context.life(), hall.colony(), source, page / 2);
        List<Row> rows = view.rows();
        int half = view.page() == page / 2 && page % 2 == 1 && rows.size() > teen_pro_YT_PAGE_ROWS ? 1 : 0;
        int shown = view.page() * 2 + half, offset = half * teen_pro_YT_PAGE_ROWS;
        int pages = view.page() == view.pages() - 1 ? view.page() * 2 + (rows.size() > teen_pro_YT_PAGE_ROWS ? 2 : 1) : view.pages() * 2;
        if (rows.isEmpty()) lines.add(new Line(RichText.key(source == LifeViews.teen_pro_YT_JOURNAL ? "screen.colonyloom.hall.no_entries" : "screen.colonyloom.hall.nothing"), "", -1));
        pager(tab, shown, pages, choices);
        for (int i = offset; i < Math.min(rows.size(), offset + teen_pro_YT_PAGE_ROWS); i++) {
            Row row = rows.get(i);
            lines.add(new Line(row.name(), row.state(), -1));
            String more = row.reason().isEmpty() ? row.detail() : row.reason();
            if (!more.isEmpty()) lines.add(new Line(more, "", -1));
            if (source != LifeViews.teen_pro_YT_JOURNAL && choices.size() < LifePayloads.teen_pro_YT_CHOICES - 1) {
                LifeState state = subject(context, hall, row);
                if (state != null && choices.stream().noneMatch(choice -> choice.id().equals(teen_pro_YT_CARD + state.citizenId())))
                    choices.add(new Choice(teen_pro_YT_CARD + state.citizenId(), RichText.literal(state.fullName()), true));
            }
        }
    }

    private static LifeState subject(ColonyBuildings.Context context, Hall hall, Row row) {
        for (LifeState state : context.life().life().states()) {
            if (state.deceased() || !state.colonyId().equals(hall.colony().colonyId())) continue;
            if (row.name().equals(RichText.literal(state.fullName()))) return state;
        }
        return null;
    }

    private static LifePayloads.Building picker(ColonyBuildings.Context context, Hall hall) {
        List<Choice> choices = new ArrayList<>();
        List<LifeState> residents = residents(context, hall);
        residents.removeIf(LifeState::child);
        residents.sort(Comparator.comparingInt((LifeState state) -> -state.level(colonyloom.core.life.content.Skill.SOCIAL)).thenComparing(LifeState::fullName).thenComparing(LifeState::citizenId));
        for (LifeState state : residents) {
            if (choices.size() >= LifePayloads.teen_pro_YT_CHOICES - 1) break;
            choices.add(new Choice(teen_pro_YT_APPOINT + state.citizenId(),
                    RichText.of("screen.colonyloom.hall.candidate", RichText.literal(state.fullName()), Integer.toString(state.level(colonyloom.core.life.content.Skill.SOCIAL))), true));
        }
        choices.add(new Choice(ColonyBuildings.teen_pro_YT_BACK, RichText.key("screen.colonyloom.card.back"), true));
        List<Line> lines = List.of(new Line(RichText.key(residents.isEmpty() ? "screen.colonyloom.hall.no_candidates" : "screen.colonyloom.hall.choose_mayor"), "", -1),
                new Line(RichText.key("screen.colonyloom.hall.mayor_hint"), "", -1));
        return new LifePayloads.Building(hall.pos().asLong(), RichText.key("block.colonyloom.town_hall"), hall.colony().name(), teen_pro_YT_TABS, teen_pro_YT_OVERVIEW, lines, choices, "");
    }

    private static String appoint(ColonyBuildings.Context context, Hall hall, String text) {
        if (context.life() == null) return RichText.key("screen.colonyloom.life.disabled");
        UUID id;
        try {
            id = UUID.fromString(text);
        } catch (IllegalArgumentException malformed) {
            return RichText.key("screen.colonyloom.hut.gone");
        }
        LifeState state = context.life().life().state(id);
        if (state == null || state.deceased() || state.child() || !state.colonyId().equals(hall.colony().colonyId())) return RichText.key("screen.colonyloom.hut.gone");
        hall.entity().mayor(id);
        context.life().life().record(hall.colony().colonyId(), context.life().gameTime(), Journal.Category.EVENT,
                RichText.of("colonyloom.journal.mayor_appointed", RichText.literal(state.fullName())), id);
        return RichText.of("screen.colonyloom.hall.mayor_appointed", RichText.literal(state.fullName()));
    }
}

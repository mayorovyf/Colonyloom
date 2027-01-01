package colonyloom.minecraft.life;

import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.life.RichText;
import colonyloom.core.life.content.GeneDefinition;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.Condition;
import colonyloom.core.life.state.Journal;
import colonyloom.core.life.state.LifeRegistry;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Acquaintance;
import colonyloom.core.life.state.Records.AllelePair;
import colonyloom.core.life.state.Records.Bond;
import colonyloom.gameplay.life.Body;
import colonyloom.gameplay.life.MindEngine;
import colonyloom.gameplay.life.Relations;
import colonyloom.gameplay.life.Resident;
import colonyloom.minecraft.life.net.LifePayloads;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import colonyloom.minecraft.life.net.LifePayloads.Tab;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class LifeCards {
    static final int teen_pro_YT_MOOD_PARTS = 8;
    static final int teen_pro_YT_ACQUAINTANCES = 10;
    static final int teen_pro_YT_JOURNAL = 14;
    static final int teen_pro_YT_GENES = 10;

    private LifeCards() {}

    public static LifePayloads.Card card(MinecraftLifeService service, UUID lifeId, int entityId, boolean inventory) {
        return card(service,lifeId,entityId,inventory,null,false);
    }
    public static LifePayloads.Card card(MinecraftLifeService service, UUID lifeId, int entityId, boolean inventory,UUID viewer,boolean manage) {
        LifeRegistry life = service.life();
        LifeState state = life.state(lifeId);
        if (state == null) return null;
        Body body = service.body(lifeId);
        long ticksPerYear = life.settings().ticksPerYear();
        String subtitle = RichText.of("screen.colonyloom.card.subtitle", RichText.key("colonyloom.sex." + state.sex().id()),
                Integer.toString(state.years(ticksPerYear)), RichText.key("colonyloom.stage." + state.stage(ticksPerYear).id()));
        List<Tab> tabs = new ArrayList<>();
        tabs.add(main(service, state, body));
        tabs.add(needs(service, state, body));
        tabs.add(health(state));
        tabs.add(character(life, state));
        tabs.add(family(life, state));
        tabs.add(journal(service, state));
        tabs.add(routine(service,state,body,manage));
        tabs.add(experience(service,state,viewer));
        String name = state.fullName().isBlank() ? "?" : state.fullName();
        return new LifePayloads.Card(entityId, lifeId, name, subtitle, tabs, inventory && !state.child());
    }

    private static Tab routine(MinecraftLifeService service,LifeState state,Body body,boolean manage) {
        var life=service.life();
        long year=life.settings().ticksPerYear();
        var rows=new ArrayList<Line>();
        int hour=body==null?0:colonyloom.gameplay.life.LifeRules.hour(service.dayTime(body.position().dimension()));
        String auto=colonyloom.gameplay.life.DailyLife.schedule(state,life.content(),year,true);
        boolean editable=manage && !state.deceased() && state.stage(year).mayWork();
        rows.add(new Line("day:"+auto,state.timetable(),hour+(editable?24:0)));
        var primary=colonyloom.gameplay.life.DailyLife.favorite(state);
        var secondary=colonyloom.gameplay.life.DailyLife.second(state);
        rows.add(new Line("Интересы",primary.title+" · "+secondary.title,-1));
        var mind=service.minds().mind(state);
        if (service.minds().striking(state)) rows.add(new Line("Требование","Улучшить условия труда",-1));
        else if (mind.decision()!=null) {
            var steps=mind.decision().plan().steps();
            for (int i=0;i<steps.size();i++) rows.add(new Line(i==0?"План":"Затем",steps.get(i).title,-1));
        }
        if (!state.lastPastime().isBlank()) rows.add(new Line("Недавно",RichText.key("colonyloom.activity."+topic(state.lastPastime())),-1));
        return new Tab("Распорядок",rows);
    }
    private static Tab experience(MinecraftLifeService service,LifeState state,UUID viewer) {
        var rows=new ArrayList<Line>();
        var xp=state.experience();
        rows.add(new Line("Роль в общине",switch(xp.rank()) {
            case WORKER -> "Житель";case FOREMAN -> "Бригадир";case ELDER -> "Старейшина";},-1));
        if (viewer!=null) rows.add(new Line("Доверие к вам",String.valueOf(state.trust(viewer)),-1));
        for (var event:service.minds().mind(state).memory(service.gameTime()).keySet()) {
            String what=switch(event) {
                case ATTACK -> "Недавно напали";
                case TOOL_MISSING -> "Не хватает снаряжения";
                case NIGHT -> "Темно на улице";
                case BLOCKED -> "Непроходимая дорога";
                case RAIN -> "Недавно шёл дождь";
                case ASKED -> "Передал заявку на материалы";
                case ASSISTED -> "Помог соседу";
            };
            rows.add(new Line("Помнит",what,-1));
        }
        for (var skill:colonyloom.core.life.state.SkillTree.values())
            rows.add(new Line(skill.title,"Уровень "+xp.level(skill)+"  ·  Успехов "+xp.wins(skill),xp.level(skill)*5));
        for (var entry:state.obligations().entrySet()) {
            var other=service.life().state(entry.getKey());
            if (other!=null) rows.add(new Line(other.fullName(),(entry.getValue()>0?"Получено услуг — ":"Оказано услуг — ")+Math.abs(entry.getValue()),-1));
        }
        return new Tab("Опыт",rows);
    }

    private static Line line(String labelKey, String value, int bar) {
        return new Line(RichText.key(labelKey), value == null ? "" : value, bar);
    }

    private static int percent(int micro) {
        return Math.max(0, Math.min(100, Math.round(micro / 10_000f)));
    }

    private static Tab main(MinecraftLifeService service, LifeState state, Body body) {
        List<Line> lines = new ArrayList<>();
        ColonyRuntime colony = service.colony(state.colonyId());
        lines.add(line("screen.colonyloom.card.colony", colony == null ? "?" : RichText.literal(colony.name()), -1));
        if (state.child()) lines.add(line("screen.colonyloom.card.status", RichText.key("command.colonyloom.life.child_of_colony"), -1));
        else lines.add(line("screen.colonyloom.card.profession", profession(body == null ? null : body.professionId()), -1));
        lines.add(line("screen.colonyloom.card.doing", doing(state, body), -1));
        lines.add(new Line("Увлечения",colonyloom.gameplay.life.DailyLife.favorite(state).title+" · "+
                colonyloom.gameplay.life.DailyLife.second(state).title,-1));
        if (!state.child() && body!=null && body.professionId()!=null
                && service.entity(state.citizenId()) instanceof colonyloom.minecraft.entity.CitizenEntity citizen) {
            var skill=WorkerNeeds.specialty(service,state);
            lines.add(new Line(RichText.key("colonyloom.skill."+skill.id()),"Уровень "+state.level(skill),-1));
            String request=WorkerNeeds.request(service,state,body.professionId(),citizen);
            if (!request.isBlank()) lines.add(new Line("Запрос",request,-1));
        }
        var workplace=service.jobs().workplace(state.citizenId());
        if (workplace!=null) {
            lines.add(new Line("Рабочее место",workplace.getX()+"  "+workplace.getY()+"  "+workplace.getZ(),-1));
            String status=service.jobs().status(state.citizenId());
            if (!status.isBlank()) lines.add(new Line("На смене",status,-1));
        }
        lines.add(line("screen.colonyloom.card.mood", Integer.toString(state.mood()), Math.max(0, Math.min(100, state.mood()))));
        if (state.inspiration() != null) lines.add(line("screen.colonyloom.card.inspiration", RichText.key("colonyloom.inspiration." + state.inspiration()), -1));
        if (state.pregnancy() != null) lines.add(line("screen.colonyloom.health.pregnant", RichText.of("screen.colonyloom.health.trimester",
                Integer.toString(state.pregnancy().trimester()), Long.toString(progress(state))), (int) progress(state)));
        int sick = 0;
        for (Condition condition : state.conditions()) if (condition.visible()) sick++;
        lines.add(line("screen.colonyloom.card.health", sick == 0 ? RichText.key("command.colonyloom.life.healthy")
                : RichText.of("screen.colonyloom.card.conditions", Integer.toString(sick)), -1));
        return new Tab(RichText.key("screen.colonyloom.card.tab.main"), lines);
    }

    private static long progress(LifeState state) {
        return Math.min(100, state.pregnancy().elapsed() * 100 / Math.max(1, state.pregnancy().term()));
    }

    static String profession(String id) {
        if (id == null || id.isBlank()) return RichText.key("screen.colonyloom.card.no_profession");
        if (id.matches("(colonyloom|teen_pro_yt):[a-z0-9_]{1,48}")) return RichText.key("colonyloom.profession." + id.substring(id.indexOf(':') + 1));
        return RichText.literal(id);
    }

    static String doing(LifeState state, Body body) {
        if (state.mental() != null) return RichText.of("screen.colonyloom.life.break", RichText.key("colonyloom.activity." + topic(state.mental().activityId())));
        if (state.activity() != null) return RichText.key("colonyloom.activity." + topic(state.activity().activityId()));
        if (body != null && body.busy()) return RichText.key("screen.colonyloom.life.working");
        if (state.child()) return RichText.key("screen.colonyloom.life.playing");
        return RichText.key("screen.colonyloom.life.free");
    }

    private static Tab needs(MinecraftLifeService service, LifeState state, Body body) {
        List<Line> lines = new ArrayList<>();
        lines.add(line("screen.colonyloom.card.rest", percent(state.rest()) + "%", percent(state.rest())));
        lines.add(line("screen.colonyloom.card.recreation", percent(state.recreation()) + "%", percent(state.recreation())));
        lines.add(line("screen.colonyloom.card.social", percent(state.social()) + "%", percent(state.social())));
        lines.add(line("screen.colonyloom.card.hygiene", percent(state.hygiene()) + "%", percent(state.hygiene())));
        if (body != null && !state.child()) {
            int food = Math.max(0, Math.min(100, body.food() * 5));
            lines.add(line("screen.colonyloom.card.food", food + "%", food));
        }
        if (service.life().active() && body != null) {
            List<MindEngine.MoodPart> parts = new ArrayList<>(service.controller().mind().breakdown(new Resident(state, body), service.environment(state.citizenId())));
            parts.sort(Comparator.comparingInt((MindEngine.MoodPart part) -> -Math.abs(part.value())));
            for (MindEngine.MoodPart part : parts.subList(0, Math.min(teen_pro_YT_MOOD_PARTS, parts.size())))
                lines.add(new Line(part.label(), (part.value() > 0 ? "+" : "") + part.value(), -1));
        }
        return new Tab(RichText.key("screen.colonyloom.card.tab.needs"), lines);
    }

    private static Tab health(LifeState state) {
        List<Line> lines = new ArrayList<>();
        for (Condition condition : state.conditions()) {
            if (!condition.visible()) continue;
            String value = RichText.of(condition.tended() ? "screen.colonyloom.health.row_tended" : "screen.colonyloom.health.row",
                    RichText.key("colonyloom.condition.stage." + condition.stage().label()), Integer.toString(percent(condition.severity())), Integer.toString(percent(condition.immunity())));
            lines.add(new Line(condition.disease().name().spec(), value, percent(condition.severity())));
            if (lines.size() >= LifePayloads.teen_pro_YT_CARD_LINES - 2) break;
        }
        if (state.pregnancy() != null) lines.add(line("screen.colonyloom.health.pregnant", RichText.of("screen.colonyloom.health.trimester",
                Integer.toString(state.pregnancy().trimester()), Long.toString(progress(state))), (int) progress(state)));
        if (lines.isEmpty()) lines.add(line("command.colonyloom.life.healthy", "", -1));
        return new Tab(RichText.key("screen.colonyloom.card.tab.health"), lines);
    }

    private static Tab character(LifeRegistry life, LifeState state) {
        List<Line> lines = new ArrayList<>();
        for (String trait : state.traits()) lines.add(new Line(RichText.key("colonyloom.trait." + topic(trait)), RichText.key("screen.colonyloom.card.trait"), -1));
        for (Skill skill : Skill.values()) {
            int level = state.level(skill);
            if (level > 0) lines.add(new Line(RichText.key("colonyloom.skill." + skill.id()), Integer.toString(level), Math.min(100, level * 5)));
        }
        int genes = 0;
        for (Map.Entry<String, AllelePair> entry : state.genome().entrySet()) {
            GeneDefinition gene = life.content().genes().get(entry.getKey());
            if (gene == null || gene.alleles().isEmpty() || genes >= teen_pro_YT_GENES) continue;
            String common = gene.alleles().stream().max(Comparator.comparingInt(GeneDefinition.Allele::frequency)).orElseThrow().id();
            AllelePair pair = entry.getValue();
            if (common.equals(pair.first()) && (pair.second() == null || common.equals(pair.second()))) continue;
            String first = RichText.key("colonyloom.allele." + topic(gene.id()) + "." + pair.first());
            String value = pair.second() == null ? first : RichText.of("screen.colonyloom.card.alleles", first, RichText.key("colonyloom.allele." + topic(gene.id()) + "." + pair.second()));
            lines.add(new Line(RichText.key("colonyloom.gene." + topic(gene.id())), value, -1));
            genes++;
        }
        if (lines.isEmpty()) lines.add(line("screen.colonyloom.card.nothing", "", -1));
        return new Tab(RichText.key("screen.colonyloom.card.tab.character"), lines.size() > LifePayloads.teen_pro_YT_CARD_LINES ? lines.subList(0, LifePayloads.teen_pro_YT_CARD_LINES) : lines);
    }

    private static Tab family(LifeRegistry life, LifeState state) {
        List<Line> lines = new ArrayList<>();
        for (Bond bond : state.bonds()) {
            LifeState other = life.state(bond.other());
            if (other == null) continue;
            String name = other.fullName().isBlank() ? "?" : RichText.literal(other.fullName());
            lines.add(new Line(RichText.key("colonyloom.bond." + bond.kind().name().toLowerCase(Locale.ROOT)), other.deceased()
                    ? RichText.of("screen.colonyloom.card.deceased", name) : name, -1));
        }
        List<Acquaintance> known = new ArrayList<>(state.acquaintances());
        known.sort(Comparator.comparingInt((Acquaintance acquaintance) -> -Math.abs(Relations.opinion(state, acquaintance.other()))));
        int shown = 0;
        for (Acquaintance acquaintance : known) {
            if (shown >= teen_pro_YT_ACQUAINTANCES || lines.size() >= LifePayloads.teen_pro_YT_CARD_LINES) break;
            LifeState other = life.state(acquaintance.other());
            if (other == null || other.deceased() || state.bond(acquaintance.other()) != null) continue;
            int opinion = Relations.opinion(state, acquaintance.other());
            String kind = Relations.friend(state, acquaintance.other()) ? "screen.colonyloom.card.friend" : Relations.rival(state, acquaintance.other())
                    ? "screen.colonyloom.card.rival" : "screen.colonyloom.card.acquaintance";
            lines.add(new Line(other.fullName().isBlank() ? "?" : RichText.literal(other.fullName()),
                    RichText.of(kind, (opinion > 0 ? "+" : "") + opinion), Math.max(0, Math.min(100, (opinion + 100) / 2))));
            shown++;
        }
        if (lines.isEmpty()) lines.add(line("screen.colonyloom.card.alone", "", -1));
        return new Tab(RichText.key("screen.colonyloom.card.tab.family"), lines);
    }

    private static Tab journal(MinecraftLifeService service, LifeState state) {
        List<Line> lines = new ArrayList<>();
        Journal journal = service.life().existingJournal(state.colonyId());
        if (journal != null) for (Journal.Entry entry : journal.latest(256, null)) {
            if (!state.citizenId().equals(entry.subject())) continue;
            lines.add(new Line(LifeViews.journal(state.colonyId(), entry).name(), entry.text(), -1));
            if (lines.size() >= teen_pro_YT_JOURNAL) break;
        }
        if (lines.isEmpty()) lines.add(line("screen.colonyloom.card.no_events", "", -1));
        return new Tab(RichText.key("screen.colonyloom.card.tab.journal"), lines);
    }

    private static String topic(String id) {
        return id.substring(id.indexOf(':') + 1).replace('/', '.');
    }
}

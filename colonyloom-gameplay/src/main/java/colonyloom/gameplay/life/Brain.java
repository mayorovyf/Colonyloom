package colonyloom.gameplay.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.content.ActivityDefinition;
import colonyloom.core.life.content.ActivityDefinition.Place;
import colonyloom.core.life.content.ActivityDefinition.Purpose;
import colonyloom.core.life.content.Emote;
import colonyloom.core.life.content.LifeContent;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.TraitDefinition;
import colonyloom.core.life.state.Condition;
import colonyloom.core.life.state.LifeRegistry;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Activity;
import colonyloom.core.life.state.Records.Bond;
import colonyloom.core.life.state.Records.BondKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.random.RandomGenerator;

public final class Brain {
    public enum Block { SLEEP, WORK, LEISURE }
    static final long teen_pro_YT_IDLE_BEFORE_ACTIVITY = 200;
    static final long teen_pro_YT_IDLE_ACTIVITY_MAX = 400;
    static final long teen_pro_YT_TRAVEL_LIMIT = 1_600;
    static final double teen_pro_YT_PLACE_RANGE = 48;
    static final int teen_pro_YT_BORED = 450_000, teen_pro_YT_LONELY = 350_000;

    private final LifeRegistry teen_pro_YT_life;
    private final LifePort teen_pro_YT_port;
    private final RandomGenerator teen_pro_YT_random;
    private Completion teen_pro_YT_completion = (state, activity, definition) -> {};

    @FunctionalInterface
    public interface Completion {
        void completed(LifeState state, Activity activity, ActivityDefinition definition);
    }

    public void onCompletion(Completion completion) { teen_pro_YT_completion = Objects.requireNonNull(completion); }

    public Brain(LifeRegistry life, LifePort port, RandomGenerator random) {
        this.teen_pro_YT_life = Objects.requireNonNull(life); this.teen_pro_YT_port = Objects.requireNonNull(port); this.teen_pro_YT_random = Objects.requireNonNull(random);
    }

    private LifeRegistry life() { return teen_pro_YT_life; }
    private LifeContent content() { return life().content(); }
    private long ticksPerYear() { return life().settings().ticksPerYear(); }

    public Block block(LifeState state, int dayTime) {
        int years = state.years(ticksPerYear());
        return switch(DailyLife.hour(state,years,DailyLife.shift(state,content()),LifeRules.hour(dayTime))) {
            case 'S' -> Block.SLEEP;
            case 'W' -> Block.WORK;
            default -> Block.LEISURE;
        };
    }

    private record Avoid(WorldPosition pos,long until) {}
    private final java.util.Map<LifeState,Avoid> avoid=new java.util.WeakHashMap<>();
    private boolean avoided(LifeState state,WorldPosition pos) {
        var tried=avoid.get(state);
        return tried!=null && state.clock()<tried.until() && tried.pos().equals(pos);
    }

    boolean unreachable(LifeState state,Activity expected) {
        if (expected==null || state.activity()!=expected || expected.performing()) return false;
        var definition=content().activity(expected.activityId());
        if (definition==null || definition.tags().contains("errand")) return false;
        switch (definition.purpose()) {
            case IDLE, LEISURE, CHILD, MEDICAL, SLEEP, BED_REST -> {
                avoid.put(state,new Avoid(expected.target(),state.clock()+600));
                cancel(state);
                return true;
            }
            default -> {return false;}
        }
    }

    private boolean workable(LifeState state) {
        var job=teen_pro_YT_port.job(state.citizenId());
        return job!=null && !avoided(state,job.target());
    }

    private boolean invalidCompany(Resident resident,Activity current,ActivityDefinition definition) {
        if (current.partner()==null || definition.purpose()!=Purpose.LEISURE) return false;
        var companion=teen_pro_YT_port.body(current.partner());
        if (companion==null || !companion.present() || companion.busy()) return true;
        var state=life().state(current.partner());
        if (state==null || state.deceased() || needsRest(state)) return true;
        var doing=state.activity()==null?null:content().activity(state.activity().activityId());
        if (doing!=null && (doing.purpose()==Purpose.WORK || doing.purpose()==Purpose.SLEEP)) return true;
        return current.performing() && LifeRules.distance(resident.body().position(),companion.position())>6;
    }

    public static boolean needsRest(LifeState state) {
        if (state.stats().unconscious()) return true;
        for (Condition condition : state.conditions()) if (condition.visible() && condition.stage().bedRest()) return true;
        return false;
    }

    public void update(Resident resident, long elapsed, List<Resident> colony) {
        LifeState state = resident.life();
        Activity current = state.activity();
        var hereNow=resident.body().position();
        var phase=block(state,teen_pro_YT_port.dayTime(hereNow.dimension()));
        var decision=teen_pro_YT_port.think(resident,phase);
        if (teen_pro_YT_port.inDanger(state.citizenId()) && !needsRest(state)) {
            if (current!=null) cancel(state);
            return;
        }
        var intent=decision==null?null:decision.step();
        if (intent!=null && !resident.body().busy() && mandatory(resident)==null) {
            String name=switch(intent) {
                case RETREAT -> "colonyloom:seek_shelter";
                case GET_BREAD -> "colonyloom:fetch_bread";
                case DEFEND -> "colonyloom:respond_alarm";
                default -> null;
            };
            var target=name==null?null:teen_pro_YT_port.objective(state.citizenId());
            if (target!=null && content().activity(name)!=null && !avoided(state,target)
                    && teen_pro_YT_port.territory(state.colonyId())!=null && teen_pro_YT_port.territory(state.colonyId()).contains(target)
                    && (current==null || !current.activityId().equals(name) || !current.target().equals(target))) {
                cancel(state);
                startAt(resident,content().activity(name),new Target(target,null),false);
                return;
            }
        }
        if (current != null) {
            ActivityDefinition definition = content().activity(current.activityId());
            if (definition == null || resident.body().busy()) { cancel(state); current = null; }
            else {
                current.advance(elapsed);
                long limit=definition.purpose()==Purpose.WORK || definition.purpose()==Purpose.SLEEP
                        ?teen_pro_YT_TRAVEL_LIMIT:500;
                if (!current.performing() && current.travel()>limit) {
                    avoid.put(state,new Avoid(current.target(),state.clock()+1200));
                    cancel(state); current=null;
                } else if (invalidCompany(resident,current,definition)) { cancel(state); current=null; }
                else if (current.finished()) { complete(state, current, definition); current = null; }
                else if (definition.tags().contains("errand") ?
                        intent==null || mandatory(resident)!=null || !current.target().equals(teen_pro_YT_port.objective(state.citizenId())) :
                        interrupts(resident, definition, intent)) { cancel(state); current = null; }
                else if (definition.purpose() == Purpose.WORK && !same(current, teen_pro_YT_port.job(state.citizenId()))) { cancel(state); current = null; }
            }
        }
        if (current != null || resident.body().busy()) {
            state.idleTicks(0);
            return;
        }
        WorldPosition here = resident.body().position();
        int dayTime = teen_pro_YT_port.dayTime(here.dimension());
        Block block = block(state, dayTime);
        ActivityDefinition next = mandatory(resident);
        boolean idle = false;
        if (next==null && (state.rest()<110_000 || intent==colonyloom.gameplay.life.ai.Action.REST)) next=first(Purpose.SLEEP,state);
        if (next==null && intent==colonyloom.gameplay.life.ai.Action.TREAT) {
            if (HealthEngine.needsCare(state)) {
                for (var option:content().activities().values()) {
                    if (option.purpose()!=Purpose.MEDICAL || !option.ageAllows(state.years(ticksPerYear()))) continue;
                    var destination=resolve(resident,option,colony);
                    if (destination!=null && !avoided(state,destination.position())) {
                        startAt(resident,option,destination,false);
                        return;
                    }
                }
            }
            next=first(Purpose.BED_REST,state);
        }
        boolean voluntary=intent==colonyloom.gameplay.life.ai.Action.RELAX || intent==colonyloom.gameplay.life.ai.Action.MEET;
        if (intent==colonyloom.gameplay.life.ai.Action.RETREAT && next==null) next=first(Purpose.BED_REST,state);
        if (voluntary && block==Block.WORK && workable(state)) block=Block.LEISURE;
        if (next==null && block!=Block.SLEEP && state.hygiene()<75_000) {
            var wash=content().activity("colonyloom:wash_up");
            if (wash!=null && wash.ageAllows(state.years(ticksPerYear()))) next=wash;
        }
        if (next == null) {
            if (block == Block.WORK && state.stage(ticksPerYear()).mayWork()) {
                if (!HealthEngine.urgentCare(state) && state.hygiene()>=75_000 && work(resident)) return;
                state.idleTicks(state.idleTicks() + elapsed);
                if (state.idleTicks()<freeTimeDelay(state.citizenId())) return;
                idle=true;
            }
            if ((idle || block==Block.LEISURE && !workable(state)) && !voluntary && state.social()>250_000
                    && prefersOuting(state) && promenade(resident)) return;
            var choice=decide(resident,block,dayTime,teen_pro_YT_port.raining(here),colony,idle,intent==colonyloom.gameplay.life.ai.Action.MEET);
            if (choice!=null) startAt(resident,choice.definition(),choice.target(),idle);
            return;
        }
        if (next != null) start(resident, next, colony, idle);
    }

    static int freeTimeDelay(java.util.UUID id) {
        return 110+Math.floorMod(id.hashCode(),71);
    }

    private boolean prefersOuting(LifeState state) {
        double chance=switch (DailyLife.favorite(state)) {
            case SPORT,NATURE -> .54;
            case COMPANY,MUSIC,ART -> .24;
            default -> .16;
        };
        return teen_pro_YT_random.nextDouble()<chance;
    }

    private boolean promenade(Resident person) {
        var state=person.life();
        if (state.child() || state.rest()<260_000 || person.body().food()<7 || HealthEngine.urgentCare(state)) return false;
        var walk=content().activity("colonyloom:explore");
        if (walk==null || !walk.ageAllows(state.years(ticksPerYear()))) return false;
        var target=teen_pro_YT_port.stroll(state.citizenId());
        return target!=null && !avoided(state,target) && startAt(person,walk,new Target(target,null),true);
    }

    private static boolean same(Activity activity, Job job) {
        return job != null && activity.activityId().equals(job.activityId()) && activity.target().equals(job.target());
    }

    boolean work(Resident resident) {
        LifeState state = resident.life();
        Job job = teen_pro_YT_port.job(state.citizenId());
        ActivityDefinition activity = job == null ? null : content().activity(job.activityId());
        if (activity == null || activity.purpose() != Purpose.WORK) return false;
        Territory territory = teen_pro_YT_port.territory(state.colonyId());
        if (territory == null || !territory.contains(job.target()) || avoided(state,job.target())) return false;
        state.activity(new Activity(activity.id(), job.target(), null, LifeRules.between(teen_pro_YT_random, activity.minDuration(), activity.maxDuration()), 0, false));
        state.idleTicks(0);
        life().changed(state.citizenId());
        return true;
    }

    ActivityDefinition mandatory(Resident resident) {
        LifeState state = resident.life();
        if (state.stats().unconscious()) return first(Purpose.COLLAPSE, state);
        if (state.mental() != null) {
            ActivityDefinition definition = content().activity(state.mental().activityId());
            if (definition != null) return definition;
        }
        if (needsRest(state)) return first(Purpose.BED_REST, state);
        return null;
    }

    private ActivityDefinition first(Purpose purpose, LifeState state) {
        int years = state.years(ticksPerYear());
        ActivityDefinition fallback = null;
        for (ActivityDefinition activity : content().activities().values()) if (activity.purpose() == purpose) {
            if (activity.ageAllows(years)) return activity;
            if (fallback == null) fallback = activity;
        }
        return fallback;
    }

    boolean interrupts(Resident resident, ActivityDefinition current) {return interrupts(resident,current,null);}
    private boolean interrupts(Resident resident,ActivityDefinition current,colonyloom.gameplay.life.ai.Action action) {
        LifeState state = resident.life();
        Purpose purpose = current.purpose();
        boolean busy = resident.body().busy();
        if (purpose == Purpose.COLLAPSE) return !state.stats().unconscious() && !needsRest(state) && busy;
        if (purpose == Purpose.MENTAL) return state.mental() == null || !state.mental().activityId().equals(current.id());
        if (busy) return true;
        if (state.stats().unconscious() || state.mental() != null) return true;
        if (needsRest(state)) return purpose != Purpose.BED_REST && purpose != Purpose.SLEEP;
        if (purpose == Purpose.BED_REST) return action!=null && action!=colonyloom.gameplay.life.ai.Action.TREAT && action!=colonyloom.gameplay.life.ai.Action.RETREAT;
        Block block = block(state, teen_pro_YT_port.dayTime(resident.body().position().dimension()));
        if (purpose == Purpose.SLEEP) return action!=colonyloom.gameplay.life.ai.Action.REST && block != Block.SLEEP && state.rest() >= (block == Block.WORK ? 600_000 : 900_000);
        if (state.rest()<110_000 && purpose!=Purpose.SLEEP) return true;
        boolean personal=action==colonyloom.gameplay.life.ai.Action.RELAX || action==colonyloom.gameplay.life.ai.Action.MEET;
        if (purpose==Purpose.WORK && (state.hygiene()<75_000 || personal || action==colonyloom.gameplay.life.ai.Action.RETREAT
                || action==colonyloom.gameplay.life.ai.Action.REST || action==colonyloom.gameplay.life.ai.Action.TREAT)) return true;
        if (purpose==Purpose.LEISURE || purpose==Purpose.IDLE || purpose==Purpose.CHILD) {
            var here=resident.body().position();
            if (!current.timeAllows(teen_pro_YT_port.dayTime(here.dimension()))) return true;
            if (current.weather()==ActivityDefinition.Weather.CLEAR && teen_pro_YT_port.raining(here)) return true;
            if (block==Block.SLEEP) return true;
            if (block==Block.WORK && state.stage(ticksPerYear()).mayWork()) {
                return !personal && workable(state) && !HealthEngine.urgentCare(state) && state.hygiene()>=75_000;
            }
        }
        return !current.schedule().isEmpty() && !current.schedule().contains(ActivityDefinition.Block.valueOf(block.name()));
    }

    public ActivityDefinition choose(Resident resident, Block block, int dayTime, boolean raining, List<Resident> colony, boolean idle) {
        var choice=decide(resident,block,dayTime,raining,colony,idle,false);
        return choice==null?null:choice.definition();
    }

    private record Choice(ActivityDefinition definition,Target target) {}
    private Choice decide(Resident resident,Block block,int dayTime,boolean raining,List<Resident> colony,boolean idle,boolean seekingCompany) {
        LifeState state = resident.life();
        int years = state.years(ticksPerYear());
        boolean sick = false;
        for (Condition condition : state.conditions()) sick |= condition.visible() && !condition.disease().chronic();
        boolean contagious = contagious(state);
        boolean bored = state.idleTicks()>=teen_pro_YT_IDLE_BEFORE_ACTIVITY || state.recreation() < teen_pro_YT_BORED || state.social() < teen_pro_YT_LONELY;
        boolean worker = state.stage(ticksPerYear()).mayWork();
        List<Choice> options = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (ActivityDefinition activity : content().activities().values()) {
            if (!allowed(activity, block, years, idle, bored, worker) || !activity.ageAllows(years) || !activity.timeAllows(dayTime)) continue;
            if (activity.weather() == ActivityDefinition.Weather.CLEAR && raining || activity.weather() == ActivityDefinition.Weather.RAIN && !raining) continue;
            if (activity.tags().contains("errand") || LifeIds.teen_pro_YT_TEND_PATIENT.equals(activity.id())) continue;
            if (activity.place()==Place.DROPS && (!idle || resident.body().professionId()!=null)) continue;
            if (contagious && (activity.place()==Place.CROWD || activity.place()==Place.FRIEND)) continue;
            Target target=resolve(resident,activity,colony);
            if (target==null || avoided(state,target.position())) continue;
            double weight = utility(state, activity) * illness(activity, sick, contagious) * DailyLife.interest(state,activity);
            if (seekingCompany && !contagious && target.partner()!=null && activity.social()>0) weight*=8;
            if (raining && (activity.place()==Place.WANDER || activity.place()==Place.SKY
                    || activity.place()==Place.WATER || activity.place()==Place.VIEW)) weight*=.08;
            if (activity.purpose()!=Purpose.SLEEP)
                weight/=1+LifeRules.distance(resident.body().position(),target.position())/40.0;
            if (weight <= 0) continue;
            options.add(new Choice(activity,target)); weights.add(weight);
        }
        if (options.isEmpty()) return null;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) order.add(i);
        order.sort(Comparator.comparing((Integer i) -> weights.get(i)).reversed().thenComparing(i -> options.get(i).definition().id()));
        List<Choice> top = new ArrayList<>();
        List<Double> topWeights = new ArrayList<>();
        for (int i = 0; i < Math.min(3, order.size()); i++) { top.add(options.get(order.get(i))); topWeights.add(weights.get(order.get(i))); }
        return weightedPick(top, topWeights, teen_pro_YT_random);
    }

    private static boolean allowed(ActivityDefinition activity, Block block, int years, boolean idle, boolean bored, boolean worker) {
        Purpose purpose = activity.purpose();
        if (purpose == Purpose.MENTAL || purpose == Purpose.COLLAPSE || purpose == Purpose.BED_REST) return false;
        if (block == Block.SLEEP) return purpose == Purpose.SLEEP;
        if (purpose == Purpose.SLEEP) return false;
        boolean scheduled = activity.schedule().contains(ActivityDefinition.Block.valueOf(block.name()));
        if (idle) return purpose == Purpose.IDLE || purpose == Purpose.MEDICAL || purpose == Purpose.CARE || purpose == Purpose.LEISURE && (scheduled || bored);
        if (years < 13 && purpose == Purpose.CHILD) return true;
        if (block == Block.WORK && !worker && years >= 13 && purpose == Purpose.LEISURE) return true;
        return (purpose == Purpose.LEISURE || purpose == Purpose.CARE || purpose == Purpose.MEDICAL || purpose == Purpose.IDLE || purpose == Purpose.CHILD)
                && scheduled;
    }

    double utility(LifeState state, ActivityDefinition activity) {
        double weight = LifeRules.fraction(activity.weight());
        double need = 1;
        if (activity.recreation() > 0) need += 2.5 * (1 - LifeRules.fraction(state.recreation()));
        if (activity.social() > 0) need += 2.0 * (1 - LifeRules.fraction(state.social()));
        if (activity.rest() > 0) need += 2.0 * (1 - LifeRules.fraction(state.rest()));
        if (activity.hygiene() > 0) need += 3.0 * (1 - LifeRules.fraction(state.hygiene()));
        weight *= need;
        for (String tag : activity.tags()) weight *= state.stats().activityWeight(tag);
        if (activity.joyKind() != null) weight *= 1 - 0.8 * LifeRules.fraction(state.tolerance(activity.joyKind()));
        if (activity.purpose() == Purpose.MEDICAL) weight *= HealthEngine.needsCare(state) ? 4 : 0;
        if (activity.tags().contains("isolate")) weight *= contagious(state) ? 3 : 0;
        if (activity.purpose() == Purpose.CARE) weight *= state.mood() >= 30 ? 1.2 : 0.6;
        return weight * (0.75 + 0.5 * teen_pro_YT_random.nextDouble());
    }

    static double illness(ActivityDefinition activity, boolean sick, boolean contagious) {
        if (activity.allowSick() || !sick && !contagious) return 1;
        var tags = activity.tags();
        if (sick && (tags.contains("sport") || tags.contains("crowd") || tags.contains("explore"))) return 0;
        double factor = sick ? 0.6 : 1;
        if (contagious && (tags.contains("social") || tags.contains("crowd") || tags.contains("romance") || tags.contains("care") || tags.contains("play"))) factor *= 0.1;
        return factor;
    }

    static boolean contagious(LifeState state) {
        for (Condition condition : state.conditions()) if (condition.visible() && condition.contagiousNow()) return true;
        return false;
    }

    Target resolve(Resident resident, ActivityDefinition activity, List<Resident> colony) {
        Target target = place(resident, activity, colony);
        Purpose purpose = activity.purpose();
        if (target == null && (purpose == Purpose.COLLAPSE || purpose == Purpose.MENTAL)) {
            Territory territory = teen_pro_YT_port.territory(resident.life().colonyId());
            WorldPosition here = resident.body().position();
            if (territory != null && territory.dimension().equals(here.dimension())) target = new Target(clamp(territory, here), null);
        }
        return target;
    }

    private Target place(Resident resident, ActivityDefinition activity, List<Resident> colony) {
        LifeState state = resident.life();
        WorldPosition here = resident.body().position();
        Territory territory = teen_pro_YT_port.territory(state.colonyId());
        if (territory == null || !territory.dimension().equals(here.dimension())) return null;
        Place place = activity.place();
        return switch (place) {
            case HERE -> new Target(clamp(territory, here), null);
            case DROPS -> {
                var point=teen_pro_YT_port.looseItem(state.citizenId());
                yield point!=null && territory.contains(point) && !avoided(state,point)?new Target(point,null):null;
            }
            case WANDER, SKY, AWAY -> {
                int radius = place == Place.AWAY ? activity.radius() * 2 : activity.radius();
                int dx = radius == 0 ? 0 : teen_pro_YT_random.nextInt(2 * radius + 1) - radius, dz = radius == 0 ? 0 : teen_pro_YT_random.nextInt(2 * radius + 1) - radius;
                var point=teen_pro_YT_port.outing(state.citizenId(),clamp(territory,
                        new WorldPosition(here.dimension(),here.x()+dx,here.y(),here.z()+dz)));
                yield point!=null && territory.contains(point) && !avoided(state,point)?new Target(point,null):null;
            }
            case PARTNER, LOVER -> person(resident, colony, other -> {
                Bond partner = state.partner();
                return partner != null && partner.other().equals(other.life().citizenId()) && (place == Place.PARTNER || partner.kind() == BondKind.LOVER || partner.kind() == BondKind.FIANCE);
            }, territory);
            case FRIEND -> person(resident, colony, other -> Relations.friend(state, other.life().citizenId()), territory);
            case PARENT -> person(resident, colony, other -> { Bond bond = state.bond(other.life().citizenId()); return bond != null && bond.kind() == BondKind.PARENT; }, territory);
            case BABY -> person(resident, colony, other -> { Bond bond = state.bond(other.life().citizenId());
                return bond != null && bond.kind() == BondKind.CHILD && other.life().years(ticksPerYear()) < 3; }, territory);
            case DOCTOR -> {
                Resident healer = healer(resident, colony, false);
                yield healer == null || !territory.contains(healer.body().position()) ? null : new Target(healer.body().position(), healer.life().citizenId());
            }
            case CROWD -> person(resident,colony,other -> {
                if (activity.id().equals("colonyloom:conversation")) {
                    Block phase=block(other.life(),teen_pro_YT_port.dayTime(other.body().position().dimension()));
                    if (phase==Block.SLEEP || phase==Block.WORK && workable(other.life())
                            || !activity.ageAllows(other.life().years(ticksPerYear()))
                            || Relations.rival(state,other.life().citizenId()) || other.life().mental()!=null
                            || other.life().activity()!=null && other.life().activity().partner()!=null
                            || LifeRules.distance(here,other.body().position())>12) return false;
                }
                if (other.body().busy() || needsRest(other.life()) || contagious(other.life())) return false;
                var action=other.life().activity();
                if (action==null) return true;
                var def=content().activity(action.activityId());
                return def!=null && (def.purpose()==Purpose.LEISURE || def.purpose()==Purpose.IDLE)
                        && (action.partner()==null || state.citizenId().equals(action.partner()));
            },territory);
            case VIEW, FLOWERS, WATER, FIRE, BELL, BOOKS, MUSIC, BED, TREES, INFIRMARY, GARDEN, WORKBENCH -> {
                if (place == Place.BED && activity.purpose() == Purpose.SLEEP) {
                    Target shared = besidePartner(state, colony, territory);
                    if (shared != null) yield shared;
                }
                WorldPosition best = null;
                double bestDistance = place==Place.BED ? Double.MAX_VALUE : teen_pro_YT_PLACE_RANGE;
                var reserved=new java.util.HashSet<WorldPosition>();
                if (place==Place.BED) for (var other:colony) {
                    var current=other.life().activity();
                    if (other.present() && current!=null && other.life()!=state
                            && content().activity(current.activityId())!=null && content().activity(current.activityId()).place()==Place.BED)
                        reserved.add(current.target());
                }
                for (WorldPosition candidate : teen_pro_YT_port.places(state.colonyId(), place)) {
                    if (reserved.contains(candidate) || avoided(state,candidate)) continue;
                    double distance = LifeRules.distance(here, candidate);
                    if (territory.contains(candidate) && distance <= bestDistance) { best = candidate; bestDistance = distance; }
                }
                yield best == null ? null : new Target(best, null);
            }
        };
    }

    private Target besidePartner(LifeState state, List<Resident> colony, Territory territory) {
        Bond partner = state.partner();
        if (partner == null) return null;
        for (Resident other : colony) {
            if (!other.life().citizenId().equals(partner.other()) || !other.present()) continue;
            Activity activity = other.life().activity();
            ActivityDefinition definition = activity == null ? null : content().activity(activity.activityId());
            if (definition == null || definition.purpose() != Purpose.SLEEP) return null;
            WorldPosition spot = activity.target();
            WorldPosition best = null;
            double bestDistance = 2.5;
            for (WorldPosition bed : teen_pro_YT_port.places(state.colonyId(), Place.BED)) {
                double distance = LifeRules.distance(spot, bed);
                if (distance > 0 && distance <= bestDistance && territory.contains(bed)) { best = bed; bestDistance = distance; }
            }
            if (best==null || avoided(state,best) || !territory.contains(best)) return null;
            for (var r:colony) if (r.life()!=state && r.present() && r.life().activity()!=null
                    && best.equals(r.life().activity().target())) return null;
            return new Target(best, null);
        }
        return null;
    }

    private Target person(Resident resident, List<Resident> colony, java.util.function.Predicate<Resident> wanted, Territory territory) {
        Resident best = null;
        double bestDistance = teen_pro_YT_PLACE_RANGE;
        for (Resident other : colony) {
            if (other.life() == resident.life() || !other.present() || !wanted.test(other)) continue;
            double distance = LifeRules.distance(resident.body().position(), other.body().position());
            if (distance <= bestDistance && territory.contains(other.body().position())) { best = other; bestDistance = distance; }
        }
        return best == null ? null : new Target(best.body().position(), best.life().citizenId());
    }

    record Target(WorldPosition position, UUID partner) {}

    public Resident healer(Resident patient, List<Resident> colony, boolean idleOnly) {
        Resident best = null;
        int bestLevel = idleOnly ? -1 : 0;
        double bestDistance = Double.MAX_VALUE;
        for (Resident other : colony) {
            LifeState state = other.life();
            if (other == patient || state == patient.life() || !other.present() || !state.stage(ticksPerYear()).mayWork()) continue;
            if (avoided(patient.life(),other.body().position()) || state.activity()!=null
                    && ("colonyloom:see_doctor".equals(state.activity().activityId()) || LifeIds.teen_pro_YT_TEND_PATIENT.equals(state.activity().activityId())
                    && !patient.life().citizenId().equals(state.activity().partner()))) continue;
            if (idleOnly && (other.body().busy() || !interruptible(state) || state.mental() != null || needsRest(state) || HealthEngine.needsCare(state))) continue;
            int level = state.level(colonyloom.core.life.content.Skill.MEDICINE) + (LifeIds.teen_pro_YT_DOCTOR.equals(other.body().professionId()) ? 10 : 0);
            double distance = LifeRules.distance(patient.body().position(), other.body().position());
            if (distance > teen_pro_YT_PLACE_RANGE) continue;
            if (level > bestLevel || level == bestLevel && distance < bestDistance) { best = other; bestLevel = level; bestDistance = distance; }
        }
        return best;
    }

    boolean interruptible(LifeState state) {
        Activity current = state.activity();
        if (current == null) return true;
        ActivityDefinition definition = content().activity(current.activityId());
        return definition == null || definition.purpose() == Purpose.LEISURE || definition.purpose() == Purpose.IDLE;
    }

    public boolean tend(Resident healer, Resident patient) {
        ActivityDefinition activity = content().activity(LifeIds.teen_pro_YT_TEND_PATIENT);
        LifeState state = healer.life();
        if (activity == null || healer.body().busy() || !interruptible(state)) return false;
        Territory territory = teen_pro_YT_port.territory(state.colonyId());
        if (territory == null || !territory.contains(patient.body().position())) return false;
        cancel(state);
        long duration = LifeRules.between(teen_pro_YT_random, activity.minDuration(), activity.maxDuration());
        state.activity(new Activity(activity.id(), patient.body().position(), patient.life().citizenId(), duration, 0, false));
        var waiting=patient.life();
        var visit=content().activity("colonyloom:see_doctor");
        if (visit!=null && visit.ageAllows(waiting.years(ticksPerYear())) && !patient.body().busy()
                && !needsRest(waiting) && waiting.mental()==null && interruptible(waiting)) {
            cancel(waiting);
            waiting.activity(new Activity(visit.id(),patient.body().position(),state.citizenId(),duration+100,0,false));
            life().changed(waiting.citizenId());
        }
        state.idleTicks(0);
        teen_pro_YT_port.lookAt(state.citizenId(), patient.life().citizenId());
        life().changed(state.citizenId());
        return true;
    }

    static WorldPosition clamp(Territory territory, WorldPosition position) {
        return new WorldPosition(territory.dimension(), Math.max(territory.minX(), Math.min(territory.maxX(), position.x())), position.y(),
                Math.max(territory.minZ(), Math.min(territory.maxZ(), position.z())));
    }

    public boolean start(Resident resident, ActivityDefinition activity, List<Resident> colony, boolean idle) {
        return startAt(resident,activity,resolve(resident,activity,colony),idle);
    }

    private boolean startAt(Resident resident,ActivityDefinition activity,Target target,boolean idle) {
        LifeState state=resident.life();
        if (target == null) return false;
        long duration = LifeRules.between(teen_pro_YT_random, activity.minDuration(), activity.maxDuration());
        if (idle) duration = Math.min(duration, teen_pro_YT_IDLE_ACTIVITY_MAX);
        if (state.mental() != null && activity.id().equals(state.mental().activityId())) duration = Math.max(20, Math.min(48_000, state.mental().remaining()));
        state.activity(new Activity(activity.id(), target.position(), target.partner(), duration, 0, false));
        state.idleTicks(0);
        if (activity.emote() != Emote.NONE) teen_pro_YT_port.emote(state.citizenId(), activity.emote());
        if (activity.speech() > 0 && activity.purpose() != Purpose.MENTAL && life().settings().speech() && LifeRules.roll(teen_pro_YT_random, 0.35))
            teen_pro_YT_port.speak(state.citizenId(), Thoughts.line(Thoughts.topic(activity.id()), activity.speech(), teen_pro_YT_random));
        if (target.partner() != null) teen_pro_YT_port.lookAt(state.citizenId(), target.partner());
        if (activity.id().equals("colonyloom:conversation") && target.partner()!=null) {
            // Reserve a willing companion without interrupting duties, existing conversations or care.
            var other=life().state(target.partner());
            var body=teen_pro_YT_port.body(target.partner());
            if (other!=null && body!=null && body.present() && !body.busy() && interruptible(other)
                    && other.mental()==null && !other.deceased() && !needsRest(other) && !contagious(other)
                    && other.colonyId().equals(state.colonyId()) && !teen_pro_YT_port.inDanger(target.partner())
                    && activity.ageAllows(other.years(ticksPerYear()))
                    && (other.activity()==null || other.activity().partner()==null)
                    && block(other,teen_pro_YT_port.dayTime(body.position().dimension()))!=Block.SLEEP
                    && (block(other,teen_pro_YT_port.dayTime(body.position().dimension()))!=Block.WORK || !workable(other))) {
                other.activity(new Activity(activity.id(),target.position(),state.citizenId(),duration,0,false));
                other.idleTicks(0);
                life().changed(other.citizenId());
            } else {
                state.activity(null);
                life().changed(state.citizenId());
                return false;
            }
        }
        life().changed(state.citizenId());
        return true;
    }

    void complete(LifeState state, Activity current, ActivityDefinition definition) {
        DailyLife.finished(state,definition);
        close(state, definition);
        teen_pro_YT_completion.completed(state, current, definition);
    }

    public void cancel(LifeState state) {
        if (state.activity() == null) return;
        close(state, null);
    }

    private void close(LifeState state, ActivityDefinition rewarded) {
        Activity current = state.activity();
        state.activity(null);
        if (rewarded != null && rewarded.memory() != null) Thoughts.remember(content(), state, rewarded.memory(), current == null ? null : current.partner());
        life().changed(state.citizenId());
    }

    static <T> T weightedPick(List<T> items, List<Double> weights, RandomGenerator random) {
        double total = 0;
        for (double weight : weights) total += Math.max(0, weight);
        if (total <= 0) return items.get(random.nextInt(items.size()));
        double pick = random.nextDouble() * total;
        for (int i = 0; i < items.size(); i++) {
            pick -= Math.max(0, weights.get(i));
            if (pick < 0) return items.get(i);
        }
        return items.getLast();
    }
}

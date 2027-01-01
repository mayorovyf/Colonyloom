package colonyloom.gameplay.life.ai;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import static colonyloom.gameplay.life.ai.UtilityEvaluator.*;

public final class VillagerMind {
    public enum Event { ATTACK, NIGHT, RAIN, TOOL_MISSING, BLOCKED, ASKED, ASSISTED }
    public record Decision(Goal goal,double utility,GoapPlanner.Plan plan) {
        public Action step() {return plan.first();}
    }
    private static final Goal[] GOALS=Goal.values();
    private final UUID id;
    private final EnumMap<Event,Long> memories=new EnumMap<>(Event.class);
    private final EnumMap<Action,Long> failed=new EnumMap<>(Action.class);
    private final int interval;
    private Situation senses;
    private Decision decision;
    private long next,version=-1,last=-1;
    public VillagerMind(UUID id) {
        this.id=id;
        interval=65+Math.floorMod(id.hashCode(),46);
    }
    public VillagerMind copyForPlanning() {
        var copy=new VillagerMind(id);
        copy.failed.putAll(failed);
        copy.decision=decision;
        return copy;
    }
    public void accept(Situation observation,Decision result,long now,long revision) {
        senses=observation;
        decision=result;
        last=now;next=now+interval;version=revision;
    }
    public UUID id() {return id;}
    public Decision decision() {return decision;}
    public Situation senses() {return senses;}
    public boolean remembers(Event event,long now) {return memories.getOrDefault(event,-1L)>now;}
    public void notice(Event event,long now,int duration) {
        if (!remembers(event,now)) next=0;
        memories.put(event,now+duration);
    }
    public Map<Event,Long> memory(long now) {
        memories.values().removeIf(until->until<=now);
        return Map.copyOf(memories);
    }
    public boolean due(long now,long revision) {
        return now<last || now>=next || (revision!=version && now-last>=20);
    }
    public void invalidate() {next=0;}
    public Decision think(Situation situation,long now,long revision,UtilityEvaluator evaluator,GoapPlanner planner) {
        senses=situation; last=now; version=revision; next=now+interval;
        Goal prior=decision==null?null:decision.goal();
        Decision best=null;
        for (Goal goal:GOALS) {
            double upper=evaluator.score(goal,situation,prior);
            if (upper<=0 || best!=null && upper<=best.utility()) continue;
            var route=planner.plan(situation.facts(),goal.target,
                    action->failed.getOrDefault(action,-1L)>now?0:situation.price(action));
            if (!route.possible() || route.steps().isEmpty()) continue;
            double score=upper-.42*route.cost();
            if (score>0 && (best==null || score>best.utility())) best=new Decision(goal,score,route);
        }
        decision=best;
        return decision;
    }
    public Action.Result execute(long observed,long now,Action.Executor executor) {
        if (decision==null) return Action.Result.BLOCKED;
        Action step=decision.step();
        Action.Result result=step.execute(observed,executor);
        if (result==Action.Result.BLOCKED) {
            failed.put(step,now+240);
            notice(Event.BLOCKED,now,240);
        }
        if (result!=Action.Result.RUNNING) invalidate();
        return result;
    }
}

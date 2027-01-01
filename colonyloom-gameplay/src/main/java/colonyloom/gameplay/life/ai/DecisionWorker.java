package colonyloom.gameplay.life.ai;

import colonyloom.core.life.state.ExperienceWeights;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Server-owned queue. Only value snapshots cross the simulation thread boundary. */
public final class DecisionWorker implements AutoCloseable {
    public record Result(UUID id,long sampled,long revision,UtilityEvaluator.Situation situation,
                         VillagerMind.Decision decision,int experienceRevision,double[] learned) {
        public Result { learned=learned.clone(); }
        @Override public double[] learned() {return learned.clone();}
    }
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128),r -> {
                var t=new Thread(r,"Colonyloom planner");
                t.setDaemon(true);
                return t;
            });
    private final ArrayBlockingQueue<Result> ready=new ArrayBlockingQueue<>(160);
    private final GoapPlanner planner=new GoapPlanner();
    private final UtilityEvaluator utility=new UtilityEvaluator();
    private volatile RuntimeException failure;
    public DecisionWorker(){executor.allowCoreThreadTimeOut(true);}
    public boolean submit(VillagerMind mind,UtilityEvaluator.Situation facts,long now,long revision,ExperienceWeights experience) {
        var isolated=mind.copyForPlanning();
        var counts=experience.snapshot();
        int version=experience.revision();
        if (ready.remainingCapacity()<16) return false;
        try {
            executor.execute(()->{
                try {
                    var weights=ExperienceWeights.estimate(counts);
                    var plan=isolated.think(facts,now,revision,utility,planner);
                    ready.offer(new Result(isolated.id(),now,revision,facts,plan,version,weights));
                } catch (RuntimeException error) {failure=error;}
            });
            return true;
        } catch (RejectedExecutionException full) {return false;}
    }
    public void drain(int budget,Consumer<Result> accept) {
        if (failure!=null) throw new IllegalStateException("Decision worker failed",failure);
        for (int i=0;i<budget;i++) {
            Result result=ready.poll();
            if (result==null) return;
            accept.accept(result);
        }
    }
    @Override public void close() {executor.shutdownNow();ready.clear();}
}

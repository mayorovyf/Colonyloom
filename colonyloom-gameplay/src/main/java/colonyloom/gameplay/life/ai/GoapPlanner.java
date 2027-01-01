package colonyloom.gameplay.life.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;

/** Bounded uniform-cost search. Scratch space belongs to one simulation thread. */
public final class GoapPlanner {
    private static final int CAPACITY=64;
    private static final Action[] OPERATORS=Action.values();
    private final long[] states=new long[CAPACITY];
    private final int[] cost=new int[CAPACITY],parent=new int[CAPACITY];
    private final Action[] via=new Action[CAPACITY];
    private final boolean[] closed=new boolean[CAPACITY];

    public record Plan(boolean possible,int cost,List<Action> steps) {
        public Plan {steps=List.copyOf(steps);}
        public Action first() {return steps.isEmpty()?null:steps.getFirst();}
    }
    private static final Plan FAILED=new Plan(false,Integer.MAX_VALUE,List.of());
    public Plan plan(long initial,long goal,ToIntFunction<Action> price) {
        if (goal==0) throw new IllegalArgumentException("Empty goal");
        long relevant=goal;
        long before;
        do {
            before=relevant;
            for (var op:OPERATORS) if ((op.adds&relevant)!=0) relevant|=op.requires;
        } while (before!=relevant);
        Arrays.fill(closed,false);
        states[0]=initial&relevant; cost[0]=0; parent[0]=-1;
        int n=1;
        for (int iteration=0;iteration<CAPACITY;iteration++) {
            int best=-1;
            for (int i=0;i<n;i++) if (!closed[i] && (best<0 || cost[i]<cost[best])) best=i;
            if (best<0) return FAILED;
            long facts=states[best];
            if ((facts&goal)==goal) {
                var path=new ArrayList<Action>();
                for (int i=best;parent[i]>=0;i=parent[i]) path.add(via[i]);
                Collections.reverse(path);
                return new Plan(true,cost[best],path);
            }
            closed[best]=true;
            for (var op:OPERATORS) {
                if ((op.adds&relevant)==0 || !op.applicable(facts)) continue;
                int edge=price.applyAsInt(op);
                if (edge<=0 || edge>=Integer.MAX_VALUE-cost[best]) continue;
                int total=cost[best]+edge;
                long next=op.predict(facts)&relevant;
                int j=0;
                while (j<n && states[j]!=next) j++;
                if (j==n) {
                    if (n==CAPACITY) continue;
                    states[n++]=next;
                } else if (closed[j] || total>=cost[j]) continue;
                cost[j]=total; parent[j]=best; via[j]=op;
            }
        }
        return FAILED;
    }
}

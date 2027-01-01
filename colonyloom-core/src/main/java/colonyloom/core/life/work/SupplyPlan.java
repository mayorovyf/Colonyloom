package colonyloom.core.life.work;

import java.util.*;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;
import colonyloom.core.life.work.CraftBook.*;

/** A bounded backwards search within a workshop. Missing inputs become orders for other workers. */
public final class SupplyPlan {
    public record Want(String key, int amount) {
        public Want { Objects.requireNonNull(key); if (amount < 1) throw new IllegalArgumentException(key); }
    }
    public record Step(int recipe, List<Want> shortages, int cost) {
        public Step { shortages=List.copyOf(shortages); }
        public boolean ready() {return shortages.isEmpty();}
    }
    private final Workshop shop;
    private final IntPredicate enabled;
    private final ToIntFunction<String> local, remote;
    private final java.util.function.BiPredicate<String,String> matches;
    private final Set<Integer> visiting=new HashSet<>();
    private int remaining;

    public SupplyPlan(Workshop shop, IntPredicate enabled, ToIntFunction<String> local, ToIntFunction<String> remote,
                      java.util.function.BiPredicate<String,String> matches) {
        this.shop=shop;
        this.enabled=enabled;
        this.local=local;
        this.remote=remote;
        this.matches=matches;
    }
    public Step next(String key) {
        remaining=48;
        return choose(key,0);
    }
    private Step choose(String key,int depth) {
        if (depth>=6 || remaining<=0) return null;
        Step best=null;
        for (int i=0;i<shop.recipes().size() && remaining>0;i++) {
            Recipe recipe=shop.recipes().get(i);
            if (!matches.test(key,recipe.main().id()) || !enabled.test(i) || !visiting.add(i)) continue;
            remaining--;
            var needs=new ArrayList<Want>();
            for (Part part:recipe.inputs()) {
                int count=part.count()-local.applyAsInt(part.id());
                if (count>0) needs.add(new Want(part.id(),count));
            }
            if (recipe.fire() && local.applyAsInt(CraftBook.teen_pro_YT_COALS)==0) {
                String input=recipe.inputs().getFirst().id();
                boolean wood=CraftBook.teen_pro_YT_WOOD.stream()
                        .anyMatch(id->local.applyAsInt(id)>(id.equals(input)?1:0));
                if (!wood) {
                    var fuel=CraftBook.teen_pro_YT_COALS;
                    if (remote.applyAsInt(fuel)==0) for (String id:CraftBook.teen_pro_YT_WOOD)
                        if (!id.equals(input) && remote.applyAsInt(id)>0) {fuel=id;break;}
                    needs.add(new Want(fuel,1));
                }
            }
            int cost=0;
            Step component=null;
            for (var need:needs) {
                if (recipe.local()) {cost+=1000;continue;}
                if (remote.applyAsInt(need.key())>=need.amount()) {cost+=3;continue;}
                Step sub=choose(need.key(),depth+1);
                if (sub==null) cost+=40;
                else {
                    cost+=sub.cost()+1;
                    if (component==null || sub.cost()<component.cost()) component=sub;
                }
            }
            visiting.remove(i);
            Step candidate=component==null?new Step(i,needs,cost):new Step(component.recipe(),component.shortages(),cost);
            if (best==null || candidate.cost()<best.cost()) best=candidate;
            if (cost==0) break;
        }
        return best;
    }
}

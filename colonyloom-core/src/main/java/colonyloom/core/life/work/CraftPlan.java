package colonyloom.core.life.work;

import colonyloom.core.life.work.CraftBook.Part;
import colonyloom.core.life.work.CraftBook.Recipe;
import java.util.List;

public final class CraftPlan {
    public enum Kind { MAKE, FETCH, MISSING, STOCKED, EMPTY }

    public enum Fuel { NONE, COAL, WOOD }

    public record Choice(Kind kind, int recipe, int batch, Fuel fuel, String wood, String missing) {}

    public interface Stock {
        int own(String id);

        int depot(String id);

        boolean local(String id);
    }

    private CraftPlan() {}

    public static Choice choose(List<Recipe> recipes, int cursor, Stock stock) {
        return choose(recipes,cursor,stock,i->recipes.get(i).limit());
    }

    public static Choice choose(List<Recipe> recipes,int cursor,Stock stock,java.util.function.IntUnaryOperator targets) {
        if (recipes.isEmpty()) return new Choice(Kind.EMPTY, -1, 0, Fuel.NONE, null, null);
        String missing = null;
        int size = recipes.size();
        for (int step = 0; step < size; step++) {
            int index = Math.floorMod(cursor + step, size);
            Recipe recipe = recipes.get(index);
            Part main = recipe.main();
            int goal=Math.clamp(targets.applyAsInt(index),0,256);
            if (goal==0) continue;
            int room = goal - stock.own(main.id()) - stock.depot(main.id());
            if (room <= 0) continue;
            Choice choice = recipe.fire() ? fire(recipe, index, room, stock) : craft(recipe, index, room, stock);
            if (choice.kind() == Kind.MISSING) {
                if (missing == null) missing = choice.missing();
                continue;
            }
            return choice;
        }
        return missing == null ? new Choice(Kind.STOCKED, -1, 0, Fuel.NONE, null, null) : new Choice(Kind.MISSING, -1, 0, Fuel.NONE, null, missing);
    }

    public static int reachable(Recipe recipe, Stock stock, String id) { return recipe.local() || stock.local(id) ? 0 : Math.max(0, stock.depot(id)); }

    private static Choice craft(Recipe recipe, int index, int room, Stock stock) {
        int batch = Math.min(CraftBook.teen_pro_YT_CRAFT_BATCH, Math.max(1, (room + recipe.main().count() - 1) / recipe.main().count()));
        boolean fetch = false;
        for (Part part : recipe.inputs()) {
            int own = Math.max(0, stock.own(part.id()));
            if (own >= part.count()) {
                batch = Math.min(batch, own / part.count());
                continue;
            }
            if (own + reachable(recipe, stock, part.id()) >= part.count()) {
                fetch = true;
                continue;
            }
            return new Choice(Kind.MISSING, index, 0, Fuel.NONE, null, part.id());
        }
        return new Choice(fetch ? Kind.FETCH : Kind.MAKE, index, fetch ? 1 : Math.max(1, batch), Fuel.NONE, null, null);
    }

    private static Choice fire(Recipe recipe, int index, int room, Stock stock) {
        Part input = recipe.inputs().getFirst();
        int own = Math.max(0, stock.own(input.id())), total = own + reachable(recipe, stock, input.id());
        if (total < 1) return new Choice(Kind.MISSING, index, 0, Fuel.NONE, null, input.id());
        int coalOwn = Math.max(0, stock.own(CraftBook.teen_pro_YT_COALS)), coalFar = Math.max(0, stock.depot(CraftBook.teen_pro_YT_COALS));
        if (coalOwn + coalFar > 0) {
            int batch = Math.min(CraftBook.teen_pro_YT_FIRE_BATCH, Math.min(total, room));
            boolean fetch = own < batch || coalOwn < 1;
            return new Choice(fetch ? Kind.FETCH : Kind.MAKE, index, batch, Fuel.COAL, null, null);
        }
        if (own < 1) return new Choice(Kind.MISSING, index, 0, Fuel.NONE, null, CraftBook.teen_pro_YT_COALS);
        for (String wood : CraftBook.teen_pro_YT_WOOD) {
            int spare = Math.max(0, stock.own(wood)) - (wood.equals(input.id()) ? 1 : 0);
            if (spare > 0) return new Choice(Kind.MAKE, index, 1, Fuel.WOOD, wood, null);
        }
        return new Choice(Kind.MISSING, index, 0, Fuel.NONE, null, CraftBook.teen_pro_YT_COALS);
    }
}

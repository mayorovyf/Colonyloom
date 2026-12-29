package colonyloom.core.life.work;

import static org.junit.jupiter.api.Assertions.assertEquals;

import colonyloom.core.life.work.CraftBook.Recipe;
import colonyloom.core.life.work.CraftPlan.Choice;
import colonyloom.core.life.work.CraftPlan.Fuel;
import colonyloom.core.life.work.CraftPlan.Kind;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class CraftPlanTest {
    private static final class Shelf implements CraftPlan.Stock {
        final Map<String, Integer> teen_pro_YT_own = new HashMap<>(), teen_pro_YT_depot = new HashMap<>();
        final Set<String> teen_pro_YT_local = new HashSet<>();

        Shelf own(String id, int count) { teen_pro_YT_own.put(CraftBook.qualify(id), count); return this; }

        Shelf depot(String id, int count) { teen_pro_YT_depot.put(CraftBook.qualify(id), count); return this; }

        Shelf mine(String id) { teen_pro_YT_local.add(CraftBook.qualify(id)); return this; }

        @Override public int own(String id) { return teen_pro_YT_own.getOrDefault(id, 0); }

        @Override public int depot(String id) { return teen_pro_YT_depot.getOrDefault(id, 0); }

        @Override public boolean local(String id) { return teen_pro_YT_local.contains(id); }
    }

    private static Recipe craft(String inputs, String outputs, int limit) {
        return new Recipe(CraftBook.parts(inputs), CraftBook.parts(outputs), false, false, 60, limit);
    }

    private static Recipe fire(String input, String output) {
        return new Recipe(CraftBook.parts(input), CraftBook.parts(output), true, false, 40, 64);
    }

    @Test void theCrafterMakesWhatIsAtHandAndFetchesTheRest() {
        List<Recipe> recipes = List.of(craft("3 wheat", "bread", 64), craft("2 wheat, cocoa_beans", "8 cookie", 64));
        Choice bread = CraftPlan.choose(recipes, 0, new Shelf().own("wheat", 7));
        assertEquals(Kind.MAKE, bread.kind());
        assertEquals(0, bread.recipe());
        assertEquals(2, bread.batch(), "two loaves from seven wheat");
        Choice cookies = CraftPlan.choose(recipes, 1, new Shelf().own("wheat", 7).depot("cocoa_beans", 5));
        assertEquals(Kind.FETCH, cookies.kind(), "the cocoa is in the warehouse");
        assertEquals(1, cookies.recipe());
        Choice fetchWheat = CraftPlan.choose(recipes, 0, new Shelf().own("wheat", 1).depot("wheat", 30));
        assertEquals(Kind.FETCH, fetchWheat.kind());
        assertEquals(0, fetchWheat.recipe());
    }

    @Test void fullShelvesAndMissingInputsAreTold() {
        List<Recipe> recipes = List.of(craft("3 wheat", "bread", 64), craft("2 wheat, cocoa_beans", "8 cookie", 64));
        assertEquals(Kind.STOCKED, CraftPlan.choose(recipes, 0, new Shelf().own("wheat", 50).own("bread", 40).depot("bread", 24).depot("cookie", 64)).kind());
        Choice missing = CraftPlan.choose(recipes, 0, new Shelf().own("bread", 64).own("wheat", 9));
        assertEquals(Kind.MISSING, missing.kind());
        assertEquals("minecraft:cocoa_beans", missing.missing());
        Choice room = CraftPlan.choose(List.of(craft("3 wheat", "bread", 64)), 0, new Shelf().own("wheat", 30).own("bread", 63));
        assertEquals(1, room.batch(), "never more than the shelf can take");
        assertEquals(Kind.EMPTY, CraftPlan.choose(List.of(), 0, new Shelf()).kind());
    }

    @Test void buildingMaterialsAreNeverTakenFromTheWarehouse() {
        List<Recipe> recipes = List.of(craft("4 stone", "4 stone_bricks", 64));
        Choice choice = CraftPlan.choose(recipes, 0, new Shelf().depot("stone", 100).mine("stone"));
        assertEquals(Kind.MISSING, choice.kind());
        assertEquals("minecraft:stone", choice.missing());
        assertEquals(Kind.MAKE, CraftPlan.choose(recipes, 0, new Shelf().own("stone", 8).depot("stone", 100).mine("stone")).kind());
        Recipe seeds = new Recipe(CraftBook.parts("8 wheat_seeds"), CraftBook.parts("bone_meal"), false, true, 60, 64);
        assertEquals(Kind.MISSING, CraftPlan.choose(List.of(seeds), 0, new Shelf().depot("wheat_seeds", 64)).kind(), "a local recipe uses only the hut's own chests");
    }

    @Test void furnacesBurnCoalByTheEightOrWoodOneByOne() {
        List<Recipe> recipes = List.of(fire("beef", "cooked_beef"));
        Choice coal = CraftPlan.choose(recipes, 0, new Shelf().own("beef", 20).own(CraftBook.teen_pro_YT_COALS, 1));
        assertEquals(Kind.MAKE, coal.kind());
        assertEquals(Fuel.COAL, coal.fuel());
        assertEquals(8, coal.batch());
        Choice far = CraftPlan.choose(recipes, 0, new Shelf().own("beef", 20).depot(CraftBook.teen_pro_YT_COALS, 3));
        assertEquals(Kind.FETCH, far.kind(), "the coal is fetched first");
        Choice wood = CraftPlan.choose(recipes, 0, new Shelf().own("beef", 20).own("#planks", 2));
        assertEquals(Kind.MAKE, wood.kind());
        assertEquals(Fuel.WOOD, wood.fuel());
        assertEquals("#minecraft:planks", wood.wood());
        assertEquals(1, wood.batch());
        Choice cold = CraftPlan.choose(recipes, 0, new Shelf().own("beef", 20));
        assertEquals(Kind.MISSING, cold.kind());
        assertEquals(CraftBook.teen_pro_YT_COALS, cold.missing());
        List<Recipe> charcoal = List.of(fire("#logs_that_burn", "charcoal"));
        assertEquals(Kind.MISSING, CraftPlan.choose(charcoal, 0, new Shelf().own("#logs_that_burn", 1)).kind(), "one log cannot burn itself");
        assertEquals(Fuel.WOOD, CraftPlan.choose(charcoal, 0, new Shelf().own("#logs_that_burn", 2)).fuel());
        assertEquals(3, CraftPlan.choose(recipes, 0, new Shelf().own("beef", 20).own("cooked_beef", 61).own(CraftBook.teen_pro_YT_COALS, 4)).batch());
    }

    @Test void theWorkGoesRoundTheRecipes() {
        List<Recipe> recipes = List.of(craft("cobblestone", "gravel", 64), craft("gravel", "sand", 64), craft("bone", "3 bone_meal", 64));
        Shelf shelf = new Shelf().own("cobblestone", 10).own("gravel", 10).own("bone", 10);
        assertEquals(0, CraftPlan.choose(recipes, 0, shelf).recipe());
        assertEquals(1, CraftPlan.choose(recipes, 1, shelf).recipe());
        assertEquals(2, CraftPlan.choose(recipes, 2, shelf).recipe());
        assertEquals(0, CraftPlan.choose(recipes, 3, shelf).recipe());
    }
}

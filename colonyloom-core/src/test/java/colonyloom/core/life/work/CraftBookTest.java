package colonyloom.core.life.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import colonyloom.core.life.content.Skill;
import colonyloom.core.life.structure.BuildDesigns;
import colonyloom.core.life.work.CraftBook.Part;
import colonyloom.core.life.work.CraftBook.Recipe;
import colonyloom.core.life.work.CraftBook.Workshop;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class CraftBookTest {
    private static final Set<String> teen_pro_YT_SINGLE = Set.of("minecraft:bow", "minecraft:fishing_rod", "minecraft:cake", "minecraft:mushroom_stew",
            "minecraft:beetroot_soup", "minecraft:rabbit_stew", "minecraft:shears", "minecraft:iron_hoe", "minecraft:iron_axe", "minecraft:iron_pickaxe",
            "minecraft:iron_shovel", "minecraft:iron_sword", "minecraft:iron_helmet", "minecraft:iron_chestplate", "minecraft:iron_leggings", "minecraft:iron_boots");

    @Test void everyWorkshopBelongsToABuildingAndMakesSomething() {
        assertEquals(15, CraftBook.buildings().size());
        for (String building : CraftBook.buildings()) {
            assertTrue(BuildDesigns.teen_pro_YT_IDS.contains(building), building + " is a colony building");
            Workshop workshop = CraftBook.workshop(building);
            assertNotNull(workshop);
            assertEquals(building, workshop.building());
            assertFalse(workshop.recipes().isEmpty(), building);
            for (Recipe recipe : workshop.recipes()) {
                assertTrue(recipe.limit() >= recipe.main().count() || recipe.main().chance() < 100, building + " can finish a batch of " + recipe.main().id());
                if (teen_pro_YT_SINGLE.contains(recipe.main().id())) assertTrue(recipe.limit() <= 8, building + " keeps only a few " + recipe.main().id());
                for (Part part : recipe.inputs()) assertTrue(part.chance() == 100, "inputs are always spent");
                if (recipe.fire()) assertEquals(CraftBook.teen_pro_YT_FIRE_TICKS, recipe.ticks());
            }
        }
        assertNull(CraftBook.workshop("farmer"), "fields and herds have their own work");
        assertEquals(Skill.ARTS, CraftBook.workshop("dyer").skill());
        assertEquals(Skill.FARMING, CraftBook.workshop("composter").skill());
        assertEquals(32, CraftBook.workshop("concrete_mixer").recipes().size());
        Workshop crusher = CraftBook.workshop("crusher");
        assertTrue(crusher.products().contains("minecraft:gravel") && crusher.materials().contains("minecraft:gravel"));
        assertFalse(crusher.goods().contains("minecraft:gravel"), "gravel is ground on into sand, so it stays at the crusher");
        assertTrue(crusher.goods().containsAll(Set.of("minecraft:sand", "minecraft:bone_meal")));
    }

    @Test void theBakerBakesBreadFromThreeWheat() {
        Recipe bread = CraftBook.workshop("baker").recipes().getFirst();
        assertEquals(List.of(new Part("minecraft:wheat", 3, 100)), bread.inputs());
        assertEquals(new Part("minecraft:bread", 1, 100), bread.main());
        assertFalse(bread.fire());
        Recipe cake = CraftBook.workshop("baker").recipes().get(3);
        assertTrue(cake.outputs().contains(new Part("minecraft:bucket", 3, 100)), "the buckets come back");
        assertTrue(CraftBook.workshop("cook").recipes().stream().allMatch(Recipe::fire), "the cook only fries");
        assertTrue(CraftBook.workshop("cook").keys().contains(CraftBook.teen_pro_YT_COALS), "a furnace asks for fuel");
        assertFalse(CraftBook.workshop("baker").keys().contains(CraftBook.teen_pro_YT_COALS));
        assertTrue(CraftBook.workshop("composter").recipes().stream().filter(recipe -> recipe.main().id().equals("minecraft:bone_meal"))
                .anyMatch(recipe -> recipe.local() && recipe.inputs().getFirst().id().equals("minecraft:wheat_seeds")), "seeds for the fields are never taken from the warehouse");
    }

    @Test void partsAreWrittenShortAndReadFully() {
        assertEquals(List.of(new Part("minecraft:flint", 1, 50), new Part("minecraft:iron_nugget", 2, 100), new Part("#minecraft:planks", 3, 100)),
                CraftBook.parts("flint 50%, 2 iron_nugget, 3 #planks"));
        assertEquals("othermod:thing", CraftBook.qualify("othermod:thing"));
        assertThrows(IllegalArgumentException.class, () -> CraftBook.parts("3"));
        assertThrows(IllegalArgumentException.class, () -> CraftBook.parts("wheat 50"));
        assertThrows(IllegalArgumentException.class, () -> new Part("Minecraft:Wheat", 1, 100));
        assertThrows(IllegalArgumentException.class, () -> new Part("minecraft:wheat", 65, 100));
        assertThrows(IllegalArgumentException.class, () -> new Recipe(CraftBook.parts("2 sand"), CraftBook.parts("glass"), true, false, 40, 64), "a furnace takes one item at a time");
        assertThrows(IllegalArgumentException.class, () -> new Recipe(CraftBook.parts("gravel"), CraftBook.parts("gravel, flint"), false, false, 40, 64));
        assertThrows(IllegalArgumentException.class, () -> new Recipe(CraftBook.parts("wheat, wheat"), CraftBook.parts("bread"), false, false, 40, 64));
        assertThrows(IllegalArgumentException.class, () -> new Recipe(CraftBook.parts("wheat"), CraftBook.parts("#planks"), false, false, 40, 64));
    }
}

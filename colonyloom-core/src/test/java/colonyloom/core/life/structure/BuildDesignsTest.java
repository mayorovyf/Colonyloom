package colonyloom.core.life.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class BuildDesignsTest {
    @Test void allPlansAllowIndoorControlBlocks() {
        for (String id : BuildDesigns.teen_pro_YT_IDS) {
            var plan=BuildDesigns.plan(id);
            assertFalse(plan.interiors().isEmpty(),id);
            var fixed=plan.control();
            assertTrue(plan.interiors().contains(fixed),id);
            assertTrue(plan.at(fixed.x(),0,fixed.z()+1)!=BuildMaterial.BED,id);
            for (int t=0;t<4;t++) {
                int x=BuildPlan.rotateX(-fixed.x(),-fixed.z(),t), z=BuildPlan.rotateZ(-fixed.x(),-fixed.z(),t);
                assertEquals(0,x+BuildPlan.rotateX(fixed.x(),fixed.z(),t),id);
                assertEquals(0,z+BuildPlan.rotateZ(fixed.x(),fixed.z(),t),id);
                assertTrue(x!=0 || z!=0,id);
            }
            for (var c:plan.interiors()) {
                assertTrue(c.x()!=1 && c.z()>1,id);
                assertTrue(plan.at(c.x(),0,c.z())==null && plan.at(c.x(),1,c.z())==null,id);
            }
        }
    }

    private static final Set<String> teen_pro_YT_PENS = Set.of("shepherd", "cowboy", "swineherd", "chicken_herder", "rabbit_hutch", "stable");

    private static String at(int x, int y, int z) { return x + "," + y + "," + z; }

    @Test void everyBuildingHasABoundedPlanThatSparesItsOwnBlock() {
        assertEquals(53, BuildDesigns.teen_pro_YT_IDS.size());
        assertEquals(53, new HashSet<>(BuildDesigns.teen_pro_YT_IDS).size());
        for (String id : BuildDesigns.teen_pro_YT_IDS) {
            BuildPlan plan = BuildDesigns.plan(id);
            assertSame(plan, BuildDesigns.plan(id), id + " is planned once");
            assertTrue(plan.blocks() >= 30 && plan.blocks() <= 600, id + " asks for a sane amount of blocks: " + plan.blocks());
            assertTrue(plan.size() <= 2_400, id + " stays small: " + plan.size());
            assertTrue(plan.minZ() == 0 && plan.maxZ() >= 5, id + " rises behind its block");
            assertTrue(plan.minX() <= 0 && plan.maxX() >= BuildDesigns.teen_pro_YT_DOOR_X, id + " keeps its block and its door inside the site");
            Set<String> placed = new HashSet<>(), gates = new HashSet<>();
            boolean placing = false;
            int lastY = Integer.MIN_VALUE;
            for (BuildCell cell : plan.cells()) {
                assertFalse(cell.x() == 0 && cell.y() == 0 && cell.z() == 0, id + " never touches its own block");
                if (cell.material() == BuildMaterial.CLEAR) {
                    assertFalse(placing, id + " clears the site before it builds");
                    assertTrue(cell.y() >= 0, id + " never digs below the floor");
                    continue;
                }
                placing = true;
                assertTrue(cell.y() >= lastY, id + " is built from the ground up");
                lastY = cell.y();
                assertTrue(cell.y() >= -1 && cell.y() <= plan.maxY(), id);
                assertTrue(placed.add(at(cell.x(), cell.y(), cell.z())), id + " places one block per cell");
                if (cell.material() == BuildMaterial.GATE) gates.add(at(cell.x(), cell.y(), cell.z()));
            }
            String door = at(BuildDesigns.teen_pro_YT_DOOR_X, 0, 1);
            assertFalse(placed.contains(door) && !gates.contains(door) || placed.contains(at(BuildDesigns.teen_pro_YT_DOOR_X, 1, 1)), id + " keeps its doorway open or gated");
            assertEquals(teen_pro_YT_PENS.contains(id) ? Set.of(door) : Set.of(), gates, id + " has a gate only where animals are kept");
        }
        assertThrows(IllegalArgumentException.class, () -> BuildDesigns.plan("castle"));
    }

    @Test void materialsShrinkAsTheWorkGoesOn() {
        BuildPlan plan = BuildDesigns.plan("residence");
        Map<BuildMaterial, Integer> all = plan.materials(0);
        assertEquals(4, all.get(BuildMaterial.BED), "a residence sleeps four");
        assertTrue(all.get(BuildMaterial.PLANKS) > 50 && all.get(BuildMaterial.STAIRS) > 20 && all.get(BuildMaterial.GLASS) >= 4);
        assertFalse(all.containsKey(BuildMaterial.CLEAR));
        int total = 0;
        for (int amount : all.values()) total += amount;
        assertEquals(plan.blocks(), total);
        assertEquals(0, plan.blocksBefore(0));
        assertEquals(plan.blocks(), plan.blocksBefore(plan.size()));
        assertTrue(plan.materials(plan.size()).isEmpty());
        int middle = plan.size() - plan.blocks() / 2;
        assertEquals(plan.blocks(), plan.blocksBefore(middle) + plan.materials(middle).values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(6, BuildDesigns.plan("warehouse").materials(0).get(BuildMaterial.CHEST), "a warehouse comes with chests");
        assertEquals(4, BuildDesigns.plan("library").materials(0).get(BuildMaterial.BOOKSHELF));
    }

    @Test void theTapeRingWalksAroundTheSiteWithoutEnteringIt() {
        for (String id : List.of("residence", "guard_tower", "farmer", "mystical_site", "town_hall")) {
            BuildPlan plan = BuildDesigns.plan(id);
            List<int[]> ring = plan.ring();
            assertEquals(2 * (plan.maxX() - plan.minX() + 3) + 2 * (plan.maxZ() - plan.minZ() + 3) - 4, ring.size(), id);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < ring.size(); i++) {
                int[] here = ring.get(i), next = ring.get((i + 1) % ring.size());
                assertEquals(1, Math.abs(here[0] - next[0]) + Math.abs(here[1] - next[1]), id + " ring is unbroken");
                assertTrue(here[0] < plan.minX() || here[0] > plan.maxX() || here[1] < plan.minZ() || here[1] > plan.maxZ(), id + " ring stays outside");
                assertTrue(seen.add(here[0] + "," + here[1]));
            }
            assertTrue(seen.contains("0,-1"), id + " leaves the builders a place in front of the block");
        }
    }

    @Test void quarterTurnsCarryTheFrontAroundTheCompass() {
        assertEquals(0, BuildPlan.rotateX(0, 5, 0));
        assertEquals(5, BuildPlan.rotateZ(0, 5, 0));
        assertEquals(-5, BuildPlan.rotateX(0, 5, 1), "a block that faces east builds to the west");
        assertEquals(0, BuildPlan.rotateZ(0, 5, 1));
        assertEquals(-5, BuildPlan.rotateZ(0, 5, 2));
        assertEquals(5, BuildPlan.rotateX(0, 5, 3));
        for (int turns = 0; turns < 4; turns++) {
            int x = BuildPlan.rotateX(3, 7, turns), z = BuildPlan.rotateZ(3, 7, turns);
            assertEquals(3, BuildPlan.rotateX(x, z, 4 - turns));
            assertEquals(7, BuildPlan.rotateZ(x, z, 4 - turns));
        }
        assertThrows(IllegalArgumentException.class, () -> new BuildCell(0, 0, 1, BuildMaterial.STAIRS, 4));
        assertTrue(BuildMaterial.BED.furniture() && BuildMaterial.CHEST.furniture() && !BuildMaterial.PLANKS.furniture() && !BuildMaterial.GATE.furniture());
    }

    @Test void openGroundIsWhatTheFencesEncloseAndNoRoofCovers() {
        BuildPlan farm = BuildDesigns.plan("farmer");
        List<int[]> field = farm.open();
        assertEquals(33, field.size(), "a 7 by 7 field without the shelter and its eaves");
        Set<String> seen = new HashSet<>();
        Set<String> built = new HashSet<>();
        for (BuildCell cell : farm.cells()) if (cell.material() != BuildMaterial.CLEAR && cell.y() >= 0) built.add(cell.x() + "," + cell.z());
        for (int[] cell : field) {
            assertTrue(seen.add(cell[0] + "," + cell[1]), "each cell is listed once");
            assertFalse(built.contains(cell[0] + "," + cell[1]), "nothing is built on the field");
            assertTrue(cell[0] > farm.minX() && cell[0] < farm.maxX() && cell[1] > 1 && cell[1] < farm.maxZ(), "the field lies inside the fence");
        }
        assertTrue(seen.contains(BuildDesigns.teen_pro_YT_DOOR_X + ",2"), "the field starts right behind the gap in the fence");
        assertEquals(33, BuildDesigns.plan("shepherd").open().size());
        assertEquals(9, BuildDesigns.plan("chicken_herder").open().size());
        assertTrue(BuildDesigns.plan("residence").open().isEmpty(), "a house leaves no open ground");
    }
}

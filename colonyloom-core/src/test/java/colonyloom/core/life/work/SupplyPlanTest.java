package colonyloom.core.life.work;

import colonyloom.core.life.content.Skill;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SupplyPlanTest {
    private static SupplyPlan planner(String id,Map<String,Integer> local,Map<String,Integer> remote) {
        return new SupplyPlan(CraftBook.workshop(id),i->true,
                k->local.getOrDefault(k,0),k->remote.getOrDefault(k,0),
                (wanted,item)->wanted.equals(item) || wanted.equals("#minecraft:planks") && item.endsWith("_planks"));
    }
    private static String output(String id,SupplyPlan.Step step) {
        return CraftBook.workshop(id).recipes().get(step.recipe()).main().id();
    }
    @Test void blacksmithWorksBackFromAnAxeToPlanks() {
        var empty=planner("blacksmith",Map.of(),Map.of());
        var sticks=empty.next("minecraft:iron_axe");
        assertEquals("minecraft:stick",output("blacksmith",sticks));
        assertEquals(List.of(new SupplyPlan.Want("#minecraft:planks",2)),sticks.shortages());
        var ingots=planner("blacksmith",Map.of("minecraft:stick",2),Map.of()).next("minecraft:iron_axe");
        assertEquals(List.of(new SupplyPlan.Want("minecraft:iron_ingot",3)),ingots.shortages());
        var axe=planner("blacksmith",Map.of("minecraft:stick",2,"minecraft:iron_ingot",3),Map.of()).next("minecraft:iron_axe");
        assertTrue(axe.ready());
        assertEquals("minecraft:iron_axe",output("blacksmith",axe));
    }
    @Test void timberSpeciesFollowsActualStock() {
        var planer=planner("carpenter_hut",Map.of("minecraft:birch_log",1),Map.of());
        var boards=planer.next("#minecraft:planks");
        assertTrue(boards.ready());
        assertEquals("minecraft:birch_planks",output("carpenter_hut",boards));
        assertNull(planer.next("minecraft:iron_leggings"));
    }
    @Test void rawOreDoesNotSmeltForFree() {
        var inv=Map.of("minecraft:raw_iron",4);
        var cold=planner("smeltery",inv,Map.of()).next("minecraft:iron_ingot");
        assertFalse(cold.ready());
        var hot=planner("smeltery",Map.of("minecraft:raw_iron",4,"#minecraft:coals",1),Map.of());
        assertTrue(hot.next("minecraft:iron_ingot").ready());
    }
    @Test void remoteIngredientsAreNotAlreadyCrafted() {
        var step=planner("baker",Map.of("minecraft:wheat",1),Map.of("minecraft:wheat",5)).next("minecraft:bread");
        assertFalse(step.ready());
        assertEquals(List.of(new SupplyPlan.Want("minecraft:wheat",2)),step.shortages());
    }
    @Test void disabledAndCyclicRecipesCannotInventStock() {
        var loop=List.of(new CraftBook.Recipe(CraftBook.parts("stick"),CraftBook.parts("apple"),false,false,40,4),
                new CraftBook.Recipe(CraftBook.parts("apple"),CraftBook.parts("stick"),false,false,40,4));
        var shop=new CraftBook.Workshop("loop",Skill.CRAFTING,loop);
        var cycle=new SupplyPlan(shop,i->true,id->0,id->0,String::equals);
        assertFalse(cycle.next("minecraft:stick").ready());
        var turnedOff=new SupplyPlan(shop,i->i!=1,id->12,id->12,String::equals);
        assertNull(turnedOff.next("minecraft:stick"));
    }
    @Test void allPublishedRecipesAreReachableInAnEquippedWorkshop() {
        int count=0;
        for (String id:CraftBook.buildings()) {
            var shop=CraftBook.workshop(id);
            for (int i=0;i<shop.recipes().size();i++) {
                int selected=i;
                var plan=new SupplyPlan(shop,index->index==selected,k->64,k->0,String::equals);
                var request=plan.next(shop.recipes().get(i).main().id());
                assertNotNull(request,id+"/"+i);
                assertEquals(i,request.recipe());
                assertTrue(request.ready());
                count++;
            }
        }
        assertTrue(count>=200);
    }
}

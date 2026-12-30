package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Alpha4Test {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void generatedSettlementHasSixConnectedAndThreeStandaloneChests() {
        var states=new LinkedHashMap<BlockPos,BlockState>();
        for (var lot:VillageLayout.LOTS)
            assertTrue(VillageStart.placeDesign(states,lot,new BlockPos(lot.x(),70,lot.z())));
        var chests=states.values().stream().filter(s->s.is(Blocks.CHEST)).toList();
        assertEquals(9,chests.size());
        assertEquals(6,chests.stream().filter(s->s.getValue(ChestBlock.TYPE)!=ChestType.SINGLE).count());
    }

    @Test void allRotationsHaveThreeCompleteWarehousePairs() {
        var lot=VillageLayout.LOTS.stream().filter(l->l.kind()==ColonyBlockKind.WAREHOUSE).findFirst().orElseThrow();
        for (int turns=0;turns<4;turns++) {
            var states=new LinkedHashMap<BlockPos,BlockState>();
            for (var c:lot.plan().cells()) if (c.material()==BuildMaterial.CHEST)
                states.put(ColonySites.world(BlockPos.ZERO,turns,c.x(),c.y(),c.z()),
                        ColonyMaterials.state(new ItemStack(Items.CHEST),ColonySites.direction(c.facing(),turns)));
            WarehouseChests.pair(states);
            assertEquals(6,states.size());
            var copy=Map.copyOf(states);
            WarehouseChests.pair(states);
            assertEquals(copy,states);
            for (var e:states.entrySet()) {
                var state=e.getValue();
                assertNotEquals(ChestType.SINGLE,state.getValue(ChestBlock.TYPE));
                var other=e.getKey().relative(ChestBlock.getConnectedDirection(state));
                assertNotNull(states.get(other));
                assertEquals(e.getKey(),other.relative(ChestBlock.getConnectedDirection(states.get(other))));
            }
        }
    }

    @Test void generationSurvivesLoadingAndRestarts() {
        var queue=new VillageQueue();
        var center=new BlockPos(-248,0,232);
        queue.offer(center);
        queue.offer(center);
        queue.process(p->{assertEquals(center,p);return VillageQueue.Result.RETRY;});
        queue.process(p->{assertEquals(center,p);return VillageQueue.Result.NEXT;});
        var restored=VillageQueue.read(queue.save(new CompoundTag(),null));
        var tried=new HashSet<BlockPos>();
        tried.add(center);
        for (int i=0;i<24;i++) restored.process(p->{assertTrue(tried.add(p));return VillageQueue.Result.NEXT;});
        assertEquals(25,tried.size());
        restored.process(p->{throw new AssertionError("exhausted candidate");});
    }

    @Test void previousNineSlotsSurviveExpansionAndNewSlotsPersist() {
        var access=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        var old=new SimpleContainer(9);
        old.setItem(0,new ItemStack(Items.WOODEN_AXE));
        old.setItem(8,new ItemStack(Items.BREAD,19));
        var nbt=new CompoundTag();
        net.minecraft.world.ContainerHelper.saveAllItems(nbt,old.getItems(),access);
        var expanded=new SimpleContainer(CitizenEntity.INVENTORY_SIZE);
        net.minecraft.world.ContainerHelper.loadAllItems(nbt,expanded.getItems(),access);
        assertTrue(expanded.getItem(0).is(Items.WOODEN_AXE));
        assertEquals(19,expanded.getItem(8).getCount());
        for (int i=9;i<36;i++) assertTrue(expanded.getItem(i).isEmpty());
        expanded.setItem(35,new ItemStack(Items.IRON_INGOT,44));
        net.minecraft.world.ContainerHelper.saveAllItems(nbt,expanded.getItems(),access);
        expanded.clearContent();
        net.minecraft.world.ContainerHelper.loadAllItems(nbt,expanded.getItems(),access);
        assertEquals(44,expanded.getItem(35).getCount());
        assertEquals(19,expanded.getItem(8).getCount());
    }

    @Test void fullInventoryDoesNotConsumeSource() {
        var chest=new SimpleContainer(new ItemStack(Items.STONE,37));
        var bag=new SimpleContainer(36);
        for (int i=0;i<36;i++) bag.setItem(i,new ItemStack(Items.DIRT,64));
        assertEquals(0,ColonyStock.move(List.of(ColonyStock.Store.of(chest)),List.of(ColonyStock.Store.of(bag)),s->true,16));
        assertEquals(37,chest.countItem(Items.STONE));
    }

    @Test void newSlotsAndSafeStackMerge() {
        assertEquals(36,CitizenEntity.INVENTORY_SIZE);
        var inv=new SimpleContainer(CitizenEntity.INVENTORY_SIZE);
        var chest=new SimpleContainer(27);
        inv.setItem(35,new ItemStack(Items.COBBLESTONE,61));
        chest.setItem(0,new ItemStack(Items.COBBLESTONE,12));
        int moved=ColonyStock.move(List.of(ColonyStock.Store.of(chest)),List.of(ColonyStock.Store.of(inv)),
                s->s.is(Items.COBBLESTONE),8);
        assertEquals(8,moved);
        assertEquals(64,inv.getItem(35).getCount());
        assertEquals(5,inv.getItem(0).getCount());
        assertEquals(4,chest.getItem(0).getCount());
    }

    @Test void gearRanksIncreaseWithBuilding() {
        int i=0;
        for (var tool:List.of(Items.WOODEN_AXE,Items.STONE_AXE,Items.IRON_AXE,Items.DIAMOND_AXE,Items.NETHERITE_AXE))
            assertEquals(++i,WorkerGear.rank(new ItemStack(tool)));
        i=0;
        for (var armor:List.of(Items.LEATHER_BOOTS,Items.CHAINMAIL_BOOTS,Items.IRON_BOOTS,Items.DIAMOND_BOOTS,Items.NETHERITE_BOOTS))
            assertEquals(++i,WorkerGear.rank(new ItemStack(armor)));
    }

    @Test void upgradesAlwaysHaveDistinctWorkWithinFootprint() {
        for (var kind:ColonyBlockKind.values()) {
            var seen=new HashSet<BlockPos>();
            for(int tier=1;tier<5;tier++) {
                var cells=Renovation.cells(kind.plan(),tier);
                assertFalse(cells.isEmpty(),kind.id()+" tier "+tier);
                for (var c:cells) {
                    var p=new BlockPos(c.x(),c.y(),c.z());
                    assertTrue(seen.add(p));
                    assertTrue(ColonySites.box(BlockPos.ZERO,0,kind.plan(),0).contains(p));
                }
            }
        }
    }
}

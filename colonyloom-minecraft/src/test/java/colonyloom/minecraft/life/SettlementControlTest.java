package colonyloom.minecraft.life;

import colonyloom.core.life.content.Skill;
import colonyloom.core.life.work.CraftBook;
import colonyloom.core.life.work.CraftPlan;
import colonyloom.minecraft.life.block.*;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettlementControlTest {
    @SuppressWarnings("unchecked")
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // The unit-test runtime has no mod registry. Only block-state validation is used here.
        ColonyBlocks.install(()->(BlockEntityType<ColonyBlockEntity>)(BlockEntityType<?>)BlockEntityType.BARREL);
    }

    private static ColonyBlockEntity hut() {
        return new ColonyBlockEntity(BlockPos.ZERO,Blocks.BARREL.defaultBlockState());
    }

    @Test void cargoIsNotInstalledAndUnavailableChunksAreNotSupply() {
        var bill=new SiteBill(2,15,3,200,false,4,1);
        assertEquals(5,bill.shortage());
        assertEquals(13,bill.percent());
        assertEquals(bill,SiteBill.read(bill.line("logs")));
        var legacy=new colonyloom.minecraft.life.net.LifePayloads.Line("wood","site2,2,15,3,200,0",100);
        assertEquals(new SiteBill(2,15,3,200,false),SiteBill.read(legacy));
        assertEquals(0,new SiteBill(0,20,20,700,false,12,0).percent());
    }

    @Test void bedNeedsTheCorrectFootAndMatchingHead() {
        var dir=net.minecraft.core.Direction.EAST;
        var foot=Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING,dir)
                .setValue(net.minecraft.world.level.block.BedBlock.PART,net.minecraft.world.level.block.state.properties.BedPart.FOOT);
        var head=foot.setValue(net.minecraft.world.level.block.BedBlock.PART,net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        assertTrue(SiteLedger.completeBed(foot,head,dir));
        assertFalse(SiteLedger.completeBed(foot,foot,dir));
        assertFalse(SiteLedger.completeBed(foot,Blocks.AIR.defaultBlockState(),dir));
        assertFalse(SiteLedger.completeBed(foot,head,dir.getOpposite()));
        assertFalse(SiteLedger.completeBed(head,foot,dir));
    }

    @Test void deniedOrFakedExtractionNeverCreditsTheBuilder() {
        for (boolean fake:List.of(false,true)) {
            var bin=new SimpleContainer(1) {
                @Override public ItemStack removeItem(int slot,int count) {
                    return fake?getItem(slot).copyWithCount(count):ItemStack.EMPTY;
                }
            };
            var bag=new SimpleContainer(1);
            var expected=new ItemStack(Items.OAK_LOG);
            bin.setItem(0,expected.copyWithCount(5));
            assertEquals(0,SiteTransfer.transfer(bin,0,expected,bag,3));
            var sources=List.of(ColonyStock.Store.of(bin));
            assertEquals(0,ColonyStock.move(sources,List.of(ColonyStock.Store.of(bag)),s->true,5));
            assertTrue(ColonyStock.takeOne(sources,s->true).isEmpty());
            assertFalse(ColonyStock.take(sources,List.of(ColonyStock.Need.of(Items.OAK_LOG,3))));
            assertFalse(SiteTransfer.place(bin,0,expected,()->fail("fake debit")));
            assertTrue(bag.isEmpty());
            assertEquals(5,bin.countItem(Items.OAK_LOG));
        }
    }

    @Test void failedSecondDebitRestoresTheWholeOrder() {
        var bin=new SimpleContainer(2) {
            private int attempts;
            @Override public ItemStack removeItem(int slot,int amount) {
                return ++attempts==2?ItemStack.EMPTY:super.removeItem(slot,amount);
            }
        };
        for (int i=0;i<2;i++) bin.setItem(i,new ItemStack(Items.IRON_INGOT,2));
        var order=List.of(ColonyStock.Need.of(Items.IRON_INGOT,4));
        var stores=List.of(ColonyStock.Store.of(bin));
        assertFalse(ColonyStock.take(stores,order));
        assertEquals(4,bin.countItem(Items.IRON_INGOT));
        assertTrue(ColonyStock.take(stores,order));
        assertTrue(bin.isEmpty());
    }

    @Test void staleSlotFullBagAndSelfTransfersAreSafe() {
        var bin=new SimpleContainer(new ItemStack(Items.OAK_LOG,5));
        var bag=new SimpleContainer(new ItemStack(Items.OAK_LOG,63));
        var expected=new ItemStack(Items.OAK_LOG);
        assertEquals(0,SiteTransfer.transfer(bin,0,new ItemStack(Items.OAK_PLANKS),bag,2));
        assertEquals(0,SiteTransfer.transfer(bin,0,expected,bin,3));
        assertEquals(1,SiteTransfer.transfer(bin,0,expected,bag,4));
        assertEquals(0,SiteTransfer.transfer(bin,0,expected,bag,4));
        assertEquals(4,bin.countItem(Items.OAK_LOG));
        assertEquals(64,bag.countItem(Items.OAK_LOG));
    }

    @Test void debitIsVisibleBeforeInstallationAndFailedPlacementIsRefunded() {
        var bin=new SimpleContainer(new ItemStack(Items.OAK_LOG,2));
        var expected=new ItemStack(Items.OAK_LOG);
        assertFalse(SiteTransfer.place(bin,0,expected,()->{
            assertEquals(1,bin.countItem(Items.OAK_LOG));
            return false;
        }));
        assertEquals(2,bin.countItem(Items.OAK_LOG));
        assertThrows(IllegalStateException.class,()->SiteTransfer.place(bin,0,expected,()->{throw new IllegalStateException();}));
        assertEquals(2,bin.countItem(Items.OAK_LOG));
        assertTrue(SiteTransfer.place(bin,0,expected,()->true));
        assertTrue(SiteTransfer.place(bin,0,expected,()->true));
        assertFalse(SiteTransfer.place(bin,0,expected,()->fail("empty bag")));
        assertTrue(bin.isEmpty());
    }

    @Test void workstationsAndStorageAreNotWalkingSurfaces() {
        for (var furniture:List.of(Blocks.CRAFTING_TABLE,Blocks.CHEST,Blocks.BARREL,Blocks.RED_BED,Blocks.BOOKSHELF))
            assertTrue(colonyloom.minecraft.entity.ResidentNavigation.furniture(furniture.defaultBlockState()));
        for (var floor:List.of(Blocks.DIRT_PATH,Blocks.OAK_STAIRS,Blocks.OAK_PLANKS,Blocks.GRASS_BLOCK))
            assertFalse(colonyloom.minecraft.entity.ResidentNavigation.furniture(floor.defaultBlockState()));
    }

    @Test void onlyOnePermanentAppointmentUntilReleased() {
        var h=hut();
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        assertTrue(h.assign(a,true));
        assertTrue(h.assign(a,true));
        assertFalse(h.canAssign(b));
        assertFalse(h.assign(b,true));
        assertEquals(java.util.Set.of(a),h.staff());
        h.assign(a,false);
        assertTrue(h.assign(b,true));
    }

    @Test void savesQueueStaffAndRecipeLimitsIncludingZero() {
        var access=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        var h=hut();
        var worker=UUID.randomUUID();
        h.stage(ColonyBlockEntity.teen_pro_YT_DONE);
        h.order(50);h.queue(20,true);h.progress(5);
        h.production(3,256,true);h.production(2,0,false);
        h.assign(worker,true);h.excavation(true);
        var copy=hut();
        copy.loadWithComponents(h.saveWithoutMetadata(access),access);
        assertTrue(copy.paused());
        assertTrue(copy.repairing());
        assertEquals(5,copy.progress());
        assertEquals(10,copy.priority());
        assertEquals(h.orderRevision(),copy.orderRevision());
        assertEquals(256,copy.recipeTarget(3,17));
        assertEquals(0,copy.recipeTarget(2,17));
        assertEquals(17,copy.recipeTarget(4,17));
        assertEquals(3,copy.preferredRecipe());
        assertTrue(copy.pinned(worker));
        assertTrue(copy.excavation());
        copy.assign(worker,false);assertFalse(copy.pinned(worker));
        copy.production(3,0,false);assertEquals(-1,copy.preferredRecipe());
    }
    @Test void oldWorldDoesNotEnableExcavationOrPauseAnOrder() {
        var h=hut();
        h.loadWithComponents(new net.minecraft.nbt.CompoundTag(),net.minecraft.core.RegistryAccess.EMPTY);
        assertFalse(h.excavation());assertFalse(h.paused());
        assertEquals(5,h.priority());
        assertEquals(-1,h.preferredRecipe());
    }
    @Test void changesInvalidateOldButtonsAndAnUpgradeIsNotARepair() {
        var h=hut(); h.order(25);
        var rev=h.orderRevision();
        h.queue(-10,true);assertEquals(0,h.priority());
        assertNotEquals(rev,h.orderRevision());
        h.stage(ColonyBlockEntity.teen_pro_YT_DONE);h.order(35);h.upgradeIron(5);
        assertFalse(h.paused());assertEquals(5,h.priority());
        assertTrue(h.upgrading());assertFalse(h.repairing());
    }
    @Test void pauseTakesPrecedenceOverPriorityAndTiesAreStable() {
        var h=hut();var j=hut();h.order(12);j.order(15);
        assertTrue(OrderOffice.compare(h,j)<0);
        h.queue(5,false);j.queue(9,false);assertTrue(OrderOffice.compare(h,j)>0);
        j.queue(10,true);assertTrue(OrderOffice.compare(h,j)<0);
        assertTrue(ColonySites.compareOrders(5,2,-1,5,2,4)<0);
        assertTrue(ColonySites.compareOrders(10-20,2,-1,0,2,4)>0);
    }
    @Test void repeatedWalkDoesNotPostponeTimeout() {
        var start=ColonySites.journey(null,BlockPos.ZERO,BlockPos.ZERO.east(),100);
        for (long tick=101;tick<800;tick++) {
            var next=ColonySites.journey(start,start.site(),start.target(),tick);
            assertEquals(700,next.expires());
        }
        assertEquals(1400,ColonySites.journey(start,start.site(),BlockPos.ZERO.west(),800).expires());
    }
    @Test void contributionsRespectDeficitCapacityAndEquipmentSlots() {
        var from=new SimpleContainer(41); var to=new SimpleContainer(1);
        from.setItem(35,new ItemStack(Items.IRON_INGOT,18));
        from.setItem(36,new ItemStack(Items.IRON_INGOT,17));
        to.setItem(0,new ItemStack(Items.IRON_INGOT,60));
        var n=OrderOffice.shortage("iron_ingot",1);
        assertEquals("minecraft:iron_ingot",n.id());
        assertFalse(n.matches(new ItemStack(Items.GOLD_INGOT)));
        var src=List.of(ColonyStock.Store.of(from,0,36)); var dest=List.of(ColonyStock.Store.of(to));
        assertEquals(2,ColonyStock.move(src,dest,n::matches,2));
        assertEquals(2,ColonyStock.move(src,dest,n::matches,20));
        assertEquals(14,from.getItem(35).getCount()); assertEquals(17,from.getItem(36).getCount());
        assertEquals(64,to.getItem(0).getCount());
    }
    @Test void repairDoesNotReplaceAnyOccupiedCell() {
        assertTrue(ColonySites.repairSpace(Blocks.AIR.defaultBlockState()));
        for (var b:List.of(Blocks.SHORT_GRASS,Blocks.WATER,Blocks.CHEST,Blocks.OAK_PLANKS,Blocks.WHEAT))
            assertFalse(ColonySites.repairSpace(b.defaultBlockState()));
    }
    @Test void quarryHasABoundedFootprintAndNoDuplicateCells() {
        for (int level=1;level<=5;level++) {
            var cells=new HashSet<BlockPos>();
            int depth=WorkMine.depth(level);
            assertTrue(depth>=2 && depth<=4);
            for (int i=0;i<depth*25;i++) {
                var cell=WorkMine.cell(BlockPos.ZERO,i);
                assertTrue(Math.abs(cell.getX())<=2 && Math.abs(cell.getZ())<=2);
                assertTrue(cell.getY()<0 && cell.getY()>=-depth);
                assertTrue(cells.add(cell));
            }
        }
        assertTrue(WorkMine.natural(Blocks.DIRT.defaultBlockState()));
        assertFalse(WorkMine.natural(Blocks.CHEST.defaultBlockState()));
        assertFalse(WorkMine.natural(Blocks.BEDROCK.defaultBlockState()));
    }
    @Test void disabledRecipesStayOffEvenWhenAMasonCouldSupplyAnUpgrade() {
        var m=CraftBook.workshop("stonemason");
        for (int tier=1;tier<5;tier++) {
            var n=OrderOffice.shortage("masonry",tier);
            int i=WorkCraft.requested(m,List.of(n),j->64);
            assertTrue(i>=0);
            assertEquals(n.id(),m.recipes().get(i).main().id());
            assertEquals(-1,WorkCraft.requested(m,List.of(n),j->0));
        }
        assertNull(OrderOffice.shortage("delivery",2));
        assertNull(OrderOffice.shortage("masonry",5));
    }
    @Test void targetsUseOwnAndWarehouseStockAndCanStopProduction() {
        var recipe=CraftBook.workshop("baker").recipes().getFirst();
        var stock=new CraftPlan.Stock() {
            public int own(String id) {return id.equals("minecraft:wheat")?24:5;}
            public int depot(String id) {return 3;}
            public boolean local(String id) {return false;}
        };
        for (int goal:List.of(0,5,8)) assertEquals(CraftPlan.Kind.STOCKED,CraftPlan.choose(List.of(recipe),0,stock,i->goal).kind());
        assertEquals(1,CraftPlan.choose(List.of(recipe),0,stock,i->9).batch());
    }
    @Test void usefulJobsAndTrainingAreAssignedToTheRightBuildings() {
        for (var k:List.of(QUARRY,MINER,PLANTATION,BEEKEEPER,FLORIST,STABLE,ARCHERY,COMBAT_ACADEMY,SCHOOL,LIBRARY,ALCHEMIST,ENCHANTER))
            assertTrue(WorkRole.productive(k),k.id());
        for (var k:List.of(PLANTATION,BEEKEEPER,FLORIST)) assertFalse(k.plan().open().isEmpty(),k.id());
        assertEquals(Skill.CONSTRUCTION,ColonyBuildings.aptitude(BUILDER_HUT));
        assertEquals(Skill.MEDICINE,ColonyBuildings.aptitude(INFIRMARY));
        assertEquals(Skill.ATHLETICS,WorkClassroom.subject(ARCHERY));
        assertEquals(4,WorkClassroom.limit(1));assertEquals(20,WorkClassroom.limit(5));
        assertEquals(EntityType.HORSE,WorkHerd.type(STABLE));assertFalse(WorkHerd.canCull(EntityType.HORSE));
        assertTrue(Frontier.defender(GATEHOUSE));assertFalse(Frontier.defender(SCHOOL));
    }
    @Test void searchIsIndependentOfCaseAndBothSpellingsOfYo() {
        assertEquals("федор",ColonyHall.query(" Фёдор "));
        assertEquals("федор",ColonyHall.query("ФЕДОР"));
        assertEquals("иван-петр",ColonyHall.query("#Иван-Пётр:"));
        assertEquals(32,ColonyHall.query("а".repeat(100)).length());
    }
    @Test void aDemandCannotShowMoreThanRequiredAndDoesNotMutateChests() {
        var inv=new SimpleContainer(2);
        inv.setItem(0,new ItemStack(Items.IRON_INGOT,18));
        inv.setItem(1,new ItemStack(Items.STONE_BRICKS,2));
        var iron=OrderOffice.shortage("iron_ingot",1);
        var brick=OrderOffice.shortage("masonry",1);
        var demand=Map.of(iron,8,brick,5);
        var available=OrderOffice.available(demand,List.of(ColonyStock.Store.of(inv)));
        assertEquals(8,available.get(iron));assertEquals(2,available.get(brick));
        assertEquals(18,inv.getItem(0).getCount());assertEquals(2,inv.getItem(1).getCount());
    }
    @Test void allWorkshopProductsActuallyExistAndAreValidForMenus() {
        int count=0;
        for (String id:CraftBook.buildings()) {
            var shop=CraftBook.workshop(id);
            for (var r:shop.recipes()) {
                for (var item:r.inputs()) assertTrue(WorkItems.known(item.id()),item.id());
                for (var item:r.outputs()) assertNotSame(Items.AIR,WorkItems.item(item.id()),item.id());
                assertNotNull(WorkCraft.output(r.main()));
                assertNotNull(WorkCraft.inputs(r));
                count++;
            }
        }
        assertEquals(272,count);
        System.out.println("Recipes verified in the settlement ledger = "+count);
        var products=CraftBook.workshop("blacksmith").products();
        for (var s:List.of("wooden","stone","iron","diamond")) for (var tool:List.of("hoe","axe","shovel","pickaxe","sword"))
            assertTrue(products.contains("minecraft:"+s+"_"+tool));
    }
    @Test void everyWorkingBuildingHasAnExecutor() {
        var roles=new java.util.HashSet<String>();
        for (var kind:ColonyBlockKind.values()) {
            if (kind.profession()==null) continue;
            roles.add(kind.profession());
            if (kind==BUILDER_HUT) continue;
            var executor=WorkRole.of(kind);
            assertNotNull(executor,kind.id());
            if (executor==WorkRole.teen_pro_YT_POST)
                assertTrue(java.util.Set.of(GUARD_TOWER,BARRACKS,BARRACKS_TOWER,GATEHOUSE,INFIRMARY,GRAVEYARD,COURIER_HUT)
                        .contains(kind),kind.id());
            if (CraftBook.workshop(kind.id())!=null) assertSame(WorkRole.teen_pro_YT_CRAFT,executor);
        }
        assertEquals(45,roles.size());
        var products=CraftBook.workshop("blacksmith").products();
        for (var material:List.of("leather","golden","iron","diamond"))
            for (var piece:List.of("boots","leggings","chestplate","helmet"))
                assertTrue(products.contains("minecraft:"+material+"_"+piece));
    }
    @Test void caravanRequiresUnloadingAndCannotReceiveItsOwnStock() {
        var cargo=new SimpleContainer(2);var real=new SimpleContainer(1);
        cargo.setItem(0,new ItemStack(Items.OAK_PLANKS,32));
        cargo.setItem(1,new ItemStack(Items.OAK_PLANKS,64));
        var reserve=List.of(ColonyStock.Store.of(cargo));var warehouse=List.of(ColonyStock.Store.of(real));
        String plank="minecraft:oak_planks";
        assertEquals(0,OrderOffice.unload(reserve,reserve,plank));
        assertEquals(0,OrderOffice.unload(reserve,warehouse,"minecraft:oak_log"));
        assertEquals(64,OrderOffice.unload(reserve,warehouse,plank));
        assertEquals(0,OrderOffice.unload(reserve,warehouse,plank));
        real.removeItem(0,3);
        assertEquals(3,OrderOffice.unload(reserve,warehouse,plank));
        assertEquals(29,ColonyStock.count(reserve,s->true));
        assertEquals(64,ColonyStock.count(warehouse,s->true));
        assertEquals(0,new SiteBill(0,3,0,999,false).percent());
        assertEquals(3,new SiteBill(0,3,0,999,false).shortage());
    }

    @Test void pageNumbersStayInRange() {
        assertEquals(0,OrderOffice.page("-3"));assertEquals(0,OrderOffice.page("invalid"));
        assertEquals(10000,OrderOffice.page("10001"));assertEquals(199,OrderOffice.page("199"));
    }
}

package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlphaSixVillageTest {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void dryTerrainAcceptsSnowAndBanksButRejectsLiquidContainersAndBuildings() {
        var soil=net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        assertEquals(0,VillageStart.ground(0,false,y->soil));
        assertEquals(-4,VillageStart.ground(-4,false,y->soil));
        assertEquals(4,VillageStart.ground(4,false,y->soil));
        assertEquals(1,VillageStart.ground(2,false,y->y>=1?net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState():soil));
        for (var block:List.of(net.minecraft.world.level.block.Blocks.WATER,net.minecraft.world.level.block.Blocks.LAVA,
                net.minecraft.world.level.block.Blocks.CHEST,net.minecraft.world.level.block.Blocks.OAK_PLANKS,
                net.minecraft.world.level.block.Blocks.OAK_LOG)) {
            for (boolean first:List.of(false,true))
                assertEquals(Integer.MIN_VALUE,VillageStart.ground(1,first,y->y==0?block.defaultBlockState():soil));
        }
    }

    @Test void newWorldIsConsumedOnceAndOldWorldIsNotSelected() {
        var q=new VillageQueue();
        assertFalse(q.takeNewWorld());
        q.markNewWorld();
        q=VillageQueue.read(q.save(new CompoundTag(),null));
        assertTrue(q.takeNewWorld());
        assertFalse(VillageQueue.read(q.save(new CompoundTag(),null)).takeNewWorld());
    }

    @Test void skipUnloadedCenterAndRememberRejectedAlternative() {
        var q=new VillageQueue();
        var c=new BlockPos(-88,0,40);
        q.offer(c);
        var second=VillageQueue.candidate(c,1);
        var called=new ArrayList<BlockPos>();
        q.process(second::equals,p->{called.add(p);return VillageQueue.Result.NEXT;});
        q=VillageQueue.read(q.save(new CompoundTag(),null));
        q.process(second::equals,p->fail("must not retry a rejected site"));
        q.process(c::equals,p->{called.add(p);return VillageQueue.Result.DONE;});
        assertEquals(List.of(second,c),called);
        q.process(p->fail("must not duplicate a village"));
    }

    @Test void legacyQueueDoesNotRecheckExhaustedSites() {
        var tag=new CompoundTag();
        tag.putLongArray("Centers",new long[]{0});
        tag.putIntArray("Attempts",new int[]{24});
        var q=VillageQueue.read(tag);
        var tried=new ArrayList<BlockPos>();
        for (int i=0;i<2;i++) q.process(p->{tried.add(p);return VillageQueue.Result.NEXT;});
        assertEquals(List.of(VillageQueue.candidate(BlockPos.ZERO,24)),tried);
    }

    @Test void spawnSearchUsesOnlyFourChunksPerSiteAndAvoidsPlayerLand() {
        for (var spawn:List.of(BlockPos.ZERO,new BlockPos(55,123,-416),new BlockPos(-88,-12,120))) {
            var sites=VillageLayout.startingSites(spawn,1234567L);
            assertEquals(4,new HashSet<>(sites).size());
            for (var p:sites) {
                assertTrue(Math.max(Math.abs(p.getX()-spawn.getX()),Math.abs(p.getZ()-spawn.getZ()))>=120);
                assertEquals(0,p.getX()&15);
                assertEquals(0,p.getZ()&15);
            }
        }
        for (var lot:VillageLayout.LOTS) {
            var box=ColonySites.box(new BlockPos(lot.x(),0,lot.z()),lot.turns(),lot.plan(),0);
            assertTrue(box.minX()>=-15 && box.maxX()<=15 && box.minZ()>=-14 && box.maxZ()<=14);
        }
    }

    @Test void everyUpgradeAltersExteriorAndPreservesEntrancesAndFurniture() {
        for (var kind:ColonyBlockKind.values()) {
            var p=kind.plan();
            var seen=new HashSet<BlockPos>();
            var control=new BlockPos(p.control().x(),0,p.control().z());
            for (int t=1;t<=4;t++) {
                String name=p.id()+" "+t;
                var steps=Renovation.work(p,t);
                var old=Renovation.cells(p,t);
                assertEquals(old,steps.stream().limit(old.size()).map(Renovation.Detail::cell).toList());
                assertTrue(steps.stream().filter(s->s.cell().y()>=0).count()>=2,name);
                for (var step:steps) {
                    var c=step.cell();
                    assertTrue(seen.add(step.pos()),name);
                    assertNotEquals(control,step.pos(),name);
                    assertFalse(c.y()>=0 && c.y()<2 && c.x()==1 && c.z()<=1,name);
                    if (step.addition()) assertNull(p.at(c.x(),c.y(),c.z()),name);
                    else assertFalse(c.material().furniture(),name);
                    for (int turn=0;turn<4;turn++)
                        assertTrue(ColonySites.box(BlockPos.ZERO,turn,p,0)
                            .contains(ColonySites.world(BlockPos.ZERO,turn,c.x(),c.y(),c.z())),name);
                }
            }
            assertTrue(Renovation.maxY(p)>p.maxY() || p.id().equals("nether_worker"),p.id());
        }
    }

    @Test void allDescriptionsExplainAnEffectWithoutInternalTimeUnits() {
        assertEquals(700,ResearchTree.ALL.size());
        for (var n:ResearchTree.ALL) {
            assertFalse(n.effect().isBlank());
            assertFalse(n.effect().matches("(?iu).*(паузы|просто[ея]|[0-9] тик|операциями|обходного подхода).*"),n.label());
        }
    }

    @Test void suppliesCanOnlyBeClaimedOncePerProfessionInTwentyMinutes() {
        var b=new Science.Book();
        assertEquals(19,Science.SUPPLIES.size());
        for (int d=0;d<19;d++) {
            assertEquals(0,b.supply(d,19));
            b.complete.set(d*25+15,d*25+20);
            assertEquals(5,b.supply(d,20));
            assertEquals(0,b.supply(d,20));
        }
        var copy=Science.Book.read(b.write());
        assertEquals(0,copy.supply(0,24019));
        assertEquals(5,copy.supply(0,24020));
        assertEquals(5,copy.supply(18,24020));
        assertEquals(0,copy.supply(19,24020));
    }

    @Test void notesAreBoundedPersistedAndPreservedWhilePaused() {
        var b=new Science.Book();
        assertFalse(b.recordNotes(0,0));
        b.complete.set(20,25);
        assertFalse(b.recordNotes(0,25));
        for (int i=0;i<6;i++) assertTrue(b.recordNotes(0,24));
        assertFalse(b.recordNotes(0,0));
        assertEquals(0,b.spendNotes());
        b.queue.add(0);
        b.paused=true;
        var copy=Science.Book.read(b.write());
        assertEquals(0,copy.spendNotes());
        assertEquals(30,copy.notes);
        copy.paused=false;
        for (int i=0;i<30;i++) assertEquals(100,copy.spendNotes());
        assertEquals(0,copy.spendNotes());
    }

    @Test void oceanAndCliffsAreRejectedBeforeLoadingAnyChunks() {
        assertEquals(VillageSurvey.WATER,VillageSurvey.relief(63,(x,z)->x>0?61:64));
        assertEquals(VillageSurvey.STEEP,VillageSurvey.relief(63,(x,z)->x<0?92:72));
        assertEquals(2,VillageSurvey.relief(63,(x,z)->x==0?72:74));
        assertEquals(0,VillageSurvey.relief(-63,(x,z)->-60));
    }

    @Test void searchExpandsInReproducibleChunkAlignedRings() {
        for (long seed:new long[]{42,-987654321,Long.MAX_VALUE,1001}) {
            var spawn=new BlockPos(-647,132,88);
            var positions=new HashSet<BlockPos>();
            int previous=0;
            for (int r:VillageSurvey.RADII) {
                assertTrue(r>previous);
                previous=r;
                var ring=VillageSurvey.ring(spawn,seed,r);
                assertEquals(ring,VillageSurvey.ring(spawn,seed,r));
                for (var point:ring) {
                    assertTrue(positions.add(point));
                    assertEquals(0,(point.getX()|point.getZ())&15);
                    double distance=Math.hypot(point.getX()-spawn.getX(),point.getZ()-spawn.getZ());
                    assertEquals(r,distance,23);
                }
            }
            assertTrue(positions.size()>=80 && positions.size()<=128);
        }
    }

    @Test void constructionReachIsFromEyesToBlockCenterInThreeDimensions() {
        var b=new BlockPos(-34,89,6);
        var center=net.minecraft.world.phys.Vec3.atCenterOf(b);
        assertTrue(ColonySites.withinReach(center.add(3,4,0),b));
        assertTrue(ColonySites.withinReach(center.add(0,0,-5),b));
        assertFalse(ColonySites.withinReach(center.add(0,5.0001,0),b));
        assertFalse(ColonySites.withinReach(center.add(4,0,4),b));
    }

    @Test void bordersGrowSymmetricallyRejectPartialPlansAndRespectExistingTerritory() {
        var area=new colonyloom.core.colony.Territory("minecraft:overworld",-48,-48,47,47);
        var crossing=new ColonySites.Box(43,65,-10,50,68,0);
        assertFalse(ColonyGrowth.contains(area,crossing));
        area=ColonyGrowth.expanded(area,3);
        assertTrue(ColonyGrowth.contains(area,crossing));
        assertEquals(-51,area.minZ());
        assertEquals(50,area.maxZ());
        for (int i=0;i<20;i++) area=ColonyGrowth.expanded(area,3);
        assertEquals(128,area.maxX()-area.minX()+1);
        assertEquals(128,area.maxZ()-area.minZ()+1);
    }

    @Test void universitiesAndInstitutesTrainTheRightProfession() {
        for (var k:List.of(ColonyBlockKind.UNIVERSITY,ColonyBlockKind.INSTITUTE))
            assertSame(WorkRole.CLASSROOM,WorkRole.of(k));
        assertEquals(ColonyBlockKind.BUILDER_HUT,WorkerNeeds.workplace(ColonyBlockKind.BUILDER_HUT.profession()));
        assertEquals(colonyloom.core.life.content.Skill.CONSTRUCTION,ColonyBuildings.aptitude(ColonyBlockKind.BUILDER_HUT));
        assertNull(WorkerNeeds.workplace(null));
        assertFalse(WorkerNeeds.waiting("access").isBlank());
    }
}

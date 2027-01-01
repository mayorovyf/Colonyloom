package colonyloom.gameplay.life;

import colonyloom.core.life.content.Sex;
import colonyloom.core.life.state.*;
import colonyloom.gameplay.life.ai.*;
import colonyloom.gameplay.life.ai.UtilityEvaluator.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static colonyloom.gameplay.life.ai.Action.Facts.*;
import static colonyloom.gameplay.life.ai.Action.*;
import static colonyloom.gameplay.life.LifeTestKit.*;

class IntelligenceTest {
    private static Situation facts(long bits,char phase,double risk,boolean blocked) {
        return new Situation(new Needs(.1,risk,.1,0,.2,.1,.2),new Colony(1,0,.2,.1),bits,phase,4,blocked);
    }
    private final GoapPlanner planner=new GoapPlanner();
    private final UtilityEvaluator scores=new UtilityEvaluator();

    @Test void logsToPlanksToWarehouseIsARealChain() {
        var s=facts(LOGGER|AXE|ARTISAN,'W',0,false);
        assertEquals(List.of(HARVEST,CRAFT,DELIVER),planner.plan(s.facts(),DELIVERED,s::price).steps());
        assertEquals(List.of(LOAD_LOG,CRAFT,DELIVER),planner.plan(s.facts()|WOOD_STOCK,DELIVERED,s::price).steps());
        assertEquals(List.of(CRAFT,DELIVER),planner.plan(s.facts()|LOGS,DELIVERED,s::price).steps());
        assertFalse(planner.plan(LOGGER|ARTISAN,DELIVERED,s::price).possible());
        assertEquals(List.of(REQUEST,FETCH,BUILD),planner.plan(BUILDER|SHORTAGE,PROGRESS,s::price).steps());
    }
    @Test void blockedWarehouseNeverGrantsAnItem() {
        var s=facts(LOGGER|AXE|ARTISAN|LOGS,'W',0,true);
        assertFalse(planner.plan(s.facts(),DELIVERED,s::price).possible());
        assertEquals(Action.Result.BLOCKED,BUILD.execute(BUILDER,op->fail("missing real material")));
        assertEquals(Action.Result.BLOCKED,CRAFT.execute(ARTISAN,op->fail("missing log")));
    }
    @Test void guardCanOnlyProtectOthersWhileArmedAndCapable() {
        var mind=new VillagerMind(id(101));
        var alarm=new Colony(0,1,0,0);
        var calm=new Needs(.1,.05,0,0,.1,.1,.1);
        assertEquals(DEFEND,mind.think(new Situation(calm,alarm,ARMED|ALARM,'W',6,false),0,1,scores,planner).step());
        assertNotEquals(DEFEND,mind.think(new Situation(calm,alarm,ALARM,'W',6,false),100,1,scores,planner).step());
        var hurt=new Needs(.1,.35,0,1,.1,.1,.1);
        assertEquals(TREAT,mind.think(new Situation(hurt,alarm,ARMED|ALARM,'W',6,false),200,1,scores,planner).step());
    }
    @Test void dangerAndDiscontentChangeWorkChoice() {
        var m=new VillagerMind(id(101));
        assertEquals(WORK,m.think(facts(JOB,'W',.1,false),0,1,scores,planner).step());
        assertFalse(m.due(3,1));
        assertTrue(m.due(40,2));
        assertEquals(RETREAT,m.think(facts(JOB,'W',1,false),40,2,scores,planner).step());
        var s=facts(JOB,'W',0,false);
        assertNotEquals(WORK,m.think(new Situation(s.needs(),s.colony(),JOB,'W',1,false,.5,.5,true),100,4,scores,planner).step());
        assertEquals(REST,m.think(facts(JOB,'S',.05,false),200,5,scores,planner).step());
        assertEquals(RELAX,m.think(facts(JOB,'L',0,false),300,5,scores,planner).step());
    }
    @Test void hungerAndSocialIsolationBeatRoutineWork() {
        var mind=new VillagerMind(id(103));
        var s=facts(JOB|FOOD_STORE,'W',0,false);
        assertEquals(GET_BREAD,mind.think(new Situation(new Needs(.98,.01,0,0,0,0,0),s.colony(),s.facts(),'W',1,false),0,0,scores,planner).step());
        assertEquals(MEET,mind.think(new Situation(new Needs(.1,.01,0,0,.1,1,0),s.colony(),JOB,'W',1,false),120,2,scores,planner).step());
    }
    @Test void oneAssigneeAtATimeAndExpiredWorkCanBeTakenOver() {
        var bus=new ColonyBus();
        var topic=ColonyBus.Topic.PLANKS;
        bus.send(topic,id(1),pos(5,5),0);
        assertFalse(bus.claim(topic,id(1),1));
        assertTrue(bus.claim(topic,id(2),2));
        assertFalse(bus.claim(topic,id(3),50));
        assertTrue(bus.claim(topic,id(3),220));
        assertFalse(bus.finish(topic,id(2),221));
        assertTrue(bus.finish(topic,id(3),222));
        assertNull(bus.read(topic,224));
        bus.send(topic,id(1),pos(3,4),500);
        assertNull(bus.read(topic,1200));
    }
    @Test void schedulesInterestsLearningAndDebtsSurviveSerialization() {
        var kit=new LifeTestKit(7);
        var s=kit.add(10,Sex.FEMALE,30,3,4).life();
        s.timetable("SSSSSSSLWWWWLWWWWWLLLLSS");
        s.lastPastime("colonyloom:read");
        s.nextPractice(4200);
        s.rememberPlayer(id(4),-20);
        s.obligation(id(5),1);
        s.experience().success(SkillTree.HARVEST);
        s.experience().failure(SkillTree.BUILD,true,false);
        var copy=LifeCodec.decode(new LifeSnapshot(List.of(LifeCodec.encodeCitizen(s)))).citizens().getFirst();
        assertEquals(s.timetable(),copy.timetable());
        assertEquals(s.lastPastime(),copy.lastPastime());
        assertEquals(s.trust(),copy.trust());
        assertEquals(s.obligations(),copy.obligations());
        assertEquals(4200,copy.nextPractice());
        assertEquals(1,copy.experience().wins(SkillTree.HARVEST));
        assertTrue(copy.experience().exposure(SkillTree.BUILD,true,false)>0);
        assertEquals(0,copy.experience().exposure(SkillTree.BUILD,false,true));
        assertEquals(DailyLife.favorite(s),DailyLife.favorite(copy));
        assertNotEquals(DailyLife.favorite(s),DailyLife.second(s));
        assertThrows(IllegalArgumentException.class,()->copy.timetable("SLEEP"));
    }
    @Test void practiceUpdatesPredictionsAndRank() {
        var e=new ExperienceWeights();
        for (int i=0;i<100;i++) e.success(SkillTree.HARVEST);
        e.apply(ExperienceWeights.estimate(e.snapshot()));
        assertEquals(SkillTree.Rank.FOREMAN,e.rank());
        assertTrue(e.duration(SkillTree.HARVEST,100)<100);
        assertTrue(e.precision(SkillTree.HARVEST)>e.precision(SkillTree.BUILD));
        e.setback(SkillTree.LOGISTICS);
        assertEquals(0,e.exposure(SkillTree.LOGISTICS,true,true));
        double before=e.quality(SkillTree.HARVEST);
        for (int i=0;i<10;i++) e.failure(SkillTree.HARVEST,true,false);
        e.apply(ExperienceWeights.estimate(e.snapshot()));
        assertTrue(e.quality(SkillTree.HARVEST)<before);
        for (int i=0;i<300;i++) e.success(SkillTree.HARVEST);
        assertEquals(SkillTree.Rank.ELDER,e.rank());
    }
    @Test void plannerUsesAnIsolatedSnapshot() throws InterruptedException {
        var mind=new VillagerMind(id(101));
        var state=new ExperienceWeights();
        var result=new ArrayList<DecisionWorker.Result>();
        try (var queue=new DecisionWorker()) {
            assertTrue(queue.submit(mind,facts(LOGGER|AXE|ARTISAN,'W',0,false),42,3,state));
            state.success(SkillTree.HARVEST);
            for (int i=0;i<200 && result.isEmpty();i++) {
                Thread.sleep(5);
                queue.drain(1,result::add);
            }
            assertEquals(1,result.size());
            var answer=result.getFirst();
            assertNotEquals(state.revision(),answer.experienceRevision());
            answer.learned()[SkillTree.HARVEST.ordinal()]=0;
            assertEquals(.5,answer.learned()[SkillTree.HARVEST.ordinal()]);
            assertEquals(List.of(HARVEST,CRAFT,DELIVER),answer.decision().plan().steps());
            assertNull(mind.decision());
            assertEquals(3,answer.revision());
        }
    }
    @Test void minorInjuryDoesNotPreventLightWorkButContagionRequiresIsolation() {
        var kit=new LifeTestKit(12);
        var worker=kit.add(11,Sex.FEMALE,35,3,4).life();
        assertFalse(HealthEngine.urgentCare(worker));
        var wound=teen_pro_YT_CONTENT.disease(colonyloom.core.life.content.LifeIds.teen_pro_YT_WOUND_INFECTION);
        var c=kit.teen_pro_YT_life.infect(worker,wound,0,LifeRules.teen_pro_YT_UNIT,null);
        c.severity(250_000);
        assertTrue(HealthEngine.needsCare(worker));
        assertFalse(HealthEngine.urgentCare(worker));
        c.severity(600_000);
        assertTrue(HealthEngine.urgentCare(worker));
        var other=kit.add(12,Sex.MALE,20,1,1).life();
        var illness=teen_pro_YT_CONTENT.disease("colonyloom:plague");
        var infection=kit.teen_pro_YT_life.infect(other,illness,0,LifeRules.teen_pro_YT_UNIT,null);
        infection.severity(400_000);
        infection.tend(500_000,1000);
        assertTrue(HealthEngine.urgentCare(other));
    }
    @Test void nightShiftReversesMorningAndEvening() {
        var kit=new LifeTestKit(9);
        var s=kit.add(10,Sex.MALE,35,3,4).life();
        s.timetable("WWWLWWWLLSSSSSSSSSLLWWWW");
        var brain=new Brain(kit.teen_pro_YT_life,kit.teen_pro_YT_port,kit.teen_pro_YT_random);
        assertEquals(Brain.Block.WORK,brain.block(s,GrowthAndBrainTest.at(22)));
        assertEquals(Brain.Block.SLEEP,brain.block(s,GrowthAndBrainTest.at(10)));
        assertEquals(Brain.Block.LEISURE,brain.block(s,GrowthAndBrainTest.at(19)));
    }
}

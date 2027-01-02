package colonyloom.minecraft.life;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static colonyloom.minecraft.life.SurvivalBrain.Mode.*;

class ResidentRouteTest {
    private final ResidentRoute route = new ResidentRoute();
    private final BlockPos goal = new BlockPos(10,4,0);

    @Test void progressAroundCornerDoesNotRestartPath() {
        assertTrue(route.check(goal,Vec3.ZERO,0,false));
        for (int i=1;i<=100;i++) assertFalse(route.check(goal,new Vec3(0,0,i*0.1),i,true));
    }

    @Test void smallJitterEventuallyTriggersDetour() {
        route.check(goal,Vec3.ZERO,0,false);
        assertFalse(route.check(goal,new Vec3(0.1,0,0),39,true));
        assertTrue(route.check(goal,new Vec3(0.1,0,0),40,true));
        assertTrue(route.trySide());
    }

    @Test void repeatedShortPathsAndOscillationCannotResetRealProgress() {
        route.check(goal,Vec3.ZERO,0,false);
        for (int step=1;step<=34;step++)
            route.check(goal,new Vec3(0,0,(step&1)==0?1:0),5L*step,false);
        assertTrue(route.stalled());
        assertTrue(route.check(goal.east(),Vec3.ZERO,171,false));
        assertFalse(route.stalled());
        route.reset();
        assertFalse(route.stalled());
    }

    @Test void cornerWithOngoingForwardProgressIsNotALoop() {
        var end=new BlockPos(45,0,0);
        for (int t=0;t<310;t++) {
            route.check(end,new Vec3(t*.1,0,Math.sin(t*.015)*3),t,true);
            assertFalse(route.stalled());
        }
    }

    @Test void newGoalOverridesFailureCooldown() {
        route.check(goal,Vec3.ZERO,0,false);
        route.reject(1);
        assertFalse(route.check(goal,Vec3.ZERO,2,false));
        assertTrue(route.check(goal.east(),Vec3.ZERO,2,false));
        assertFalse(route.trySide());
    }

    @Test void partialPathMustAdvanceAndSideStepMustReach() {
        assertFalse(ResidentRoute.usable(false,25,25,false));
        assertTrue(ResidentRoute.usable(false,25,9,false));
        assertFalse(ResidentRoute.usable(false,25,9,true));
        assertTrue(ResidentRoute.usable(true,25,30,true));
    }

    @Test void burstIsBoundedAndRefillsNextTick() {
        var b = new ResidentRoute.Budget();
        for (int i=0;i<1200;i++) assertEquals(i<8,b.take(14));
        assertTrue(b.take(15));
    }

    @Test void escapeOverridesWorkButNotMilitaryOrders() {
        assertEquals(ESCAPE,SurvivalBrain.decide(false,false,true));
        assertEquals(NORMAL,SurvivalBrain.decide(false,true,true));
        assertEquals(NORMAL,SurvivalBrain.decide(false,false,false));
        assertEquals(SURFACE,SurvivalBrain.decide(true,true,true));
        assertEquals(SURFACE,SurvivalBrain.decide(true,false,false));
    }

    @Test void imminentBlastOutranksNearerHostile() {
        assertTrue(SurvivalBrain.risk(16,true,false)>SurvivalBrain.risk(4,false,true));
        assertTrue(SurvivalBrain.risk(9,false,true)>SurvivalBrain.risk(9,false,false));
    }

    @Test void seekNearShoreButRunFarFromHostiles() {
        assertTrue(SurvivalBrain.exitScore(true,2,0,false)>SurvivalBrain.exitScore(true,8,1,false));
        assertTrue(SurvivalBrain.exitScore(false,9,1,false)>SurvivalBrain.exitScore(false,9,0,false));
        assertTrue(SurvivalBrain.exitScore(false,9,1,true)<SurvivalBrain.exitScore(false,6,0,false));
    }
}

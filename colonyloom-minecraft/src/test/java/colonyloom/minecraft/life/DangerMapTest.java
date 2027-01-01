package colonyloom.minecraft.life;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DangerMapTest {
    @Test void injuriesAreLocalAndSensitiveToTimeAndEquipment() {
        var grid=new DangerMap.Cells(new long[0]);
        var at=new BlockPos(-1,64,-1);
        grid.mark(at,100,true,false,false);
        double value=grid.score(at,100,true,false);
        assertTrue(value>.29);
        assertEquals(value,grid.score(new BlockPos(-8,64,-8),100,true,false));
        assertEquals(0,grid.score(new BlockPos(0,64,0),100,true,false));
        assertTrue(grid.score(at,100,false,false)<value);
        assertTrue(grid.score(at,100,true,true)<value);
        assertEquals(0,grid.score(at,7100,true,false));
    }
    @Test void heatSurvivesReloadAndHistoryHasAHardLimit() {
        var grid=new DangerMap.Cells(new long[0]);
        for (int i=0;i<200;i++) grid.mark(new BlockPos(i*8,64,0),1000,false,true,true);
        assertEquals(128,grid.save().length);
        var copy=new DangerMap.Cells(grid.save());
        assertEquals(0,copy.score(BlockPos.ZERO,1100,false,true));
        assertTrue(copy.score(new BlockPos(199*8,67,0),1100,false,true)>.5);
        assertArrayEquals(grid.save(),copy.save());
    }
}

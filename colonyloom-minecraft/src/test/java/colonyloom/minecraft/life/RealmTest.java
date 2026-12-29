package colonyloom.minecraft.life;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class RealmTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void tradeRequiresBothGoodsAndSpace() {
        var a=new SimpleContainer(2);
        var b=new SimpleContainer(2);
        var one=List.of(ColonyStock.Store.of(a));
        var two=List.of(ColonyStock.Store.of(b));
        a.setItem(0,new ItemStack(Items.BREAD,8));
        assertFalse(Realms.exchange(one,two));
        b.setItem(0,new ItemStack(Items.IRON_INGOT,2));
        b.setItem(1,new ItemStack(Items.COAL,64));
        assertFalse(Realms.exchange(one,two));
        assertEquals(8,a.countItem(Items.BREAD));
        b.setItem(1,ItemStack.EMPTY);
        assertTrue(Realms.exchange(one,two));
        assertEquals(4,a.countItem(Items.BREAD));
        assertEquals(1,a.countItem(Items.IRON_INGOT));
        assertEquals(4,b.countItem(Items.BREAD));
        assertEquals(1,b.countItem(Items.IRON_INGOT));
    }
    @Test void taxesAndTrustAreBounded() {
        assertEquals(0,Realms.tax(8,30));
        assertEquals(3,Realms.tax(18,30));
        assertEquals(16,Realms.tax(500,100));
        assertEquals(100,Realms.reputation(90,15));
        assertEquals(-100,Realms.reputation(-70,-50));
    }
    @Test void troopsTakeDistinctPositions() {
        for(int shape=0;shape<3;shape++) {
            Set<BlockPos> positions=new HashSet<>();
            for(int i=0;i<16;i++) positions.add(Tactics.position(new BlockPos(100,60,10),i,shape,BlockPos.ZERO,16));
            assertEquals(16,positions.size());
        }
        assertTrue(Tactics.bonus("spear",false,true,false)>Tactics.bonus("sword",false,true,false));
        assertTrue(Tactics.bonus("knight",true,false,true)>Tactics.bonus("knight",false,false,false));
    }
    @Test void wallHasOneGateAndNoDuplicateCorners() {
        var walls=Siege.ring(BlockPos.ZERO);
        assertEquals(64,new HashSet<>(walls).size());
        assertEquals(64,walls.size());
        assertTrue(walls.contains(BlockPos.ZERO.south(8)));
        assertTrue(Siege.damage(true,false)>Siege.damage(false,false));
        assertTrue(Siege.damage(false,true)>Siege.damage(true,false));
    }
}

package colonyloom.minecraft.life;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FrontierRulesTest {
    @Test void researchAndTierCaps() {
        assertEquals(4,FrontierRules.upgradeCost(1,0));
        assertEquals(-1,FrontierRules.upgradeCost(3,2));
        assertEquals(12,FrontierRules.upgradeCost(3,3));
        assertEquals(16,FrontierRules.upgradeCost(4,3));
        assertEquals(-1,FrontierRules.upgradeCost(5,3));
        assertEquals(4,FrontierRules.capacity(1,0));
        assertEquals(9,FrontierRules.capacity(5,1));
    }

    @Test void settlementNeedsHousingFoodAndTime() {
        assertFalse(FrontierRules.canInvite(4,4,50,50,8));
        assertFalse(FrontierRules.canInvite(3,4,49,50,8));
        assertFalse(FrontierRules.canInvite(3,4,50,50,7));
        assertTrue(FrontierRules.canInvite(3,4,50,50,8));
    }
}

package colonyloom.minecraft.life;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FrontierStockTest {
    @Test void ironDebitIsAtomicAcrossContainers() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var a = new SimpleContainer(new ItemStack(Items.IRON_INGOT,3));
        var b = new SimpleContainer(new ItemStack(Items.IRON_INGOT,1));
        var stores = List.of(ColonyStock.Store.of(a), ColonyStock.Store.of(b));
        assertFalse(ColonyStock.take(stores,List.of(ColonyStock.Need.of(Items.IRON_INGOT,8))));
        assertEquals(3,a.getItem(0).getCount());
        assertEquals(1,b.getItem(0).getCount());
        assertTrue(ColonyStock.take(stores,List.of(ColonyStock.Need.of(Items.IRON_INGOT,4))));
        assertTrue(a.isEmpty() && b.isEmpty());
        var blocks = new java.util.EnumMap<colonyloom.minecraft.life.block.ColonyBlockKind,java.util.function.Supplier<? extends net.minecraft.world.level.block.Block>>(colonyloom.minecraft.life.block.ColonyBlockKind.class);
        for (var kind : Frontier.KIT) blocks.put(kind, () -> net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK);
        colonyloom.minecraft.life.block.ColonyBlocks.install(() -> net.minecraft.world.level.block.Blocks.AIR,blocks);
        try {
            var caravan = new SimpleContainer(192);
            Frontier.equip(caravan);
            assertEquals(128,caravan.countItem(Items.BREAD));
            assertEquals(Frontier.KIT.size(),caravan.countItem(Items.DIAMOND_BLOCK));
            assertEquals(6,caravan.countItem(Items.BOOK));
        } finally {
            colonyloom.minecraft.life.block.ColonyBlocks.install(() -> net.minecraft.world.level.block.Blocks.AIR,java.util.Map.of());
        }

    }
}


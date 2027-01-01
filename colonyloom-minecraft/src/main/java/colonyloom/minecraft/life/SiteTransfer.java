package colonyloom.minecraft.life;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import colonyloom.minecraft.life.ColonyStock.Store;

final class SiteTransfer {
    private SiteTransfer() {}

    static int transfer(Container from,int slot,ItemStack expected,Container to,int limit) {
        return ColonyStock.transferSlot(from,slot,expected,List.of(Store.of(to)),limit);
    }

    static boolean place(Container bag,int slot,ItemStack expected,BooleanSupplier install) {
        var paid=ColonyStock.debit(bag,slot,expected,1);
        if (paid.isEmpty()) return false;
        boolean done=false;
        try {
            done=install.getAsBoolean();
            return done;
        } finally {
            if (!done) ColonyStock.refund(bag,slot,paid);
        }
    }
}

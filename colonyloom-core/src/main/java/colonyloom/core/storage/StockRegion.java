package colonyloom.core.storage;

import java.util.Objects;

/** A canonical physical inventory slot, independent of registration aliases. */
public record StockRegion(StorageId storage, int slot) {
    public static final int MAX_SLOT = 26;
    public static final int CITIZEN_SLOTS = 36;
    public StockRegion {
        Objects.requireNonNull(storage, "storage");
        if (slot < 0 || slot > (storage.bindingEpoch() == 0 ? MAX_SLOT : CITIZEN_SLOTS - 1))
            throw new IllegalArgumentException("Storage slot outside physical envelope");
    }
}

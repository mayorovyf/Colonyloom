package colonyloom.core.life.structure;

import java.util.Locale;

public enum BuildMaterial {
    CLEAR, STONE, PLANKS, LOG, GLASS, SLAB, STAIRS, FENCE, GATE, WOOL, BED, TORCH, CHEST, CRAFTING_TABLE, FURNACE, BOOKSHELF, HAY;

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public boolean furniture() { return ordinal() >= BED.ordinal(); }
}

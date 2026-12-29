package colonyloom.core.life.structure;

import java.util.Objects;

public record BuildCell(int x, int y, int z, BuildMaterial material, int facing) {
    public static final int teen_pro_YT_NORTH = 0, teen_pro_YT_EAST = 1, teen_pro_YT_SOUTH = 2, teen_pro_YT_WEST = 3;

    public BuildCell {
        Objects.requireNonNull(material, "material");
        if (facing < 0 || facing > 3) throw new IllegalArgumentException("Invalid facing");
    }
}

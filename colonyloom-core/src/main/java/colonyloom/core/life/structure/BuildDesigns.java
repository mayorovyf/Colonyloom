package colonyloom.core.life.structure;

import static colonyloom.core.life.structure.BuildCell.teen_pro_YT_EAST;
import static colonyloom.core.life.structure.BuildCell.teen_pro_YT_NORTH;
import static colonyloom.core.life.structure.BuildCell.teen_pro_YT_SOUTH;
import static colonyloom.core.life.structure.BuildCell.teen_pro_YT_WEST;
import static colonyloom.core.life.structure.BuildMaterial.BED;
import static colonyloom.core.life.structure.BuildMaterial.BOOKSHELF;
import static colonyloom.core.life.structure.BuildMaterial.CHEST;
import static colonyloom.core.life.structure.BuildMaterial.CLEAR;
import static colonyloom.core.life.structure.BuildMaterial.CRAFTING_TABLE;
import static colonyloom.core.life.structure.BuildMaterial.FENCE;
import static colonyloom.core.life.structure.BuildMaterial.FURNACE;
import static colonyloom.core.life.structure.BuildMaterial.GATE;
import static colonyloom.core.life.structure.BuildMaterial.GLASS;
import static colonyloom.core.life.structure.BuildMaterial.HAY;
import static colonyloom.core.life.structure.BuildMaterial.LOG;
import static colonyloom.core.life.structure.BuildMaterial.PLANKS;
import static colonyloom.core.life.structure.BuildMaterial.SLAB;
import static colonyloom.core.life.structure.BuildMaterial.STAIRS;
import static colonyloom.core.life.structure.BuildMaterial.STONE;
import static colonyloom.core.life.structure.BuildMaterial.TORCH;
import static colonyloom.core.life.structure.BuildMaterial.WOOL;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class BuildDesigns {
    public static final int teen_pro_YT_DOOR_X = 1;
    public static final List<String> teen_pro_YT_IDS = List.of("town_hall", "builder_hut", "carpenter_hut", "courier_hut", "infirmary", "residence", "tavern",
            "warehouse", "farmer", "fisherman", "lumberjack", "miner", "quarry", "smeltery", "stone_smeltery", "baker", "cook", "kitchen", "stonemason", "crusher",
            "sifter", "glassblower", "dyer", "fletcher", "blacksmith", "mechanic", "concrete_mixer", "alchemist", "enchanter", "plantation", "florist", "composter",
            "beekeeper", "shepherd", "cowboy", "swineherd", "chicken_herder", "rabbit_hutch", "stable", "guard_tower", "barracks", "barracks_tower", "gatehouse",
            "archery", "combat_academy", "library", "school", "laboratory", "institute", "university", "graveyard", "mystical_site", "nether_worker");
    private static final Map<String, BuildPlan> teen_pro_YT_PLANS = new ConcurrentHashMap<>();

    private BuildDesigns() {}

    public static BuildPlan plan(String id) {
        if (!teen_pro_YT_IDS.contains(id)) throw new IllegalArgumentException("Unknown building design " + id);
        return teen_pro_YT_PLANS.computeIfAbsent(id, BuildDesigns::create);
    }

    private static BuildPlan create(String id) {
        Sketch s = new Sketch();
        switch (id) {
            case "town_hall" -> house(s, 11, 9, 4, STONE, 0, CRAFTING_TABLE, CHEST, BOOKSHELF);
            case "builder_hut" -> house(s, 7, 5, 3, PLANKS, 0, CRAFTING_TABLE, CHEST);
            case "courier_hut", "fisherman" -> house(s, 5, 5, 3, PLANKS, 0, CHEST);
            case "warehouse" -> house(s, 9, 9, 4, PLANKS, 0, CHEST, CHEST, CHEST, CHEST, CHEST, CHEST);
            case "infirmary" -> house(s, 7, 7, 3, WOOL, 2, CHEST);
            case "residence" -> house(s, 9, 7, 3, PLANKS, 4, CHEST);
            case "tavern" -> house(s, 9, 9, 4, PLANKS, 2, FURNACE, CHEST);
            case "baker" -> house(s, 7, 7, 3, PLANKS, 0, FURNACE, CRAFTING_TABLE, CHEST);
            case "cook" -> house(s, 9, 7, 3, PLANKS, 0, FURNACE, FURNACE, CHEST);
            case "kitchen" -> house(s, 7, 7, 3, STONE, 0, FURNACE, CRAFTING_TABLE, CHEST);
            case "alchemist" -> house(s, 7, 7, 3, STONE, 0, BOOKSHELF, CHEST);
            case "barracks" -> house(s, 11, 9, 4, STONE, 6, CHEST);
            case "library" -> house(s, 9, 7, 4, PLANKS, 0, BOOKSHELF, BOOKSHELF, BOOKSHELF, BOOKSHELF);
            case "school" -> house(s, 9, 7, 3, PLANKS, 0, BOOKSHELF, CRAFTING_TABLE);
            case "laboratory" -> house(s, 9, 7, 4, STONE, 0, CRAFTING_TABLE, FURNACE, CHEST, BOOKSHELF);
            case "institute" -> house(s, 11, 9, 5, STONE, 0, BOOKSHELF, BOOKSHELF, CHEST, CRAFTING_TABLE, FURNACE);
            case "university" -> house(s, 11, 9, 4, STONE, 0, BOOKSHELF, BOOKSHELF, BOOKSHELF, BOOKSHELF, CRAFTING_TABLE);
            case "carpenter_hut", "stonemason", "mechanic" -> shed(s, 7, 5, 3, CRAFTING_TABLE, CHEST);
            case "lumberjack", "crusher", "sifter", "concrete_mixer" -> shed(s, 5, 5, 3, CHEST);
            case "miner", "glassblower" -> shed(s, 7, 5, 3, FURNACE, CHEST);
            case "smeltery", "stone_smeltery" -> shed(s, 7, 5, 3, FURNACE, FURNACE, CHEST);
            case "dyer" -> shed(s, 7, 5, 3, CHEST);
            case "fletcher" -> shed(s, 5, 5, 3, CRAFTING_TABLE, CHEST);
            case "blacksmith" -> shed(s, 7, 5, 3, FURNACE, CRAFTING_TABLE, CHEST);
            case "enchanter" -> tower(s, 5, 6, true, BOOKSHELF, BOOKSHELF);
            case "guard_tower" -> tower(s, 5, 7, false);
            case "barracks_tower" -> tower(s, 7, 9, true, CHEST);
            case "gatehouse" -> tower(s, 7, 5, false);
            case "farmer" -> yard(s, 9, 9, 3, HAY, CHEST);
            case "shepherd", "cowboy", "swineherd" -> pen(s, 9, 9, 3, HAY, CHEST);
            case "quarry", "plantation" -> yard(s, 9, 9, 3, CHEST);
            case "florist", "composter", "beekeeper" -> yard(s, 7, 7, 3, CHEST);
            case "chicken_herder", "rabbit_hutch" -> pen(s, 7, 7, 3, HAY, CHEST);
            case "stable" -> pen(s, 11, 9, 5, HAY, HAY, CHEST);
            case "archery" -> yard(s, 9, 11, 3, HAY, HAY);
            case "combat_academy" -> yard(s, 11, 11, 3, HAY, CHEST);
            case "graveyard" -> yard(s, 9, 9, 0);
            case "mystical_site" -> shrine(s, 5, false);
            case "nether_worker" -> shrine(s, 5, true);
            default -> throw new IllegalArgumentException("Unknown building design " + id);
        }
        return s.plan(id);
    }

    private static int left(int width) { return teen_pro_YT_DOOR_X - (width - 1) / 2; }

    private static void floor(Sketch s, int x0, int z0, int x1, int z1, BuildMaterial inner) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) s.put(x, -1, z, x == x0 || x == x1 || z == z0 || z == z1 ? STONE : inner);
    }

    private static void house(Sketch s, int width, int depth, int height, BuildMaterial wall, int beds, BuildMaterial... furniture) {
        int x0 = left(width), x1 = x0 + width - 1, z0 = 1, z1 = depth;
        floor(s, x0, z0, x1, z1, PLANKS);
        for (int y = 0; y < height; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
            if (!edgeX && !edgeZ) continue;
            if (edgeX && edgeZ) { s.put(x, y, z, LOG); continue; }
            boolean window = y == 1 && (edgeX ? (z - z0) % 2 == 0 && z - z0 >= 2 && z1 - z >= 2
                    : z == z0 ? Math.abs(x - teen_pro_YT_DOOR_X) % 2 == 0 && Math.abs(x - teen_pro_YT_DOOR_X) >= 2 : (x - x0) % 2 == 0 && x - x0 >= 2 && x1 - x >= 2);
            s.put(x, y, z, window ? GLASS : wall);
        }
        s.open(teen_pro_YT_DOOR_X, 0, z0);
        s.open(teen_pro_YT_DOOR_X, 1, z0);
        roof(s, x0, z0, x1, z1, height, wall == WOOL ? WOOL : PLANKS);
        int middle = (z0 + z1) / 2;
        s.put(x0 + 1, 0, middle, TORCH);
        s.put(x1 - 1, 0, middle, TORCH);
        int placed = 0;
        for (int x = x0 + 1; x <= x1 - 1 && placed < beds; x += 2, placed++) {
            s.put(x, 0, z1 - 2, BED, teen_pro_YT_SOUTH);
            s.reserve(x, 0, z1 - 1);
        }
        for (int x = x0 + 1; x <= x1 - 1 && placed < beds; x += 2) {
            if (Math.abs(x - teen_pro_YT_DOOR_X) <= 1) continue;
            s.put(x, 0, z0 + 2, BED, teen_pro_YT_NORTH);
            s.reserve(x, 0, z0 + 1);
            placed++;
        }
        int x = x1 - 1;
        for (BuildMaterial item : furniture) {
            while (x > x0 && s.taken(x, 0, z1 - 1)) x--;
            if (x <= x0) break;
            s.put(x--, 0, z1 - 1, item, teen_pro_YT_NORTH);
        }
    }

    private static void roof(Sketch s, int x0, int z0, int x1, int z1, int height, BuildMaterial gable) {
        int y = height - 1;
        if (x1 - x0 <= z1 - z0) {
            int low = x0 - 1, high = x1 + 1;
            for (; low < high; low++, high--, y++) {
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    s.put(low, y, z, STAIRS, teen_pro_YT_EAST);
                    s.put(high, y, z, STAIRS, teen_pro_YT_WEST);
                }
                if (y >= height) for (int x = low + 1; x < high; x++) { s.put(x, y, z0, gable); s.put(x, y, z1, gable); }
            }
            if (low == high) for (int z = z0 - 1; z <= z1 + 1; z++) s.put(low, y - 1, z, gable);
        } else {
            int low = z0 - 1, high = z1 + 1;
            for (; low < high; low++, high--, y++) {
                for (int x = x0 - 1; x <= x1 + 1; x++) {
                    s.put(x, y, low, STAIRS, teen_pro_YT_SOUTH);
                    s.put(x, y, high, STAIRS, teen_pro_YT_NORTH);
                }
                if (y >= height) for (int z = low + 1; z < high; z++) { s.put(x0, y, z, gable); s.put(x1, y, z, gable); }
            }
            if (low == high) for (int x = x0 - 1; x <= x1 + 1; x++) s.put(x, y - 1, low, gable);
        }
    }

    private static void shed(Sketch s, int width, int depth, int height, BuildMaterial... furniture) {
        int x0 = left(width), x1 = x0 + width - 1, z0 = 1, z1 = depth;
        floor(s, x0, z0, x1, z1, STONE);
        int half = (z0 + z1) / 2;
        for (int y = 0; y < height; y++) {
            for (int x = x0; x <= x1; x++) s.put(x, y, z1, x == x0 || x == x1 ? LOG : PLANKS);
            for (int z = z0; z < z1; z++) {
                BuildMaterial side = z == z0 ? LOG : z >= half ? PLANKS : y == 0 ? FENCE : null;
                if (side == null) continue;
                s.put(x0, y, z, side);
                s.put(x1, y, z, side);
            }
        }
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) s.put(x, height, z, SLAB);
        s.put(x0 + 1, 0, z1 - 1, TORCH);
        int x = x1 - 1;
        for (BuildMaterial item : furniture) {
            if (x <= x0 + 1) break;
            s.put(x--, 0, z1 - 1, item, teen_pro_YT_NORTH);
        }
    }

    private static void tower(Sketch s, int width, int height, boolean roofed, BuildMaterial... furniture) {
        int x0 = left(width), x1 = x0 + width - 1, z0 = 1, z1 = width, middle = (z0 + z1) / 2;
        floor(s, x0, z0, x1, z1, STONE);
        for (int y = 0; y < height; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
            if (!edgeX && !edgeZ) continue;
            boolean slit = y % 3 == 2 && (edgeX ? z == middle : x == teen_pro_YT_DOOR_X);
            s.put(x, y, z, slit ? GLASS : STONE);
        }
        s.open(teen_pro_YT_DOOR_X, 0, z0);
        s.open(teen_pro_YT_DOOR_X, 1, z0);
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) s.put(x, height, z, STONE);
        int top = height + 1;
        if (roofed) {
            for (int y = top; y < top + 2; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
                if (!edgeX && !edgeZ) continue;
                boolean window = y == top && (edgeX ? z == middle : x == teen_pro_YT_DOOR_X);
                s.put(x, y, z, edgeX && edgeZ ? LOG : window ? GLASS : PLANKS);
            }
            int a0 = x0 - 1, a1 = x1 + 1, b0 = z0 - 1, b1 = z1 + 1, y = top + 1;
            for (; a0 < a1; a0++, a1--, b0++, b1--, y++) {
                for (int z = b0; z <= b1; z++) { s.put(a0, y, z, STAIRS, teen_pro_YT_EAST); s.put(a1, y, z, STAIRS, teen_pro_YT_WEST); }
                for (int x = a0 + 1; x < a1; x++) { s.put(x, y, b0, STAIRS, teen_pro_YT_SOUTH); s.put(x, y, b1, STAIRS, teen_pro_YT_NORTH); }
            }
            if (a0 == a1) {
                s.put(a0, y - 1, b0, PLANKS);
                s.put(a0, y, b0, SLAB);
            }
        } else {
            for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
                boolean edge = x == x0 - 1 || x == x1 + 1 || z == z0 - 1 || z == z1 + 1;
                if (edge && Math.floorMod(x + z, 2) == 0) s.put(x, top, z, STONE);
            }
            s.put(teen_pro_YT_DOOR_X, top, middle, TORCH);
        }
        s.put(x0 + 1, 0, z1 - 1, TORCH);
        int x = x1 - 1;
        for (BuildMaterial item : furniture) {
            if (x <= x0 + 1) break;
            s.put(x--, 0, z1 - 1, item, teen_pro_YT_NORTH);
        }
    }

    private static void yard(Sketch s, int width, int depth, int shelter, BuildMaterial... furniture) {
        int x0 = left(width), x1 = x0 + width - 1, z0 = 1, z1 = depth;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (x != x0 && x != x1 && z != z0 && z != z1) continue;
            boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
            s.put(x, 0, z, corner ? LOG : FENCE);
            if (corner) s.put(x, 1, z, TORCH);
        }
        s.open(teen_pro_YT_DOOR_X, 0, z0);
        if (shelter <= 0) return;
        int a0 = x0 + 1, a1 = x0 + shelter, b0 = z1 - shelter, b1 = z1 - 1;
        for (int y = 0; y < 3; y++) {
            s.put(a0, y, b0, LOG); s.put(a1, y, b0, LOG);
            s.put(a0, y, b1, LOG); s.put(a1, y, b1, LOG);
            for (int x = a0 + 1; x < a1; x++) s.put(x, y, b1, PLANKS);
        }
        for (int x = a0 - 1; x <= a1 + 1; x++) for (int z = b0 - 1; z <= b1 + 1; z++) s.put(x, 3, z, SLAB);
        int x = a0;
        for (BuildMaterial item : furniture) {
            if (x > a1 || b1 - 1 <= b0) break;
            s.put(x++, 0, b1 - 1, item, teen_pro_YT_NORTH);
        }
    }

    private static void pen(Sketch s, int width, int depth, int shelter, BuildMaterial... furniture) {
        yard(s, width, depth, shelter, furniture);
        s.put(teen_pro_YT_DOOR_X, 0, 1, GATE, teen_pro_YT_NORTH);
    }

    private static void shrine(Sketch s, int width, boolean arch) {
        int x0 = left(width), x1 = x0 + width - 1, z0 = 1, z1 = width, middle = (z0 + z1) / 2;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) s.put(x, -1, z, STONE);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) {
            for (int y = 0; y < 3; y++) s.put(x, y, z, STONE);
            s.put(x, 3, z, TORCH);
        }
        if (arch) {
            for (int y = 0; y < 4; y++) { s.put(teen_pro_YT_DOOR_X - 1, y, middle, STONE); s.put(teen_pro_YT_DOOR_X + 1, y, middle, STONE); }
            for (int x = teen_pro_YT_DOOR_X - 1; x <= teen_pro_YT_DOOR_X + 1; x++) s.put(x, 4, middle, STONE);
            s.put(x1 - 1, 0, z1 - 1, CHEST, teen_pro_YT_NORTH);
        } else {
            s.put(teen_pro_YT_DOOR_X, 0, middle, STONE);
            s.put(teen_pro_YT_DOOR_X, 1, middle, STONE);
            s.put(teen_pro_YT_DOOR_X, 2, middle, TORCH);
        }
    }

    private static final class Sketch {
        private final Map<Long, BuildCell> teen_pro_YT_cells = new LinkedHashMap<>();
        private final Set<Long> teen_pro_YT_reserved = new HashSet<>();

        private static long key(int x, int y, int z) { return (long) (x + 512) << 40 | (long) (y + 512) << 20 | z + 512; }

        void put(int x, int y, int z, BuildMaterial material) { put(x, y, z, material, teen_pro_YT_NORTH); }

        void put(int x, int y, int z, BuildMaterial material, int facing) {
            if (x == 0 && y == 0 && z == 0) return;
            teen_pro_YT_cells.put(key(x, y, z), new BuildCell(x, y, z, material, facing));
        }

        void open(int x, int y, int z) { teen_pro_YT_cells.remove(key(x, y, z)); }

        void reserve(int x, int y, int z) { teen_pro_YT_reserved.add(key(x, y, z)); }

        boolean taken(int x, int y, int z) { return teen_pro_YT_cells.containsKey(key(x, y, z)) || teen_pro_YT_reserved.contains(key(x, y, z)); }

        BuildPlan plan(String id) {
            List<BuildCell> placed = new ArrayList<>(teen_pro_YT_cells.values());
            placed.sort(Comparator.comparingInt(BuildCell::y).thenComparingInt((BuildCell cell) -> cell.material().furniture() ? 1 : 0)
                    .thenComparingInt(BuildCell::z).thenComparingInt(BuildCell::x));
            int minX = 0, maxX = 0, minZ = 0, maxZ = 0, maxY = 0;
            for (BuildCell cell : placed) {
                minX = Math.min(minX, cell.x()); maxX = Math.max(maxX, cell.x());
                minZ = Math.min(minZ, cell.z()); maxZ = Math.max(maxZ, cell.z());
                maxY = Math.max(maxY, cell.y());
                if (cell.material() == BED) {
                    int dx = cell.facing() == teen_pro_YT_EAST ? 1 : cell.facing() == teen_pro_YT_WEST ? -1 : 0, dz = cell.facing() == teen_pro_YT_SOUTH ? 1 : cell.facing() == teen_pro_YT_NORTH ? -1 : 0;
                    if (teen_pro_YT_cells.containsKey(key(cell.x() + dx, cell.y(), cell.z() + dz))) throw new IllegalStateException("Bed head is blocked in " + id);
                }
            }
            List<BuildCell> cells = new ArrayList<>();
            for (int y = maxY; y >= 0; y--) for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
                if (x == 0 && y == 0 && z == 0) continue;
                cells.add(new BuildCell(x, y, z, CLEAR, teen_pro_YT_NORTH));
            }
            cells.addAll(placed);
            return new BuildPlan(id, cells);
        }
    }
}

package colonyloom.core.life.structure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BuildPlan {
    public static final int teen_pro_YT_MAX_SPAN = 24;
    public static final int teen_pro_YT_MAX_HEIGHT = 20;

    private final String teen_pro_YT_id;
    private final List<BuildCell> teen_pro_YT_cells;
    private final int teen_pro_YT_minX, teen_pro_YT_maxX, teen_pro_YT_minZ, teen_pro_YT_maxZ, teen_pro_YT_maxY, teen_pro_YT_work;
    private final Map<Long, BuildMaterial> teen_pro_YT_placed = new HashMap<>();
    private final List<int[]> teen_pro_YT_open;

    BuildPlan(String id, List<BuildCell> cells) {
        teen_pro_YT_id = id;
        teen_pro_YT_cells = List.copyOf(cells);
        int minX = 0, maxX = 0, minZ = 0, maxZ = 0, maxY = 0, work = 0;
        for (BuildCell cell : cells) {
            minX = Math.min(minX, cell.x()); maxX = Math.max(maxX, cell.x());
            minZ = Math.min(minZ, cell.z()); maxZ = Math.max(maxZ, cell.z());
            maxY = Math.max(maxY, cell.y());
            if (cell.material() != BuildMaterial.CLEAR) work++;
        }
        if (maxX - minX >= teen_pro_YT_MAX_SPAN || maxZ - minZ >= teen_pro_YT_MAX_SPAN || maxY >= teen_pro_YT_MAX_HEIGHT) throw new IllegalArgumentException("Building plan is too large: " + id);
        teen_pro_YT_minX = minX; teen_pro_YT_maxX = maxX; teen_pro_YT_minZ = minZ; teen_pro_YT_maxZ = maxZ; teen_pro_YT_maxY = maxY; teen_pro_YT_work = work;
        for (BuildCell cell : teen_pro_YT_cells) if (cell.material() != BuildMaterial.CLEAR) teen_pro_YT_placed.put(cell(cell.x(), cell.y(), cell.z()), cell.material());
        teen_pro_YT_open = Collections.unmodifiableList(ground());
    }

    public String id() { return teen_pro_YT_id; }
    public List<BuildCell> cells() { return teen_pro_YT_cells; }
    public record Interior(int x,int z) {}
    public Interior control() {
        // Keep the doorway and both halves of any bed free.
        if (at(0,0,2)==null && at(0,1,2)==null && at(0,0,3)!=BuildMaterial.BED) return new Interior(0,2);
        return interiors().getFirst();
    }
    public List<Interior> interiors() {
        List<Interior> out=new java.util.ArrayList<>();
        for (int z=2; z<maxZ(); z++) {
            int left=minX(),right=maxX();
            while (left<right && at(left,0,z)==null && at(left,-1,z)==null) left++;
            while (right>left && at(right,0,z)==null && at(right,-1,z)==null) right--;
            for (int x=left+1;x<right;x++) {
                if (x==BuildDesigns.teen_pro_YT_DOOR_X || at(x,0,z)!=null || at(x,1,z)!=null) continue;
                out.add(new Interior(x,z));
            }
        }
        out.sort(java.util.Comparator.comparingInt(c -> c.z()*2+Math.abs(c.x()-BuildDesigns.teen_pro_YT_DOOR_X)));
        return out;
    }

    public int size() { return teen_pro_YT_cells.size(); }
    public int blocks() { return teen_pro_YT_work; }
    public int minX() { return teen_pro_YT_minX; }
    public int maxX() { return teen_pro_YT_maxX; }
    public int minZ() { return teen_pro_YT_minZ; }
    public int maxZ() { return teen_pro_YT_maxZ; }
    public int maxY() { return teen_pro_YT_maxY; }

    public Map<BuildMaterial, Integer> materials(int from) {
        EnumMap<BuildMaterial, Integer> needed = new EnumMap<>(BuildMaterial.class);
        for (int i = Math.max(0, from); i < teen_pro_YT_cells.size(); i++) {
            BuildMaterial material = teen_pro_YT_cells.get(i).material();
            if (material != BuildMaterial.CLEAR) needed.merge(material, 1, Integer::sum);
        }
        return needed;
    }

    public int blocksBefore(int index) {
        int done = 0;
        for (int i = 0; i < Math.min(index, teen_pro_YT_cells.size()); i++) if (teen_pro_YT_cells.get(i).material() != BuildMaterial.CLEAR) done++;
        return done;
    }

    public List<int[]> ring() {
        List<int[]> ring = new ArrayList<>();
        int x0 = teen_pro_YT_minX - 1, x1 = teen_pro_YT_maxX + 1, z0 = teen_pro_YT_minZ - 1, z1 = teen_pro_YT_maxZ + 1;
        for (int x = x0; x <= x1; x++) ring.add(new int[]{x, z0});
        for (int z = z0 + 1; z <= z1; z++) ring.add(new int[]{x1, z});
        for (int x = x1 - 1; x >= x0; x--) ring.add(new int[]{x, z1});
        for (int z = z1 - 1; z > z0; z--) ring.add(new int[]{x0, z});
        return ring;
    }

    public BuildMaterial at(int x, int y, int z) { return teen_pro_YT_placed.get(cell(x, y, z)); }

    public List<int[]> open() { return teen_pro_YT_open; }

    private List<int[]> ground() {
        Set<Long> covered = new HashSet<>();
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
        for (BuildCell cell : teen_pro_YT_cells) {
            if (cell.material() == BuildMaterial.CLEAR || cell.y() < 0) continue;
            covered.add(column(cell.x(), cell.z()));
            if (cell.y() != 0) continue;
            x0 = Math.min(x0, cell.x()); x1 = Math.max(x1, cell.x());
            z0 = Math.min(z0, cell.z()); z1 = Math.max(z1, cell.z());
        }
        List<int[]> open = new ArrayList<>();
        for (int z = z0 + 1; z < z1; z++) for (int x = x0 + 1; x < x1; x++) if (!covered.contains(column(x, z))) open.add(new int[]{x, z});
        return open;
    }

    private static long column(int x, int z) { return (long) x << 32 ^ z & 0xFFFFFFFFL; }

    private static long cell(int x, int y, int z) { return (long) (x + 512) << 40 | (long) (y + 512) << 20 | z + 512; }

    public static int turns(int facing) { return Math.floorMod(facing, 4); }

    public static int rotateX(int x, int z, int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> -z;
            case 2 -> -x;
            case 3 -> z;
            default -> x;
        };
    }

    public static int rotateZ(int x, int z, int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> x;
            case 2 -> -z;
            case 3 -> -x;
            default -> z;
        };
    }
}

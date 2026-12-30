package colonyloom.minecraft.life;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public final class ResearchTree {
    public static final int SIZE=700, BRANCHES=28;
    private static final int[] THRESHOLDS={0,10,30,60,100};

    public static int reward(int id) {return 10*(id%5+1);}
    public static int xp(BitSet completed) {
        int xp=0;
        for (int id=completed.nextSetBit(0);id>=0 && id<SIZE;id=completed.nextSetBit(id+1)) xp+=reward(id);
        return xp;
    }
    public static int level(int xp) {
        int level=1;
        while (level<THRESHOLDS.length && xp>=THRESHOLDS[level]) level++;
        return level;
    }
    public static int required(int stage) {return THRESHOLDS[stage];}
    public static int mastery(BitSet completed,int branch) {
        return completed.get(branch*25,branch*25+25).cardinality()/5;
    }
    public static int bonus(BitSet completed,int branch) {
        return 5*(level(xp(completed))-1)+4*mastery(completed,branch);
    }
    public record Node(int id,String branch,String name,String facility,String cost,int quantity,int seconds,List<Integer> needs,String effect) {
        public int stage() { return id%5; }
        public int discipline() { return id/25; }
        public int track() { return id%25/5; }
        public String label() { return (id+1)+" · "+name; }
    }
    public static final List<Node> ALL=load();
    public static final List<List<Integer>> NEXT=successors();
    private static List<List<Integer>> successors() {
        var next=new ArrayList<List<Integer>>();
        for (int i=0;i<SIZE;i++) next.add(new ArrayList<>());
        for (Node node:ALL) for (int id:node.needs()) next.get(id).add(node.id());
        return next.stream().map(List::copyOf).toList();
    }

    private static List<Node> load() {
        var result=new ArrayList<Node>();
        Set<String> names=new HashSet<>();
        try (var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(ResearchTree.class.getResourceAsStream("/colonyloom/research.tsv")), StandardCharsets.UTF_8))) {
            for (String line;(line=in.readLine())!=null;) {
                String[] x=line.split("\t");
                var n=new Node(Integer.parseInt(x[0]),x[1],x[2],x[3],x[4],Integer.parseInt(x[5]),Integer.parseInt(x[6]),
                        x[7].equals("-")?List.of():Arrays.stream(x[7].split(",")).map(Integer::parseInt).toList(),x[8]);
                if (n.id()!=result.size() || !names.add(n.name()) || n.needs().stream().anyMatch(i->i<0 || i>=SIZE || i%5>=n.stage()))
                    throw new IllegalStateException("Invalid technology "+n.id());
                result.add(n);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        if (result.size()!=SIZE) throw new IllegalStateException("Research catalog size");
        return List.copyOf(result);
    }

    public static void plan(int id,BitSet complete,LinkedHashSet<Integer> queue) {
        if (complete.get(id) || queue.contains(id)) return;
        for (int p:ALL.get(id).needs()) plan(p,complete,queue);
        queue.add(id);
    }
    static int active(int rank,boolean day,boolean rain,int tier) {
        return (rank>0?1:0)+(rank>=2 && day?1:0)+(rank>=3 && rain?1:0)+(rank>=4 && tier>=2?1:0)+(rank>=5 && tier>=3?1:0);
    }
}

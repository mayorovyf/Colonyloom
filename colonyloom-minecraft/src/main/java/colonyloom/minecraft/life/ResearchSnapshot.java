package colonyloom.minecraft.life;

import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.*;

public record ResearchSnapshot(BitSet complete,BitSet paid,LinkedHashSet<Integer> queue) {
    // All nodes fit in two bounded lines, including a full ordered queue.
    static List<Line> encode(BitSet complete,int[] progress,LinkedHashSet<Integer> queue,String status) {
        StringBuilder states=new StringBuilder(ResearchTree.SIZE);
        StringBuilder order=new StringBuilder();
        for (int i=0;i<ResearchTree.SIZE;i++) states.append(complete.get(i)?'D':progress[i]>0?'P':'-');
        for (int i:queue) order.append((char)(0x400+i));
        int pct=queue.isEmpty()?0:Math.min(100,progress[queue.getFirst()]/ResearchTree.ALL.get(queue.getFirst()).seconds());
        return List.of(new Line("ui:research",states.toString(),complete.cardinality()/7),new Line(order.toString(),status,pct));
    }
    public static ResearchSnapshot read(List<Line> lines) {
        BitSet complete=new BitSet(),paid=new BitSet();
        LinkedHashSet<Integer> queue=new LinkedHashSet<>();
        String states=lines.getFirst().value();
        for (int i=0;i<Math.min(states.length(),ResearchTree.SIZE);i++) {
            if (states.charAt(i)=='D') complete.set(i);
            if (states.charAt(i)=='P') paid.set(i);
        }
        for (char c:lines.get(1).label().toCharArray()) if (c>=1024 && c<1024+ResearchTree.SIZE) queue.add(c-1024);
        return new ResearchSnapshot(complete,paid,queue);
    }
    public static String route(String action) {
        if (!action.endsWith("sci:all")) throw new IllegalArgumentException("research route");
        return action.substring(0,action.length()-"sci:all".length());
    }
}

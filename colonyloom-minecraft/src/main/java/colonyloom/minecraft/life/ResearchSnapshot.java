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
    static List<Line> details(boolean paused,int[] progress,int[] staffing,int[] stock) {
        var lines=new ArrayList<Line>();
        var bar=new StringBuilder(ResearchTree.SIZE);
        for (var n:ResearchTree.ALL)
            bar.append((char)(1024+Math.clamp(progress[n.id()]/n.seconds(),0,100)));
        lines.add(new Line(paused?"paused":"running",bar.toString(),-1));
        for (int i=0;i<5;i++) lines.add(new Line(Integer.toString(staffing[i]),Integer.toString(stock[i]),-1));
        return lines;
    }
    public record Details(boolean paused,int[] progress,int[] facilities,int[] stock) {}
    public static Details details(List<Line> lines) {
        int[] progress=new int[ResearchTree.SIZE],facilities=new int[5],stock=new int[5];
        if (lines.size()<8) return new Details(false,progress,facilities,stock);
        String bar=lines.get(2).value();
        for (int i=0;i<Math.min(bar.length(),progress.length);i++) progress[i]=Math.clamp(bar.charAt(i)-1024,0,100);
        for (int i=0;i<5;i++) {
            facilities[i]=Math.clamp(Integer.parseInt(lines.get(3+i).label()),-1,5);
            stock[i]=Math.max(0,Integer.parseInt(lines.get(3+i).value()));
        }
        return new Details(lines.get(2).label().equals("paused"),progress,facilities,stock);
    }
    public static String route(String action) {
        if (!action.endsWith("sci:all")) throw new IllegalArgumentException("research route");
        return action.substring(0,action.length()-"sci:all".length());
    }
}

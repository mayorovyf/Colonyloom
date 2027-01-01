package colonyloom.core.life.state;

import java.util.Arrays;

/** Per-skill outcome counters and conditional injury counts for day/night and armored/unarmored work. */
public final class ExperienceWeights {
    private static final int WIDTH=6;
    private static final int SIZE=SkillTree.values().length*WIDTH;
    private final int[] counts=new int[SIZE];
    private final double[] reliability=new double[SkillTree.values().length];
    private int revision;
    public ExperienceWeights(){Arrays.fill(reliability,.5);}
    private static int row(SkillTree skill){return skill.ordinal()*WIDTH;}
    private static int index(SkillTree skill,boolean night,boolean armored) {
        return row(skill)+2+(night?2:0)+(armored?1:0);
    }
    private void increase(int i) {if (counts[i]<1_000_000) {counts[i]++;revision++;}}
    public void success(SkillTree skill){increase(row(skill));}
    public void failure(SkillTree skill,boolean night,boolean armored) {
        increase(row(skill)+1); increase(index(skill,night,armored));
    }
    public int wins(SkillTree skill){return counts[row(skill)];}
    public int level(SkillTree skill){return SkillTree.level(wins(skill));}
    public double exposure(SkillTree skill,boolean night,boolean insured) {
        return Math.min(.38,counts[index(skill,night,insured)]*.085);
    }
    public double quality(SkillTree skill) {return reliability[skill.ordinal()]*level(skill)/20;}
    public double precision(SkillTree skill) {return .8+.19*quality(skill);}
    public void setback(SkillTree skill) {increase(row(skill)+1);}
    public int duration(SkillTree skill,int base) {return Math.max(1,(int)Math.round(base*(1-.23*quality(skill))));}
    public SkillTree.Rank rank() {
        int best=0,total=0;
        for (SkillTree skill:SkillTree.values()) {best=Math.max(best,level(skill));total+=wins(skill);}
        return SkillTree.rank(best,total);
    }
    public int revision(){return revision;}
    public int[] snapshot(){return counts.clone();}
    public void restore(int[] data) {
        if (data.length!=SIZE || Arrays.stream(data).anyMatch(n->n<0 || n>1_000_000)) throw new IllegalArgumentException("Invalid experience");
        System.arraycopy(data,0,counts,0,SIZE);
        revision++;
        apply(estimate(data));
    }
    public static double[] estimate(int[] observation) {
        double[] updated=new double[SkillTree.values().length];
        for (int i=0;i<updated.length;i++) {
            int success=observation[i*WIDTH],failure=observation[i*WIDTH+1];
            updated[i]=(success+2.0)/(success+failure+4.0);
        }
        return updated;
    }
    public void apply(double[] estimate) {
        if (estimate.length!=reliability.length) throw new IllegalArgumentException("Invalid learned weights");
        System.arraycopy(estimate,0,reliability,0,reliability.length);
    }
}

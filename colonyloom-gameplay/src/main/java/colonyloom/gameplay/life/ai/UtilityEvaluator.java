package colonyloom.gameplay.life.ai;

import static colonyloom.gameplay.life.ai.Action.Facts.*;

public final class UtilityEvaluator {
    public enum Goal {
        SAFETY(SAFE), HUNGER(FED), SLEEP(RESTED), HEALTH(TREATED), SOCIAL(COMPANY), HOBBY(JOY),
        JOB(DUTY), DEFENCE(PROTECTED), CONSTRUCTION(PROGRESS), SUPPLY(DELIVERED);
        public final long target;
        Goal(long target) {this.target=target;}
    }
    public record Needs(double hunger,double danger,double fatigue,double illness,double lowMood,
                        double loneliness,double boredom) {
        public Needs {check(hunger,danger,fatigue,illness,lowMood,loneliness,boredom);}
    }
    public record Colony(double shortage,double defence,double housing,double repair) {
        public Colony {check(shortage,defence,housing,repair);}
    }
    private static void check(double... values) {
        for (double v:values) if (!(v>=0 && v<=1)) throw new IllegalArgumentException("Score outside [0,1]");
    }
    public record Situation(Needs needs,Colony colony,long facts,char phase,int distance,boolean blocked,double mastery,double ambition,boolean protesting) {
        public Situation(Needs needs,Colony colony,long facts,char phase,int distance,boolean blocked) {
            this(needs,colony,facts,phase,distance,blocked,0,0,false);
        }
        public Situation {
            check(mastery,ambition);
            if ("SWL".indexOf(phase)<0 || distance<0) throw new IllegalArgumentException("Invalid snapshot");
        }
        public int price(Action action) {
            if (action==Action.HAUL && (facts&ARTISAN)!=0) return 0;
            int base=switch (action) {
                case GET_BREAD, FETCH, HAUL, DELIVER, LOAD_LOG -> blocked?0:action.cost+Math.min(25,distance/5);
                default -> action.cost;
            };
            return base==0?0:Math.max(1,(int)Math.round(base*(1-.25*mastery+.35*needs.danger())));

        }
    }

    public double score(Goal goal,Situation s,Goal previous) {
        var n=s.needs();
        var c=s.colony();
        boolean shift=s.phase()=='W' && !s.protesting(),bed=s.phase()=='S';
        double willingness=(1-.7*n.danger())*(1-.45*n.fatigue());
        double rank=switch(goal) {
            case SAFETY -> Math.max(0,n.danger()-.25)*245;
            case HUNGER -> 132*n.hunger()*n.hunger();
            case SLEEP -> (bed?80:0)+128*Math.pow(n.fatigue(),3);
            case HEALTH -> 135*n.illness();
            case SOCIAL -> (bed?0:9)+n.loneliness()*66+n.lowMood()*9;
            case HOBBY -> (bed?0:shift?12:26)+n.boredom()*34+n.lowMood()*19+s.ambition()*5;
            case JOB -> shift?(57+s.ambition()*6)*willingness:0;
            case DEFENCE -> 125*c.defence()*willingness;
            case CONSTRUCTION -> shift?(77+17*c.housing()+14*c.repair())*willingness:0;
            case SUPPLY -> shift?(45+52*c.shortage())*willingness:0;
        };
        return rank>0 && goal==previous?rank+4:rank;
    }
}

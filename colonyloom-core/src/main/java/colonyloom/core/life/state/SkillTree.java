package colonyloom.core.life.state;

public enum SkillTree {
    HARVEST("Добыча"), BUILD("Строительство"), COMBAT("Оборона"), TRADE("Торговля"),
    LOGISTICS("Доставка"), CRAFT("Ремесло");

    public final String title;
    SkillTree(String title) {this.title=title;}
    public static int level(int successes) {
        return Math.min(20,(int)Math.sqrt(Math.max(0,successes)/2.0));
    }
    public enum Rank { WORKER, FOREMAN, ELDER }
    public static Rank rank(int best,int total) {
        return best>=10 && total>=400?Rank.ELDER:best>=5 && total>=70?Rank.FOREMAN:Rank.WORKER;
    }
}

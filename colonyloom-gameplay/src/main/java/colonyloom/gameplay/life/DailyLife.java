package colonyloom.gameplay.life;

import colonyloom.core.life.content.ActivityDefinition;
import colonyloom.core.life.content.LifeContent;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.LifeState;
import java.util.UUID;

/** Persistent interests are derived from the life identity, independent of the current entity or job. */
public final class DailyLife {
    private DailyLife() {}

    public enum Hobby {
        BOOKS("Чтение",Skill.TEACHING), NATURE("Садоводство",Skill.FARMING),
        MUSIC("Музыка",Skill.MUSIC), SPORT("Спорт",Skill.ATHLETICS),
        ART("Рисование",Skill.ARTS), COMPANY("Общение",Skill.SOCIAL),
        CRAFT("Ремесло",Skill.CRAFTING), BUILD("Зодчество",Skill.CONSTRUCTION);
        public final String title;
        public final Skill skill;
        Hobby(String title,Skill skill) {this.title=title;this.skill=skill;}
    }
    private static final Hobby[] HOBBIES=Hobby.values();
    private static int seed(LifeState s) {
        UUID id=s.citizenId();
        int n=(int)(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(),11) ^ (id.getLeastSignificantBits()>>>32));
        n=(n^(n>>>16))*0x7feb352d;
        n=(n^(n>>>15))*0x846ca68b;
        return n^(n>>>16);
    }
    public static Hobby favorite(LifeState s) {return HOBBIES[Math.floorMod(seed(s),HOBBIES.length)];}
    public static Hobby second(LifeState s) {
        return HOBBIES[(favorite(s).ordinal()+1+Math.floorMod(seed(s)>>>6,HOBBIES.length-1))%HOBBIES.length];
    }
    public static Hobby hobby(String id) {
        return switch (id) {
            case "colonyloom:read","colonyloom:study","colonyloom:keep_diary" -> Hobby.BOOKS;
            case "colonyloom:admire_flowers","colonyloom:garden","colonyloom:botany" -> Hobby.NATURE;
            case "colonyloom:sing","colonyloom:play_music","colonyloom:dance" -> Hobby.MUSIC;
            case "colonyloom:exercise","colonyloom:walk","colonyloom:explore","colonyloom:play","colonyloom:hide_and_seek" -> Hobby.SPORT;
            case "colonyloom:sketch","colonyloom:watch_clouds","colonyloom:stargaze" -> Hobby.ART;
            case "colonyloom:chat_with_friend","colonyloom:conversation","colonyloom:play_together","colonyloom:date","colonyloom:visit_family" -> Hobby.COMPANY;
            case "colonyloom:carve","colonyloom:handicraft" -> Hobby.CRAFT;
            case "colonyloom:draw_plans","colonyloom:observe_building" -> Hobby.BUILD;
            default -> null;
        };
    }

    public static int shift(LifeState state,LifeContent content) {
        int shift=0;
        for (String id:state.traits()) {
            var trait=content.traits().get(id);
            if (trait!=null) shift+=trait.scheduleShiftHours();
        }
        return Math.clamp(shift,-6,6);
    }

    public static char automatic(LifeState state,int years,int shift,int localHour) {
        int hour=Math.floorMod(localHour-shift,24);
        if (years<3) return hour>=19 || hour<8?'S':'L';
        if (years<13) return hour>=20 || hour<7?'S':hour>=8 && hour<15 && hour!=12?'W':'L';
        int rhythm=Math.floorMod(seed(state)>>>12,3);
        if (hour>=21+rhythm || hour<6+rhythm) return 'S';
        int start=6+rhythm;
        if (hour<start || hour>=16+rhythm || hour==11+rhythm) return 'L';
        return 'W';
    }
    public static char hour(LifeState state,int years,int shift,int localHour) {
        if (years>=16 && !state.timetable().isEmpty()) return state.timetable().charAt(localHour);
        return automatic(state,years,shift,localHour);
    }
    public static String schedule(LifeState state,LifeContent content,long year,boolean automatic) {
        int shift=shift(state,content),years=state.years(year);
        StringBuilder text=new StringBuilder(24);
        for (int h=0;h<24;h++) text.append(automatic?automatic(state,years,shift,h):hour(state,years,shift,h));
        return text.toString();
    }
    public static String title(char phase) {
        return switch(phase) {case 'S' -> "Сон";case 'W' -> "Работа";default -> "Личное время";};
    }

    static double interest(LifeState state,ActivityDefinition a) {
        var favorite=favorite(state);
        var hobby=hobby(a.id());
        double factor=hobby==favorite?4.5:hobby==second(state)?2.7:1;
        if (hobby!=null) factor*=1+Math.min(.4,state.level(hobby.skill)*.025);
        if (a.id().equals(state.lastPastime())) factor*=.075;
        if (a.purpose()==ActivityDefinition.Purpose.IDLE) factor*=.10;
        if (a.hygiene()>0 && state.hygiene()<300_000) factor*=20;
        if (a.social()>0 && state.social()<280_000) factor*=7;
        if (a.rest()>0 && state.rest()<300_000) factor*=12;
        if (a.id().equals("colonyloom:nap") && state.rest()>650_000) factor*=.03;
        if (a.place()==ActivityDefinition.Place.DROPS) factor*=7;
        return factor;
    }

    /** Only performed and finished activities count. Cooldown uses the resident's active time. */
    static void finished(LifeState state,ActivityDefinition a) {
        if (a.purpose()!=ActivityDefinition.Purpose.LEISURE && a.purpose()!=ActivityDefinition.Purpose.CHILD
                && a.purpose()!=ActivityDefinition.Purpose.IDLE) return;
        if (a.tags().contains("errand")) return;
        state.lastPastime(a.id());
        var hobby=hobby(a.id());
        if (hobby==null || state.clock()<state.nextPractice()) return;
        int xp=hobby==favorite(state)?2:1;
        state.xp(hobby.skill,state.xp(hobby.skill)+xp);
        state.nextPractice(state.clock()+2400);
        if (hobby==favorite(state) || hobby==second(state)) state.recreation(state.recreation()+40_000);
    }
}

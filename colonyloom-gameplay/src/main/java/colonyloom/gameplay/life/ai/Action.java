package colonyloom.gameplay.life.ai;

import static colonyloom.gameplay.life.ai.Action.Facts.*;

public enum Action {
    RETREAT("Укрыться",0,SAFE,0,1),
    GET_BREAD("Сходить за хлебом",FOOD_STORE,FOOD,0,3),
    EAT("Поесть",FOOD,FED,FOOD,1),
    REST("Выспаться",0,RESTED,0,1),
    TREAT("Получить помощь",0,TREATED,0,1),
    MEET("Найти собеседника",0,COMPANY,0,1),
    RELAX("Заняться любимым делом",0,JOY,0,1),
    WORK("Работать по профессии",JOB,DUTY,0,2),
    DEFEND("Ответить на тревогу",ARMED|ALARM,PROTECTED,0,2),
    REQUEST("Передать заявку мастерам",BUILDER|SHORTAGE,AVAILABLE,0,12),
    FETCH("Взять материалы со склада",BUILDER|SHORTAGE|AVAILABLE,MATERIAL,0,2),
    BUILD("Выполнить этап стройки",BUILDER|MATERIAL,PROGRESS,MATERIAL,1),
    HARVEST("Заготовить древесину",LOGGER|AXE,LOGS,0,5),
    HAUL("Отнести брёвна на склад",LOGGER|LOGS,DELIVERED,LOGS,2),
    LOAD_LOG("Забрать бревно со склада",ARTISAN|WOOD_STOCK,LOGS,0,1),
    CRAFT("Распилить бревно",ARTISAN|LOGS,PRODUCT,LOGS,4),
    DELIVER("Доставить заказ",ARTISAN|PRODUCT,DELIVERED,PRODUCT,2);

    public static final class Facts {
        private Facts() {}
        public static final long SAFE=1, FOOD_STORE=2, FOOD=4, FED=8, RESTED=16, TREATED=32, COMPANY=64, JOY=128,
                JOB=256, DUTY=512, ARMED=1024, ALARM=2048, PROTECTED=4096, BUILDER=8192, SHORTAGE=16384,
                AVAILABLE=32768, MATERIAL=65536, PROGRESS=131072, LOGGER=262144, AXE=524288, LOGS=1048576,
                DELIVERED=2097152, ARTISAN=4194304, WOOD_STOCK=8388608, PRODUCT=16777216;
    }
    public final String title;
    public final long requires, adds, removes;
    public final int cost;
    Action(String title,long requires,long adds,long removes,int cost) {
        this.title=title; this.requires=requires; this.adds=adds; this.removes=removes; this.cost=cost;
    }
    public boolean applicable(long facts) {return (facts&requires)==requires && (facts&adds)!=adds;}
    public long predict(long facts) {return (facts&~removes)|adds;}

    public enum Result { RUNNING, SUCCEEDED, BLOCKED }
    @FunctionalInterface public interface Executor { Result perform(Action step); }
    public Result execute(long observed,Executor executor) {
        if ((observed&adds)==adds) return Result.SUCCEEDED;
        if ((observed&requires)!=requires) return Result.BLOCKED;
        return executor.perform(this);
    }
}

package colonyloom.minecraft.life;
import java.util.*;
import net.minecraft.world.item.*;
import colonyloom.core.life.structure.BuildMaterial;
import net.minecraft.core.BlockPos;

enum VillageStyle {
    OAK(Items.OAK_LOG,Items.OAK_PLANKS,Items.OAK_STAIRS),
    PINE(Items.SPRUCE_LOG,Items.SPRUCE_PLANKS,Items.SPRUCE_STAIRS),
    BIRCH(Items.BIRCH_LOG,Items.BIRCH_PLANKS,Items.DARK_OAK_STAIRS),
    CHERRY(Items.CHERRY_LOG,Items.CHERRY_PLANKS,Items.SPRUCE_STAIRS);
    final Item log,planks,roof;
    VillageStyle(Item log,Item planks,Item roof) {this.log=log;this.planks=planks;this.roof=roof;}
    Item item(BuildMaterial material) {
        return switch(material) {
            case LOG -> log;
            case PLANKS -> planks;
            case STAIRS -> roof;
            default -> ColonyMaterials.free(material);
        };
    }
    static long mix(long seed,BlockPos p) {return seed ^ p.getX()*341873128712L ^ p.getZ()*132897987541L;}
    static VillageStyle at(long seed,BlockPos p) {return values()[new Random(mix(seed,p)).nextInt(values().length)];}
    static String name(long seed,BlockPos p,int index) {
        String[] names={"Пеньково","Мокрые Носки","Честная Лопата","Кукуево","Кривой Мост","Бобровый Лог","Три Пня",
                "Верхние Пельмени","Огурцово","Сонные Куры","Сырой Овраг","Без Кирки","Семь Бочек","Заячья Горка",
                "Потерянный Топор","Ведёркино","Добрый Дуб","Сапогово","Хрустящий Хлеб","Барсучий Брод","Колотушкино",
                "Сорочий Базар","Нижние Грабли","Тихий Омут"};
        return names[Math.floorMod((int)(seed^(seed>>>32))+index*7,names.length)];
    }
}

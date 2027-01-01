package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.block.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.tags.ItemTags;

final class WorkerNeeds {
    static ColonyBlockKind workplace(String profession) {
        if (profession!=null) for (var k:ColonyBlockKind.values()) if (profession.equals(k.profession())) return k;
        return null;
    }
    static Skill specialty(MinecraftLifeService service,LifeState state) {
        var record=state.body()==null?null:service.registry().findCitizen(state.body()).orElse(null);
        var k=record==null?null:workplace(record.professionId());
        return k==null?Skill.CRAFTING:ColonyBuildings.aptitude(k);
    }
    static String waiting(String need) {
        if (need==null) return "";
        return switch(need) {
            case "climb" -> "Поднимаюсь на леса";
            case "approach" -> "Иду к следующему блоку";
            case "access" -> "Нужен проход к месту работы";
            case "delivery" -> "Иду за материалами";
            case "full" -> "Освободите место в сумке";
            case "blocked" -> "Мешает защищённый блок или закрыт проход";
            case "occupied" -> "Освободите место установки";
            case "support" -> "Нет опоры для установки";
            case "height" -> "Блок за пределами высоты мира";
            case "unloaded" -> "Жду загрузки участка";
            case "carried" -> "Материал несёт другой строитель";
            case "storage" -> "Нет прохода к сундуку";
            case "pickaxe" -> "Нужна кирка";
            case "iron_ingot" -> "Нужен железный слиток";
            case "tool" -> "Нужен подходящий инструмент";
            default -> "";
        };
    }
    static String request(MinecraftLifeService service,LifeState state,String profession,CitizenEntity citizen) {
        var kind=workplace(profession);
        if (kind==null) return "";
        if (kind==ColonyBlockKind.BUILDER_HUT) {
            var pos=service.sites().current(state.colonyId());
            if (pos!=null && citizen.level().isLoaded(pos) && citizen.level().getBlockEntity(pos) instanceof ColonyBlockEntity e
                    && state.colonyId().equals(e.colony()) && e.missing()!=null) {
                for (var m:BuildMaterial.values()) if (m.id().equals(e.missing()))
                    return RichText.of("colonyloom.speech.site_missing",RichText.key(ColonyMaterials.key(m)));
                return waiting(e.missing());
            }
        }
        var status=service.jobs().status(state.citizenId());
        if (status.startsWith("Нуж") || status.startsWith("Нет ")) return status;
        var tag=switch(kind) {
            case GUARD_TOWER, BARRACKS, BARRACKS_TOWER, GATEHOUSE, COMBAT_ACADEMY -> ItemTags.SWORDS;
            case LUMBERJACK -> ItemTags.AXES;
            case MINER, QUARRY -> ItemTags.PICKAXES;
            case FARMER, PLANTATION -> ItemTags.HOES;
            default -> null;
        };
        if (tag==null) return "";
        if (!citizen.getMainHandItem().is(tag) && citizen.inventory().getItems().stream().noneMatch(s->s.is(tag))) {
            if (tag==ItemTags.PICKAXES) return "Нужна кирка";
            if (tag==ItemTags.AXES) return "Нужен топор";
            if (tag==ItemTags.HOES) return "Нужна мотыга";
            return "Нужен меч";
        }
        if (tag==ItemTags.SWORDS && kind!=ColonyBlockKind.COMBAT_ACADEMY) {
            if (citizen.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) return "Нужен нагрудник";
            if (citizen.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return "Нужен шлем";
            if (citizen.getItemBySlot(EquipmentSlot.LEGS).isEmpty()) return "Нужны поножи";
            if (citizen.getItemBySlot(EquipmentSlot.FEET).isEmpty()) return "Нужны ботинки";
        }
        return "";
    }
}

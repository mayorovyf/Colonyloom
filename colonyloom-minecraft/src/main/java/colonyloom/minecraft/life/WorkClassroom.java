package colonyloom.minecraft.life;

import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.List;
import colonyloom.core.life.state.LifeState;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.entity.ResidentChildEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

final class WorkClassroom extends WorkRole {
    @Override String activity() { return LifeIds.teen_pro_YT_WORK_POST; }
    static Skill subject(ColonyBlockKind kind) {
        return switch (kind) {
            case SCHOOL -> Skill.CRAFTING;
            case LIBRARY -> Skill.TEACHING;
            default -> Skill.ATHLETICS;
        };
    }
    static int limit(int tier) { return Math.min(20,4*tier); }
    @Override void describe(ColonyBlockKind k,List<Line> lines) {
        String who=switch (k) {
            case SCHOOL -> "Детям поблизости — ремесло";
            case UNIVERSITY -> "Рабочий навык до ур. 4 × уровень вуза + 4";
            case INSTITUTE -> "Рабочий навык до ур. 4 × уровень института + 8";
            case LIBRARY -> "Жителям поблизости — преподавание";
            default -> "Взрослым поблизости — атлетика";
        };
        lines.add(new Line(who,k==ColonyBlockKind.ARCHERY?"Стрела за тренировку":
                k==ColonyBlockKind.COMBAT_ACADEMY?"Для упражнений нужен меч":"Лист бумаги за урок",-1));
    }
    @Override void act(WorkContext c) {
        var k=c.post().kind();
        var dest=station(c);
        var reached=c.reach(dest,2.5);
        if (reached==ColonyJobs.Reach.MOVING) {c.busy(RichText.literal("Иду на занятие"));c.pause(10);return;}
        if (reached==ColonyJobs.Reach.FAR || dest.distToCenterSqr(c.body().position())>16) {
            c.idle(RichText.literal("Нет прохода к месту занятий"));return;
        }
        var skill=subject(k);
        boolean degree=k==ColonyBlockKind.UNIVERSITY || k==ColonyBlockKind.INSTITUTE;
        int tier=c.building().tier();
        int cap=limit(tier+(k==ColonyBlockKind.INSTITUTE?2:degree?1:0));
        int lowest=Integer.MAX_VALUE;
        var life=c.service().life();
        LifeState best=null;
        for (var body:c.level().getEntities(c.body(),new AABB(dest).inflate(9,4,9),entity->
                entity.isAlive() && (entity instanceof ResidentChildEntity || entity instanceof CitizenEntity))) {
            LifeState pupil;
            if (body instanceof ResidentChildEntity child && (k==ColonyBlockKind.SCHOOL || k==ColonyBlockKind.LIBRARY))
                pupil=life.state(child.lifeId());
            else if (body instanceof CitizenEntity adult && k!=ColonyBlockKind.SCHOOL
                    && !adult.survival().active() && !c.service().campaign().deployed(body.getUUID()))
                pupil=life.byBody(adult.citizenId());
            else continue;
            if (pupil==null || pupil==c.worker() || !c.worker().colonyId().equals(pupil.colonyId())
                    || !c.body().hasLineOfSight(body)) continue;
            var target=degree?WorkerNeeds.specialty(c.service(),pupil):subject(k);
            if (pupil.level(target)>=cap) continue;
            if (best==null || pupil.xp(target)<lowest) {
                best=pupil;
                lowest=pupil.xp(target);
                skill=target;
            }
        }
        if (best==null) { c.idle(RichText.literal("Жду учеников"));c.pause(100);return; }
        if (k==ColonyBlockKind.COMBAT_ACADEMY) {
            var sword=tool(c,net.minecraft.tags.ItemTags.SWORDS);
            if (sword.isEmpty()) {c.idle(RichText.literal("Нужен меч"));return;}
            wear(sword);
        } else {
            var item=k==ColonyBlockKind.ARCHERY?Items.ARROW:Items.PAPER;
            if (ColonyStock.takeOne(c.stock(),s->s.is(item)).isEmpty()) {
                c.idle(RichText.literal(k==ColonyBlockKind.ARCHERY?"Нужны стрелы":"Нужна бумага"));return;
            }
        }
        best.xp(skill,best.xp(skill)+(degree?tier+1:1)+c.worker().level(Skill.TEACHING)/5);
        life.changed(best.citizenId());
        c.learn(Skill.TEACHING);c.busy(RichText.literal("Обучаю "+best.fullName()+" до ур. "+cap));
        c.swing(dest);c.pause(c.pace(Skill.TEACHING,240));
    }
}

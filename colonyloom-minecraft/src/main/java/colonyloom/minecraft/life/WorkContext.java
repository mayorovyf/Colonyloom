package colonyloom.minecraft.life;

import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.LifeState;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

record WorkContext(ColonyJobs jobs, MinecraftLifeService service, ColonyJobs.Post post, ColonyBlockEntity building, LifeState worker, CitizenEntity body,
                   ColonyJobs.Shift shift, long tick, RandomGenerator random) {
    ServerLevel level() { return post.level(); }

    BlockPos hut() { return building.origin(); }

    BlockPos door() { return post.door(); }

    BlockPos world(int x, int y, int z) { return ColonySites.world(building.origin(), post.turns(), x, y, z); }

    List<Store> own() { return jobs.stores(post.level(), post.chests()); }

    List<Store> depot() { return jobs.depot(post); }

    BlockPos depotDoor() { return jobs.depotDoor(post); }

    List<Store> bag() { return List.of(Store.of(building.basket())); }

    List<Store> stock() {
        List<Store> all = new ArrayList<>(bag());
        all.addAll(own());
        return all;
    }

    int research(int track) {
        int d=Science.branch(post.kind());
        if (d<0) return 0;
        int n=Science.rank(level(),post.colony(),d,track);
        return ResearchTree.active(n,level().isDay(),level().isRaining(),building.tier());
    }

    boolean extraYield() {
        int rank=research(0);
        return rank>0 && random.nextInt(100)<5*rank;
    }

    /** Called once per successful harvest, catch, husbandry action or workshop batch. */
    void produced() {
        service.minds().success(worker,MindDirector.discipline(post.kind()),ColonyBuildings.aptitude(post.kind()));
        int branch=Science.branch(post.kind());
        if (branch<0) return;
        var science=Science.of(level());
        var book=science.book(post.colony());
        int supply=book.supply(branch,level().getGameTime());
        boolean notes=book.rank(branch,4)>0 && book.recordNotes(branch,random.nextInt(100));
        if (notes || supply>0) science.setDirty();
        if (supply>0) collect(ColonyStock.put(own(),new ItemStack(Science.SUPPLIES.get(branch),supply)));
    }

    Reach reach(BlockPos target, double distance) {
        distance+=research(2)*0.2;
        if (!target.equals(shift.goal())) {
            BlockPos goal = target.immutable();
            BlockPos footing = ColonyJobs.footing(level(), goal);
            shift.head(goal, footing == null ? goal : footing.immutable(), tick);
            service.hurry(worker.citizenId());
        }
        double dx = body.getX() - (target.getX() + 0.5D), dy = body.getY() - target.getY(), dz = body.getZ() - (target.getZ() + 0.5D);
        double squared = dx * dx + dy * dy * 0.25D + dz * dz;
        if (squared <= distance * distance) return Reach.HERE;
        long waited = tick - shift.since();
        if (waited >= ColonyJobs.teen_pro_YT_PATIENCE-30*research(4) && squared <= ColonyJobs.teen_pro_YT_FAR * ColonyJobs.teen_pro_YT_FAR) return Reach.HERE;
        return waited >= ColonyJobs.teen_pro_YT_GIVE_UP || waited < 0 ? Reach.FAR : Reach.MOVING;
    }

    double distance(net.minecraft.world.entity.Entity other) { return body.distanceTo(other); }

    void status(String spec) { shift.status(spec); }

    void pause(int ticks) { shift.next(tick + Math.max(1, ticks)); }

    void busy(String spec) {
        shift.status(spec);
        shift.busy();
    }

    void idle(String spec) {
        shift.status(spec);
        shift.idle(tick);
        pause(40-4*research(3));
    }

    void complain(String spec) {
        if (shift.mayComplain(tick)) service.speak(worker.citizenId(), spec);
    }

    void swing(BlockPos at) {
        body.swing(InteractionHand.MAIN_HAND);
        look(at);
    }

    void look(BlockPos at) { body.getLookControl().setLookAt(at.getX() + 0.5D, at.getY() + 0.5D, at.getZ() + 0.5D); }

    void learn(Skill skill) { learn(skill, 1); }

    void learn(Skill skill, int amount) { int bonus=research(1); worker.xp(skill, worker.xp(skill) + Math.max(0, amount) + (bonus>0 && amount>0 && random.nextInt(100)<12*bonus?1:0)); }

    int pace(Skill skill, int base) { base=worker.experience().duration(MindDirector.discipline(post.kind()),base);return Math.max(Math.max(1, base / 2), base - worker.level(skill) * base / 40); }

    void collect(ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemStack rest = ColonyStock.put(bag(), stack);
        if (!rest.isEmpty()) Block.popResource(level(), body.blockPosition(), rest);
    }
}

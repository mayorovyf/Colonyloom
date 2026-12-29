package colonyloom.neoforge.life;

import colonyloom.minecraft.life.ColonySites;
import colonyloom.minecraft.life.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import java.util.Map;
import java.util.List;
import colonyloom.minecraft.life.net.LifePayloads;
import net.minecraft.world.phys.BlockHitResult;
import java.util.WeakHashMap;

final class PlannedBlockItem extends BlockItem {
    private record Preview(ServerLevel level,BlockPos pos,ColonyBlockKind kind,Direction facing,int created,BlockHitResult hit) {
        BlockPos origin() { return ColonySites.planOrigin(pos,facing,kind); }
        boolean matches(ServerPlayer p,BlockPos target,ColonyBlockKind building) {
            return level==p.serverLevel() && pos.equals(target) && kind==building
                    && p.server.getTickCount()-created<2400;
        }
    }
    private static final Map<ServerPlayer,Preview> previews=new WeakHashMap<>();
    private static final Map<ServerPlayer,Preview> confirming=new WeakHashMap<>();
    private final ColonyBlockKind kind;

    PlannedBlockItem(ColonyBlock block) {
        super(block,new Properties());
        kind=block.kind();
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getHand()!=InteractionHand.MAIN_HAND || context.getPlayer()==null
                || !context.getPlayer().getOffhandItem().is(LifeMod.WAND.get())) return super.useOn(context);
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        BlockPos pos=new BlockPlaceContext(context).getClickedPos().immutable();
        Preview accepted=confirming.remove(player);
        if (accepted!=null) {
            if (!accepted.matches(player,pos,kind) || overlaps(accepted)) return InteractionResult.FAIL;
            return place(new BlockPlaceContext(context) {
                @Override public Direction getHorizontalDirection() { return accepted.facing().getOpposite(); }
            });
        }
        Direction front=context.getHorizontalDirection().getOpposite();
        var hit=new BlockHitResult(context.getClickLocation(),context.getClickedFace(),context.getClickedPos(),context.isInside());
        Preview plan=new Preview(player.serverLevel(),pos,kind,player.isShiftKeyDown()?front.getClockWise():front,player.server.getTickCount(),hit);
        previews.put(player,plan);
        menu(player,plan);
        return InteractionResult.CONSUME;
    }

    private static void menu(ServerPlayer player,Preview plan) {
        draw(player,plan);
        boolean blocked=overlaps(plan);
        var meta=new LifePayloads.Line("ui:plan",plan.kind().id()+","+ColonySites.turns(plan.facing())+",1,0",-1);
        LifeNetwork.teen_pro_YT_SYNC.building(player,new LifePayloads.Building(plan.pos().asLong(),
                "#block.colonyloom."+plan.kind().id(),"Разметка",List.of(meta),List.of(
                new LifePayloads.Choice("plan:place","Установить",!blocked)),
                blocked?"#wand.colonyloom.overlap":""));
    }

    static void action(ServerPlayer player,BlockPos pos,String action) {
        Preview plan=previews.get(player);
        if (plan==null || !plan.pos().equals(pos)) return;
        if ("plan:cancel".equals(action)) { previews.remove(player); return; }
        var held=player.getMainHandItem();
        if (!(held.getItem() instanceof PlannedBlockItem item) || !player.isAlive() || player.isSpectator()
                || !player.getOffhandItem().is(LifeMod.WAND.get()) || !plan.matches(player,pos,item.kind)
                || !player.canInteractWithBlock(plan.hit().getBlockPos(),1.0) || !plan.level().isLoaded(pos)
                || !plan.level().mayInteract(player,pos) || !plan.level().mayInteract(player,plan.hit().getBlockPos())
                || !plan.level().getWorldBorder().isWithinBounds(pos)) {
            previews.remove(player);
            player.displayClientMessage(Component.literal("Выберите место заново"),true);
            return;
        }
        if ("plan:left".equals(action) || "plan:right".equals(action)) {
            Direction facing="plan:left".equals(action)?plan.facing().getCounterClockWise():plan.facing().getClockWise();
            var rotated=new Preview(plan.level(),pos,item.kind,facing,player.server.getTickCount(),plan.hit());
            previews.put(player,rotated);
            menu(player,rotated);
        } else if ("plan:place".equals(action)) {
            previews.remove(player);
            if (overlaps(plan) || !player.mayUseItemAt(pos,plan.hit().getDirection(),held)) {
                player.displayClientMessage(Component.literal("Место недоступно"),true);
                return;
            }
            confirming.put(player,plan);
            try {
                player.gameMode.useItemOn(player,plan.level(),held,InteractionHand.MAIN_HAND,plan.hit());
            } finally { confirming.remove(player); }
            if (plan.level().getBlockEntity(pos) instanceof ColonyBlockEntity building && building.colony()!=null
                    && ColonySites.kind(building.getBlockState())==plan.kind()) {
                LifeMod.building(player,pos,plan.kind()==ColonyBlockKind.TOWN_HALL?"project":null);
            } else player.displayClientMessage(Component.literal("Не удалось поставить блок. Проверьте место и права на строительство."),true);
        }
    }

    private static boolean overlaps(Preview plan) {
        var box=ColonySites.box(plan.origin(),ColonySites.turns(plan.facing()),plan.kind().plan(),0);
        for (var other:ColonyBlocks.loaded(plan.level())) {
            if (box.contains(other.getBlockPos())) return true;
            var state=other.getBlockState();
            var kind=ColonySites.kind(state);
            if (kind!=null && box.touches(ColonySites.box(other.origin(),
                    ColonySites.turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)),kind.plan(),0),0)) return true;
        }
        return false;
    }

    static void showPlans(MinecraftServer server) {
        if (previews.isEmpty()) return;
        previews.entrySet().removeIf(entry -> {
            ServerPlayer p=entry.getKey();
            Preview plan=entry.getValue();
            if (p.server!=server || !p.isAlive() || p.isRemoved() || !p.blockPosition().closerThan(plan.pos(),32)
                    || !p.getOffhandItem().is(LifeMod.WAND.get())
                    || !(p.getMainHandItem().getItem() instanceof PlannedBlockItem held)
                    || !plan.matches(p,plan.pos(),held.kind)) return true;
            draw(p,plan);
            return false;
        });
    }

    private static void draw(ServerPlayer player,Preview plan) {
        int turns=ColonySites.turns(plan.facing());
        BlockPos origin=plan.origin();
        boolean blocked=overlaps(plan);
        for (int[] cell:plan.kind().plan().ring()) {
            BlockPos p=ColonySites.world(origin,turns,cell[0],0,cell[1]);
            plan.level().sendParticles(player,blocked?ParticleTypes.FLAME:ParticleTypes.HAPPY_VILLAGER,false,
                    p.getX()+0.5,p.getY()+0.2,p.getZ()+0.5,1,0,0,0,0);
        }
        BlockPos door=ColonySites.world(origin,turns,1,0,1);
        for (int h=0;h<5;h++) plan.level().sendParticles(player,ParticleTypes.END_ROD,false,
                door.getX()+0.5,door.getY()+0.3+h*0.42,door.getZ()+0.5,1,0,0,0,0);
        BlockPos c=plan.pos();
        plan.level().sendParticles(player,ParticleTypes.SOUL_FIRE_FLAME,false,
                c.getX()+0.5,c.getY()+0.5,c.getZ()+0.5,5,0.12,0.15,0.12,0);
    }
}

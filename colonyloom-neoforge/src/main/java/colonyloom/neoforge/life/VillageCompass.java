package colonyloom.neoforge.life;

import colonyloom.minecraft.life.MinecraftLifeService;
import colonyloom.minecraft.life.VillageLocator;
import colonyloom.minecraft.life.VillageLocator.Site;
import colonyloom.minecraft.life.net.LifePayloads.Bearing;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

final class VillageCompass extends Item {
    private static final String MODE="ColonyloomFindRuins";
    private static final String NEAR="ColonyloomNearby";
    VillageCompass() { super(new Properties().stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("compass.colonyloom.creative").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("compass.colonyloom.toggle").withStyle(ChatFormatting.GRAY));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        ItemStack held=player.getItemInHand(hand);
        if (!player.isCreative()) {
            if (!level.isClientSide()) player.displayClientMessage(Component.translatable("compass.colonyloom.creative"),true);
            return InteractionResultHolder.fail(held);
        }
        if (player instanceof ServerPlayer p) {
            var service=LifeMod.service(p.server);
            if (service!=null) {
                var tag=p.getPersistentData();
                if (p.isShiftKeyDown()) tag.putBoolean(MODE,!tag.getBoolean(MODE));
                guide(p,VillageLocator.sites(service,p.serverLevel()),!p.isShiftKeyDown());
                p.getCooldowns().addCooldown(this,8);
            }
        }
        return InteractionResultHolder.sidedSuccess(held,level.isClientSide());
    }

    static void scan(MinecraftLifeService service) {
        for (var level:service.server().getAllLevels()) {
            if (level.players().isEmpty()) continue;
            var sites=VillageLocator.sites(service,level);
            for (var p:level.players()) {
                if (p.isSpectator() || !p.isAlive() || p instanceof net.neoforged.neoforge.common.util.FakePlayer) continue;
                if (p.isCreative() && p.isHolding(LifeMod.COMPASS.get())) guide(p,sites,false);
                var data=p.getPersistentData();
                var seen=new HashSet<Long>();
                for (long key:data.getLongArray(NEAR)) seen.add(key);
                var next=new HashSet<Long>();
                for (Site site:sites) {
                    long distance=site.distance2(p.getBlockX(),p.getBlockZ());
                    long key=net.minecraft.core.BlockPos.asLong(site.x(),site.ruin()?1:0,site.z());
                    if (!VillageLocator.nearby(seen.contains(key),distance)) continue;
                    next.add(key);
                    if (!seen.contains(key)) p.sendSystemMessage(Component.translatable(site.ruin()
                            ?"compass.colonyloom.discovered_ruins":"compass.colonyloom.discovered",
                            site.name(),Math.round(Math.sqrt(distance))).withStyle(site.ruin()?ChatFormatting.GOLD:ChatFormatting.GREEN));
                }
                if (!next.equals(seen)) data.putLongArray(NEAR,next.stream().mapToLong(Long::longValue).toArray());
            }
        }
    }

    private static void guide(ServerPlayer p,List<Site> sites,boolean chat) {
        if (!p.isCreative() || !p.isHolding(LifeMod.COMPASS.get())) return;
        boolean ruins=p.getPersistentData().getBoolean(MODE);
        Site target=VillageLocator.nearest(sites,p.getBlockX(),p.getBlockZ(),ruins);
        PacketDistributor.sendToPlayer(p,target==null?new Bearing(false,0,0):new Bearing(true,target.x(),target.z()));
        Component message;
        if (target==null) message=Component.translatable(ruins?"compass.colonyloom.no_ruins":"compass.colonyloom.none");
        else message=Component.translatable(ruins?"compass.colonyloom.ruins":"compass.colonyloom.target",
                target.name(),Math.round(Math.sqrt(target.distance2(p.getBlockX(),p.getBlockZ()))),target.x(),target.z());
        p.displayClientMessage(message,!chat);
    }
}

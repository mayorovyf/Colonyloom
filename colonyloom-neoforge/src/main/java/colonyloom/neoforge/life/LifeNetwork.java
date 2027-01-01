package colonyloom.neoforge.life;

import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.colony.MemberRank;
import colonyloom.core.life.state.LifeState;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.LifeCards;
import colonyloom.minecraft.life.LifeCitizens;
import colonyloom.minecraft.life.LifeSync;
import colonyloom.minecraft.life.LifeViews;
import colonyloom.minecraft.life.MinecraftLifeService;
import colonyloom.minecraft.life.net.LifePayloads;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

public final class LifeNetwork {
    static final int teen_pro_YT_REQUEST_COOLDOWN = 4;
    static final double teen_pro_YT_REACH = 8.0D;
    static final ThreadLocal<Boolean> teen_pro_YT_FORWARDING = ThreadLocal.withInitial(() -> false);
    private static final Logger teen_pro_YT_LOGGER = LogUtils.getLogger();
    private static volatile boolean teen_pro_YT_clientFailed;
    private static volatile Consumer<CustomPacketPayload> teen_pro_YT_client = payload -> {};
    private static final Map<UUID, Long> teen_pro_YT_requests = new HashMap<>();
    private static final Map<UUID, Long> teen_pro_YT_cards = new HashMap<>();
    private static final Map<UUID, Long> teen_pro_YT_actions = new HashMap<>();

    static final LifeSync teen_pro_YT_SYNC = new LifeSync() {
        @Override
        public void outfit(Entity entity, String outfit) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new LifePayloads.Outfit(entity.getId(), outfit));
        }

        @Override
        public void outfit(ServerPlayer player, Entity entity, String outfit) {
            PacketDistributor.sendToPlayer(player, new LifePayloads.Outfit(entity.getId(), outfit));
        }

        @Override
        public void speech(Entity entity, String spec) {
            PacketDistributor.sendToPlayersTrackingEntity(entity, new LifePayloads.Speech(entity.getId(), spec));
        }

        @Override
        public void view(ServerPlayer player, LifePayloads.View view) {
            PacketDistributor.sendToPlayer(player, view);
        }

        @Override
        public void card(ServerPlayer player, LifePayloads.Card card) {
            PacketDistributor.sendToPlayer(player, card);
        }

        @Override
        public void building(ServerPlayer player, LifePayloads.Building building) {
            PacketDistributor.sendToPlayer(player, building);
        }
    };

    private LifeNetwork() {}

    public static void client(Consumer<CustomPacketPayload> sink) {
        teen_pro_YT_client = sink == null ? payload -> {} : sink;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(LifePayloads.teen_pro_YT_VERSION);
        registrar.playToClient(LifePayloads.Bearing.TYPE,LifePayloads.Bearing.CODEC,LifeNetwork::toClient);
        registrar.playToClient(LifePayloads.Outfit.teen_pro_YT_TYPE, LifePayloads.Outfit.teen_pro_YT_CODEC, LifeNetwork::toClient);
        registrar.playToClient(LifePayloads.Speech.teen_pro_YT_TYPE, LifePayloads.Speech.teen_pro_YT_CODEC, LifeNetwork::toClient);
        registrar.playToClient(LifePayloads.View.teen_pro_YT_TYPE, LifePayloads.View.teen_pro_YT_CODEC, LifeNetwork::toClient);
        registrar.playToServer(LifePayloads.ViewRequest.teen_pro_YT_TYPE, LifePayloads.ViewRequest.teen_pro_YT_CODEC, LifeNetwork::request);
        registrar.playToClient(LifePayloads.Card.teen_pro_YT_TYPE, LifePayloads.Card.teen_pro_YT_CODEC, LifeNetwork::toClient);
        registrar.playToServer(LifePayloads.Timetable.TYPE,LifePayloads.Timetable.CODEC,LifeNetwork::timetable);
        registrar.playToServer(LifePayloads.CardRequest.teen_pro_YT_TYPE, LifePayloads.CardRequest.teen_pro_YT_CODEC, LifeNetwork::cardRequest);
        registrar.playToServer(LifePayloads.Action.teen_pro_YT_TYPE, LifePayloads.Action.teen_pro_YT_CODEC, LifeNetwork::action);
        registrar.playToClient(LifePayloads.Building.teen_pro_YT_TYPE, LifePayloads.Building.teen_pro_YT_CODEC, LifeNetwork::toClient);
        registrar.playToServer(LifePayloads.BuildingAction.teen_pro_YT_TYPE, LifePayloads.BuildingAction.teen_pro_YT_CODEC, LifeNetwork::buildingAction);
    }

    static boolean member(ServerPlayer player, ColonyRuntime colony) {
        return player.hasPermissions(2) || colony != null && colony.rank(player.getUUID()) != null;
    }

    static boolean manager(ServerPlayer player, ColonyRuntime colony) {
        if (colony == null) return false;
        MemberRank rank = colony.rank(player.getUUID());
        return rank == MemberRank.OWNER || rank == MemberRank.MANAGER;
    }

    static void card(ServerPlayer player, MinecraftLifeService service, UUID lifeId, Entity entity) {
        LifeState state = service.life().state(lifeId);
        if (state == null) return;
        ColonyRuntime colony = service.colony(state.colonyId());
        if (!member(player, colony)) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.life.no_access"));
            return;
        }
        boolean inventory = entity instanceof CitizenEntity && manager(player, colony);
        LifePayloads.Card card = LifeCards.card(service, lifeId, entity == null ? -1 : entity.getId(), inventory,player.getUUID(),manager(player,colony));
        if (card != null) teen_pro_YT_SYNC.card(player, card);
    }

    private static boolean throttled(ServerPlayer player, Map<UUID, Long> seen) {
        long now = player.server.getTickCount();
        Long last = seen.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < teen_pro_YT_REQUEST_COOLDOWN) return true;
        seen.put(player.getUUID(), now);
        return false;
    }

    private static void timetable(LifePayloads.Timetable request,IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || throttled(player,teen_pro_YT_actions)) return;
        var service=LifeMod.service(player.server);
        if (service==null || !service.active()) return;
        var state=service.life().state(request.lifeId());
        if (state==null || state.deceased() || !state.stage(service.life().settings().ticksPerYear()).mayWork()) return;
        var colony=service.registry().colony(state.colonyId());
        if (colony==null || !colony.available() || !manager(player,colony)) return;
        if (state.timetable().equals(request.previous())) {
            state.timetable(request.next());
            service.life().changed(state.citizenId());
            service.reschedule(state);
        } else player.sendSystemMessage(Component.literal("Расписание уже изменили. Показана текущая версия."));
        card(player,service,state.citizenId(),service.entity(state.citizenId()));
    }

    private static void cardRequest(LifePayloads.CardRequest request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || throttled(player, teen_pro_YT_cards)) return;
        MinecraftLifeService service = LifeMod.service(player.server);
        if (service == null) return;
        try {
            card(player, service, request.lifeId(), service.entity(request.lifeId()));
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom citizen card could not be built", failure);
        }
    }

    private static void buildingAction(LifePayloads.BuildingAction action, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || throttled(player, teen_pro_YT_actions)) return;
        if (action.id().startsWith("plan:")) PlannedBlockItem.action(player,BlockPos.of(action.pos()),action.id());
        else LifeMod.building(player, BlockPos.of(action.pos()), action.id());
    }

    private static void action(LifePayloads.Action action, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || throttled(player, teen_pro_YT_actions)) return;
        try {
            if (action.kind() == LifePayloads.Action.teen_pro_YT_MANAGE) {
                if (action.colony() == null) return;
                List<String> answer = LifeCitizens.run(player.server, player.createCommandSourceStack(), "colonyloom ui " + action.colony());
                if (!answer.contains("UI_OPENED")) for (String line : answer) player.sendSystemMessage(Component.literal(line));
                return;
            }
            Entity target = player.serverLevel().getEntity(action.entityId());
            if (!(target instanceof CitizenEntity citizen) || citizen.distanceTo(player) > teen_pro_YT_REACH) return;
            PlayerInteractEvent.EntityInteract forwarded = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, citizen);
            teen_pro_YT_FORWARDING.set(true);
            try {
                NeoForge.EVENT_BUS.post(forwarded);
            } finally {
                teen_pro_YT_FORWARDING.set(false);
            }
            if (!forwarded.isCanceled()) player.sendSystemMessage(Component.translatable("screen.colonyloom.card.no_inventory"));
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom citizen action failed", failure);
        }
    }

    private static void toClient(CustomPacketPayload payload, IPayloadContext context) {
        try {
            teen_pro_YT_client.accept(payload);
        } catch (RuntimeException | LinkageError failure) {
            if (!teen_pro_YT_clientFailed) teen_pro_YT_LOGGER.error("Colonyloom life could not show {}; later failures are not logged", payload.getClass().getSimpleName(), failure);
            teen_pro_YT_clientFailed = true;
        }
    }

    private static void request(LifePayloads.ViewRequest request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || throttled(player, teen_pro_YT_requests)) return;
        MinecraftLifeService service = LifeMod.service(player.server);
        LifePayloads.View view;
        try {
            view = service == null ? LifeViews.empty(request.colony(), "", "screen.colonyloom.life.disabled") : service.view(player, request.colony(), request.tab(), request.page());
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom life page could not be built for {}", player.getGameProfile().getName(), failure);
            view = LifeViews.empty("screen.colonyloom.life.empty");
        }
        context.reply(view);
    }

    static void forget(UUID player) {
        teen_pro_YT_requests.remove(player);
        teen_pro_YT_cards.remove(player);
        teen_pro_YT_actions.remove(player);
    }

    static void clear() {
        teen_pro_YT_requests.clear();
        teen_pro_YT_cards.clear();
        teen_pro_YT_actions.clear();
    }
}

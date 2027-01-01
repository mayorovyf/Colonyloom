package colonyloom.neoforge.life;

import colonyloom.core.colony.ColonyRegistry;
import colonyloom.core.life.content.LifeContent;
import colonyloom.core.outfit.OutfitCatalog;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.ColonyBuildings;
import colonyloom.minecraft.life.ColonyFounding;
import colonyloom.minecraft.life.ColonyHall;
import colonyloom.minecraft.life.LifeContentLoader;
import colonyloom.minecraft.life.MinecraftLifeService;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.block.ConstructionTapeBlock;
import colonyloom.minecraft.life.entity.ResidentChildEntity;
import colonyloom.minecraft.life.net.LifePayloads;
import colonyloom.minecraft.runtime.MinecraftServerRuntime;
import colonyloom.neoforge.ConstructionExecutorEvent;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(LifeMod.teen_pro_YT_MOD_ID)
public final class LifeMod {
    public static final String teen_pro_YT_MOD_ID = "colonyloom";
    static final int teen_pro_YT_SETTINGS_INTERVAL = 20;
    static final int teen_pro_YT_FAILURE_LIMIT = 3;
    static final int teen_pro_YT_EVENT_FAILURE_LIMIT = 8;
    private static final Logger teen_pro_YT_LOGGER = LogUtils.getLogger();
    private static final DeferredRegister<EntityType<?>> teen_pro_YT_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, teen_pro_YT_MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<ResidentChildEntity>> teen_pro_YT_CHILD = teen_pro_YT_TYPES.register(ResidentChildEntity.teen_pro_YT_ID,
            () -> EntityType.Builder.<ResidentChildEntity>of(ResidentChildEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).clientTrackingRange(8).build(teen_pro_YT_MOD_ID + ":" + ResidentChildEntity.teen_pro_YT_ID));
    private static final DeferredRegister<Block> teen_pro_YT_BLOCKS = DeferredRegister.create(Registries.BLOCK, teen_pro_YT_MOD_ID);
    private static final DeferredRegister<Item> teen_pro_YT_ITEMS = DeferredRegister.create(Registries.ITEM, teen_pro_YT_MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> teen_pro_YT_BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, teen_pro_YT_MOD_ID);
    private static final DeferredRegister<CreativeModeTab> teen_pro_YT_CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, teen_pro_YT_MOD_ID);
    static final DeferredHolder<Item,VillageCompass> COMPASS=teen_pro_YT_ITEMS.register("village_compass",VillageCompass::new);
    static final DeferredHolder<Item,Item> WAND = teen_pro_YT_ITEMS.register("build_wand",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,
                                                      net.minecraft.world.item.TooltipFlag flag) {
                    lines.add(Component.translatable("wand.colonyloom.hands").withStyle(net.minecraft.ChatFormatting.AQUA));
                    lines.add(Component.translatable("wand.colonyloom.keys").withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            });
    public static final Map<ColonyBlockKind, DeferredHolder<Block, ColonyBlock>> teen_pro_YT_COLONY_BLOCKS = new EnumMap<>(ColonyBlockKind.class);
    public static final Map<ColonyBlockKind, DeferredHolder<Item, BlockItem>> teen_pro_YT_COLONY_ITEMS = new EnumMap<>(ColonyBlockKind.class);
    static {
        for (ColonyBlockKind kind : ColonyBlockKind.values()) {
            DeferredHolder<Block, ColonyBlock> block = teen_pro_YT_BLOCKS.register(kind.id(), () -> new ColonyBlock(kind,
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 6.0F).sound(SoundType.WOOD).noOcclusion()));
            teen_pro_YT_COLONY_BLOCKS.put(kind, block);
            teen_pro_YT_COLONY_ITEMS.put(kind, teen_pro_YT_ITEMS.register(kind.id(), () -> new PlannedBlockItem(block.get())));
        }
    }
    public static final DeferredHolder<Block, ConstructionTapeBlock> teen_pro_YT_TAPE = teen_pro_YT_BLOCKS.register("construction_tape", () -> new ConstructionTapeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).noCollission().instabreak().sound(SoundType.WOOL)
                    .pushReaction(PushReaction.DESTROY).replaceable().noOcclusion()));
    static final DeferredHolder<Block,colonyloom.minecraft.life.block.BuilderRig> RIG=teen_pro_YT_BLOCKS.register("builder_rig",
            ()->new colonyloom.minecraft.life.block.BuilderRig(BlockBehaviour.Properties.of().noCollission().instabreak()
                    .noLootTable().noOcclusion().replaceable().sound(SoundType.SCAFFOLDING)));
    static final DeferredHolder<Item,BlockItem> TAPE_ITEM=teen_pro_YT_ITEMS.register("construction_tape",
            ()->new BlockItem(teen_pro_YT_TAPE.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ColonyBlockEntity>> teen_pro_YT_COLONY_ENTITY = teen_pro_YT_BLOCK_ENTITIES.register("colony_block",
            () -> BlockEntityType.Builder.of(ColonyBlockEntity::new, teen_pro_YT_COLONY_BLOCKS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> teen_pro_YT_TAB = teen_pro_YT_CREATIVE_TABS.register("colony", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.colonyloom.colony"))
            .icon(() -> new ItemStack(teen_pro_YT_COLONY_ITEMS.get(ColonyBlockKind.TOWN_HALL).get()))
            .displayItems((parameters, output) -> { output.accept(WAND.get()); output.accept(TAPE_ITEM.get()); output.accept(COMPASS.get()); for (DeferredHolder<Item, BlockItem> item : teen_pro_YT_COLONY_ITEMS.values()) output.accept(item.get()); })
            .build());
    private static final Map<MinecraftServer, MinecraftServerRuntime> teen_pro_YT_RUNTIMES = new IdentityHashMap<>();
    private static final Map<MinecraftServer, MinecraftLifeService> teen_pro_YT_SERVICES = new IdentityHashMap<>();
    private static final Map<MinecraftServer, Integer> teen_pro_YT_FAILURES = new IdentityHashMap<>();
    private static final Map<MinecraftServer, Integer> teen_pro_YT_EVENT_FAILURES = new IdentityHashMap<>();
    private static OutfitCatalog teen_pro_YT_outfits;

    public LifeMod(IEventBus modBus, ModContainer container) {
        teen_pro_YT_TYPES.register(modBus);
        teen_pro_YT_BLOCKS.register(modBus);
        teen_pro_YT_ITEMS.register(modBus);
        teen_pro_YT_BLOCK_ENTITIES.register(modBus);
        teen_pro_YT_CREATIVE_TABS.register(modBus);
        ColonyBlocks.install(teen_pro_YT_COLONY_ENTITY::get);
        Map<ColonyBlockKind, Supplier<? extends Block>> blocks = new EnumMap<>(ColonyBlockKind.class);
        teen_pro_YT_COLONY_BLOCKS.forEach((kind, block) -> blocks.put(kind, block::get));
        ColonyBlocks.rig=RIG::get;
        ColonyBlocks.install(teen_pro_YT_TAPE::get, blocks);
        ColonyBlocks.hooks(new ColonyBlocks.Hooks() {
            @Override public void used(ServerLevel level, BlockPos pos, ServerPlayer player, ColonyBlockKind kind) { building(player, pos, null); }

            @Override public void removed(ServerLevel level, BlockPos pos, ColonyBlockKind kind, ColonyBlockEntity entity) {
                guarded(level.getServer(), "building removal", service -> service.sites().removed(level, entity));
            }
        });
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(teen_pro_YT_CHILD.get(), ResidentChildEntity.attributes().build()));
        modBus.addListener(LifeNetwork::register);
        container.registerConfig(ModConfig.Type.SERVER, LifeConfig.teen_pro_YT_SPEC, LifeConfig.teen_pro_YT_FILE);
        NeoForge.EVENT_BUS.addListener((ConstructionExecutorEvent event) -> runtime(event.server(), event.runtime()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, LifeMod::tick);
        NeoForge.EVENT_BUS.addListener(LifeMod::save);
        NeoForge.EVENT_BUS.addListener((LevelEvent.CreateSpawnPosition event) -> {
            if (event.getLevel() instanceof ServerLevel level && level.dimension()==Level.OVERWORLD
                    && !disabled(level.getServer())) MinecraftLifeService.newWorld(level);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) -> {
            var server=event.getServer();
            if (start(server)!=null) guarded(server,"first village",MinecraftLifeService::firstVillage);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> {
            if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
            var chunk = event.getChunk().getPos();
            level.getServer().execute(()->MinecraftLifeService.generated(level,chunk.x,chunk.z));
            if (Math.floorMod(chunk.x,6)==0 && Math.floorMod(chunk.z,6)==0) {
                var sim=service(level.getServer());
                if (sim!=null && sim.active()) sim.ruinLand(chunk.getMiddleBlockX(),chunk.getMiddleBlockZ());
                return;
            }
            if (Math.floorMod(chunk.x, 10) != 3 || Math.floorMod(chunk.z, 10) != 3) return;
            level.getServer().execute(() -> MinecraftLifeService.newLand(level,chunk.getMinBlockX(),chunk.getMinBlockZ()));
        });
        NeoForge.EVENT_BUS.addListener(LifeMod::stopped);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, LifeMod::joined);
        NeoForge.EVENT_BUS.addListener(LifeMod::left);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LifeMod::died);
        NeoForge.EVENT_BUS.addListener(LifeMod::injured);
        NeoForge.EVENT_BUS.addListener(LifeMod::tracking);
        NeoForge.EVENT_BUS.addListener(LifeMod::loggedOut);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, LifeMod::interact);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LifeMod::placed);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, (RegisterCommandsEvent event) -> LifeCommands.register(event.getDispatcher()));
    }

    public static synchronized MinecraftLifeService service(MinecraftServer server) {
        return server == null ? null : teen_pro_YT_SERVICES.get(server);
    }

    static boolean disabled(MinecraftServer server) {
        if (Boolean.getBoolean("colonyloom.life.force")) return false;
        if (server instanceof GameTestServer) return true;
        for (String key : System.getProperties().stringPropertyNames()) if (key.startsWith("colonyloom.test")) return true;
        return false;
    }

    public static synchronized OutfitCatalog outfits() {
        if (teen_pro_YT_outfits == null) {
            try {
                teen_pro_YT_outfits = OutfitCatalog.load(path -> LifeMod.class.getResourceAsStream("/" + OutfitCatalog.teen_pro_YT_ROOT + path));
            } catch (IOException | RuntimeException failure) {
                teen_pro_YT_LOGGER.error("Colonyloom outfits could not be read; residents keep their plain look", failure);
                teen_pro_YT_outfits = OutfitCatalog.teen_pro_YT_EMPTY;
            }
        }
        return teen_pro_YT_outfits;
    }

    private static synchronized void runtime(MinecraftServer server, MinecraftServerRuntime runtime) {
        teen_pro_YT_RUNTIMES.put(server, runtime);
    }

    private static synchronized MinecraftLifeService start(MinecraftServer server) {
        MinecraftLifeService service = teen_pro_YT_SERVICES.get(server);
        if (service != null) return service;
        if (teen_pro_YT_FAILURES.getOrDefault(server, 0) >= teen_pro_YT_FAILURE_LIMIT || disabled(server)) return null;
        MinecraftServerRuntime runtime = teen_pro_YT_RUNTIMES.get(server);
        if (runtime == null) return null;
        try {
            LifeContent content = LifeContentLoader.load();
            service = new MinecraftLifeService(server, runtime, teen_pro_YT_CHILD::get, LifeNetwork.teen_pro_YT_SYNC, content, LifeConfig.snapshot(), outfits());
            teen_pro_YT_SERVICES.put(server, service);
            service.sites().settings(LifeConfig.construction());
            for (ServerLevel level : server.getAllLevels()) {
                List<Entity> loaded = new ArrayList<>();
                level.getAllEntities().forEach(loaded::add);
                for (Entity entity : loaded) service.joined(entity);
            }
            return service;
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_SERVICES.remove(server);
            teen_pro_YT_FAILURES.put(server, teen_pro_YT_FAILURE_LIMIT);
            teen_pro_YT_LOGGER.error("Colonyloom life simulation could not start; colonies keep working without it", failure);
            return null;
        }
    }

    private static void pause(MinecraftServer server, MinecraftLifeService service) {
        teen_pro_YT_LOGGER.error("Colonyloom life simulation is paused until the world is reopened; colonies keep working");
        try {
            service.save();
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom life state could not be saved while pausing", failure);
        }
        synchronized (LifeMod.class) {
            teen_pro_YT_SERVICES.remove(server);
            teen_pro_YT_FAILURES.put(server, teen_pro_YT_FAILURE_LIMIT);
        }
    }

    private static void guarded(MinecraftServer server, String what, Consumer<MinecraftLifeService> action) {
        MinecraftLifeService service = service(server);
        if (service == null) return;
        try {
            action.accept(service);
        } catch (RuntimeException | LinkageError failure) {
            int failures;
            synchronized (LifeMod.class) { failures = teen_pro_YT_EVENT_FAILURES.merge(server, 1, Integer::sum); }
            teen_pro_YT_LOGGER.error("Colonyloom life {} failed ({} of {})", what, failures, teen_pro_YT_EVENT_FAILURE_LIMIT, failure);
            if (failures >= teen_pro_YT_EVENT_FAILURE_LIMIT) pause(server, service);
        }
    }

    private static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        MinecraftLifeService service = start(server);
        if (service == null) return;
        try {
            if (server.getTickCount() % teen_pro_YT_SETTINGS_INTERVAL == 0) {
                service.settings(LifeConfig.snapshot());
                service.sites().settings(LifeConfig.construction());
            }
            service.tick();
            if (server.getTickCount()%20==0) VillageCompass.scan(service);
            if (server.getTickCount()%10==0) PlannedBlockItem.showPlans(server);
            synchronized (LifeMod.class) { teen_pro_YT_FAILURES.remove(server); }
        } catch (RuntimeException | LinkageError failure) {
            int failures;
            synchronized (LifeMod.class) { failures = teen_pro_YT_FAILURES.merge(server, 1, Integer::sum); }
            teen_pro_YT_LOGGER.error("Colonyloom life tick failed ({} of {})", failures, teen_pro_YT_FAILURE_LIMIT, failure);
            if (failures >= teen_pro_YT_FAILURE_LIMIT) pause(server, service);
        }
    }

    private static void save(LevelEvent.Save event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        guarded(level.getServer(), "save", MinecraftLifeService::save);
    }

    private static void stopped(ServerStoppedEvent event) {
        synchronized (LifeMod.class) {
            var stopped=teen_pro_YT_SERVICES.remove(event.getServer());
            if (stopped!=null) stopped.stopPlanning();
            teen_pro_YT_RUNTIMES.remove(event.getServer());
            teen_pro_YT_FAILURES.remove(event.getServer());
            teen_pro_YT_EVENT_FAILURES.remove(event.getServer());
        }
        LifeNetwork.clear();
    }

    private static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        guarded(level.getServer(), "entity join", service -> service.joined(event.getEntity()));
    }

    private static void left(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        guarded(level.getServer(), "entity leave", service -> service.left(event.getEntity()));
    }

    private static void died(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        guarded(level.getServer(), "death", service -> service.died(event.getEntity(), event.getSource()));
    }

    private static void injured(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0F || !(event.getEntity().level() instanceof ServerLevel level)) return;
        guarded(level.getServer(), "injury", service -> service.injured(event.getEntity(), event.getSource()));
    }

    private static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        guarded(player.server, "tracking", service -> service.tracking(player, event.getTarget()));
    }

    private static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LifeNetwork.forget(event.getEntity().getUUID());
    }

    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (LifeNetwork.teen_pro_YT_FORWARDING.get()) return;
        Entity target = event.getTarget();
        boolean child = target instanceof ResidentChildEntity;
        if (!child && !(target instanceof CitizenEntity)) return;
        boolean main = event.getHand() == InteractionHand.MAIN_HAND;
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            if (main) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }
        MinecraftLifeService service = service(player.server);
        UUID lifeId = service == null || !service.active() ? null : service.lifeOf(target);
        if (lifeId == null && !child) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (main && lifeId != null) guarded(player.server, "citizen card", running -> LifeNetwork.card(player, running, lifeId, target));
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getPlacedBlock().getBlock() instanceof ColonyBlock block) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        if (level.getBlockEntity(event.getPos()) instanceof ColonyBlockEntity entity)
            entity.anchor(colonyloom.minecraft.life.ColonySites.planOrigin(event.getPos(),
                    event.getPlacedBlock().getValue(ColonyBlock.teen_pro_YT_FACING),block.kind()));
        boolean accepted = block.kind() == ColonyBlockKind.TOWN_HALL ? hallPlaced(level, event.getPos(), player, held(player, block)) : hutPlaced(level, event.getPos(), player, block.kind());
        if (accepted) return;
        event.setCanceled(true);
        player.inventoryMenu.sendAllDataToRemote();
    }

    private static ItemStack held(ServerPlayer player, ColonyBlock block) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof BlockItem item && item.getBlock() == block) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static ColonyRegistry registry(MinecraftServer server) {
        MinecraftServerRuntime runtime;
        synchronized (LifeMod.class) { runtime = teen_pro_YT_RUNTIMES.get(server); }
        return runtime == null ? null : runtime.core().registry();
    }

    private static ColonyBuildings.Context buildings(MinecraftServer server) {
        ColonyRegistry registry = registry(server);
        return registry == null ? null : new ColonyBuildings.Context(server, registry, service(server), LifeConfig.colony());
    }

    private static boolean hutPlaced(ServerLevel level, BlockPos pos, ServerPlayer player, ColonyBlockKind kind) {
        ColonyBuildings.Context context = buildings(level.getServer());
        if (context == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
            return false;
        }
        try {
            return ColonyBuildings.placed(context, level, pos, player, kind);
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom building could not be placed at {}", pos, failure);
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
            return false;
        }
    }

    static void building(ServerPlayer player, BlockPos pos, String action) {
        ColonyBuildings.Context context = buildings(player.server);
        if (context == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
            return;
        }
        try {
            ServerLevel level = player.serverLevel();
            boolean hall = level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof ColonyBlock block && block.kind() == ColonyBlockKind.TOWN_HALL;
            LifePayloads.Building view = hall ? action == null ? ColonyHall.open(context, level, pos, player) : ColonyHall.act(context, level, pos, player, action)
                    : action == null ? ColonyBuildings.open(context, level, pos, player) : ColonyBuildings.act(context, level, pos, player, action);
            if (view != null) LifeNetwork.teen_pro_YT_SYNC.building(player, view);
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom building window failed at {}", pos, failure);
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
        }
    }

    private static boolean hallPlaced(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        ColonyRegistry registry = registry(level.getServer());
        if (registry == null) {
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
            return false;
        }
        try {
            return ColonyFounding.placed(level.getServer(), registry, level, pos, player, stack, LifeConfig.colony());
        } catch (RuntimeException | LinkageError failure) {
            teen_pro_YT_LOGGER.error("Colonyloom town hall could not found a colony at {}", pos, failure);
            player.sendSystemMessage(Component.translatable("screen.colonyloom.hall.unavailable"));
            return false;
        }
    }
}

package colonyloom.minecraft.life.block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class ColonyBlockEntity extends BlockEntity {
    public static final int teen_pro_YT_IDLE = 0, teen_pro_YT_BUILDING = 1, teen_pro_YT_DONE = 2;
    static final String teen_pro_YT_COLONY = "ColonyloomColony";
    static final String teen_pro_YT_WORKSHOP = "ColonyloomWorkshop";
    static final String teen_pro_YT_STAGE = "ColonyloomStage";
    static final String teen_pro_YT_PROGRESS = "ColonyloomProgress";
    static final String teen_pro_YT_ORDERED = "ColonyloomOrdered";
    static final String teen_pro_YT_MAYOR = "ColonyloomMayor";
    static final String teen_pro_YT_CHOSEN = "ColonyloomChosen";
    static final String teen_pro_YT_BASKET_TAG = "ColonyloomBasket";
    public static final int teen_pro_YT_BASKET = 9;
    static final int teen_pro_YT_CHOICES = 32;
    static final int teen_pro_YT_ITEM_ID = 128;

    private UUID teen_pro_YT_colony, teen_pro_YT_workshop, teen_pro_YT_mayor;
    private int teen_pro_YT_stage, teen_pro_YT_progress;
    private long teen_pro_YT_ordered;
    private final Map<String, String> teen_pro_YT_chosen = new HashMap<>();
    private String teen_pro_YT_missing;
    private int teen_pro_YT_skipped, teen_pro_YT_waited;
    private final SimpleContainer teen_pro_YT_basket = new SimpleContainer(teen_pro_YT_BASKET);

    public ColonyBlockEntity(BlockPos pos, BlockState state) {
        super(ColonyBlocks.entityType(), pos, state);
        teen_pro_YT_basket.addListener(container -> setChanged());
    }

    private int tier = 1, knowledge, upgradeIron;
    private boolean paused;
    private boolean excavation;
    public boolean excavation() { return excavation; }
    public void excavation(boolean value) { excavation=value;setChanged(); }
    private int priority=5;
    private long orderRevision;
    private final java.util.Set<UUID> staff=new java.util.LinkedHashSet<>();
    private final Map<Integer,Integer> recipeTargets=new HashMap<>();
    private int preferredRecipe=-1;
    public boolean paused() { return paused; }
    public int priority() { return priority; }
    public long orderRevision() { return orderRevision; }
    public void queue(int value,boolean hold) {
        priority=Math.clamp(value,0,10);
        paused=hold;
        orderRevision++;
        setChanged();
    }
    public boolean canAssign(UUID id) { return staff.size()<64 || staff.contains(id); }
    public java.util.Set<UUID> staff() { return java.util.Set.copyOf(staff); }
    public boolean pinned(UUID id) { return staff.contains(id); }
    public boolean assign(UUID id,boolean assign) {
        boolean changed=assign ? staff.size()<64 && staff.add(id) : staff.remove(id);
        if (changed) setChanged();
        return staff.contains(id);
    }
    public int recipeTarget(int recipe,int fallback) { return recipeTargets.getOrDefault(recipe,fallback); }
    public int preferredRecipe() { return preferredRecipe; }
    public void production(int recipe,int target,boolean first) {
        if (recipe<0 || recipe>=512 || target<0 || target>256) return;
        recipeTargets.put(recipe,target);
        if (first) preferredRecipe=recipe;
        else if (preferredRecipe==recipe) preferredRecipe=-1;
        setChanged();
    }
    private boolean repair;
    public boolean repairing() { return repair && !upgrading() && stage()==teen_pro_YT_BUILDING; }
    public boolean upgrading() { return upgradeIron>0 && tier<5 && stage()==teen_pro_YT_BUILDING; }
    public int upgradeIron() { return upgradeIron; }
    public void upgradeIron(int cost) { upgradeIron=Math.clamp(cost,0,16); setChanged(); }
    private long arrival, study;
    private UUID enemy, warOwner;
    private boolean attacking;
    private long deadline, safeUntil;
    private int occupation;
    public UUID enemy() { return enemy; }
    public UUID warOwner() { return warOwner; }
    public boolean attacking() { return attacking; }
    public int occupation() { return occupation; }
    public long deadline() { return deadline; }
    public long safeUntil() { return safeUntil; }
    public void occupation(int value) { occupation = value; setChanged(); }
    public void campaign(UUID target, UUID owner, boolean attack, long end) {
        enemy = target;
        warOwner = owner;
        attacking = attack;
        deadline = end;
        occupation(0);
    }
    public void peace(long until) {
        safeUntil = until;
        campaign(null,null,false,0);
    }
    private SimpleContainer provisions;
    public SimpleContainer provisions() { return provisions; }
    public SimpleContainer caravan() {
        if (provisions == null) {
            provisions = new SimpleContainer(192);
            provisions.addListener(c -> setChanged());
        }
        return provisions;
    }
    public int tier() { return tier; }
    public void improve() { tier = Math.min(5, tier + 1); setChanged(); }
    public int knowledge() { return knowledge; }
    public long study() { return study; }
    public void discover(long next) { knowledge = Math.min(3, knowledge + 1); study = next; setChanged(); }
    public long arrival() { return arrival; }
    public void arrived(long next) { arrival = next; setChanged(); }

    public SimpleContainer basket() { return teen_pro_YT_basket; }

    private BlockPos planOrigin;
    public BlockPos origin() { return planOrigin==null ? getBlockPos() : planOrigin; }
    public void anchor(BlockPos origin) {
        if (planOrigin!=null || stage()!=teen_pro_YT_IDLE) return;
        planOrigin=origin.immutable();
        setChanged();
    }

    public UUID colony() { return teen_pro_YT_colony; }

    public void colony(UUID colony) {
        teen_pro_YT_colony = colony;
        setChanged();
    }

    public UUID workshop() { return teen_pro_YT_workshop; }

    public void workshop(UUID workshop) {
        teen_pro_YT_workshop = workshop;
        setChanged();
    }

    public UUID mayor() { return teen_pro_YT_mayor; }

    public void mayor(UUID mayor) {
        teen_pro_YT_mayor = mayor;
        setChanged();
    }

    public int stage() { return teen_pro_YT_stage; }

    public int progress() { return teen_pro_YT_progress; }

    public long ordered() { return teen_pro_YT_ordered; }

    public void order(long gameTime) {
        repair=stage()==teen_pro_YT_DONE;
        teen_pro_YT_stage = teen_pro_YT_BUILDING;
        teen_pro_YT_progress = 0;
        teen_pro_YT_ordered = Math.max(0, gameTime);
        queue(5,false);
        teen_pro_YT_missing = null;
        teen_pro_YT_skipped = 0;
        setChanged();
    }

    public void stage(int stage) {
        teen_pro_YT_stage = stage < teen_pro_YT_IDLE || stage > teen_pro_YT_DONE ? teen_pro_YT_IDLE : stage;
        teen_pro_YT_missing = null;
        setChanged();
    }

    public void progress(int progress) {
        teen_pro_YT_progress = Math.max(0, progress);
        setChanged();
    }

    public String chosen(String material) { return teen_pro_YT_chosen.get(material); }

    public void chosen(String material, String item) {
        if (material == null || item == null || item.length() > teen_pro_YT_ITEM_ID || item.equals(teen_pro_YT_chosen.get(material))) return;
        if (teen_pro_YT_chosen.size() >= teen_pro_YT_CHOICES && !teen_pro_YT_chosen.containsKey(material)) return;
        teen_pro_YT_chosen.put(material, item);
        setChanged();
    }

    public String missing() { return teen_pro_YT_missing; }

    public void missing(String material) { teen_pro_YT_missing = material; }

    public int skipped() { return teen_pro_YT_skipped; }

    public void skip() {
        teen_pro_YT_skipped++;
        teen_pro_YT_waited = 0;
    }

    public boolean patient(int patience) { return ++teen_pro_YT_waited <= patience; }

    public void rested() { teen_pro_YT_waited = 0; }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        ColonyBlocks.track(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        ColonyBlocks.forget(level, worldPosition);
        super.setRemoved();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        ColonyBlocks.track(level, worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (planOrigin!=null) tag.putLong("PlanOrigin",planOrigin.asLong());
        tag.putBoolean("Repair",repairing());
        tag.putBoolean("Excavation",excavation);
        tag.putBoolean("Paused",paused);
        tag.putInt("OrderPriority",priority);
        tag.putLong("OrderRevision",orderRevision);
        tag.putInt("FirstRecipe",preferredRecipe);
        tag.putIntArray("RecipeLimits",recipeTargets.entrySet().stream().mapToInt(e->e.getKey()*512+e.getValue()).toArray());
        var staffTags=new net.minecraft.nbt.ListTag();
        for (var id:staff) staffTags.add(net.minecraft.nbt.NbtUtils.createUUID(id));
        tag.put("Staff",staffTags);
        tag.putInt("Development", tier);
        tag.putInt("UpgradeIron",upgradeIron);
        tag.putInt("Knowledge", knowledge);
        tag.putLong("Study", study);
        tag.putLong("PeaceUntil", safeUntil);
        if (enemy != null && warOwner != null) {
            tag.putUUID("Opponent", enemy);
            tag.putUUID("WarOwner", warOwner);
            tag.putBoolean("Offensive", attacking);
            tag.putLong("CampaignEnd", deadline);
            tag.putInt("Occupation", occupation);
        }
        tag.putLong("Arrival", arrival);
        if (provisions != null) {
            CompoundTag stock = new CompoundTag();
            ContainerHelper.saveAllItems(stock, provisions.getItems(), registries);
            tag.put("Caravan", stock);
        }
        if (teen_pro_YT_colony != null) tag.putUUID(teen_pro_YT_COLONY, teen_pro_YT_colony);
        if (teen_pro_YT_workshop != null) tag.putUUID(teen_pro_YT_WORKSHOP, teen_pro_YT_workshop);
        if (teen_pro_YT_mayor != null) tag.putUUID(teen_pro_YT_MAYOR, teen_pro_YT_mayor);
        if (teen_pro_YT_stage != teen_pro_YT_IDLE) {
            tag.putInt(teen_pro_YT_STAGE, teen_pro_YT_stage);
            tag.putInt(teen_pro_YT_PROGRESS, teen_pro_YT_progress);
            tag.putLong(teen_pro_YT_ORDERED, teen_pro_YT_ordered);
        }
        if (!teen_pro_YT_chosen.isEmpty()) {
            CompoundTag chosen = new CompoundTag();
            teen_pro_YT_chosen.forEach(chosen::putString);
            tag.put(teen_pro_YT_CHOSEN, chosen);
        }
        if (!teen_pro_YT_basket.isEmpty()) {
            CompoundTag basket = new CompoundTag();
            ContainerHelper.saveAllItems(basket, teen_pro_YT_basket.getItems(), registries);
            tag.put(teen_pro_YT_BASKET_TAG, basket);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        planOrigin=tag.contains("PlanOrigin") ? BlockPos.of(tag.getLong("PlanOrigin")) : null;
        if (planOrigin!=null && (planOrigin.getY()!=getBlockPos().getY() || !planOrigin.closerThan(getBlockPos(),32))) planOrigin=null;
        repair=tag.getBoolean("Repair");
        excavation=tag.getBoolean("Excavation");
        paused=tag.getBoolean("Paused");
        priority=tag.contains("OrderPriority")?Math.clamp(tag.getInt("OrderPriority"),0,10):5;
        orderRevision=tag.getLong("OrderRevision");
        preferredRecipe=tag.contains("FirstRecipe")?Math.clamp(tag.getInt("FirstRecipe"),-1,511):-1;
        recipeTargets.clear();
        for (int encoded:tag.getIntArray("RecipeLimits"))
            if (encoded>=0 && encoded/512<512 && encoded%512<=256) recipeTargets.put(encoded/512,encoded%512);
        staff.clear();
        for (var member:tag.getList("Staff",net.minecraft.nbt.Tag.TAG_INT_ARRAY)) {
            if (staff.size()>=64) break;
            if (member instanceof net.minecraft.nbt.IntArrayTag a && a.size()==4) staff.add(net.minecraft.nbt.NbtUtils.loadUUID(member));
        }
        tier = Math.clamp(tag.getInt("Development"), 1, 5);
        upgradeIron=Math.clamp(tag.getInt("UpgradeIron"),0,16);
        knowledge = Math.clamp(tag.getInt("Knowledge"), 0, 3);
        study = tag.getLong("Study");
        safeUntil = tag.getLong("PeaceUntil");
        enemy = tag.hasUUID("Opponent") && tag.hasUUID("WarOwner") ? tag.getUUID("Opponent") : null;
        warOwner = enemy == null ? null : tag.getUUID("WarOwner");
        attacking = tag.getBoolean("Offensive");
        deadline = tag.getLong("CampaignEnd");
        occupation = Math.clamp(tag.getInt("Occupation"),0,29);
        arrival = tag.getLong("Arrival");
        provisions = null;
        if (tag.contains("Caravan")) ContainerHelper.loadAllItems(tag.getCompound("Caravan"), caravan().getItems(), registries);
        teen_pro_YT_colony = tag.hasUUID(teen_pro_YT_COLONY) ? tag.getUUID(teen_pro_YT_COLONY) : null;
        teen_pro_YT_workshop = tag.hasUUID(teen_pro_YT_WORKSHOP) ? tag.getUUID(teen_pro_YT_WORKSHOP) : null;
        teen_pro_YT_mayor = tag.hasUUID(teen_pro_YT_MAYOR) ? tag.getUUID(teen_pro_YT_MAYOR) : null;
        int stage = tag.getInt(teen_pro_YT_STAGE);
        teen_pro_YT_stage = stage < teen_pro_YT_IDLE || stage > teen_pro_YT_DONE ? teen_pro_YT_IDLE : stage;
        teen_pro_YT_progress = Math.max(0, tag.getInt(teen_pro_YT_PROGRESS));
        teen_pro_YT_ordered = Math.max(0, tag.getLong(teen_pro_YT_ORDERED));
        teen_pro_YT_chosen.clear();
        CompoundTag chosen = tag.getCompound(teen_pro_YT_CHOSEN);
        for (String key : chosen.getAllKeys()) {
            String item = chosen.getString(key);
            if (teen_pro_YT_chosen.size() < teen_pro_YT_CHOICES && !item.isBlank() && item.length() <= teen_pro_YT_ITEM_ID) teen_pro_YT_chosen.put(key, item);
        }
        NonNullList<ItemStack> items = teen_pro_YT_basket.getItems();
        for (int slot = 0; slot < items.size(); slot++) items.set(slot, ItemStack.EMPTY);
        if (tag.contains(teen_pro_YT_BASKET_TAG)) ContainerHelper.loadAllItems(tag.getCompound(teen_pro_YT_BASKET_TAG), items, registries);
    }
}

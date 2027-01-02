package colonyloom.gametest;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.neoforge.life.LifeMod;
import java.nio.file.*;
import java.util.*;
import colonyloom.minecraft.entity.CitizenInventoryMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(value="colonyloom_tests",dist=Dist.CLIENT)
public final class ObserveVillage {
    private Path root;
    private boolean started,closed;
    private int clock;
    private volatile int age;
    private final boolean equipment=Boolean.getBoolean("colonyloom.outfitTest");
    private int last=-1;
    private CitizenEntity subject;
    private int phase;
    private CitizenEntity followed;
    private int followAngle,furnitureSamples;
    private final Set<UUID> slept=new HashSet<>();
    private int invalidSleep;
    private final boolean night=Boolean.getBoolean("colonyloom.nightTest");
    private static double distance(CitizenEntity citizen) {
        return citizen.getDeltaMovement().horizontalDistanceSqr();
    }
    private void watch(net.minecraft.server.level.ServerPlayer player) {
        if (age<175 || age%5!=0) return;
        var level=player.serverLevel();
        if (followed==null || age%100==0 || !followed.isAlive()) {
            CitizenEntity moving=null;
            for (var e:level.getAllEntities()) if (e instanceof CitizenEntity c && !c.isQuarantined()
                    && c.isAlive() && !c.getNavigation().isDone() && (moving==null || distance(c)>distance(moving))) moving=c;
            if (moving!=null) followed=moving;
        }
        if (followed==null || !followed.isAlive()) return;
        var eyes=followed.getEyePosition();
        for (int i=0;i<12;i++) {
            double angle=(followAngle+i)*Math.PI/6;
            var at=eyes.add(3.9*Math.sin(angle),1.25,3.9*Math.cos(angle));
            var hit=level.clip(new net.minecraft.world.level.ClipContext(eyes,at,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,player));
            if (hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) continue;
            followAngle=(followAngle+i)%12;
            player.teleportTo(level,at.x,at.y-player.getEyeHeight(),at.z,(float)(180-Math.toDegrees(angle)),25);
            break;
        }
    }
    private volatile int gearStart;
    private boolean allow=true;

    private void inventoryClicks(Minecraft mc) {
        if (!(mc.player.containerMenu instanceof CitizenInventoryMenu menu) || mc.gameMode==null || gearStart==0) return;
        mc.options.hideGui=false;
        int time=age-gearStart;
        int first=CitizenInventoryMenu.PLAYER;
        if (phase==0 && time>=50) {
            for (int i=0;i<6;i++) mc.gameMode.handleInventoryMouseClick(menu.containerId,first+i,0,ClickType.QUICK_MOVE,mc.player);
            phase++;
        } else if (phase==1 && time>=140) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId,CitizenInventoryMenu.HAND,0,ClickType.QUICK_MOVE,mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId,first+6,0,ClickType.PICKUP,mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId,CitizenInventoryMenu.HAND,0,ClickType.PICKUP,mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId,CitizenInventoryMenu.HAND,1,ClickType.PICKUP,mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId,first+6,0,ClickType.PICKUP,mc.player);
            phase++;
        } else if (phase==2 && time>=215) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId,CitizenInventoryMenu.BAG,0,ClickType.QUICK_MOVE,mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId,CitizenInventoryMenu.HAND,0,ClickType.QUICK_MOVE,mc.player);
            phase++;
        }
    }

    private static void require(boolean value,String what) {
        if (!value) throw new IllegalStateException("Inventory check "+what);
    }
    private void outfit(net.minecraft.server.level.ServerPlayer player) {
        if (age<175) return;
        if (subject==null) {
            for (var e:player.serverLevel().getAllEntities()) if (e instanceof CitizenEntity c && !c.isQuarantined()
                    && c.isAlive() && c.getOffhandItem().isEmpty() && c.getArmorValue()==0) {
                subject=c;
                break;
            }
            if (subject==null) return;
            player.setGameMode(GameType.CREATIVE);
            player.teleportTo(subject.getX(),subject.getY(),subject.getZ()+3);
            subject.setHealth(17);
            var items=List.of(Items.IRON_HELMET,Items.IRON_CHESTPLATE,Items.IRON_LEGGINGS,Items.IRON_BOOTS,Items.SHIELD,
                    Items.DIAMOND,Items.TORCH);
            for (int i=0;i<items.size();i++) player.getInventory().setItem(9+i,new ItemStack(items.get(i),i==6?12:1));
            require(subject.openInventory(player,p->allow && p==player),"open");
            var menu=(CitizenInventoryMenu)player.containerMenu;
            require(menu.slots.size()==77 && menu.getSlot(40).mayPlace(new ItemStack(Items.TORCH))
                    && !menu.getSlot(36).mayPlace(new ItemStack(Items.IRON_BOOTS)),"slot rules");
            gearStart=age;
        }
        int time=age-gearStart;
        if (time<280 && player.distanceToSqr(subject)>16)
            player.teleportTo(subject.getX(),subject.getY(),subject.getZ()+1);
        if (time==120) {
            require(subject.getArmorValue()==15 && subject.getOffhandItem().is(Items.SHIELD)
                    && subject.inventory().countItem(Items.DIAMOND)==1,"shift click");
            var tag=new net.minecraft.nbt.CompoundTag();
            subject.saveWithoutId(tag);
            require(!tag.getList("ArmorItems",10).getCompound(3).isEmpty()
                    && !tag.getList("HandItems",10).getCompound(1).isEmpty(),"NBT");
            System.out.println("GEAR_TEST armor=15 shield=1 bag=36 saved=true");
        } else if (time==195) {
            require(subject.getOffhandItem().is(Items.TORCH) && subject.getOffhandItem().getCount()==6
                    && player.getInventory().countItem(Items.TORCH)==6 && player.getInventory().countItem(Items.SHIELD)==1,"split");
            System.out.println("GEAR_TEST offhand=6 player=6");
        } else if (time==265) {
            require(subject.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && player.getInventory().countItem(Items.IRON_HELMET)==1
                    && player.getInventory().countItem(Items.TORCH)==12 && subject.getOffhandItem().isEmpty(),"return");
            allow=false;
            player.containerMenu.clicked(37,0,ClickType.QUICK_MOVE,player);
            require(subject.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),"revocation");
        } else if (time==280) {
            require(player.containerMenu==player.inventoryMenu,"close");
            System.out.println("GEAR_TEST PASS restored=12 revoked=true");
            player.setGameMode(GameType.SPECTATOR);
        }
    }
    public ObserveVillage() {
        var path=System.getProperty("colonyloom.observe","");
        if (path.isBlank()) return;
        root=Path.of(path);
        if (!root.isAbsolute() || !Files.isRegularFile(root.resolve("disposable"))) throw new IllegalStateException("test directory");
        NeoForge.EVENT_BUS.addListener(this::client);
        NeoForge.EVENT_BUS.addListener(this::server);
    }

    private void client(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        if (closed) return;
        if (!root.normalize().equals(mc.gameDirectory.toPath().toAbsolutePath().normalize())) throw new IllegalStateException("wrong directory");
        if (++clock>3400 || age>760) {
            System.out.println("OBSERVE_DONE age="+age+" furniture="+furnitureSamples+" realSleep="+slept.size()+" invalidSleep="+invalidSleep);
            closed=true;
            mc.stop();
            return;
        }
        if (!mc.isGameLoadFinished() || mc.getOverlay()!=null) return;
        if (!started && mc.screen instanceof TitleScreen) {
            started=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.hideGui=true;
            mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
            mc.createWorldOpenFlows().openWorld("walk",()->{});
            return;
        }
        if (!started || mc.player==null || age<60) return;
        if (equipment) inventoryClicks(mc);
        if (equipment) mc.getToasts().clear();
        int frame=age/30;
        if (frame==last) return;
        last=frame;
        String name="look-"+frame+".png";
        Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),msg->System.out.println("FRAME "+name));
    }

    private void server(ServerTickEvent.Post event) {
        var server=event.getServer();
        if (!started || server.getPlayerList().getPlayers().isEmpty()) return;
        var player=server.getPlayerList().getPlayers().getFirst();
        var level=server.overworld();
        if (++age==1) {
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(level,243.5,67,182,155,25);
            level.setDayTime(night?17000:3500);
        }
        if (equipment) outfit(player); else watch(player);
        if (equipment && age==490) player.teleportTo(level,243,67,182,155,25);
        if (age%5!=0) return;
        var service=LifeMod.service(server);
        for (var e:level.getAllEntities()) if (e instanceof CitizenEntity c && !c.isQuarantined()) {
            var st=service.life().byBody(c.citizenId());
            if (st==null) continue;
            if (c.onGround() && !c.isSleeping() && !c.getNavigation().isDone()
                    && colonyloom.minecraft.entity.ResidentNavigation.furniture(level.getBlockState(c.blockPosition().below()))) furnitureSamples++;
            if (c.isSleeping()) {
                var bed=c.getSleepingPos().orElse(null);
                if (bed==null || !level.isLoaded(bed) || !(level.getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock)
                        || !level.getBlockState(bed).getValue(net.minecraft.world.level.block.BedBlock.OCCUPIED)
                        || bed.distToCenterSqr(c.position())>1) invalidSleep++;
                else if (slept.add(c.getUUID())) System.out.println("BED_OK id="+c.getId()+" head="+bed);
            }
            var a=st.activity();
            var nav=c.getNavigation();
            var p=nav.getPath();
            var at=nav.getTargetPos();
            System.out.printf(Locale.ROOT,"TRACE,%d,%d,%.3f,%.3f,%.3f,%.1f,%s,%b,%b,%d,%d,%d,%d,%d,%b%n",age,c.getId(),c.getX(),c.getY(),c.getZ(),c.yBodyRot,
                    a==null?"-":a.activityId(),a!=null && a.performing(),!nav.isDone(),
                    at==null?0:at.getX(),at==null?0:at.getZ(),p==null?0:p.getNextNodeIndex(),p==null?0:p.getNodeCount(),
                    c.tickCount,c.horizontalCollision);
        }
    }
}

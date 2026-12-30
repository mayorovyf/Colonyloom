package colonyloom.minecraft.life.client;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.ColonySites;
import colonyloom.minecraft.life.Renovation;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;

/** A client preview of the same rotated cells and bounds used by the server's overlap check. */
public final class SiteGhost {
    private static SiteGhost active;
    private final DeskScreen desk;
    private final BlockPos marker;
    private final AABB bounds, border;
    private record Piece(BlockPos pos, List<AABB> shapes) {}
    private final List<Piece> blocks=new ArrayList<>();
    private final BlockPos door;
    private final int tier;
    private final long expires;
    private final net.minecraft.client.multiplayer.ClientLevel world;
    private boolean walking;
    private long started;

    private SiteGhost(DeskScreen desk,ColonyBlockKind kind,int turns,String[] meta,int tier) {
        this.tier=tier;
        this.desk=desk;
        world=Minecraft.getInstance().level;
        expires=world.getGameTime()+2400;
        marker=BlockPos.of(desk.v.pos());
        var origin=ColonySites.planOrigin(marker,ColonySites.direction(0,turns),kind);
        door=ColonySites.world(origin,turns,1,0,1);
        var b=ColonySites.box(origin,turns,kind.plan(),0);
        bounds=new AABB(b.minX(),b.minY(),b.minZ(),b.maxX()+1,b.maxY()+1,b.maxZ()+1);
        border=meta.length==8 ? new AABB(Integer.parseInt(meta[4]),marker.getY()-4,Integer.parseInt(meta[5]),
                Integer.parseInt(meta[6]),marker.getY()+12,Integer.parseInt(meta[7])) : null;
        var replaced=new java.util.HashSet<BlockPos>();
        var cube=List.of(new AABB(0,0,0,1,1,1));
        for (var detail:Renovation.details(kind.plan())) {
            if (detail.tier()>=tier) break;
            var c=detail.cell();
            replaced.add(detail.pos());
            blocks.add(new Piece(ColonySites.world(origin,turns,c.x(),c.y(),c.z()),cube));
        }
        for (var c:kind.plan().cells()) {
            if (c.material()==BuildMaterial.CLEAR || replaced.contains(new BlockPos(c.x(),c.y(),c.z()))) continue;
            var at=ColonySites.world(origin,turns,c.x(),c.y(),c.z());
            var facing=ColonySites.direction(c.facing(),turns);
            var state=colonyloom.minecraft.life.ColonyMaterials.state(
                    colonyloom.minecraft.life.ColonyMaterials.free(c.material()).getDefaultInstance(),facing);
            if (state==null) continue;
            var shapes=state.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO).toAabbs();
            if (shapes.isEmpty()) shapes=List.of(new AABB(0,0,0,1,1,1));
            blocks.add(new Piece(at,shapes));
            if (c.material()==BuildMaterial.BED) blocks.add(new Piece(at.relative(facing),shapes));
        }
    }

    static void show(DeskScreen d,ColonyBlockKind kind,int turns,String[] data,int tier) {
        active=new SiteGhost(d,kind,turns,data,tier);
    }
    public static void clear() { active=null; }
    static void walk() {
        var mc=Minecraft.getInstance();
        if (active==null || mc.player==null) return;
        active.walking=true;
        active.started=net.minecraft.Util.getMillis();
        mc.setScreen(null);
        mc.player.displayClientMessage(Component.literal("Вид "+active.tier+"   •   H — вернуться   •   Голубой — здание   •   Жёлтый — граница   •   Красный — препятствия"),true);
    }
    public static void back() {
        var mc=Minecraft.getInstance();
        if (active!=null && active.walking && mc.screen==null && net.minecraft.Util.getMillis()-active.started>180) {
            active.walking=false;
            mc.setScreen(active.desk);
        }
    }
    public static void draw(PoseStack pose, Camera camera) {
        var mc=Minecraft.getInstance();
        var g=active;
        if (g==null) return;
        if (mc.player==null || mc.level!=g.world || mc.level.getGameTime()>=g.expires
                || !g.marker.closerThan(mc.player.blockPosition(),32)) { clear(); return; }
        if (!g.walking && mc.screen!=g.desk) { clear(); return; }
        if (g.walking && mc.screen instanceof DeskScreen) { clear(); return; }
        var source=mc.renderBuffers().bufferSource();
        var eye=camera.getPosition();
        pose.pushPose();
        try {
            pose.translate(-eye.x,-eye.y,-eye.z);
            var faces=source.getBuffer(RenderType.debugFilledBox());
            for (Piece part:g.blocks) {
                var p=part.pos();
                var state=mc.level.getBlockState(p);
                boolean obstacle=!state.canBeReplaced() && p.getY()>=g.marker.getY();
                double x=p.getX(), y=p.getY(), z=p.getZ();
                for (var box:part.shapes()) LevelRenderer.addChainedFilledBoxVertices(pose,faces,
                        x+box.minX+0.006,y+box.minY+0.006,z+box.minZ+0.006,
                        x+box.maxX-0.006,y+box.maxY-0.006,z+box.maxZ-0.006,
                        obstacle?1f:0.12f,obstacle?0.17f:0.76f,obstacle?0.1f:1f,0.22f);
            }
            source.endBatch(RenderType.debugFilledBox());
            var lines=source.getBuffer(RenderType.lines());
            boolean blocked=!g.desk.v.notice().isBlank();
            LevelRenderer.renderLineBox(pose,lines,g.bounds.inflate(0.02),blocked?1:0.15f,blocked?0.15f:1,0.4f,1);
            LevelRenderer.renderLineBox(pose,lines,new AABB(g.marker).inflate(0.03),1,1,1,1);
            LevelRenderer.renderLineBox(pose,lines,new AABB(g.door).expandTowards(0,1,0),0.2f,1f,0.3f,1);
            if (g.border!=null) {
                var b=g.border;
                LevelRenderer.renderLineBox(pose,lines,b,1,0.8f,0.1f,1);
                for (int dy=0;dy<=8;dy+=2)
                    LevelRenderer.renderLineBox(pose,lines,b.minX,g.marker.getY()+dy,b.minZ,b.maxX,g.marker.getY()+dy+0.02,b.maxZ,1,0.8f,0.1f,0.85f);
            }
            source.endBatch(RenderType.lines());
        } finally { pose.popPose(); }
    }
}

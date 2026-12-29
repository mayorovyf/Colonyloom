package colonyloom.minecraft.life.client;

import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.*;
import colonyloom.minecraft.life.ColonyMaterials;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.life.net.LifePayloads.*;
import net.minecraft.core.BlockPos;
import java.util.*;
import static colonyloom.minecraft.life.client.DeskScreen.*;

final class ProjectDesk {
    private final DeskScreen d;
    private final boolean plan,catalog;
    private ColonyBlockKind kind;
    private int facing,tier,stage,angle,layer=99;
    private boolean material;
    private final List<Line> info=new ArrayList<>(),stock=new ArrayList<>();
    private final List<Choice> tools=new ArrayList<>(),work=new ArrayList<>();
    private record Piece(int x,int y,int z,net.minecraft.world.level.block.state.BlockState state) {}
    private final List<Piece> pieces=new ArrayList<>();
    private boolean oriented;
    ProjectDesk(DeskScreen screen) {
        d=screen;plan=d.mode.equals("ui:plan");catalog=d.mode.equals("ui:catalog");material=plan;
    }
    private static ColonyBlockKind kind(String id) {
        for (var k:ColonyBlockKind.values()) if (k.id().equals(id)) return k;
        return ColonyBlockKind.TOWN_HALL;
    }
    void read() {
        if (catalog) return;
        var meta=d.v.lines().getFirst().value().split(",");
        kind=kind(meta[0]);facing=Integer.parseInt(meta[1]);tier=Integer.parseInt(meta[2]);stage=Integer.parseInt(meta[3]);
        if (plan || !oriented) angle=facing;
        oriented=true;
        layer=Math.min(layer,kind.plan().maxY());
        info.clear();stock.clear();tools.clear();work.clear();
        for (var line:d.v.lines().subList(1,d.v.lines().size())) {
            if (mat(line)!=null) stock.add(line);
            else if (!line.label().equals(RichText.key("screen.colonyloom.site.materials"))) info.add(line);
        }
        if (stock.isEmpty()) for (var entry:kind.plan().materials(0).entrySet())
            stock.add(new Line(RichText.key(ColonyMaterials.key(entry.getKey())),entry.getValue().toString(),-1));
        for (Choice c:d.v.choices()) {
            String id=c.id().substring(c.id().lastIndexOf(':')+1);
            if (Set.of("build","cancel","upgrade","place").contains(id)) work.add(c); else tools.add(c);
        }
        if (!plan && stage==1) {
            String refresh="open";
            for (var c:work) if (c.id().endsWith("cancel")) {
                String start=c.id().substring(0,c.id().length()-6);
                refresh=start.equals("project:")?"project":start+"open";
            }
            tools.add(new Choice(refresh,"Обновить",true));
        }
        geometry();
    }
    private static final Map<String,BuildMaterial> MATERIALS=new HashMap<>();
    static {
        for (var m:BuildMaterial.values()) MATERIALS.put(RichText.key(ColonyMaterials.key(m)),m);
    }
    private static BuildMaterial mat(Line l) {return MATERIALS.get(l.label());}
    private void geometry() {
        pieces.clear();
        var p=kind.plan();
        for (var c:p.cells()) {
            if (c.material()==BuildMaterial.CLEAR) continue;
            var direction=colonyloom.minecraft.life.ColonySites.direction(c.facing(),0);
            var state=ColonyMaterials.state(ColonyMaterials.free(c.material()).getDefaultInstance(),direction);
            if (state==null) continue;
            pieces.add(new Piece(c.x(),c.y(),c.z(),state));
            if (c.material()==BuildMaterial.BED) pieces.add(new Piece(c.x()+direction.getStepX(),c.y(),c.z()+direction.getStepZ(),
                    state.setValue(net.minecraft.world.level.block.BedBlock.PART,net.minecraft.world.level.block.state.properties.BedPart.HEAD)));
        }
        var marker=ColonyBlocks.block(kind);
        if (marker!=null) pieces.add(new Piece(p.control().x(),0,p.control().z(),marker.defaultBlockState()));
    }

    private void preview(int x,int y,int w,int h) {
        var client=net.minecraft.client.Minecraft.getInstance();
        var p=kind.plan();
        float span=(p.maxX()-p.minX()+p.maxZ()-p.minZ()+2)*0.708f;
        float modelHeight=0.5f*span+0.87f*(p.maxY()+2);
        float zoom=Math.min((w-10)/span,(h-10)/modelHeight);
        var pose=d.g.pose();
        d.box(x,y,w,h,0xff303030);
        d.g.flush();
        var buffers=client.renderBuffers().bufferSource();
        pose.pushPose();
        try {
            pose.translate(x+w/2f,y+h/2f,150);
            pose.scale(zoom,-zoom,zoom);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(30));
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(135-angle*90));
            pose.translate(-(p.minX()+p.maxX()+1)/2f,-p.maxY()/2f,-(p.minZ()+p.maxZ()+1)/2f);
            for (var piece:pieces) {
                if (piece.y()>layer) continue;
                pose.pushPose();
                pose.translate(piece.x(),piece.y(),piece.z());
                client.getBlockRenderer().renderSingleBlock(piece.state(),pose,buffers,
                        net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            buffers.endBatch();
        } finally {pose.popPose();}

    }
    private void turn(int n) {
        if (plan) d.send(n>0?"plan:right":"plan:left");
        else angle=Math.floorMod(angle+n,4);
    }
    boolean layerScroll(int x,int y,int step) {
        if (catalog || x<9 || x>d.w/2 || y<63 || y>d.h-60) return false;
        layer=Math.clamp(layer-step,-1,kind.plan().maxY());return true;
    }
    void render() {
        if (catalog) {list();return;}
        int mid=d.w/2,x=mid+5,w=d.w-mid-15,h=d.h;
        var p=kind.plan();
        String size=(p.maxX()-p.minX()+1)+" × "+(p.maxZ()-p.minZ()+1)+" × "+(p.maxY()+1);
        d.label(plan?"Разметка":"Уровень "+tier+" / 5",d.w-127,13,94,MINT);
        d.label(size+"   ("+p.blocks()+" блоков)",12,43,mid-16,WHITE);
        if (!plan) {
            d.button(x,36,w/2-2,"Сводка",BLUE,material,()->{material=false;d.scroll=0;});
            d.button(x+w/2+2,36,w-w/2-2,"Материалы",BLUE,!material,()->{material=true;d.scroll=0;});
        } else d.label("Материалы по чертежу",x+5,43,w-8,GOLD);
        preview(10,60,mid-10,h-123);
        d.button(10,h-59,23,"<",BLUE,true,()->turn(-1));
        d.button(35,h-59,23,">",BLUE,true,()->turn(1));
        d.center(plan?"Поворот":"Ракурс",59,h-53,mid-165,DIM);
        d.button(mid-101,h-59,20,"−",BLUE,layer>-1,()->layer--);
        d.center(layer==p.maxY()?"Всё":layer<0?"Пол":"Срез "+layer,mid-80,h-53,59,GOLD);
        d.button(mid-20,h-59,20,"+",BLUE,layer<p.maxY(),()->layer++);
        int toolRows=(tools.size()+1)/2;
        int bottom=h-39-22*toolRows;
        d.box(x,60,w,bottom-60,PAPER);
        if (material) {
            int rows=(bottom-65)/20;
            d.scrollLimit(stock.size(),rows,x+w-5,63,bottom-66);
            for (int i=d.scroll;i<Math.min(stock.size(),d.scroll+rows);i++) {
                var l=stock.get(i);
                int y=62+(i-d.scroll)*20;
                if (i%2==0) d.box(x+2,y,w-9,19,SOFT);
                d.icon(ColonyMaterials.free(mat(l)),x+5,y+1);
                d.label(text(l.label()),x+25,y+5,w-103,INK);
                d.label(text(l.value()),x+w-71,y+5,62,l.bar()<0?BROWN:l.bar()==100?GREEN:RED);
                if (l.bar()>=0) d.bar(x+w-71,y+14,58,l.bar(),0xff888888,GREEN);
            }
        } else {
            var rows=new ArrayList<String>();
            for (var l:info) {
                String s=text(l.label())+(l.value().isBlank()?"":"   "+text(l.value()));
                while (!s.isBlank()) {
                    String part=d.f.plainSubstrByWidth(s,w-23);
                    if (part.length()<s.length() && part.lastIndexOf(' ')>5) part=part.substring(0,part.lastIndexOf(' '));
                    if (part.isEmpty()) break;
                    rows.add(part);s=s.substring(part.length()).stripLeading();
                }
            }
            int cap=(bottom-69)/13;
            d.scrollLimit(rows.size(),cap,x+w-5,63,bottom-66);
            for (int i=d.scroll;i<Math.min(rows.size(),d.scroll+cap);i++)
                d.label(rows.get(i),x+8,66+(i-d.scroll)*13,w-18,i%2==0?INK:BROWN);
            for (var l:info) if (l.bar()>=0) {d.bar(x+3,bottom-5,w-6,l.bar(),SOFT,GREEN);break;}
        }
        for (int i=0;i<tools.size();i++) d.action(tools.get(i),x+(i%2)*(w/2+1),bottom+3+i/2*22,
                i==tools.size()-1 && i%2==0?w:w/2-2,BLUE);
        BlockPos at=BlockPos.of(d.v.pos());
        String desc="Вход на "+List.of("север","восток","юг","запад").get(facing);
        if (plan) desc+="   ·   "+at.getX()+"  "+at.getY()+"  "+at.getZ();
        else desc+="   ·   "+d.v.subtitle();
        d.label(desc,12,h-23,mid-18,DIM);
        if (plan) d.button(x,h-30,w/2-2,"Отмена",RED,true,d::onClose);
        for (int i=0;i<work.size();i++) {
            Choice choice=work.get(i);
            int slots=plan?2:work.size();
            d.action(choice,x+(plan?1:i)*(w/slots+1),h-30,w/slots-2,choice.id().endsWith("cancel")?RED:GREEN);
        }
    }
    private void list() {
        int n=(d.v.lines().size()-1)/2,offset=d.v.choices().size()-n;
        d.label("Страница "+d.v.lines().getFirst().value(),d.w-132,13,100,MINT);
        d.button(10,36,90,"К ратуше",BLUE,true,()->d.send("tab:0"));
        d.label("Здания в загруженных чанках",112,42,d.w-130,DIM);
        int visible=(d.h-98)/23;
        d.scrollLimit(n,visible,d.w-10,60,d.h-100);
        for (int i=d.scroll;i<Math.min(n,d.scroll+visible);i++) {
            var row=d.v.lines().get(1+i*2);var data=d.v.lines().get(2+i*2);var action=d.v.choices().get(offset+i);
            int y=60+(i-d.scroll)*23;
            d.row(10,y,d.w-25,22,false);
            var block=ColonyBlocks.block(kind(row.label()));
            if (block!=null) d.icon(block.asItem(),14,y+3);
            d.label(componentName(row.label()),35,y+7,d.w-315,WHITE);
            d.label("Ур. "+row.bar(),d.w-274,y+7,44,DIM);
            d.label(row.value(),d.w-222,y+7,115,DIM);
            d.label(text(data.value()),d.w-102,y+7,82,WHITE);
            if (data.bar()>=0) d.bar(d.w-102,y+17,78,data.bar(),LIGHT,MINT);
            d.hit(10,y,d.w-25,22,()->d.send(action.id()));
        }
        for (int i=0;i<offset;i++) d.action(d.v.choices().get(i),10+i*130,d.h-30,125,BLUE);

    }
    private static String componentName(String id) {return text("#block.colonyloom."+id);}
}
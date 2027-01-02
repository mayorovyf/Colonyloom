package colonyloom.minecraft.client.entity;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.entity.CitizenInventoryMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class CitizenInventoryScreen extends AbstractContainerScreen<CitizenInventoryMenu> {
    private static final ResourceLocation HEART_BASE=icon("heart/container");
    private static final ResourceLocation HEART=icon("heart/full");
    private static final ResourceLocation HALF_HEART=icon("heart/half");
    private static final ResourceLocation ABSORB=icon("heart/absorbing_full");
    private static final ResourceLocation HALF_ABSORB=icon("heart/absorbing_half");
    private static final ResourceLocation ARMOR_BASE=icon("armor_empty");
    private static final ResourceLocation ARMOR=icon("armor_full");
    private static final ResourceLocation HALF_ARMOR=icon("armor_half");
    private static ResourceLocation icon(String path) {return ResourceLocation.withDefaultNamespace("hud/"+path);}

    private static final int TEXT=0xff404040;
    private static final int X=CitizenInventoryMenu.BAG_X;
    private static final String[] GEAR={"helmet","chest","legs","boots","offhand"};

    public CitizenInventoryScreen(CitizenInventoryMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=296;
        imageHeight=196;
    }

    private CitizenEntity resident() {
        return minecraft.level!=null && minecraft.level.getEntity(menu.entityId()) instanceof CitizenEntity c?c:null;
    }

    private static Component label(String key) {
        return Component.translatable("screen.colonyloom.gear."+key);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        super.render(g,mx,my,dt);
        renderTooltip(g,mx,my);
        if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int idx=hoveredSlot.index-CitizenInventoryMenu.BAG;
            if (idx>=0 && idx<GEAR.length) g.renderTooltip(font,label(GEAR[idx]),mx,my);
        }
    }

    private static void inset(GuiGraphics g,int x,int y,int w,int h,int fill) {
        g.fill(x-1,y-1,x+w+1,y+h+1,0xffffffff);
        g.fill(x-1,y-1,x+w,y+h,0xff373737);
        g.fill(x,y,x+w,y+h,fill);
    }

    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my) {
        int x=leftPos,y=topPos,w=imageWidth,h=imageHeight;
        g.fill(x+2,y,x+w-2,y+h,0xff000000);
        g.fill(x,y+2,x+w,y+h-2,0xff000000);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xff555555);
        g.fill(x+1,y+1,x+w-3,y+h-3,0xffffffff);
        g.fill(x+3,y+3,x+w-3,y+h-3,0xffc6c6c6);
        g.fill(x+119,y+6,x+120,y+h-6,0xff8b8b8b);
        g.fill(x+120,y+6,x+121,y+h-6,0xffffffff);
        inset(g,x+27,y+19,68,70,0xff101010);
        var body=resident();
        if (body!=null) InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+27,y+19,x+95,y+89,30,.0625F,
                x+61+(mx-x-61)*.35f,y+44+(my-y-44)*.35f,body);
        for (var slot:menu.slots) inset(g,x+slot.x,y+slot.y,16,16,0xff8b8b8b);
    }

    private void text(GuiGraphics g,Component text,int x,int y,int width) {
        g.drawString(font,font.substrByWidth(text,width).getString(),x,y,TEXT,false);
    }

    private void health(GuiGraphics g,CitizenEntity body) {
        int hp=(int)Math.ceil(body.getHealth()),max=(int)Math.ceil(body.getMaxHealth());
        int absorption=(int)Math.ceil(body.getAbsorptionAmount());
        int regular=Math.clamp((max+1)/2,1,20);
        int slots=Math.min(20,regular+(absorption+1)/2);
        int y=slots>10?121:116;
        text(g,label("health"),8,102,64);
        String value=hp+"/"+max+(absorption>0?" +"+absorption:"");
        g.drawString(font,value,114-font.width(value),102,TEXT,false);
        for (int i=slots-1;i>=0;i--) {
            int px=8+(i%10)*8,py=y-i/10*10;
            boolean gold=i>=regular;
            int units=gold?absorption-2*(i-regular):hp-2*i;
            g.blitSprite(HEART_BASE,px,py,9,9);
            if (units>0) g.blitSprite(gold?(units==1?HALF_ABSORB:ABSORB):(units==1?HALF_HEART:HEART),px,py,9,9);
        }
        int protection=body.getArmorValue();
        text(g,label("armor"),8,134,78);
        var points=Integer.toString(protection);
        g.drawString(font,points,114-font.width(points),134,TEXT,false);
        for (int i=0;i<10;i++) {
            int units=protection-2*i;
            g.blitSprite(units>=2?ARMOR:units==1?HALF_ARMOR:ARMOR_BASE,8+8*i,146,9,9);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        text(g,label("equipment"),8,7,106);
        text(g,title,X,7,160);
        text(g,playerInventoryTitle,X,102,160);
        var body=resident();
        if (body==null) return;
        health(g,body);
        text(g,label("offhand"),8,162,100);
        var hand=menu.getSlot(CitizenInventoryMenu.HAND).getItem();
        var name=hand.isEmpty()?label("empty"):hand.getHoverName();
        int y=174;
        for (var line:font.split(name,106)) {
            g.drawString(font,line,8,y,0xff343434,false);
            if ((y+=font.lineHeight)>184) break;
        }
    }
}

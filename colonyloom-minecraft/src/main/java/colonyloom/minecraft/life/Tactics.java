package colonyloom.minecraft.life;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.Campaign.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.*;

final class Tactics {
    static float bonus(String role,boolean mounted,boolean cavalry,boolean led) {
        return (led?1:0)+switch(role) {
            case "spear" -> cavalry?4:0;
            case "knight" -> mounted?3:1;
            case "sword" -> 1;
            default -> 0;
        };
    }

    static BlockPos position(BlockPos goal,int slot,int formation,BlockPos origin,int total) {
        if (total<2) return goal;
        int side=0, back=0;
        if (formation==0) { side=2*(slot%5)-Math.min(4,total-1); back=2*(slot/5); }
        if (formation==1) { side=slot%2==0?-1:1; back=2*(slot/2); }
        if (formation==2) { back=(slot+1)/2; side=back*(slot%2==0?1:-1); }
        int dx=goal.getX()-origin.getX(), dz=goal.getZ()-origin.getZ();
        if (Math.abs(dx)>Math.abs(dz)) return goal.offset(-Integer.signum(dx)*back,0,side);
        return goal.offset(side,0,(dz>=0?-1:1)*back);
    }

    static Mob mount(ServerLevel level,CitizenEntity unit,Town own,String role) {
        if (!role.equals("knight")) return unit;
        if (unit.getVehicle() instanceof Horse horse) return horse;
        for (var horse:level.getEntitiesOfClass(Horse.class,unit.getBoundingBox().inflate(5+2*Realms.tech(own,Science.HORSE,2)))) {
            if (horse.isAlive() && horse.isTamed() && horse.isSaddled() && !horse.isVehicle() && !horse.isLeashed()
                    && own.colony().ownerId().equals(horse.getOwnerUUID()) && unit.startRiding(horse)) return horse;
        }
        return unit;
    }

    static void shoot(ServerLevel level,CitizenEntity unit,CitizenEntity target,int research,Science.Book book) {
        var arrow=new Arrow(level,unit,new ItemStack(Items.ARROW),null);
        double x=target.getX()-unit.getX(), z=target.getZ()-unit.getZ();
        unit.getLookControl().setLookAt(target,40,40);
        arrow.shoot(x,target.getY(0.5)-arrow.getY()+Math.hypot(x,z)*0.12,z,1.8f,2-0.3f*book.rank(Science.BOW,2));
        arrow.setBaseDamage((research>=2?2.5:1.75)+book.rank(Science.BOW,1)*0.2);
        arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
        level.addFreshEntity(arrow);
    }
}

package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildCell;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import java.util.EnumMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

final class SiteLedger {
    final EnumMap<BuildMaterial,Integer> placed=new EnumMap<>(BuildMaterial.class);
    final EnumMap<BuildMaterial,Integer> needed=new EnumMap<>(BuildMaterial.class);
    final EnumMap<BuildMaterial,Integer> unknown=new EnumMap<>(BuildMaterial.class);
    int firstGap=-1;
    int total,done;

    static boolean installed(ServerLevel level,BlockPos pos,BuildCell cell,int turns) {
        BlockState state=level.getBlockState(pos);
        if (!ColonyMaterials.matches(cell.material(),state) && !Renovation.installed(cell,state)) return false;
        if (cell.material()!=BuildMaterial.BED) return true;
        var facing=ColonySites.direction(cell.facing(),turns);
        var head=pos.relative(facing);
        return level.isLoaded(head) && completeBed(state,level.getBlockState(head),facing);
    }

    static boolean completeBed(BlockState foot,BlockState head,Direction facing) {
        return foot.getBlock() instanceof BedBlock && head.is(foot.getBlock())
                && foot.getValue(BedBlock.PART)==BedPart.FOOT && head.getValue(BedBlock.PART)==BedPart.HEAD
                && foot.getValue(BedBlock.FACING)==facing && head.getValue(BedBlock.FACING)==facing;
    }

    private void gap(int index,BuildMaterial material,boolean loaded) {
        if (firstGap<0) firstGap=index;
        (loaded?needed:unknown).merge(material,1,Integer::sum);
        total++;
    }

    static SiteLedger inspect(ServerLevel level,ColonyBlockEntity hut,BuildPlan plan) {
        var result=new SiteLedger();
        int turns=ColonySites.turns(hut.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
        boolean repair=hut.repairing();
        for (int i=0;i<plan.size();i++) {
            var c=plan.cells().get(i);
            var material=c.material();
            if (material==BuildMaterial.CLEAR || repair && Renovation.upgraded(plan,c,hut.tier())) continue;
            var at=ColonySites.world(hut.origin(),turns,c.x(),c.y(),c.z());
            if (at.equals(hut.getBlockPos())) continue;
            var head=material==BuildMaterial.BED?at.relative(ColonySites.direction(c.facing(),turns)):null;
            if (level.isOutsideBuildHeight(at) || !level.isLoaded(at) || head!=null && !level.isLoaded(head)) {
                result.gap(i,material,false);
            } else if (installed(level,at,c,turns)) {
                result.placed.merge(material,1,Integer::sum);
                result.done++;
                result.total++;
            } else if (!repair || ColonySites.repairSpace(level.getBlockState(at))
                    && (head==null || ColonySites.repairSpace(level.getBlockState(head)))) {
                result.gap(i,material,true);
            }
        }
        if (repair && hut.tier()>1) {
            var details=Renovation.details(plan);
            for (int j=0;j<details.size();j++) {
                var part=details.get(j);
                if (part.tier()>=hut.tier()) break;
                var cell=part.cell();
                var at=ColonySites.world(hut.origin(),turns,cell.x(),cell.y(),cell.z());
                if (level.isLoaded(at)) {
                    var state=level.getBlockState(at);
                    if (part.installed(state)) {result.done++; result.total++;continue;}
                    if (!ColonySites.repairSpace(state)) continue;
                }
                if (result.firstGap<0) result.firstGap=plan.size()+j;
                result.total++;
            }
        }
        return result;
    }
}

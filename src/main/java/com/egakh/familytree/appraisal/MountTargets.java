package com.egakh.familytree.appraisal;

import com.egakh.familytree.util.PetFilter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Finds the mount a player looks at or rides. Client and server use the same rule. */
public final class MountTargets {
    public static final double LOOK_RANGE = 8.0;

    private MountTargets() {}

    public static boolean appraisable(Entity entity) {
        return entity instanceof AbstractHorse && entity.isAlive() && MountAppraisal.appraisable(PetFilter.species(entity));
    }

    public static Entity ridden(Entity viewer) {
        Entity vehicle = viewer.getVehicle();
        return appraisable(vehicle) ? vehicle : null;
    }

    /**
     * The nearest appraisable mount under the crosshair. Only blocks with collision stop the look, as in the Paper
     * plugin, so grass and flowers don't hide a mount. The viewer's own mount doesn't count.
     */
    public static Entity looked(Entity viewer, double range) {
        Vec3 eye = viewer.getEyePosition(1.0F);
        Vec3 look = viewer.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        HitResult block = viewer.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        double limit = block.getType() == HitResult.Type.MISS ? range * range : eye.distanceToSqr(block.getLocation());
        AABB area = viewer.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        Entity mount = viewer.getRootVehicle();
        Entity best = null;
        double bestDistance = limit;
        for (Entity entity : viewer.level().getEntities(viewer, area,
                candidate -> appraisable(candidate) && candidate.getRootVehicle() != mount)) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.25).clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceToSqr(hit.get());
            if (distance < bestDistance) {
                best = entity;
                bestDistance = distance;
            }
        }
        return best;
    }
}

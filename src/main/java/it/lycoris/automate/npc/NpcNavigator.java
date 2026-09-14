package it.lycoris.automate.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

public class NpcNavigator {
    private final Npc npc;
    private Path currentPath;
    private int currentPathNodeIndex;
    private Zombie pathfinderDummy;

    private Entity targetEntity;
    private double targetDistance;
    private int pathUpdateTimer;

    public NpcNavigator(Npc npc) {
        this.npc = npc;
    }

    @SuppressWarnings("resource")
    public boolean navigateTo(BlockPos targetPos) {
        if (this.pathfinderDummy == null || this.pathfinderDummy.level() != this.npc.level()) {
            this.pathfinderDummy = new Zombie(EntityTypes.ZOMBIE, this.npc.level());
            this.pathfinderDummy.setNoAi(true);
        }

        this.pathfinderDummy.setPos(this.npc.getX(), this.npc.getY(), this.npc.getZ());

        this.currentPath = this.pathfinderDummy.getNavigation().createPath(targetPos, 0);
        this.currentPathNodeIndex = 0;

        return this.currentPath != null;
    }

    @SuppressWarnings("resource")
    public boolean navigateToEntity(Entity target, double distance) {
        if (target == null || !target.isAlive() || target.level() != this.npc.level()) return false;

        this.targetEntity = target;
        this.targetDistance = distance;
        this.pathUpdateTimer = 0;

        return true;
    }

    public void stop() {
        this.currentPath = null;
        this.targetEntity = null;
        this.npc.setInputs(false, false, false, false, false, false, false);
    }

    public boolean isNavigating() {
        return (this.currentPath != null && !this.currentPath.isDone()) || this.targetEntity != null;
    }

    @SuppressWarnings("resource")
    public void tick() {
        if (!this.isNavigating()) return;

        /* ==== DYNAMIC ENTITY FOLLOWING LOGIC ==== */
        if (this.targetEntity != null) {
            if (!this.targetEntity.isAlive() || this.targetEntity.level() != this.npc.level()) {
                this.stop();
                return;
            }

            double distanceSqToTarget = this.npc.entity().distanceToSqr(this.targetEntity);
            double targetDistSq = this.targetDistance * this.targetDistance;

            if (distanceSqToTarget <= targetDistSq) {
                this.npc.setInputs(false, false, false, false, false, false, false);
                this.npc.lookAt(this.targetEntity);
                return;
            }

            if (--this.pathUpdateTimer <= 0) {
                this.pathUpdateTimer = 10;
                this.calculatePathTo(this.targetEntity.blockPosition());
            }

            if (this.currentPath == null || this.currentPath.isDone()) {
                this.npc.setInputs(false, false, false, false, false, false, false);
                this.npc.lookAt(this.targetEntity);
                return;
            }
        }

        /* ==== STATIC PATH TRAVERSAL LOGIC ==== */
        if (this.currentPath == null || this.currentPath.isDone()) return;

        Node nextNode = this.currentPath.getNode(this.currentPathNodeIndex);
        double targetX = nextNode.x + 0.5;
        double targetY = nextNode.y;
        double targetZ = nextNode.z + 0.5;

        double dx = targetX - this.npc.getX();
        double dy = targetY - this.npc.getY();
        double dz = targetZ - this.npc.getZ();

        double distanceSq = dx * dx + dz * dz;

        if (distanceSq < 0.3 && Math.abs(dy) < 1.5) {
            this.currentPathNodeIndex++;

            if (this.currentPathNodeIndex >= this.currentPath.getNodeCount()) {
                if (this.targetEntity == null) this.stop();
            }

            return;
        }

        this.npc.lookAt(targetX, this.npc.entity().getEyeY(), targetZ);

        boolean shouldJump = this.npc.entity().horizontalCollision || dy > 0.5;

        this.npc.setInputs(true, false, false, false, shouldJump, false, false);
    }

    @SuppressWarnings("resource")
    private boolean calculatePathTo(BlockPos targetPos) {
        if (this.pathfinderDummy == null || this.pathfinderDummy.level() != this.npc.level()) {
            this.pathfinderDummy = new Zombie(EntityTypes.ZOMBIE, this.npc.level());
            this.pathfinderDummy.setNoAi(true);
        }

        this.pathfinderDummy.setPos(this.npc.getX(), this.npc.getY(), this.npc.getZ());
        this.currentPath = this.pathfinderDummy.getNavigation().createPath(targetPos, 0);
        this.currentPathNodeIndex = 0;

        return this.currentPath != null;
    }


}

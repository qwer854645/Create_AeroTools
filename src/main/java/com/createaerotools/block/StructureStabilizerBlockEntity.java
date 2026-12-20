package com.createaerotools.block;

import com.createaerotools.item.PhysicsToolGun;
import com.createaerotools.config.CATConfig;
import com.createaerotools.util.WorldSpace;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3dc;
import java.util.List;

public class StructureStabilizerBlockEntity extends KineticBlockEntity {
    private int maintained;
    private int groupSize = 1;
    private double groupRadius;
    private BlockPos groupCenter;
    private boolean groupPowered;
    public StructureStabilizerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }
    public double radius() {
        return groupSize > 1 ? groupRadius : singleRadius();
    }
    public BlockPos linkCenter() {
        return groupSize > 1 && groupCenter != null ? groupCenter : getBlockPos();
    }
    public double singleRadius() {
        // Keep requested range/load under overload; getSpeed() would drop to zero and create oscillation.
        return Math.min(CATConfig.SERVER.stabilizerMaxRange.get(), Math.abs(getTheoreticalSpeed()) * CATConfig.SERVER.stabilizerRangePerRpm.get());
    }
    public boolean ready() {
        return level != null && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this
                && !isRemoved() && !isOverStressed() && Math.abs(getSpeed()) > 1e-3
                && WorldSpace.structureId(this) == null;
    }
    public void configureGroup(int size, double radius, BlockPos center, boolean powered) {
        boolean changed = groupSize != size || groupRadius != radius || !center.equals(groupCenter)
                || groupPowered != powered;
        groupSize = size;
        groupRadius = radius;
        groupCenter = center.immutable();
        groupPowered = powered;
        if (changed) sendData();
    }
    public boolean covers(Vector3dc point) {
        if (level == null || !level.hasChunkAt(worldPosition) || level.getBlockEntity(worldPosition) != this
                || !Double.isFinite(point.x()) || !Double.isFinite(point.y()) || !Double.isFinite(point.z())) return false;
        if (!ready() || groupSize > 1 && !groupPowered) return false;
        // First version only supports a world-mounted power source; no self-powered frozen craft.
        if (WorldSpace.structureId(this) != null) return false;
        BlockPos center = groupSize > 1 && groupCenter != null ? groupCenter : getBlockPos();
        return center.getCenter().distanceToSqr(point.x(), point.y(), point.z()) <= radius() * radius();
    }
    public void setMaintainedCount(int count) {
        float previousStress = lastStressApplied;
        boolean changed = count != maintained;
        maintained = count;
        float nextStress = calculateStressApplied();
        if (hasNetwork() && (changed || previousStress != nextStress))
            getOrCreateNetwork().updateStressFor(this, nextStress);
        if (changed) notifyUpdate();
    }
    @Override public float calculateStressApplied() {
        lastStressApplied = (float) com.createaerotools.util.StabilizerGroupMath.stress(radius(), groupSize,
                CATConfig.SERVER.stabilizerStressPerRange.get());
        return lastStressApplied;
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Maintained", maintained);
        if (clientPacket) {
            tag.putInt("GroupSize", groupSize);
            tag.putDouble("GroupRadius", groupRadius);
            if (groupCenter != null) tag.putLong("GroupCenter", groupCenter.asLong());
            tag.putBoolean("GroupPowered", groupPowered);
        }
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        maintained = Math.max(0, tag.getInt("Maintained"));
        if (clientPacket) {
            groupSize = Math.max(1, tag.getInt("GroupSize"));
            groupRadius = tag.getDouble("GroupRadius");
            groupCenter = tag.contains("GroupCenter") ? BlockPos.of(tag.getLong("GroupCenter")) : null;
            groupPowered = tag.getBoolean("GroupPowered");
        }
    }
    @Override public void tick() {
        super.tick();
        if (level instanceof ServerLevel server) PhysicsToolGun.get(server).registerStabilizer(this);
    }
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) PhysicsToolGun.get(server).registerStabilizer(this);
    }
    @Override public void remove() {
        if (level instanceof ServerLevel server) PhysicsToolGun.get(server).unregisterStabilizer(this);
        super.remove();
    }
    @Override public void onChunkUnloaded() {
        if (level instanceof ServerLevel server) PhysicsToolGun.get(server).unregisterStabilizer(this);
        super.onChunkUnloaded();
    }
    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        super.addToGoggleTooltip(tooltip, sneaking);
        tooltip.add(Component.translatable("createaerotools.stabilizer.stats", String.format("%.1f", radius()), maintained,
                String.format("%.1f", calculateStressApplied() * Math.abs(getTheoreticalSpeed()))));
        if (groupSize > 1) tooltip.add(Component.translatable("createaerotools.stabilizer.group", groupSize));
        return true;
    }
}

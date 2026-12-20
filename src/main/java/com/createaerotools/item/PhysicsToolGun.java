package com.createaerotools.item;

import com.createaerotools.config.CATConfig;
import com.createaerotools.block.StructureStabilizerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import com.createaerotools.util.ControlInput;
import com.createaerotools.util.StabilizerLease;
import com.simibubi.create.content.equipment.armor.BacktankUtil;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.FreeConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import com.createaerotools.network.ToolGunBeamsPayload;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 生存物理工具枪的服务端逻辑（SavedData 按维度持久化抓取会话）。
 * <p>
 * 拖拽 / 冻结约束电机改编自 Create Simulated 的 Creative Physics Staff
 *（MIT，Copyright (c) The Simulated Team / The Creators of Aeronautics）。
 */
public final class PhysicsToolGun extends SavedData implements SubLevelObserver {
    public static final String ID = "createaerotools_tool_gun";

    private final Map<UUID, Lock> locks = new HashMap<>();
    private final Map<BlockPos, StructureStabilizerBlockEntity> stabilizers = new HashMap<>();
    private final Map<UUID, DragSession> sessions = new HashMap<>();
    private final Map<UUID, Integer> consumeTicks = new HashMap<>();
    private ServerLevel level;
    private boolean observing;
    private boolean beamsDirty;

    public PhysicsToolGun() {
    }

    public static PhysicsToolGun get(ServerLevel level) {
        PhysicsToolGun data = level.getChunkSource().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PhysicsToolGun::new, PhysicsToolGun::load, null), ID);
        data.level = level;
        data.ensureObserver();
        return data;
    }

    public static PhysicsToolGun load(CompoundTag tag, HolderLookup.Provider registries) {
        PhysicsToolGun data = new PhysicsToolGun();
        ListTag list = tag.getList("Locks", Tag.TAG_INT_ARRAY);
        for (Tag entry : list) {
            UUID id = NbtUtils.loadUUID(entry);
            data.locks.put(id, new Lock(id, null));
        }
        for (Tag entry : tag.getList("PoweredLocks", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) entry;
            if (!saved.hasUUID("Structure")) continue;
            UUID id = saved.getUUID("Structure");
            Lock lock = new Lock(id, null);
            lock.station = BlockPos.of(saved.getLong("Station"));
            lock.lease = new StabilizerLease(saved.contains("GraceTicks")
                    ? saved.getInt("GraceTicks") : StabilizerLease.GRACE_TICKS);
            data.locks.put(id, lock);
        }
        return data;
    }

    public static void tickLevel(ServerLevel level) {
        get(level).tick();
    }

    public static void physicsTick(SubLevelPhysicsSystem physicsSystem) {
        ServerLevel level = physicsSystem.getLevel();
        if (level != null) {
            get(level).onPhysicsTick(physicsSystem);
        }
    }

    public static void clearLevel(ServerLevel level) {
        PhysicsToolGun data = get(level);
        data.sessions.values().forEach(DragSession::onRemoved);
        data.sessions.clear();
        data.consumeTicks.clear();
        data.stabilizers.clear();
        data.broadcastBeams();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        ListTag powered = new ListTag();
        for (Lock lock : locks.values()) {
            if (lock.station == null) list.add(NbtUtils.createUUID(lock.structure));
            else {
                CompoundTag saved = new CompoundTag();
                saved.putUUID("Structure", lock.structure);
                saved.putLong("Station", lock.station.asLong());
                saved.putInt("GraceTicks", lock.lease.remaining());
                powered.add(saved);
            }
        }
        tag.put("Locks", list);
        tag.put("PoweredLocks", powered);
        return tag;
    }

    public void drag(Player player, UUID structure, Vector3dc relativeGoal, Vector3dc localAnchor, Quaterniondc orientation) {
        ItemStack stack = PhysicsToolGunItem.held(player);
        if (stack == null || !(level.getPlayerByUUID(player.getUUID()) instanceof Player)) {
            return;
        }
        SubLevel subLevel = SubLevelContainer.getContainer(level).getSubLevel(structure);
        if (!(subLevel instanceof ServerSubLevel server) || server.isRemoved()) {
            return;
        }
        double range = CATConfig.SERVER.toolGunRange.get();
        double norm = orientation.lengthSquared();
        if (!finite(relativeGoal) || !finite(localAnchor)
                || !ControlInput.validOrientation(norm)
                || relativeGoal.lengthSquared() > range * range
                || !validAnchor(server, localAnchor) || !anchorInRange(player, server, localAnchor)) {
            stopDragging(player.getUUID());
            return;
        }
        DragSession previous = sessions.get(player.getUUID());
        if (previous != null && previous.subLevel != server) {
            stopDragging(player.getUUID());
        }
        DragSession session = sessions.get(player.getUUID());
        if (session == null) {
            if (findStabilizer(server) == null && !pay(player, stack)) {
                return;
            }
            session = new DragSession(player.getUUID(), server);
            sessions.put(player.getUUID(), session);
            consumeTicks.put(player.getUUID(), 0);
            beamsDirty = true;
        } else if (session.subLevel.getUniqueId() == null || !session.subLevel.getUniqueId().equals(structure)
                || session.plotAnchor.distanceSquared(localAnchor) > 1.0E-6D) {
            beamsDirty = true;
        }
        removeLock(server);
        session.relativeGoal.set(relativeGoal);
        session.plotAnchor.set(localAnchor);
        session.orientation.set(orientation).normalize();
        if (beamsDirty) {
            broadcastBeams();
        }
    }

    public void stopDragging(UUID playerId) {
        DragSession session = sessions.remove(playerId);
        consumeTicks.remove(playerId);
        if (session != null) {
            session.onRemoved();
            broadcastBeams();
        }
    }

    public void sendBeamsTo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, snapshot());
    }

    public void toggleLock(UUID structure) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        SubLevel subLevel = container.getSubLevel(structure);
        if (!(subLevel instanceof ServerSubLevel server) || server.isRemoved()) {
            return;
        }
        Lock existing = locks.remove(structure);
        if (existing != null) {
            existing.remove();
            refreshLoads();
            setDirty();
            return;
        }
        StructureStabilizerBlockEntity station = findStabilizer(server);
        if (station == null) return;
        PhysicsConstraintHandle handle = addLock(container, server);
        if (handle == null || !handle.isValid()) return;
        Lock lock = new Lock(structure, handle);
        lock.station = station.getBlockPos().immutable();
        locks.put(structure, lock);
        // Stop our drag motors before they can fight the newly installed lock.
        List<UUID> dragging = sessions.entrySet().stream()
                .filter(entry -> structure.equals(entry.getValue().subLevel.getUniqueId()))
                .map(Map.Entry::getKey).toList();
        dragging.forEach(this::stopDragging);
        refreshLoads();
        setDirty();
    }

    public void toggleLock(Player player, UUID structure) {
        ItemStack stack = PhysicsToolGunItem.held(player);
        if (stack == null) {
            return;
        }
        SubLevel target = SubLevelContainer.getContainer(level).getSubLevel(structure);
        if (!(target instanceof ServerSubLevel server) || server.isRemoved()
                || !structureInRange(player, server)) {
            return;
        }
        if (locks.containsKey(structure)) {
            toggleLock(structure);
            player.displayClientMessage(Component.translatable("createaerotools.stabilizer.unlocked"), true);
            return;
        }
        if (findStabilizer(server) == null) {
            player.displayClientMessage(Component.translatable("createaerotools.stabilizer.required"), true);
            return;
        }
        if (!pay(player, stack)) {
            return;
        }
        toggleLock(structure);
        if (locks.containsKey(structure))
            player.displayClientMessage(Component.translatable("createaerotools.stabilizer.locked"), true);
        else player.displayClientMessage(Component.translatable("createaerotools.stabilizer.failed"), true);
    }

    private static boolean finite(Vector3dc value) {
        return ControlInput.finiteVector(value.x(), value.y(), value.z());
    }

    private static boolean validAnchor(ServerSubLevel sub, Vector3dc anchor) {
        BoundingBox3ic box = sub.getPlot().getBoundingBox();
        return box != null && anchor.x() >= box.minX() - 0.1D && anchor.x() <= box.maxX() + 1.1D
                && anchor.y() >= box.minY() - 0.1D && anchor.y() <= box.maxY() + 1.1D
                && anchor.z() >= box.minZ() - 0.1D && anchor.z() <= box.maxZ() + 1.1D;
    }

    private static boolean anchorInRange(Player player, ServerSubLevel sub, Vector3dc anchor) {
        Vector3d world = sub.logicalPose().transformPosition(new Vector3d(anchor));
        // 留少量同步余量，避免正常拖动时被服务端与客户端的位姿差打断。
        double range = CATConfig.SERVER.toolGunRange.get() + 2.0D;
        return finite(world) && player.getEyePosition().distanceToSqr(world.x, world.y, world.z) <= range * range;
    }

    private static boolean structureInRange(Player player, ServerSubLevel sub) {
        BoundingBox3ic box = sub.getPlot().getBoundingBox();
        if (box == null) {
            return false;
        }
        Vector3d eye = new Vector3d(player.getX(), player.getEyeY(), player.getZ());
        sub.logicalPose().transformPositionInverse(eye);
        eye.set(Mth.clamp(eye.x, box.minX(), box.maxX() + 1.0D),
                Mth.clamp(eye.y, box.minY(), box.maxY() + 1.0D),
                Mth.clamp(eye.z, box.minZ(), box.maxZ() + 1.0D));
        return anchorInRange(player, sub, eye);
    }

    @Override
    public void onSubLevelAdded(SubLevel subLevel) {
        applyLockIfNeeded(subLevel);
    }

    @Override
    public void onSubLevelRemoved(SubLevel subLevel, SubLevelRemovalReason reason) {
        Lock lock = locks.get(subLevel.getUniqueId());
        if (lock != null) {
            lock.remove();
            lock.handle = null;
        }
        sessions.values().removeIf(session -> {
            UUID id = session.subLevel.getUniqueId();
            if (id != null && id.equals(subLevel.getUniqueId())) {
                session.onRemoved();
                beamsDirty = true;
                return true;
            }
            return false;
        });
        if (beamsDirty) {
            broadcastBeams();
        }
    }

    private void tick() {
        refreshLoads();
        tickPoweredLocks();
        Iterator<Map.Entry<UUID, DragSession>> iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, DragSession> entry = iterator.next();
            DragSession session = entry.getValue();
            Player player = level.getPlayerByUUID(entry.getKey());
            ItemStack stack = player == null ? null : PhysicsToolGunItem.held(player);
            if (player == null || stack == null || session.subLevel.isRemoved()
                    || !anchorInRange(player, session.subLevel, session.plotAnchor)) {
                session.onRemoved();
                consumeTicks.remove(entry.getKey());
                iterator.remove();
                beamsDirty = true;
                continue;
            }
            int ticks = consumeTicks.getOrDefault(entry.getKey(), 0) + 1;
            consumeTicks.put(entry.getKey(), ticks);
            if (ticks % Math.max(1, CATConfig.SERVER.toolGunConsumeTicks.get()) == 0
                    && findStabilizer(session.subLevel) == null && !pay(player, stack)) {
                session.onRemoved();
                consumeTicks.remove(entry.getKey());
                iterator.remove();
                beamsDirty = true;
            }
        }
        if (beamsDirty) {
            broadcastBeams();
        }
    }

    private void broadcastBeams() {
        beamsDirty = false;
        if (level != null) {
            PacketDistributor.sendToPlayersInDimension(level, snapshot());
        }
    }

    private ToolGunBeamsPayload snapshot() {
        List<ToolGunBeamsPayload.Session> list = new ArrayList<>(sessions.size());
        for (DragSession session : sessions.values()) {
            UUID structure = session.subLevel.getUniqueId();
            if (structure == null) {
                continue;
            }
            list.add(new ToolGunBeamsPayload.Session(session.playerId, structure, new Vector3d(session.plotAnchor)));
        }
        return new ToolGunBeamsPayload(list);
    }

    private void onPhysicsTick(SubLevelPhysicsSystem physicsSystem) {
        for (DragSession session : sessions.values()) {
            session.physicsTick(physicsSystem);
        }
    }

    private void applyLockIfNeeded(SubLevel subLevel) {
        Lock lock = locks.get(subLevel.getUniqueId());
        if (lock == null || (lock.handle != null && lock.handle.isValid()) || !(subLevel instanceof ServerSubLevel server)) {
            return;
        }
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (lock.station != null) {
            if (lock.lease.remaining() == 0) return;
            StructureStabilizerBlockEntity station = stabilizers.get(lock.station);
            if (station == null || !station.covers(center(server))) return;
        }
        lock.handle = addLock(container, server);
    }

    private void removeLock(ServerSubLevel subLevel) {
        Lock lock = locks.remove(subLevel.getUniqueId());
        if (lock != null) {
            lock.remove();
            refreshLoads();
            setDirty();
        }
    }

    private static PhysicsConstraintHandle addLock(ServerSubLevelContainer container, ServerSubLevel subLevel) {
        return container.physicsSystem().getPipeline().addConstraint(null, subLevel, new FixedConstraintConfiguration(
                subLevel.logicalPose().position(),
                subLevel.logicalPose().rotationPoint(),
                subLevel.logicalPose().orientation()
        ));
    }

    private void ensureObserver() {
        if (observing || level == null) {
            return;
        }
        SubLevelContainer.getContainer(level).addObserver(this);
        observing = true;
        for (SubLevel subLevel : SubLevelContainer.getContainer(level).getAllSubLevels()) {
            applyLockIfNeeded(subLevel);
        }
    }

    private static boolean pay(Player player, ItemStack stack) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        if (BacktankUtil.canAbsorbDamage(player, CATConfig.SERVER.toolGunAirUses.get())) {
            return true;
        }
        if (!stack.isDamageableItem()) {
            return false;
        }
        EquipmentSlot slot = player.getMainHandItem() == stack ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        stack.hurtAndBreak(1, player, slot);
        return !stack.isEmpty();
    }

    private static final class Lock {
        private final UUID structure;
        @Nullable
        private PhysicsConstraintHandle handle;
        private BlockPos station;
        private StabilizerLease lease = new StabilizerLease(StabilizerLease.GRACE_TICKS);

        private Lock(UUID structure, @Nullable PhysicsConstraintHandle handle) {
            this.structure = structure;
            this.handle = handle;
        }

        private void remove() {
            if (handle != null) {
                handle.remove();
                handle = null;
            }
        }
    }

    public void registerStabilizer(StructureStabilizerBlockEntity station) {
        if (station.getLevel() != level || station.isRemoved()) return;
        if (stabilizers.put(station.getBlockPos().immutable(), station) != station) refreshLoads();
    }

    public void unregisterStabilizer(StructureStabilizerBlockEntity station) {
        stabilizers.remove(station.getBlockPos(), station);
    }

    private static Vector3d center(ServerSubLevel sub) {
        var box = sub.getPlot().getBoundingBox();
        if (box == null) return new Vector3d(Double.NaN);
        return sub.logicalPose().transformPosition(new Vector3d(
                (box.minX() + (double) box.maxX() + 1) / 2,
                (box.minY() + (double) box.maxY() + 1) / 2,
                (box.minZ() + (double) box.maxZ() + 1) / 2));
    }

    private StructureStabilizerBlockEntity findStabilizer(ServerSubLevel sub) {
        Vector3d center = center(sub);
        return stabilizers.values().stream().filter(station -> station.covers(center))
                .min(java.util.Comparator.comparingDouble(station -> station.getBlockPos().getCenter()
                        .distanceToSqr(center.x, center.y, center.z))).orElse(null);
    }

    private void refreshLoads() {
        stabilizers.values().removeIf(station -> station.isRemoved() || station.getLevel() != level
                || !level.hasChunkAt(station.getBlockPos())
                || level.getBlockEntity(station.getBlockPos()) != station);
        java.util.Set<BlockPos> visited = new java.util.HashSet<>();
        for (var station : List.copyOf(stabilizers.values())) {
            if (!visited.add(station.getBlockPos())) continue;
            List<StructureStabilizerBlockEntity> group = new ArrayList<>();
            group.add(station);
            var axis = station.getBlockState().getValue(com.createaerotools.block.StructureStabilizerBlock.FACING).getAxis();
            for (int i = 0; i < group.size(); i++) {
                var member = group.get(i);
                for (var direction : net.minecraft.core.Direction.values()) {
                    if (direction.getAxis() != axis) continue;
                    BlockPos pos = member.getBlockPos().relative(direction);
                    var neighbor = stabilizers.get(pos);
                    if (neighbor == null || neighbor.getBlockState()
                            .getValue(com.createaerotools.block.StructureStabilizerBlock.FACING).getAxis() != axis) continue;
                    if (visited.add(pos)) group.add(neighbor);
                }
            }
            java.util.Set<BlockPos> positions = new java.util.HashSet<>();
            group.forEach(member -> positions.add(member.getBlockPos()));
            int count = 0;
            for (Lock lock : locks.values()) {
                if (positions.contains(lock.station)) count++;
            }
            BlockPos center = positions.stream().min(BlockPos::compareTo).orElseThrow();
            double rangeSum = group.stream().mapToDouble(StructureStabilizerBlockEntity::singleRadius).sum();
            double radius = com.createaerotools.util.StabilizerGroupMath.radius(rangeSum, group.size(),
                    CATConfig.SERVER.stabilizerGroupMaxRange.get());
            boolean powered = group.stream().allMatch(StructureStabilizerBlockEntity::ready);
            for (var member : group) member.configureGroup(group.size(), radius, center, powered);
            for (var member : group) member.setMaintainedCount(count);
            // Updating native stress can over-stress every member synchronously.
            powered = group.stream().allMatch(StructureStabilizerBlockEntity::ready);
            for (var member : group) member.configureGroup(group.size(), radius, center, powered);
        }
    }

    private void tickPoweredLocks() {
        boolean changed = false;
        var iterator = locks.values().iterator();
        while (iterator.hasNext()) {
            Lock lock = iterator.next();
            if (lock.station == null) continue; // Legacy permanent locks are deliberately preserved.
            var target = SubLevelContainer.getContainer(level).getSubLevel(lock.structure);
            var station = stabilizers.get(lock.station);
            boolean powered = target instanceof ServerSubLevel sub && !sub.isRemoved()
                    && station != null && station.covers(center(sub));
            int previousGrace = lock.lease.remaining();
            if (!lock.lease.tick(powered)) {
                lock.remove(); iterator.remove(); changed = true;
            } else if (powered) {
                applyLockIfNeeded(target);
                if (level.getGameTime() % 6 == 0 && lock.handle != null && lock.handle.isValid())
                    showStabilizerLink(station, (ServerSubLevel) target);
            }
            if (previousGrace != lock.lease.remaining()) changed = true;
        }
        // Also accounts immediately for unlocks performed through dragging or the tool gun.
        refreshLoads();
        if (changed) setDirty();
    }

    private void showStabilizerLink(StructureStabilizerBlockEntity station, ServerSubLevel target) {
        Vector3d end = center(target);
        var start = station.getBlockPos().getCenter();
        double distance = Math.sqrt(start.distanceToSqr(end.x, end.y, end.z));
        if (!Double.isFinite(distance)) return;
        List<ServerPlayer> viewers = level.players().stream()
                .filter(player -> com.simibubi.create.content.equipment.goggles.GogglesItem.isWearingGoggles(player))
                .filter(player -> {
                    var hit = player.pick(Math.max(player.blockInteractionRange(), 32.0), 1.0f, false);
                    if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block)
                            || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return false;
                    BlockPos pos = block.getBlockPos();
                    // Any member of the responsible group reveals its maintained links.
                    var lookedAt = stabilizers.get(pos);
                    return lookedAt != null && lookedAt.linkCenter().equals(station.linkCenter())
                            || target.getUniqueId().equals(com.createaerotools.util.WorldSpace.structureId(level, pos));
                }).toList();
        if (viewers.isEmpty()) return;
        int samples = Math.min(1024, Math.max(2, (int) Math.ceil(distance / 0.35)));
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.65f, 0.85f, 0.9f), 0.3f);
        // Fine dust sent only to eligible observers; never broadcast or force distant rendering.
        for (int i = 0; i <= samples; i++) {
            double t = i / (double) samples;
            for (ServerPlayer viewer : viewers) level.sendParticles(viewer, dust, false, start.x + (end.x - start.x) * t,
                    start.y + (end.y - start.y) * t, start.z + (end.z - start.z) * t,
                    1, 0, 0, 0, 0);
        }
    }

    private static final class DragSession {
        private final UUID playerId;
        private final ServerSubLevel subLevel;
        private final Vector3d plotAnchor = new Vector3d();
        private final Vector3d relativeGoal = new Vector3d();
        private final Vector3d localGoal = new Vector3d();
        private final Quaterniond orientation = new Quaterniond();
        @Nullable
        private PhysicsConstraintHandle constraint;
        private final Vector3d bakedAnchor = new Vector3d();
        private final Quaterniond bakedOrientation = new Quaterniond();

        private DragSession(UUID playerId, ServerSubLevel subLevel) {
            this.playerId = playerId;
            this.subLevel = subLevel;
        }

        private void physicsTick(SubLevelPhysicsSystem physicsSystem) {
            if (subLevel.isRemoved()) {
                return;
            }
            PhysicsPipeline pipeline = physicsSystem.getPipeline();
            boolean frameMoved = constraint == null || !constraint.isValid()
                    || bakedAnchor.distanceSquared(plotAnchor) > 1.0E-6D
                    || Math.abs(bakedOrientation.dot(orientation)) < 0.99999D;
            if (frameMoved) {
                if (constraint != null) {
                    constraint.remove();
                    constraint = null;
                }
                constraint = pipeline.addConstraint(null, subLevel,
                        new FreeConstraintConfiguration(JOMLConversion.ZERO, plotAnchor, orientation));
                if (constraint == null) {
                    return;
                }
                bakedAnchor.set(plotAnchor);
                bakedOrientation.set(orientation);
            }
            float angularStiffness = CATConfig.SERVER.toolGunAngularStiffness.get().floatValue();
            float angularDamping = CATConfig.SERVER.toolGunAngularDamping.get().floatValue();
            float linearStiffness = CATConfig.SERVER.toolGunLinearStiffness.get().floatValue();
            float linearDamping = CATConfig.SERVER.toolGunLinearDamping.get().floatValue();
            // hasForceLimit=true：与 DriveShaftPhysics 相同，避免无限力弹飞结构
            double maxAngular = CATConfig.SERVER.toolGunMaxAngularForce.get();
            double maxLinear = CATConfig.SERVER.toolGunMaxLinearForce.get();
            boolean limitAngular = maxAngular > 0.0D;
            boolean limitLinear = maxLinear > 0.0D;
            for (ConstraintJointAxis axis : ConstraintJointAxis.ANGULAR) {
                constraint.setMotor(axis, 0.0D, angularStiffness, angularDamping, limitAngular, maxAngular);
            }
            Player player = subLevel.getLevel().getPlayerByUUID(playerId);
            if (player == null) {
                return;
            }
            double pt = physicsSystem.getPartialPhysicsTick();
            double eyeX = Mth.lerp(pt, player.xOld, player.getX());
            double eyeY = Mth.lerp(pt, player.yOld, player.getY()) + player.getEyeHeight();
            double eyeZ = Mth.lerp(pt, player.zOld, player.getZ());
            localGoal.set(relativeGoal).add(eyeX, eyeY, eyeZ);
            orientation.transformInverse(localGoal);
            constraint.setMotor(ConstraintJointAxis.LINEAR_X, localGoal.x(), linearStiffness, linearDamping, limitLinear, maxLinear);
            constraint.setMotor(ConstraintJointAxis.LINEAR_Y, localGoal.y(), linearStiffness, linearDamping, limitLinear, maxLinear);
            constraint.setMotor(ConstraintJointAxis.LINEAR_Z, localGoal.z(), linearStiffness, linearDamping, limitLinear, maxLinear);
        }

        private void onRemoved() {
            if (constraint != null) {
                constraint.remove();
                constraint = null;
            }
        }
    }
}

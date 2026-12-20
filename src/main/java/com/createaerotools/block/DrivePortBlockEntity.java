package com.createaerotools.block;

import com.createaerotools.CreateAeroTools;
import com.createaerotools.util.WorldSpace;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createmod.catnip.lang.Lang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 万向传动端口方块实体。
 * <p>
 * 安山端接入 Create 应力网络；黄铜端接万向轴。
 * 连接成功后两端通过 Create 原生传播（{@link #addPropagationLocations} /
 * {@link #propagateRotationTo}）合并为同一网络，不是自定义应力桥。
 */
public class DrivePortBlockEntity extends KineticBlockEntity implements dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor {
    private UUID portId = UUID.randomUUID();
    @Nullable
    private UUID partnerId;
    /** 主端负责物理同步与拉断检测。 */
    private boolean master;
    private double restLength;
    private DriveShaftKind shaftKind = DriveShaftKind.BRASS;
    private LinkStatus status = LinkStatus.DISCONNECTED;
    private boolean chunkUnloaded;
    private int cachedKineticSign;
    private boolean physicalShaft;

    /** Collision sleeve experiment is suspended, including links saved with its old marker. */
    public boolean hasPhysicalShaft() { return false; }
    private boolean assemblyMoving;

    void beginAssemblyMove() {
        assemblyMoving = true;
        if (isLinked()) DriveShaftPhysics.destroy(isMaster() ? portId : partnerId);
    }

    void finishAssemblyMove() {
        assemblyMoving = false;
        DriveLinkTracker.register(this);
    }

    @Override
    public Iterable<dev.ryanhcode.sable.sublevel.SubLevel> sable$getConnectionDependencies() {
        DrivePortBlockEntity other = DriveLinkTracker.partner(this);
        if (other == null || !portId.equals(other.partnerId())) return List.of();
        var containing = dev.ryanhcode.sable.companion.SableCompanion.INSTANCE.getContaining(other);
        if (containing == dev.ryanhcode.sable.companion.SableCompanion.INSTANCE.getContaining(this)) return List.of();
        return containing instanceof dev.ryanhcode.sable.sublevel.SubLevel sub && !sub.isRemoved()
                ? List.of(sub) : List.of();
    }

    @Override
    public Iterable<dev.ryanhcode.sable.sublevel.SubLevel> sable$getLoadingDependencies() {
        return sable$getConnectionDependencies();
    }

    @Override
    public void sable$physicsTick(dev.ryanhcode.sable.sublevel.ServerSubLevel sub,
                                 dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle handle, double dt) {
        if (!assemblyMoving) {
            DriveShaftPhysics.actorTick(this, sub, dt);
        }
    }

    public DrivePortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public UUID portId() {
        return portId;
    }

    @Nullable
    public UUID partnerId() {
        return partnerId;
    }

    public boolean isMaster() {
        return master && isLinked();
    }

    public boolean isLinked() {
        return partnerId != null;
    }

    public double restLength() {
        return restLength;
    }

    public DriveShaftKind shaftKind() {
        return shaftKind;
    }

    /**
     * 拉断长度。普通端口按轴类型规则；气动端口会覆盖，避免红石/滚轮行程自断。
     */
    public double snapLength() {
        return shaftKind.snapLength(restLength);
    }

    /** 是否主动驱动轴长（气动端口为 true）。 */
    public boolean controlsLength() {
        return false;
    }

    /**
     * 气动：仅当玩家/红石把目标长度拉离链接时的基准长度后才为 true，
     * 防止一连上就猛推结构。
     */
    public boolean wantsLengthActuation() {
        return false;
    }

    /** 物理弹簧 / 电机应维持的目标长度。 */
    public double desiredLength() {
        return restLength;
    }

    /** 是否应向 {@link #desiredLength()} 回弹（黄铜轴）。 */
    public boolean springsToTarget() {
        return shaftKind.springsToRestLength();
    }

    public LinkStatus status() {
        return status;
    }

    public Direction facing() {
        return getBlockState().getValue(DrivePortBlock.FACING);
    }

    public ItemInteractionResult handleShaft(Player player, ItemStack stack) {
        return DriveLinkTracker.handleShaft(this, player, stack);
    }

    public void bind(DrivePortBlockEntity partner, double length, boolean isMaster, DriveShaftKind kind) {
        physicalShaft = false;
        this.partnerId = partner.portId;
        this.master = isMaster;
        this.restLength = length;
        this.shaftKind = kind;
        this.status = LinkStatus.CONNECTED;
        notifyUpdate();
    }

    public void clearLink() {
        physicalShaft = false;
        boolean wasLive = status == LinkStatus.CONNECTED;
        partnerId = null;
        cachedKineticSign = 0;
        master = false;
        restLength = 0.0D;
        shaftKind = DriveShaftKind.BRASS;
        status = LinkStatus.DISCONNECTED;
        notifyUpdate();
        if (wasLive) {
            rebuildKineticLinks();
        }
    }

    void setStatus(LinkStatus status) {
        if (this.status == status) {
            return;
        }
        LinkStatus previous = this.status;
        this.status = status;
        sendData();
        if (previous == LinkStatus.CONNECTED || status == LinkStatus.CONNECTED) {
            rebuildKineticLinks();
        }
    }

    /**
     * 重新跑 Create 邻居发现，使轴连接作为真实动能边出现/消失。
     */
    public void rebuildKineticLinks() {
        if (level == null || level.isClientSide) {
            return;
        }
        detachKinetics();
        removeSource();
        attachKinetics();
    }

    private boolean carriesLiveShaft(DrivePortBlockEntity other) {
        return isLinked()
                && status == LinkStatus.CONNECTED
                && other != null
                && other.getLevel() == level
                && !other.isRemoved()
                && partnerId != null
                && partnerId.equals(other.portId())
                && other.partnerId() != null
                && other.partnerId().equals(portId)
                && other.status == LinkStatus.CONNECTED;
    }

    /**
     * 沿安山端动能轴的有符号 1:1 传动比。两端世界轴向相反则取反。
     */
    private float kineticRatio(DrivePortBlockEntity other) {
        return cachedKineticSign == 0 ? measuredKineticSign(other, 0) : cachedKineticSign;
    }

    private int measuredKineticSign(DrivePortBlockEntity other, int previous) {
        Vec3 axisA = WorldSpace.worldNormal(this, facing().getOpposite());
        Vec3 axisB = WorldSpace.worldNormal(other, other.facing().getOpposite());
        double dot = axisA.dot(axisB);
        if (previous != 0 && Math.abs(dot) < 0.1D) return previous;
        return dot < 0.0D ? -1 : 1;
    }

    void refreshKineticSign(DrivePortBlockEntity other) {
        int sign = measuredKineticSign(other, cachedKineticSign);
        int previous = cachedKineticSign;
        int otherPrevious = other.cachedKineticSign;
        cachedKineticSign = sign;
        other.cachedKineticSign = sign;
        if ((previous != 0 && previous != sign) || (otherPrevious != 0 && otherPrevious != sign)) {
            rebuildKineticLinks();
            other.rebuildKineticLinks();
        }
    }

    @Override
    public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        super.addPropagationLocations(block, state, neighbours);
        if (status != LinkStatus.CONNECTED || !isLinked()) {
            return neighbours;
        }
        DrivePortBlockEntity partner = DriveLinkTracker.partner(this);
        if (partner != null && !partner.isRemoved() && partner.getLevel() == level) {
            neighbours.add(partner.getBlockPos());
        }
        return neighbours;
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState stateFrom, BlockState stateTo,
                                     BlockPos diff, boolean connectedViaAxes, boolean connectedViaCogs) {
        if (target instanceof DrivePortBlockEntity other && carriesLiveShaft(other)) {
            return kineticRatio(other);
        }
        return super.propagateRotationTo(target, stateFrom, stateTo, diff, connectedViaAxes, connectedViaCogs);
    }

    @Override
    public boolean isCustomConnection(KineticBlockEntity other, BlockState state, BlockState otherState) {
        return other instanceof DrivePortBlockEntity port && carriesLiveShaft(port);
    }

    @Override
    public void tick() {
        super.tick();
        if (level != null && !level.isClientSide) {
            // Assembly moves are synchronous. A surviving old endpoint means the move aborted.
            if (assemblyMoving && !isRemoved()) finishAssemblyMove();
            DriveLinkTracker.tick(this);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        chunkUnloaded = false;
        DriveLinkTracker.register(this);
    }

    @Override
    public void remove() {
        if (assemblyMoving) {
            DriveLinkTracker.unregister(this);
        } else if (chunkUnloaded) {
            DriveLinkTracker.onChunkUnloaded(this);
        } else if (level != null && !level.isClientSide) {
            DriveLinkTracker.onBlockGone(this);
        } else {
            DriveLinkTracker.unregister(this);
        }
        super.remove();
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloaded = true;
        DriveLinkTracker.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public AABB getRenderBoundingBox() {
        DrivePortBlockEntity partner = DriveLinkTracker.partner(this);
        if (partner == null || level == null) {
            return super.getRenderBoundingBox();
        }
        // 用世界锚点，避免跨结构时混用 plot 局部 BlockPos
        Vec3 a = WorldSpace.worldLinkAnchor(this, facing());
        Vec3 b = WorldSpace.worldLinkAnchor(partner, partner.facing());
        return new AABB(a, b).inflate(2.0D);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putUUID("PortId", portId);
        tag.putBoolean("PhysicalShaft", physicalShaft);
        if (partnerId != null) {
            tag.putUUID("PartnerId", partnerId);
            tag.putBoolean("Master", master);
            tag.putDouble("RestLength", restLength);
            tag.putString("ShaftKind", shaftKind.name());
        }
        tag.putString("LinkStatus", status.name());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        physicalShaft = false;
        UUID previous = portId;
        if (tag.hasUUID("PortId")) {
            portId = tag.getUUID("PortId");
        }
        if (level != null && !previous.equals(portId)) {
            DriveLinkTracker.reregister(this, previous);
        }
        if (tag.hasUUID("PartnerId")) {
            partnerId = tag.getUUID("PartnerId");
            master = tag.getBoolean("Master");
            restLength = tag.getDouble("RestLength");
            try {
                shaftKind = DriveShaftKind.valueOf(tag.getString("ShaftKind"));
            } catch (IllegalArgumentException ignored) {
                shaftKind = DriveShaftKind.BRASS;
            }
        } else {
            partnerId = null;
            master = false;
            restLength = 0.0D;
            shaftKind = DriveShaftKind.BRASS;
        }
        try {
            status = LinkStatus.valueOf(tag.getString("LinkStatus"));
        } catch (IllegalArgumentException ignored) {
            status = isLinked() ? LinkStatus.WAITING : LinkStatus.DISCONNECTED;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        Lang.builder(CreateAeroTools.MOD_ID)
                .translate("goggle.drive_header")
                .forGoggles(tooltip);

        ChatFormatting statusColor = switch (status) {
            case CONNECTED -> ChatFormatting.GREEN;
            case WAITING, CONFLICT -> ChatFormatting.YELLOW;
            case DISCONNECTED -> ChatFormatting.DARK_GRAY;
        };
        Lang.builder(CreateAeroTools.MOD_ID)
                .translate("goggle.drive_status",
                        Component.translatable(status.key()).withStyle(statusColor))
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        if (!isLinked()) {
            return true;
        }

        Lang.builder(CreateAeroTools.MOD_ID)
                .translate("goggle.drive_kind",
                        Component.translatable(shaftKind.descriptionKey())
                                .withStyle(ChatFormatting.GOLD))
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        DrivePortBlockEntity partner = DriveLinkTracker.partner(this);
        double length = partner == null
                ? restLength
                : WorldSpace.worldLinkAnchor(this, facing())
                        .distanceTo(WorldSpace.worldLinkAnchor(partner, partner.facing()));
        double snapAt = snapLength();

        Lang.builder(CreateAeroTools.MOD_ID)
                .translate("goggle.drive_length", String.format("%.1f", length))
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        if (shaftKind == DriveShaftKind.BRASS) {
            Lang.builder(CreateAeroTools.MOD_ID)
                    .translate("goggle.drive_rest", String.format("%.1f", restLength))
                    .style(ChatFormatting.GRAY)
                    .forGoggles(tooltip);
        }

        Lang.builder(CreateAeroTools.MOD_ID)
                .translate("goggle.drive_snap", String.format("%.1f", snapAt))
                .style(ChatFormatting.DARK_GRAY)
                .forGoggles(tooltip);

        if (Double.isFinite(snapAt) && snapAt > 0.05D) {
            double stretchPct = length / snapAt * 100.0D;
            ChatFormatting stretchColor = stretchPct >= 90.0D
                    ? ChatFormatting.RED
                    : stretchPct >= 70.0D ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
            Lang.builder(CreateAeroTools.MOD_ID)
                    .translate("goggle.drive_stretch_pct", String.format("%.0f", stretchPct))
                    .style(stretchColor)
                    .forGoggles(tooltip);
        }

        if (Math.abs(getSpeed()) > 0.05F) {
            Lang.builder(CreateAeroTools.MOD_ID)
                    .translate("goggle.drive_speed", String.format("%.1f", getSpeed()))
                    .style(ChatFormatting.AQUA)
                    .forGoggles(tooltip);
        }
        return true;
    }

    public enum LinkStatus {
        /** 未连接 */
        DISCONNECTED("createaerotools.goggle.drive_disconnected"),
        /** 已记录对端，但对端未就绪（组装中等） */
        WAITING("createaerotools.goggle.drive_waiting"),
        /** 正常传递应力 */
        CONNECTED("createaerotools.goggle.drive_connected"),
        /** 转速冲突 */
        CONFLICT("createaerotools.goggle.drive_conflict");

        private final String key;

        LinkStatus(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }
}

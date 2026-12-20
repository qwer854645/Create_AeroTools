package com.createaerotools.block;

import com.createaerotools.config.CATConfig;
import com.createaerotools.index.CATItems;
import com.createaerotools.item.DriveShaftItem;
import net.minecraft.world.item.ItemStack;

/**
 * 万向轴材质：黄铜回弹到链接长度；安山自由伸缩，固定最大长度拉断。
 */
public enum DriveShaftKind {
    BRASS,
    ANDESITE,
    VARIABLE,
    SMART,
    FIXED;

    public boolean fixedLength() { return this == FIXED; }

    public boolean advanced() { return this == VARIABLE || this == SMART; }
    public boolean redstoneControlled() { return this == SMART; }

    public String descriptionKey() {
        return switch (this) {
            case BRASS -> "item.createaerotools.drive_shaft";
            case ANDESITE -> "item.createaerotools.andesite_drive_shaft";
            case VARIABLE -> "item.createaerotools.variable_spring_shaft";
            case SMART -> "item.createaerotools.smart_spring_shaft";
            case FIXED -> "item.createaerotools.andesite_universal_shaft";
        };
    }

    public boolean springsToRestLength() {
        return this == BRASS;
    }

    /** 拉断长度：黄铜相对链接基准；安山用配置的绝对上限。 */
    public double snapLength(double restLength) {
        return switch (this) {
            case FIXED -> Double.POSITIVE_INFINITY;
            case VARIABLE, SMART -> {
                double max = pneumaticMaxLength();
                yield max > 0 ? max * CATConfig.SERVER.pneumaticBreakPercent.get() / 100.0D : Double.POSITIVE_INFINITY;
            }
            case BRASS -> {
                yield com.createaerotools.util.DriveTravel.brassSnapLength(restLength,
                        CATConfig.SERVER.driveBrassBreakPercent.get(), CATConfig.SERVER.driveBrassMinStretch.get());
            }
            case ANDESITE -> {
                double max = CATConfig.SERVER.driveAndesiteMaxLength.get();
                yield max > 0.0D ? max : Double.POSITIVE_INFINITY;
            }
        };
    }

    public double maxLinkLength() {
        return switch (this) {
            case FIXED -> CATConfig.SERVER.driveAndesiteMaxLength.get();
            case VARIABLE, SMART -> pneumaticMaxLength();
            case BRASS -> CATConfig.SERVER.driveMaxDistance.get();
            case ANDESITE -> CATConfig.SERVER.driveAndesiteMaxLength.get();
        };
    }

    /** 气动端口上该材质的行程 / 链接上限。 */
    public double pneumaticMaxLength() {
        return switch (this) {
            case BRASS, SMART -> CATConfig.SERVER.pneumaticBrassMaxLength.get();
            case ANDESITE, VARIABLE, FIXED -> CATConfig.SERVER.pneumaticAndesiteMaxLength.get();
        };
    }

    /** 按端口类型选择链接上限：气动用气动配置，传动用传动配置。 */
    public double maxLinkLengthFor(DrivePortBlockEntity port) {
        return maxLinkLength();
    }

    public ItemStack asStack() {
        return switch (this) {
            case BRASS -> CATItems.DRIVE_SHAFT.asStack();
            case ANDESITE -> CATItems.ANDESITE_DRIVE_SHAFT.asStack();
            case VARIABLE -> CATItems.VARIABLE_SPRING_SHAFT.asStack();
            case SMART -> CATItems.SMART_SPRING_SHAFT.asStack();
            case FIXED -> CATItems.ANDESITE_UNIVERSAL_SHAFT.asStack();
        };
    }

    public static DriveShaftKind from(ItemStack stack) {
        if (stack.getItem() instanceof DriveShaftItem shaft) {
            return shaft.kind();
        }
        return BRASS;
    }
}

package com.circulation.prototype_eng.integration.botania;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.block.HatchBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import vazkii.botania.api.wand.IWandHUD;
import vazkii.botania.api.wand.IWandable;
import vazkii.botania.client.core.handler.HUDHandler;
import vazkii.botania.common.item.ItemTwigWand;

public final class ManaHatchBlock extends HatchBlock<ManaHatchTile> implements IWandHUD, IWandable {
    private final int level;
    private final HatchMode mode;

    public ManaHatchBlock(int level, HatchMode mode) {
        super(new ResourceLocation(Tags.MOD_ID, switch (mode) {
            case INPUT -> "mana_input_hatch_" + level;
            case OUTPUT -> "mana_output_hatch_" + level;
            case MIXED -> "mana_mixed_hatch_" + level;
        }), ManaHatchTile.class, 5);
        this.level = level;
        this.mode = mode;
    }

    @Override
    protected ManaHatchTile createHatch(World world, IBlockState state) {
        return new ManaHatchTile(level, mode);
    }

    @Override
    protected NBTTagCompound itemDropData(ManaHatchTile tile) {
        return tile.saveForItemDrop();
    }

    @Override
    public boolean isOpaqueCube(@NotNull IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(@NotNull IBlockState state) {
        return false;
    }

    double manaSurfaceInset() {
        return (level <= 2 ? 3 : 2) / 16.0;
    }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing face, float hitX, float hitY, float hitZ) {
        return false;
    }

    @Override
    public boolean onUsedByWand(EntityPlayer player, ItemStack wand, World world, BlockPos pos, EnumFacing face) {
        if (!player.isSneaking() || ItemTwigWand.getBindMode(wand)) return false;
        var tile = getTileEntity(world, pos);
        return tile != null && tile.clearBinding(player, wand, face);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderHUD(Minecraft minecraft, ScaledResolution resolution, World world, BlockPos pos) {
        var tile = getTileEntity(world, pos);
        if (tile == null) return;
        int capacity = tile.configuredCapacity();
        HUDHandler.drawSimpleManaHUD(0x4443ff, Math.min(tile.getCurrentMana(), capacity), capacity, getLocalizedName(), resolution);
    }
}

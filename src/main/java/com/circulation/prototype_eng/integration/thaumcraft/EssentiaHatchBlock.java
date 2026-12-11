package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.orientation.IOrientationStrategy;
import ae2.api.orientation.OrientationStrategies;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.block.HatchBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IEssentiaContainerItem;
import thaumcraft.api.blocks.ILabelable;
import thaumcraft.api.items.ItemsTC;

public final class EssentiaHatchBlock extends HatchBlock<EssentiaHatchTile> implements ILabelable {
    private final boolean input;

    public EssentiaHatchBlock(boolean input) {
        super(new ResourceLocation(Tags.MOD_ID, input ? "essentia_input_hatch" : "essentia_output_hatch"), EssentiaHatchTile.class, 5);
        this.input = input;
        setDefaultState(getOrientationStrategy().setFacing(blockState.getBaseState(), EnumFacing.DOWN));
    }

    static @Nullable Aspect singleAspect(@Nullable AspectList aspects) {
        return aspects == null || aspects.size() != 1 ? null : aspects.getAspects()[0];
    }

    private static TextComponentTranslation aspectName(@Nullable Aspect aspect) {
        return new TextComponentTranslation(aspect == null ? "chat.prototype_eng.essentia_hatch.none" : aspect.getName());
    }

    private static boolean canEdit(EntityPlayer player, BlockPos pos, EnumFacing face, ItemStack held) {
        return player.world.isBlockModifiable(player, pos) && player.canPlayerEdit(pos, face, held);
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.facing();
    }

    @Override
    protected EssentiaHatchTile createHatch(World world, IBlockState state) {
        var tile = new EssentiaHatchTile(input);
        tile.syncOrientationFromBlockState(state);
        return tile;
    }

    @Override
    protected NBTTagCompound itemDropData(EssentiaHatchTile tile) {
        return tile.saveForItemDrop();
    }

    @Override
    public boolean applyLabel(EntityPlayer player, BlockPos pos, EnumFacing face, ItemStack stack) {
        var world = player.world;
        if (world.isRemote || !canEdit(player, pos, face, stack) || !(stack.getItem() instanceof IEssentiaContainerItem label))
            return false;
        var tile = getTileEntity(world, pos);
        if (tile == null || tile.label() != null) return false;
        var aspect = singleAspect(label.getAspects(stack));
        if (aspect == null) {
            var contents = tile.contents();
            if (contents.size() == 1) aspect = (Aspect) contents.getFirst().what().getReadOnlyStack();
        }
        return aspect != null && tile.setLabel(aspect);
    }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing face, float hitX, float hitY, float hitZ) {
        var tile = getTileEntity(world, pos);
        if (tile == null) return false;
        var held = player.getHeldItem(hand);
        if (!held.isEmpty() || hand != EnumHand.MAIN_HAND || !player.getHeldItemOffhand().isEmpty()) return false;
        var label = tile.label();
        if (player.isSneaking()) {
            if (label == null || !canEdit(player, pos, face, held)) return false;
            if (!world.isRemote && tile.setLabel(null)) {
                var returned = new ItemStack(ItemsTC.label);
                ((IEssentiaContainerItem) returned.getItem()).setAspects(returned, new AspectList().add(label, 1));
                ItemHandlerHelper.giveItemToPlayer(player, returned);
            }
        } else if (!world.isRemote) {
            var contents = tile.contents();
            var detail = new TextComponentString("");
            long total = 0;
            for (var entry : contents) {
                if (total != 0) detail.appendText(", ");
                detail.appendSibling(entry.what().getDisplayName().createCopy()).appendText(" × " + entry.amount());
                total += entry.amount();
            }
            if (contents.isEmpty()) detail.appendSibling(aspectName(null));
            player.sendMessage(new TextComponentTranslation("chat.prototype_eng.essentia_hatch.contents",
                total, tile.capacity(), detail, aspectName(label),
                new TextComponentTranslation("chat.prototype_eng.essentia_hatch.face." + tile.getForward().getName())));
        }
        return true;
    }
}

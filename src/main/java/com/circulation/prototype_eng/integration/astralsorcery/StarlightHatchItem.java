package com.circulation.prototype_eng.integration.astralsorcery;

import mezz.jei.api.ingredients.ISlowRenderItem;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.fml.common.Optional;

@Optional.Interface(iface = "mezz.jei.api.ingredients.ISlowRenderItem", modid = "jei")
final class StarlightHatchItem extends ItemBlock implements ISlowRenderItem {
    StarlightHatchItem(StarlightHatchBlock hatch) {
        super(hatch);
    }
}

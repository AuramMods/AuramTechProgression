package art.arcane.auramtechprogression.mixin.storagous;

import com.refinedmods.refinedstorage.apiimpl.autocrafting.preview.FluidCraftingPreviewElement;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.preview.ItemCraftingPreviewElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = {ItemCraftingPreviewElement.class, FluidCraftingPreviewElement.class}, remap = false)
public interface PreviewAccess {
    @Accessor("available") int auram$available();
    @Accessor("toCraft") int auram$missing();
}

package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.networking.energy.IEnergySource;
import appeng.menu.me.common.MEStorageMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MEStorageMenu.class, remap = false)
public interface StorageMenuAccess {
    @Accessor("powerSource")
    IEnergySource auram$getPowerSource();
}

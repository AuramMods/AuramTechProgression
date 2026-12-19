package art.arcane.auramtechprogression.compat.quantum;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

final class ObserverOwners extends SavedData {
    private final CompoundTag owners;

    private ObserverOwners(CompoundTag owners) {
        this.owners = owners;
    }

    static ObserverOwners get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                ObserverOwners::new, () -> new ObserverOwners(new CompoundTag()), "auram_qcraft_observer_owners");
    }

    void place(BlockPos pos, ServerPlayer player) {
        owners.putUUID(Long.toString(pos.asLong()), player.getUUID());
        setDirty();
    }

    void remove(BlockPos pos) {
        String key = Long.toString(pos.asLong());
        if (owners.contains(key)) {
            owners.remove(key);
            setDirty();
        }
    }

    ServerPlayer owner(ServerLevel level, BlockPos pos) {
        String key = Long.toString(pos.asLong());
        if (!owners.hasUUID(key)) return null;
        var player = level.getServer().getPlayerList().getPlayer(owners.getUUID(key));
        return GameplaySkillXp.eligible(player) && player.serverLevel() == level ? player : null;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        return tag.merge(owners);
    }
}

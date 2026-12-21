package art.arcane.auramtechprogression.compat.pneumatics;

import java.util.UUID;

public final class PumpCycle {
    private UUID operator;

    public boolean step(UUID player, int before, int after, boolean producedAir) {
        if (after <= before) return false;
        if (before == 0) operator = player;
        if (!player.equals(operator)) operator = null;
        if (after != 100 || operator == null) return false;
        operator = null;
        return producedAir;
    }
}

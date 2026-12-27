package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.piston.PistonBaseBlock;

import javax.annotation.Nullable;

/** Tracks the rejected pull for one server block event, independently in each level. */
public final class PistonPullSync {
    public interface Holder {
        PistonPullSync spark108$pullSync();
    }

    @Nullable private BlockPos denied;

    public void beginEvent() {
        denied = null;
    }

    public void deny(BlockPos piston) {
        denied = piston.immutable();
    }

    public int clientAction(BlockPos piston, int action) {
        // Vanilla still retracts the head when moveBlocks fails. A CONTRACT packet would make
        // the client run the pull again without the server's island limits.
        return action == PistonBaseBlock.TRIGGER_CONTRACT && piston.equals(denied)
                ? PistonBaseBlock.TRIGGER_DROP : action;
    }
}

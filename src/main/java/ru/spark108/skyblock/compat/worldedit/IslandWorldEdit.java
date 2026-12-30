package ru.spark108.skyblock.compat.worldedit;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.neoforge.NeoForgeAdapter;
import com.sk89q.worldedit.neoforge.NeoForgeWorldEdit;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.protection.IslandBounds;

/** Loaded on the server only after the WorldEdit mod check. No edits or command permissions are granted. */
public final class IslandWorldEdit {
    private static final ResourceLocation CUI = ResourceLocation.fromNamespaceAndPath("worldedit", "cui");

    private IslandWorldEdit() {}

    public static void select(ServerPlayer player, IslandBounds.Selection bounds) {
        var api = NeoForgeWorldEdit.inst;
        var world = api.getWorld(player.serverLevel());
        var session = api.getSession(player);
        session.setRegionSelector(world, new CuboidRegionSelector(world, point(bounds.min()), point(bounds.max())));
        if (session.hasCUISupport() && player.connection.hasChannel(CUI)) {
            session.dispatchCUISelection(NeoForgeAdapter.adaptPlayer(player));
        }
    }

    private static BlockVector3 point(BlockPos pos) {
        return BlockVector3.at(pos.getX(), pos.getY(), pos.getZ());
    }
}

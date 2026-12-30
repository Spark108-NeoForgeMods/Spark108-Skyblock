package ru.spark108.skyblock.gui;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;

public final class GuiCommand {
    private GuiCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("gui").executes(context -> {
            ServerPlayer player = context.getSource().getPlayerOrException();
            if (!PermissionBridge.has(player, PermissionBridge.Node.OPEN)) {
                context.getSource().sendFailure(ComponentBuilder.text("missing_permissions"));
                return 0;
            }
            SkyBlock.getNetwork().openFor(player);
            return 1;
        });
    }
}

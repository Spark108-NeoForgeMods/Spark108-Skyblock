package ru.spark108.skyblock.gui.client.screen.edit;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.base.list.SelectableListScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.data.Team;

import java.util.Set;
import java.util.UUID;

public class EditSpawnsScreen extends SelectableListScreen<BlockPos> {

    private final UUID teamId;
    private Button removeButton;

    public EditSpawnsScreen(Team team, BaseScreen prev) {
        super(ComponentBuilder.text("remove_spawns"), team.getPossibleSpawns().stream()
                .map(TemplatesConfig.Spawn::pos).distinct().toList(), prev);
        this.teamId = team.getId();
    }

    @Override
    protected Component label(BlockPos pos) {
        return Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    @Override
    protected void addActions() {
        this.removeButton = this.action(10, 142, ComponentBuilder.text("remove"), () -> {
            Set<BlockPos> positions = this.getSelectedValues();
            this.minecraft.pushGuiLayer(new YouSureScreen(this, ComponentBuilder.text("you_sure_remove_spawns", positions.size()), () -> {
                SkyBlock.getNetwork().handleRemoveSpawns(this.teamId, positions);
                this.minecraft.popGuiLayer();
            }));
        });
        this.addBack(156);
    }

    @Override
    protected void updateActions(int count) {
        this.removeButton.active = count > 0 && count < this.values.size();
    }
}

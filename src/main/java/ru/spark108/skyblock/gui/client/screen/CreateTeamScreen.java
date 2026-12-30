package ru.spark108.skyblock.gui.client.screen;

import ru.spark108.skyblock.gui.client.ui.UiEditBox;
import ru.spark108.skyblock.client.screens.ChoosePaletteScreen;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.template.TemplatePreview;
import ru.spark108.skyblock.template.TemplatePreviewRenderer;
import ru.spark108.skyblock.util.NameGenerator;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import java.util.*;

public class CreateTeamScreen extends BaseScreen {

    private static final int PAGE_SIZE = 6;
    private static final int PREVIEW_SIZE = 106;
    private static final Component NAME_COMPONENT = ComponentBuilder.text("name");
    private static final Component TEMPLATE_COMPONENT = ComponentBuilder.raw("template");
    private static final Component SETTINGS_COMPONENT = ComponentBuilder.text("settings");
    private static final Component CREATE = ComponentBuilder.button("create");
    private static final Component ABORT = ComponentBuilder.button("abort");
    private static final Component TITLE = ComponentBuilder.title("create_team");
    private static final Component ALLOW_VISITS = ComponentBuilder.text("allow_visits");
    private static final Component ALLOW_REQUESTS = ComponentBuilder.text("allow_requests");

    private final Map<String, ConfiguredTemplate> structureCache = new HashMap<>();
    private final Map<String, TemplatePreviewRenderer> renderStructureCache = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final Map<String, Button> visibleOptions = new HashMap<>();
    private final List<String> templates;
    private final RegistryAccess registryAccess;
    private String currTemplate;
    private String teamName;
    private boolean pickingTemplate;
    private int page;
    private Button palette;
    private boolean allowVisits;
    private boolean allowJoinRequests;
    private Optional<Integer> paletteIndex = Optional.empty();

    public CreateTeamScreen() {
        super(TITLE, 308, 232);
        this.templates = TemplateLoader.getTemplateNames();
        Minecraft minecraft = Minecraft.getInstance();
        this.registryAccess = minecraft.level != null ? minecraft.level.registryAccess() : null;
        this.teamName = minecraft.player != null ? minecraft.player.getGameProfile().getName() : "";
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new CreateTeamScreen());
    }

    @Override
    protected void initContent() {
        if (this.templates.isEmpty()) {
            Minecraft.getInstance().setScreen(null);
            //noinspection ConstantConditions
            Minecraft.getInstance().player.sendSystemMessage(ComponentBuilder.text("empty_templates").withStyle(ChatFormatting.BOLD, ChatFormatting.RED));
            return;
        }

        if (this.currTemplate == null) this.currTemplate = this.templates.getFirst();
        this.addRenderableWidget(Ui.tab(this.x(10), this.y(26), 144, 18, SETTINGS_COMPONENT, !this.pickingTemplate,
                () -> this.openPage(false, 0)));
        this.addRenderableWidget(Ui.tab(this.x(154), this.y(26), 144, 18, TEMPLATE_COMPONENT, this.pickingTemplate,
                () -> this.openPage(true, this.templates.indexOf(this.currTemplate) / PAGE_SIZE)));
        this.visibleOptions.clear();
        if (this.pickingTemplate) this.addTemplates();
        else this.addSettings();

        this.palette = this.addRenderableWidget(Ui.button(this.x(10), this.y(180), 110, 18,
                ComponentBuilder.text("palette"), () -> {
                    ConfiguredTemplate template = this.structureCache.get(this.currTemplate);
                    if (template != null && template.canSelectPalette()) {
                        this.minecraft.pushGuiLayer(new ChoosePaletteScreen(template, this.registryAccess,
                                index -> this.setPaletteIndex(template, index), this::resetPaletteIndex));
                    }
                }));
        this.palette.setTooltip(Tooltip.create(SkyComponents.SCREEN_SELECT_PALETTE));
        this.updatePreview();
        this.addRenderableWidget(Ui.button(this.x(10), this.y(205), 142, 18, CREATE, this::create));
        this.addRenderableWidget(Ui.button(this.x(156), this.y(205), 142, 18, ABORT, this::onClose));
    }

    private void create() {
        if (this.teamName.isBlank()) {
            this.teamName = NameGenerator.randomName(new Random());
            this.openPage(false, 0);
        } else {
            SkyBlock.getNetwork().handleCreateTeam(this.teamName.strip(), this.currTemplate,
                    this.paletteIndex, this.allowVisits, this.allowJoinRequests);
        }
    }

    private void openPage(boolean templates, int page) {
        this.pickingTemplate = templates;
        this.page = Math.clamp(page, 0, (this.templates.size() - 1) / PAGE_SIZE);
        this.rebuildWidgets();
    }

    private void addSettings() {
        UiEditBox name = new UiEditBox(this.font, this.x(126), this.y(67), 172, 20, NAME_COMPONENT);
        name.setMaxLength(Team.MAX_NAME_LENGTH);
        name.setValue(this.teamName);
        name.setResponder(value -> this.teamName = value);
        this.addRenderableWidget(name);
        this.addRenderableWidget(Ui.toggle(this.x(126), this.y(97), 172, 20, ALLOW_VISITS,
                () -> this.allowVisits, () -> this.allowVisits = !this.allowVisits));
        this.addRenderableWidget(Ui.toggle(this.x(126), this.y(121), 172, 20, ALLOW_REQUESTS,
                () -> this.allowJoinRequests, () -> this.allowJoinRequests = !this.allowJoinRequests));
    }

    private void addTemplates() {
        int start = this.page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < this.templates.size(); i++) {
            String id = this.templates.get(start + i);
            Button option = this.addRenderableWidget(Ui.segment(this.x(126), this.y(49 + 21 * i), 172, 19,
                    Component.empty(), () -> this.currTemplate.equals(id), () -> {
                        if (this.paletteIndex.isPresent()) this.renderStructureCache.remove(this.currTemplate);
                        this.paletteIndex = Optional.empty();
                        this.currTemplate = id;
                        this.updatePreview();
                    }));
            this.visibleOptions.put(id, option);
            this.updateOption(id, option);
        }
        if (this.templates.size() > PAGE_SIZE) {
            this.addRenderableWidget(Ui.button(this.x(126), this.y(180), 45, 18, Component.literal("<"),
                    () -> this.openPage(true, this.page - 1))).active = this.page > 0;
            this.addRenderableWidget(Ui.button(this.x(253), this.y(180), 45, 18, Component.literal(">"),
                    () -> this.openPage(true, this.page + 1))).active = start + PAGE_SIZE < this.templates.size();
        }
    }

    private ConfiguredTemplate metadata(String id) {
        ConfiguredTemplate template = this.structureCache.get(id);
        return template != null ? template : TemplateLoader.getConfiguredTemplate(id);
    }

    private void updateOption(String id, Button option) {
        // A server can advertise a template for which the client has only the ID.
        ConfiguredTemplate template = this.metadata(id);
        String name = template == null ? id : template.getNameComponent().getString();
        String description = template == null ? "" : template.getDescriptionComponent().getString();
        option.setMessage(Component.literal(TextHelper.shorten(this.font, name, 162)));
        option.setTooltip(Tooltip.create(Component.literal(description.isBlank() ? name : name + "\n" + description)));
    }

    private void updatePreview() {
        ConfiguredTemplate template = this.structureCache.get(this.currTemplate);
        this.palette.visible = template != null && template.canSelectPalette();
        if (template == null) {
            if (this.pending.add(this.currTemplate)) SkyBlock.getNetwork().requestTemplateFromServer(this.currTemplate);
        } else {
            this.renderStructureCache.computeIfAbsent(this.currTemplate, key -> this.renderer(template));
        }
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        if (!this.pickingTemplate) {
            g.drawString(this.font, NAME_COMPONENT, this.x(127), this.y(54), Ui.theme().muted(), false);
        } else if (this.templates.size() > PAGE_SIZE) {
            String status = (this.page + 1) + " / " + Math.ceilDiv(this.templates.size(), PAGE_SIZE);
            g.drawString(this.font, status, this.x(212 - this.font.width(status) / 2), this.y(185), Ui.theme().muted(), false);
        }
        Ui.row(g, this.x(10), this.y(49), 110, 126, false);
        ConfiguredTemplate template = this.metadata(this.currTemplate);
        String label = template == null ? this.currTemplate : template.getNameComponent().getString();
        String shortName = TextHelper.shorten(this.font, label, 102);
        g.drawString(this.font, shortName, this.x(65 - this.font.width(shortName) / 2), this.y(161), Ui.theme().accent(), false);
        TemplatePreviewRenderer renderer = this.renderStructureCache.get(this.currTemplate);
        if (renderer != null) {
            g.enableScissor(this.x(11), this.y(50), this.x(119), this.y(159));
            g.pose().pushPose();
            g.pose().translate(this.x(12), this.y(51), 0);
            renderer.render(g);
            g.pose().popPose();
            g.disableScissor();
        }
    }

    private TemplatePreviewRenderer renderer(ConfiguredTemplate template) {
        return new TemplatePreviewRenderer(new TemplatePreview(template), new TemplatePreviewRenderer.Area(PREVIEW_SIZE));
    }

    private void resetPaletteIndex() {
        this.paletteIndex = Optional.empty();
        this.renderStructureCache.remove(this.currTemplate);
        ConfiguredTemplate template = this.structureCache.get(this.currTemplate);
        if (template != null) this.renderStructureCache.put(this.currTemplate, this.renderer(template));
    }

    private void setPaletteIndex(ConfiguredTemplate template, int index) {
        this.paletteIndex = Optional.of(index);
        this.renderStructureCache.put(this.currTemplate, new TemplatePreviewRenderer(
                new TemplatePreview(template), new TemplatePreviewRenderer.Area(PREVIEW_SIZE), this.registryAccess, index));
    }

    public void addStructureToCache(String name, ConfiguredTemplate template) {
        this.pending.remove(name);
        this.structureCache.put(name, template);
        Button option = this.visibleOptions.get(name);
        if (option != null) this.updateOption(name, option);
        if (name.equals(this.currTemplate)) this.updatePreview();
    }
}

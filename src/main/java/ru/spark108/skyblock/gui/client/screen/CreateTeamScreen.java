package ru.spark108.skyblock.gui.client.screen;

import ru.spark108.skyblock.gui.client.ui.UiEditBox;
import ru.spark108.skyblock.gui.client.screen.info.AllTeamsScreen;
import ru.spark108.skyblock.gui.client.screen.notification.InformationScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.client.screens.ChoosePaletteScreen;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.template.TemplateOffer;
import ru.spark108.skyblock.template.TemplatePreview;
import ru.spark108.skyblock.template.TemplatePreviewRenderer;
import ru.spark108.skyblock.util.NameGenerator;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import javax.annotation.Nonnull;
import java.util.*;
import java.util.function.Predicate;

public class CreateTeamScreen extends BaseScreen {

    private static final int PAGE_SIZE = 6;
    private static final int TOP = 34;
    private static final int OPTIONS_TOP = TOP + 22;
    private static final Component ACCESS_COMPONENT = ComponentBuilder.text("protection.access");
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
    private List<String> templates;
    private int templateRevision;
    private boolean noAccessibleTemplates;
    private boolean mayCreate;
    private boolean submitted;
    private TemplateOffer previewOffer;
    private List<FormattedCharSequence> priceHint = List.of();
    private List<FormattedCharSequence> accessHint = List.of();
    private final RegistryAccess registryAccess;
    private final AllTeamsScreen previous;
    private String currTemplate;
    private String teamName;
    private boolean pickingTemplate;
    private int page;
    private Button palette;
    private Button createButton;
    private boolean allowVisits;
    private boolean allowJoinRequests;
    private Optional<Integer> paletteIndex = Optional.empty();

    public CreateTeamScreen() {
        super(TITLE, 308, 232);
        Minecraft minecraft = Minecraft.getInstance();
        this.previous = minecraft.screen instanceof AllTeamsScreen directory ? directory : null;
        this.registryAccess = minecraft.level != null ? minecraft.level.registryAccess() : null;
        this.teamName = minecraft.player != null ? minecraft.player.getGameProfile().getName() : "";
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new CreateTeamScreen());
    }

    @Override
    protected boolean wideLayout() {
        return true;
    }

    @Override
    public void onClose() {
        if (this.previous == null) super.onClose();
        else this.minecraft.setScreen(this.previous);
    }

    private int previewWidth() {
        return (this.xSize - 30) * 2 / 5;
    }

    private int previewHeight() {
        return this.ySize - 10 - TOP - (this.palette.visible ? 24 : 0);
    }

    private int previewSize() {
        return Math.min(this.previewWidth() - 6, this.previewHeight() - this.footerHeight() - 6);
    }

    private int footerHeight() {
        return 22 + 11 * (this.priceHint.size() + this.accessHint.size());
    }

    private int optionsLeft() {
        return this.previewWidth() + 20;
    }

    private int optionsWidth() {
        return this.xSize - 10 - this.optionsLeft();
    }

    private int actionTop() {
        return this.ySize - 30;
    }

    private void pickTemplate() {
        this.openPage(true, this.templates.indexOf(this.currTemplate) / PAGE_SIZE);
    }

    @Override
    public void tick() {
        if (this.templateRevision != TemplateLoader.clientRevision() || this.mayCreate != this.hasCreationRight()) {
            this.rebuildWidgets();
        }
    }

    private boolean hasCreationRight() {
        return this.minecraft.player != null && PermissionBridge.has(this.minecraft.player, PermissionBridge.Node.OPEN)
                && PermissionBridge.has(this.minecraft.player, PermissionBridge.Node.CREATE);
    }

    static String previewSelection(String current, List<String> names, Predicate<String> allowed) {
        // Never silently change which island a player is previewing when their permissions change.
        if (current != null && names.contains(current)) return current;
        return names.stream().filter(allowed).findFirst().orElse(names.getFirst());
    }

    @Override
    protected void initContent() {
        this.templateRevision = TemplateLoader.clientRevision();
        this.templates = TemplateLoader.clientNames();
        if (this.templates.isEmpty()) {
            Minecraft.getInstance().setScreen(null);
            //noinspection ConstantConditions
            Minecraft.getInstance().player.sendSystemMessage(ComponentBuilder.text("empty_templates").withStyle(ChatFormatting.BOLD, ChatFormatting.RED));
            return;
        }

        this.mayCreate = this.hasCreationRight();
        if (!this.mayCreate) this.pending.clear();
        this.noAccessibleTemplates = this.templates.stream().noneMatch(TemplateLoader::canUseClient);
        String selection = previewSelection(this.currTemplate, this.templates, TemplateLoader::canUseClient);
        if (!selection.equals(this.currTemplate)) {
            this.currTemplate = selection;
            this.paletteIndex = Optional.empty();
            if (this.noAccessibleTemplates) this.pickingTemplate = true;
            this.page = this.templates.indexOf(selection) / PAGE_SIZE;
        }
        this.page = Math.clamp(this.page, 0, (this.templates.size() - 1) / PAGE_SIZE);
        int left = this.optionsLeft();
        int half = (this.optionsWidth() - 4) / 2;
        int right = this.optionsWidth() - half - 4;
        this.addRenderableWidget(Ui.tab(this.x(left), this.y(TOP), half, 18, SETTINGS_COMPONENT, !this.pickingTemplate,
                () -> this.openPage(false, 0)));
        this.addRenderableWidget(Ui.tab(this.x(left + half + 4), this.y(TOP), right, 18, TEMPLATE_COMPONENT,
                this.pickingTemplate, this::pickTemplate));
        this.visibleOptions.clear();
        if (this.pickingTemplate) this.addTemplates();
        else this.addSettings();

        this.palette = this.addRenderableWidget(Ui.button(this.x(10), this.y(this.actionTop()), this.previewWidth(), 20,
                ComponentBuilder.text("palette"), () -> {
                    ConfiguredTemplate template = this.structureCache.get(this.currTemplate);
                    if (template != null && template.canSelectPalette()) {
                        this.minecraft.pushGuiLayer(new ChoosePaletteScreen(template, this.registryAccess,
                                index -> this.setPaletteIndex(template, index), this::resetPaletteIndex));
                    }
                }));
        this.palette.setTooltip(Tooltip.create(SkyComponents.SCREEN_SELECT_PALETTE));
        this.createButton = this.addRenderableWidget(Ui.primary(this.x(left), this.y(this.actionTop()), half, 20, CREATE, this::create));
        this.addRenderableWidget(Ui.button(this.x(left + half + 4), this.y(this.actionTop()), right, 20, ABORT, this::onClose));
        this.updatePreview();
    }

    private void create() {
        if (this.submitted || !this.createButton.active) return;
        if (this.teamName.isBlank()) {
            this.teamName = NameGenerator.randomName(new Random());
            this.openPage(false, 0);
            return;
        }
        this.checkout(this.currTemplate, this.previewOffer, false);
    }

    enum Checkout { BLOCKED, CONFIRM, SEND }

    static Checkout checkoutStep(TemplateOffer shown, TemplateOffer current, boolean allowed, boolean submitted, boolean confirmed) {
        if (submitted || !allowed || !shown.equals(current) || !shown.available()) return Checkout.BLOCKED;
        return shown.free() || confirmed ? Checkout.SEND : Checkout.CONFIRM;
    }

    private void checkout(String id, TemplateOffer shown, boolean confirmed) {
        if (this.minecraft.screen != this) return;
        boolean allowed = this.hasCreationRight() && this.currTemplate.equals(id) && TemplateLoader.canUseClient(id);
        switch (checkoutStep(shown, TemplateLoader.clientOffer(id), allowed, this.submitted, confirmed)) {
            case BLOCKED -> {
                if (this.submitted) return;
                this.rebuildWidgets();
                if (this.minecraft.screen == this) {
                    InformationScreen.open(ComponentBuilder.text(allowed ? "expansion.stale" : "template_locked"));
                }
            }
            case CONFIRM -> this.minecraft.pushGuiLayer(new YouSureScreen(this, List.of(
                    ComponentBuilder.text("template_confirm", this.teamName.strip(), displayName(id, this.metadata(id))),
                    ComponentBuilder.text("expansion.debit", shown.formattedPrice()).withStyle(ChatFormatting.GOLD)
            ), () -> {
                this.minecraft.popGuiLayer();
                this.checkout(id, shown, true);
            }));
            case SEND -> {
                this.submitted = true;
                this.createButton.active = false;
                this.palette.active = false;
                SkyBlock.getNetwork().handleCreateTeam(this.teamName.strip(), id,
                        this.paletteIndex, this.allowVisits, this.allowJoinRequests, shown);
            }
        }
    }

    public void creationFailed() {
        if (!this.submitted) return;
        this.submitted = false;
        this.rebuildWidgets();
    }

    private void openPage(boolean templates, int page) {
        this.pickingTemplate = templates;
        this.page = Math.clamp(page, 0, (this.templates.size() - 1) / PAGE_SIZE);
        this.rebuildWidgets();
    }

    private void addSettings() {
        int left = this.x(this.optionsLeft());
        int width = this.optionsWidth();
        int height = this.ySize / 10;
        UiEditBox name = new UiEditBox(this.font, left, this.y(OPTIONS_TOP + 19), width, height, NAME_COMPONENT);
        name.setMaxLength(Team.MAX_NAME_LENGTH);
        name.setValue(this.teamName);
        name.setResponder(value -> this.teamName = value);
        this.addRenderableWidget(name);
        this.addRenderableWidget(Ui.toggle(left, this.y(this.accessTop() + 14), width, height, ALLOW_VISITS,
                () -> this.allowVisits, () -> this.allowVisits = !this.allowVisits));
        this.addRenderableWidget(Ui.toggle(left, this.y(this.accessTop() + 18 + height), width, height, ALLOW_REQUESTS,
                () -> this.allowJoinRequests, () -> this.allowJoinRequests = !this.allowJoinRequests));
    }

    private int accessTop() {
        return OPTIONS_TOP + (this.actionTop() - OPTIONS_TOP) * 2 / 5;
    }

    private void addTemplates() {
        int start = this.page * PAGE_SIZE;
        int left = this.x(this.optionsLeft());
        int width = this.optionsWidth();
        int available = this.actionTop() - 4 - OPTIONS_TOP - (this.templates.size() > PAGE_SIZE ? 22 : 0);
        int step = available / PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < this.templates.size(); i++) {
            String id = this.templates.get(start + i);
            Button option = this.addRenderableWidget(this.templateButton(id, left, this.y(OPTIONS_TOP + i * step), width, step - 2));
            this.visibleOptions.put(id, option);
            this.updateOption(id, option);
        }
        if (this.templates.size() > PAGE_SIZE) {
            this.addRenderableWidget(Ui.button(left, this.y(this.actionTop() - 22), 38, 18, Component.literal("<"),
                    () -> this.openPage(true, this.page - 1))).active = this.page > 0;
            this.addRenderableWidget(Ui.button(left + width - 38, this.y(this.actionTop() - 22), 38, 18, Component.literal(">"),
                    () -> this.openPage(true, this.page + 1))).active = start + PAGE_SIZE < this.templates.size();
        }
    }

    private Button templateButton(String id, int x, int y, int width, int height) {
        Runnable select = () -> {
            if (this.paletteIndex.isPresent()) this.renderStructureCache.remove(this.currTemplate);
            this.paletteIndex = Optional.empty();
            this.currTemplate = id;
            this.updatePreview();
        };
        if (TemplateLoader.canUseClient(id)) {
            return Ui.segment(x, y, width, height, Component.empty(), () -> this.currTemplate.equals(id), select);
        }
        // Keep locked entries focusable and clickable for previews.
        return new Button(x, y, width, height, Component.empty(), b -> select.run(), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                var colors = Ui.theme();
                boolean selected = id.equals(CreateTeamScreen.this.currTemplate);
                int left = this.getX(), top = this.getY(), mid = top + this.getHeight() / 2;
                Ui.box(g, left, top, this.getWidth(), this.getHeight(), this.isHoveredOrFocused() ? colors.surface() : 0xFF29292B);
                if (selected) Ui.box(g, left, top + 3, 3, this.getHeight() - 6, colors.accent());
                int ink = selected ? colors.accent() : colors.muted();
                g.renderOutline(left + 9, mid - 5, 6, 6, ink);
                g.fill(left + 7, mid - 1, left + 17, mid + 5, ink);
                g.fill(left + 11, mid, left + 13, mid + 3, colors.background());
                Ui.center(g, this.getMessage().getString(), left + 19, mid - 4, this.getWidth() - 38, ink);
                if (this.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
                    g.renderOutline(left, top, this.getWidth(), this.getHeight(), colors.text());
                }
            }
        };
    }

    private ConfiguredTemplate metadata(String id) {
        ConfiguredTemplate template = this.structureCache.get(id);
        return template != null ? template : TemplateLoader.getConfiguredTemplate(id);
    }

    private static Component displayName(String id, ConfiguredTemplate template) {
        return switch (id) {
            case "default", "platform", "villa", "diamond_platform" ->
                    Component.translatableWithFallback("spark108_skyblock.template." + id, id);
            default -> template == null ? Component.literal(id) : template.getNameComponent();
        };
    }

    private static Component lockHint(String id) {
        String hint = TemplateLoader.permissionDescription(id);
        return hint.isBlank() ? ComponentBuilder.text("template_locked") : Component.literal(hint);
    }

    private void updateOption(String id, Button option) {
        // A server can advertise a template for which the client has only the ID.
        ConfiguredTemplate template = this.metadata(id);
        Component name = displayName(id, template);
        String description = template == null ? "" : template.getDescriptionComponent().getString();
        option.setMessage(name);
        var tooltip = name.copy();
        if (!description.isBlank()) tooltip.append("\n").append(description);
        TemplateOffer offer = TemplateLoader.clientOffer(id);
        if (!offer.free()) {
            tooltip.append("\n").append(ComponentBuilder.text("expansion.debit", offer.formattedPrice()).withStyle(ChatFormatting.YELLOW));
            if (!offer.available()) tooltip.append("\n").append(ComponentBuilder.text("expansion.unavailable").withStyle(ChatFormatting.RED));
        }
        if (!TemplateLoader.canUseClient(id)) tooltip.append("\n").append(lockHint(id).copy().withStyle(ChatFormatting.GOLD));
        option.setTooltip(Tooltip.create(tooltip));
    }

    private void updatePreview() {
        this.previewOffer = TemplateLoader.clientOffer(this.currTemplate);
        Component debit = this.previewOffer.free() ? null : ComponentBuilder.text("expansion.debit", this.previewOffer.formattedPrice());
        Component hint = null;
        if (!this.mayCreate) hint = ComponentBuilder.text("missing_permissions");
        else if (this.noAccessibleTemplates) hint = ComponentBuilder.text("empty_templates");
        else if (!TemplateLoader.canUseClient(this.currTemplate)) hint = lockHint(this.currTemplate);
        else if (!this.previewOffer.available()) hint = ComponentBuilder.text("expansion.unavailable");
        this.createButton.active = hint == null && !this.submitted;
        Component tooltip = hint == null ? debit : hint;
        this.createButton.setTooltip(tooltip == null ? null : Tooltip.create(tooltip));
        this.priceHint = debit == null ? List.of() : this.font.split(debit, this.previewWidth() - 10).stream().limit(3).toList();
        this.accessHint = hint == null ? List.of() : this.font.split(hint, this.previewWidth() - 10).stream().limit(3).toList();
        ConfiguredTemplate template = this.structureCache.get(this.currTemplate);
        this.palette.visible = template != null && template.canSelectPalette();
        this.palette.active = !this.submitted;
        if (template == null) {
            if (this.mayCreate && this.pending.add(this.currTemplate)) SkyBlock.getNetwork().requestTemplateFromServer(this.currTemplate);
        } else {
            TemplatePreviewRenderer renderer = this.renderStructureCache.computeIfAbsent(this.currTemplate, key -> this.renderer(template));
            renderer.setArea(new TemplatePreviewRenderer.Area(this.previewSize()));
        }
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        int left = this.x(this.optionsLeft());
        int width = this.optionsWidth();
        if (!this.pickingTemplate) {
            Ui.text(g, NAME_COMPONENT.getString(), left + 3, this.y(OPTIONS_TOP + 5), width - 6, Ui.theme().muted());
            Ui.text(g, ACCESS_COMPONENT.getString(), left + 3, this.y(this.accessTop()), width - 6, Ui.theme().muted());
        } else if (this.templates.size() > PAGE_SIZE) {
            String status = (this.page + 1) + " / " + Math.ceilDiv(this.templates.size(), PAGE_SIZE);
            Ui.center(g, status, left + 40, this.y(this.actionTop() - 17), width - 80, Ui.theme().muted());
        }
        this.renderPreview(g);
    }

    private void renderPreview(GuiGraphics g) {
        int left = this.x(10);
        int top = this.y(TOP);
        int width = this.previewWidth();
        int height = this.previewHeight();
        Ui.row(g, left, top, width, height, false);
        int contentHeight = height - this.footerHeight();
        String label = displayName(this.currTemplate, this.metadata(this.currTemplate)).getString();
        Ui.center(g, label, left + 6, top + contentHeight + 4, width - 12, Ui.theme().accent());
        int hintY = top + contentHeight + 17;
        for (var line : this.priceHint) {
            g.drawString(this.font, line, left + (width - this.font.width(line)) / 2, hintY, Ui.theme().text(), false);
            hintY += 11;
        }
        for (var line : this.accessHint) {
            g.drawString(this.font, line, left + (width - this.font.width(line)) / 2, hintY, Ui.theme().danger(), false);
            hintY += 11;
        }
        TemplatePreviewRenderer renderer = this.renderStructureCache.get(this.currTemplate);
        if (renderer != null) {
            int size = this.previewSize();
            g.enableScissor(left + 2, top + 2, left + width - 2, top + contentHeight);
            g.pose().pushPose();
            try {
                g.pose().translate(left + (width - size) / 2, top + (contentHeight - size) / 2, 0);
                renderer.render(g);
            } finally {
                g.pose().popPose();
                g.disableScissor();
            }
        } else {
            Ui.center(g, "…", left, top + height / 2 - 15, width, Ui.theme().muted());
        }
    }

    private TemplatePreviewRenderer renderer(ConfiguredTemplate template) {
        return new TemplatePreviewRenderer(new TemplatePreview(template), new TemplatePreviewRenderer.Area(this.previewSize()));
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
                new TemplatePreview(template), new TemplatePreviewRenderer.Area(this.previewSize()), this.registryAccess, index));
    }

    public void addStructureToCache(String name, ConfiguredTemplate template) {
        this.pending.remove(name);
        this.structureCache.put(name, template);
        Button option = this.visibleOptions.get(name);
        if (option != null) this.updateOption(name, option);
        if (name.equals(this.currTemplate)) this.updatePreview();
    }
}

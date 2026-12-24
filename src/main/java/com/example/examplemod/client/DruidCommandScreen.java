package com.example.examplemod.client;

import com.example.examplemod.entity.VillageDruidEntity;
import com.example.examplemod.menu.DruidCommandMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public class DruidCommandScreen extends AbstractContainerScreen<DruidCommandMenu> {
    private static final Identifier INVENTORY_TEXTURE =
        Identifier.withDefaultNamespace("textures/gui/container/inventory.png");

    private Button idleButton;
    private Button followButton;
    private Button guardButton;
    private Button patrolButton;
    private Button summonButton;
    private Button dismissButton;
    private Button promoteButton;
    private Button hireButton;

    public DruidCommandScreen(DruidCommandMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();

        int panelX = this.leftPos + 95;
        int row1Y = this.topPos + 8;
        int row2Y = this.topPos + 21;
        int row3Y = this.topPos + 34;

        this.idleButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.idle"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_MODE_IDLE)
            ).bounds(panelX, row1Y, 36, 12).build()
        );
        this.followButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.follow"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_MODE_FOLLOW)
            ).bounds(panelX + 37, row1Y, 36, 12).build()
        );
        this.guardButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.guard"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_MODE_GUARD)
            ).bounds(panelX, row2Y, 36, 12).build()
        );
        this.patrolButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.patrol"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_MODE_PATROL)
            ).bounds(panelX + 37, row2Y, 36, 12).build()
        );
        this.summonButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.druid.summon.on"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_TOGGLE_SUMMON)
            ).bounds(panelX, row3Y, 47, 12).build()
        );
        this.dismissButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.dismiss"),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_DISMISS)
            ).bounds(panelX + 48, row3Y, 25, 12)
                .tooltip(Tooltip.create(Component.translatable(
                    "gui.village_militia.dismiss.tooltip",
                    VillageDruidEntity.HIRE_COST_EMERALDS
                )))
                .build()
        );
        this.promoteButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.druid.promote_elder", String.valueOf(VillageDruidEntity.ELDER_REQUIRED_CASTS)),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_PROMOTE_ELDER)
            ).bounds(panelX, this.topPos + 47, 73, 12)
                .tooltip(Tooltip.create(Component.translatable("gui.village_militia.druid.promote_elder.tooltip")))
                .build()
        );
        this.hireButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.hire", VillageDruidEntity.HIRE_COST_EMERALDS),
                button -> this.sendMenuButton(DruidCommandMenu.BUTTON_HIRE)
            ).bounds(panelX, row2Y - 1, 73, 16)
                .tooltip(Tooltip.create(Component.translatable(
                    "gui.village_militia.druid.hire.tooltip",
                    VillageDruidEntity.HIRE_COST_EMERALDS
                )))
                .build()
        );

        this.refreshControlButtons();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.refreshControlButtons();
    }

    private void sendMenuButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    private void refreshControlButtons() {
        VillageDruidEntity druid = this.menu.getDruid();
        if (druid == null) {
            return;
        }
        boolean isHired = druid.hasOwner();
        VillageDruidEntity.DruidMode currentMode = druid.getDruidMode();

        if (this.hireButton != null) {
            this.hireButton.visible = !isHired;
            this.hireButton.active = !isHired;
        }
        if (this.idleButton != null) {
            this.idleButton.visible = isHired;
            this.idleButton.active = isHired && currentMode != VillageDruidEntity.DruidMode.IDLE;
        }
        if (this.followButton != null) {
            this.followButton.visible = isHired;
            this.followButton.active = isHired && currentMode != VillageDruidEntity.DruidMode.FOLLOW;
        }
        if (this.guardButton != null) {
            this.guardButton.visible = isHired;
            this.guardButton.active = isHired && currentMode != VillageDruidEntity.DruidMode.GUARD;
        }
        if (this.patrolButton != null) {
            this.patrolButton.visible = isHired;
            this.patrolButton.active = isHired && currentMode != VillageDruidEntity.DruidMode.PATROL;
        }
        if (this.summonButton != null) {
            this.summonButton.visible = isHired;
            this.summonButton.active = isHired;
            this.summonButton.setMessage(Component.translatable(
                druid.isAllowSummon() ? "gui.village_militia.druid.summon.on" : "gui.village_militia.druid.summon.off"
            ));
        }
        if (this.dismissButton != null) {
            this.dismissButton.visible = isHired;
            this.dismissButton.active = isHired;
        }
        if (this.promoteButton != null) {
            boolean canPromote = isHired && druid.canPromoteToElder();
            this.promoteButton.visible = canPromote;
            this.promoteButton.active = canPromote;
            if (canPromote) {
                this.promoteButton.setMessage(Component.translatable(
                    "gui.village_militia.druid.promote_elder",
                    VillageDruidEntity.formatCastCount(druid.getSpellCastCount())
                ));
            }
        }
    }

    private void drawSlotBox(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.fill(RenderPipelines.GUI, x - 1, y - 1, x + 17, y, 0xFF373737);
        graphics.fill(RenderPipelines.GUI, x - 1, y - 1, x, y + 17, 0xFF373737);
        graphics.fill(RenderPipelines.GUI, x, y + 16, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(RenderPipelines.GUI, x + 16, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(RenderPipelines.GUI, x, y, x + 16, y + 16, 0xFF8B8B8B);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            INVENTORY_TEXTURE,
            this.leftPos,
            this.topPos,
            0.0F,
            0.0F,
            this.imageWidth,
            this.imageHeight,
            256,
            256
        );
        // Clean top backdrop covering vanilla armor/crafting grid while keeping bottom player inventory
        graphics.fill(
            RenderPipelines.GUI,
            this.leftPos + 7,
            this.topPos + 7,
            this.leftPos + 169,
            this.topPos + 80,
            0xFFC6C6C6
        );

        // Framed black preview box on the left for the 3D Druid model
        int boxLeft = this.leftPos + 10;
        int boxTop = this.topPos + 8;
        int boxRight = this.leftPos + 62;
        int boxBottom = this.topPos + 78;
        graphics.fill(RenderPipelines.GUI, boxLeft - 1, boxTop - 1, boxRight + 1, boxBottom + 1, 0xFF373737);
        graphics.fill(RenderPipelines.GUI, boxLeft, boxBottom, boxRight + 1, boxBottom + 1, 0xFFFFFFFF);
        graphics.fill(RenderPipelines.GUI, boxRight, boxTop, boxRight + 1, boxBottom + 1, 0xFFFFFFFF);
        graphics.fill(RenderPipelines.GUI, boxLeft, boxTop, boxRight, boxBottom, 0xFF000000);

        // Crisp vanilla-style slot boxes for Mainhand (70, 22) and Offhand (70, 48)
        this.drawSlotBox(graphics, this.leftPos + 70, this.topPos + 22);
        this.drawSlotBox(graphics, this.leftPos + 70, this.topPos + 48);

        VillageDruidEntity druid = this.menu.getDruid();
        if (druid != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(
                graphics,
                boxLeft,
                boxTop,
                boxRight,
                boxBottom,
                30,
                0.0625F,
                mouseX,
                mouseY,
                druid
            );
        }
    }

    @Override
    public void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        VillageDruidEntity druid = this.menu.getDruid();
        if (druid == null) {
            return;
        }

        if (!druid.hasOwner()) {
            graphics.textRenderer().accept(
                95,
                10,
                Component.translatable("gui.village_militia.mode")
                    .append(": ")
                    .append(Component.translatable("gui.village_militia.mode.idle"))
            );
            graphics.textRenderer().accept(
                95,
                39,
                Component.translatable("gui.village_militia.locked")
            );
        }

        int hp = Math.round(druid.getHealth());
        int maxHp = Math.round(druid.getMaxHealth());
        Component ownerName = !druid.hasOwner()
            ? Component.translatable("gui.village_militia.no_owner")
            : (druid.getOwner() != null ? druid.getOwner().getDisplayName() : Component.literal("..."));

        boolean showPromoteButton = druid.hasOwner() && druid.canPromoteToElder();
        if (!showPromoteButton) {
            graphics.textRenderer().accept(
                95,
                49,
                Component.translatable(
                    "gui.village_militia.druid.rank_casts",
                    druid.getTitleDisplayName(),
                    VillageDruidEntity.formatCastCount(druid.getSpellCastCount())
                )
            );
        }
        graphics.textRenderer().accept(
            95,
            60,
            Component.translatable("gui.village_militia.hp", hp, maxHp)
        );
        graphics.textRenderer().accept(
            95,
            69,
            Component.translatable("gui.village_militia.owner").append(": ").append(ownerName)
        );
    }
}

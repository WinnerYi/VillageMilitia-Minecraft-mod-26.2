package com.example.examplemod.client;

import com.example.examplemod.entity.VillageMilitiaEntity;
import com.example.examplemod.menu.MilitiaEquipmentMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public class MilitiaEquipmentScreen extends AbstractContainerScreen<MilitiaEquipmentMenu> {
    private static final Identifier INVENTORY_TEXTURE =
        Identifier.withDefaultNamespace("textures/gui/container/inventory.png");

    private Button idleButton;
    private Button followButton;
    private Button guardButton;
    private Button patrolButton;
    private Button mountButton;
    private Button dismissButton;
    private Button promoteButton;
    private Button hireButton;

    public MilitiaEquipmentScreen(MilitiaEquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();

        int panelX = this.leftPos + 97;
        int row1Y = this.topPos + 8;
        int row2Y = this.topPos + 21;
        int row3Y = this.topPos + 34;

        this.idleButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.idle"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_MODE_IDLE)
            ).bounds(panelX, row1Y, 36, 12).build()
        );
        this.followButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.follow"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_MODE_FOLLOW)
            ).bounds(panelX + 37, row1Y, 36, 12).build()
        );
        this.guardButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.guard"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_MODE_GUARD)
            ).bounds(panelX, row2Y, 36, 12).build()
        );
        this.patrolButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mode.patrol"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_MODE_PATROL)
            ).bounds(panelX + 37, row2Y, 36, 12).build()
        );
        this.mountButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.mount.on"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_TOGGLE_MOUNT)
            ).bounds(panelX, row3Y, 47, 12).build()
        );
        this.dismissButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.dismiss"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_DISMISS)
            ).bounds(panelX + 48, row3Y, 25, 12)
                .tooltip(Tooltip.create(Component.translatable(
                    "gui.village_militia.dismiss.tooltip",
                    VillageMilitiaEntity.HIRE_COST_EMERALDS
                )))
                .build()
        );
        this.promoteButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.promote_captain", "30"),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_PROMOTE_CAPTAIN)
            ).bounds(panelX, this.topPos + 47, 73, 12)
                .tooltip(Tooltip.create(Component.translatable("gui.village_militia.promote_captain.tooltip")))
                .build()
        );
        this.hireButton = this.addRenderableWidget(
            Button.builder(
                Component.translatable("gui.village_militia.hire", VillageMilitiaEntity.HIRE_COST_EMERALDS),
                button -> this.sendMenuButton(MilitiaEquipmentMenu.BUTTON_HIRE)
            ).bounds(panelX, row2Y - 1, 73, 16)
                .tooltip(Tooltip.create(Component.translatable(
                    "gui.village_militia.hire.tooltip",
                    VillageMilitiaEntity.HIRE_COST_EMERALDS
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
        VillageMilitiaEntity militia = this.menu.getMilitia();
        if (militia == null) {
            return;
        }
        boolean isHired = militia.hasOwner();
        VillageMilitiaEntity.MilitiaMode currentMode = militia.getMilitiaMode();

        if (this.hireButton != null) {
            this.hireButton.visible = !isHired;
            this.hireButton.active = !isHired;
        }
        if (this.idleButton != null) {
            this.idleButton.visible = isHired;
            this.idleButton.active = isHired && currentMode != VillageMilitiaEntity.MilitiaMode.IDLE;
        }
        if (this.followButton != null) {
            this.followButton.visible = isHired;
            this.followButton.active = isHired && currentMode != VillageMilitiaEntity.MilitiaMode.FOLLOW;
        }
        if (this.guardButton != null) {
            this.guardButton.visible = isHired;
            this.guardButton.active = isHired && currentMode != VillageMilitiaEntity.MilitiaMode.GUARD;
        }
        if (this.patrolButton != null) {
            this.patrolButton.visible = isHired;
            this.patrolButton.active = isHired && currentMode != VillageMilitiaEntity.MilitiaMode.PATROL;
        }
        if (this.mountButton != null) {
            this.mountButton.visible = isHired;
            this.mountButton.active = isHired;
            this.mountButton.setMessage(Component.translatable(
                militia.isAllowMounting() ? "gui.village_militia.mount.on" : "gui.village_militia.mount.off"
            ));
        }
        if (this.dismissButton != null) {
            this.dismissButton.visible = isHired;
            this.dismissButton.active = isHired;
        }
        if (this.promoteButton != null) {
            boolean canPromote = isHired && militia.canPromoteToCaptain();
            this.promoteButton.visible = canPromote;
            this.promoteButton.active = canPromote;
            if (canPromote) {
                this.promoteButton.setMessage(Component.translatable(
                    "gui.village_militia.promote_captain",
                    VillageMilitiaEntity.formatKillCount(militia.getKillCount())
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
        // Right control panel backdrop
        graphics.fill(
            RenderPipelines.GUI,
            this.leftPos + 95,
            this.topPos + 7,
            this.leftPos + 172,
            this.topPos + 79,
            0xFFC6C6C6
        );

        // Draw crisp vanilla-style slot boxes for Ration (77, 8) and Mainhand (77, 26)
        this.drawSlotBox(graphics, this.leftPos + 77, this.topPos + 8);
        this.drawSlotBox(graphics, this.leftPos + 77, this.topPos + 26);

        VillageMilitiaEntity militia = this.menu.getMilitia();
        if (militia != null) {
            InventoryScreen.extractEntityInInventoryFollowsMouse(
                graphics,
                this.leftPos + 26,
                this.topPos + 8,
                this.leftPos + 75,
                this.topPos + 78,
                30,
                0.0625F,
                mouseX,
                mouseY,
                militia
            );
        }
    }

    @Override
    public void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        VillageMilitiaEntity militia = this.menu.getMilitia();
        if (militia == null) {
            return;
        }

        if (!militia.hasOwner()) {
            graphics.textRenderer().accept(
                97,
                10,
                Component.translatable("gui.village_militia.mode")
                    .append(": ")
                    .append(Component.translatable("gui.village_militia.mode.idle"))
            );
            graphics.textRenderer().accept(
                97,
                39,
                Component.translatable("gui.village_militia.locked")
            );
        }

        int hp = Math.round(militia.getHealth());
        int maxHp = Math.round(militia.getMaxHealth());
        Component ownerName = !militia.hasOwner()
            ? Component.translatable("gui.village_militia.no_owner")
            : (militia.getOwner() != null ? militia.getOwner().getDisplayName() : Component.literal("..."));

        boolean showPromoteButton = militia.hasOwner() && militia.canPromoteToCaptain();
        if (!showPromoteButton) {
            graphics.textRenderer().accept(
                97,
                49,
                Component.translatable(
                    "gui.village_militia.rank_kills",
                    militia.getRank().getDisplayName(),
                    VillageMilitiaEntity.formatKillCount(militia.getKillCount())
                )
            );
        }
        graphics.textRenderer().accept(
            97,
            60,
            Component.translatable("gui.village_militia.hp", hp, maxHp)
        );
        graphics.textRenderer().accept(
            97,
            69,
            Component.translatable("gui.village_militia.owner").append(": ").append(ownerName)
        );
    }
}

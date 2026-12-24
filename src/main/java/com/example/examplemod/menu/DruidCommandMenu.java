package com.example.examplemod.menu;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.entity.VillageDruidEntity;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class DruidCommandMenu extends AbstractContainerMenu {
    public static final int BUTTON_MODE_IDLE = 0;
    public static final int BUTTON_MODE_FOLLOW = 1;
    public static final int BUTTON_MODE_GUARD = 2;
    public static final int BUTTON_MODE_PATROL = 3;
    public static final int BUTTON_TOGGLE_SUMMON = 4;
    public static final int BUTTON_HIRE = 5;
    public static final int BUTTON_DISMISS = 6;
    public static final int BUTTON_PROMOTE_ELDER = 7;

    public static final MenuType<DruidCommandMenu> TYPE =
        net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(DruidCommandMenu::new);

    private static final int MAINHAND_SLOT_INDEX = 0;
    private static final int OFFHAND_SLOT_INDEX = 1;
    private static final int DRUID_SLOT_COUNT = 2;

    private final @Nullable VillageDruidEntity druid;

    public DruidCommandMenu(int containerId, Inventory playerInventory, @Nullable VillageDruidEntity druid) {
        super(TYPE, containerId);
        this.druid = druid;

        Player viewer = playerInventory.player;
        this.addSlot(new HandSlotAdapter(druid, viewer, EquipmentSlot.MAINHAND, 70, 22));
        this.addSlot(new HandSlotAdapter(druid, viewer, EquipmentSlot.OFFHAND, 70, 48));

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(
                    playerInventory,
                    column + row * 9 + 9,
                    8 + column * 18,
                    84 + row * 18,
                    Slot.Section.INVENTORY
                ));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(playerInventory, column, 8 + column * 18, 142, Slot.Section.HOTBAR));
        }
    }

    public DruidCommandMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf data) {
        this(containerId, playerInventory, resolveDruid(playerInventory, data.readVarInt()));
    }

    private static @Nullable VillageDruidEntity resolveDruid(Inventory playerInventory, int entityId) {
        Entity entity = playerInventory.player.level().getEntity(entityId);
        return entity instanceof VillageDruidEntity resolved ? resolved : null;
    }

    public @Nullable VillageDruidEntity getDruid() {
        return this.druid;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.druid != null
            && this.druid.isAlive()
            && player.distanceToSqr(this.druid) <= 64.0D
            && this.druid.canBeAccessedBy(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!this.stillValid(player) || this.druid == null) {
            return false;
        }
        return switch (buttonId) {
            case BUTTON_MODE_IDLE -> {
                this.druid.applyModeFromGui(player, VillageDruidEntity.DruidMode.IDLE);
                yield true;
            }
            case BUTTON_MODE_FOLLOW -> {
                this.druid.applyModeFromGui(player, VillageDruidEntity.DruidMode.FOLLOW);
                yield true;
            }
            case BUTTON_MODE_GUARD -> {
                this.druid.applyModeFromGui(player, VillageDruidEntity.DruidMode.GUARD);
                yield true;
            }
            case BUTTON_MODE_PATROL -> {
                this.druid.applyModeFromGui(player, VillageDruidEntity.DruidMode.PATROL);
                yield true;
            }
            case BUTTON_TOGGLE_SUMMON -> {
                this.druid.toggleAllowSummonFromGui(player);
                yield true;
            }
            case BUTTON_HIRE -> this.druid.hireFromPlayer(player);
            case BUTTON_DISMISS -> this.druid.dismissFromPlayer(player);
            case BUTTON_PROMOTE_ELDER -> this.druid.promoteToElderFromGui(player);
            default -> false;
        };
    }

    private static boolean isAllowedDruidItem(ItemStack stack) {
        return !stack.isEmpty()
            && (stack.has(DataComponents.FOOD) || stack.has(DataComponents.DEATH_PROTECTION));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (this.druid == null || !this.druid.isOwnedBy(player)) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack original = slot.getItem().copy();
        ItemStack moving = slot.getItem();
        if (slotIndex < DRUID_SLOT_COUNT) {
            if (!this.moveItemStackTo(moving, DRUID_SLOT_COUNT, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!isAllowedDruidItem(moving)) {
                return ItemStack.EMPTY;
            }
            boolean preferOffhand = moving.has(DataComponents.DEATH_PROTECTION);
            int firstTarget = preferOffhand ? OFFHAND_SLOT_INDEX : MAINHAND_SLOT_INDEX;
            int secondTarget = preferOffhand ? MAINHAND_SLOT_INDEX : OFFHAND_SLOT_INDEX;

            boolean moved = this.moveItemStackTo(moving, firstTarget, firstTarget + 1, false);
            if (!moved) {
                moved = this.moveItemStackTo(moving, secondTarget, secondTarget + 1, false);
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }

        if (moving.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    private static final class HandSlotAdapter extends Slot {
        private final @Nullable VillageDruidEntity druid;
        private final Player viewer;
        private final EquipmentSlot equipmentSlot;

        private HandSlotAdapter(
            @Nullable VillageDruidEntity druid,
            Player viewer,
            EquipmentSlot equipmentSlot,
            int x,
            int y
        ) {
            super(new HandContainer(druid, equipmentSlot), 0, x, y, Slot.Section.EQUIPMENT);
            this.druid = druid;
            this.viewer = viewer;
            this.equipmentSlot = equipmentSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return this.druid != null
                && this.druid.isOwnedBy(this.viewer)
                && isAllowedDruidItem(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return this.druid != null && this.druid.isOwnedBy(player);
        }

        @Override
        public ItemStack getItem() {
            return this.druid == null ? ItemStack.EMPTY : this.druid.getItemBySlot(this.equipmentSlot);
        }

        @Override
        public void set(ItemStack stack) {
            if (this.druid != null) {
                this.druid.setItemSlot(this.equipmentSlot, stack);
            }
        }

        @Override
        public void setByPlayer(ItemStack stack) {
            this.set(stack);
            this.setChanged();
        }

        @Override
        public Identifier getNoItemIcon() {
            String slotName = this.equipmentSlot == EquipmentSlot.MAINHAND ? "ration" : "totem";
            return Identifier.fromNamespaceAndPath(ExampleMod.MODID, "container/slot/" + slotName);
        }
    }

    private static final class HandContainer implements Container {
        private final @Nullable VillageDruidEntity druid;
        private final EquipmentSlot equipmentSlot;

        private HandContainer(@Nullable VillageDruidEntity druid, EquipmentSlot equipmentSlot) {
            this.druid = druid;
            this.equipmentSlot = equipmentSlot;
        }

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return this.getItem(0).isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == 0 && this.druid != null
                ? this.druid.getItemBySlot(this.equipmentSlot)
                : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot != 0 || this.druid == null) {
                return ItemStack.EMPTY;
            }
            ItemStack current = this.druid.getItemBySlot(this.equipmentSlot);
            ItemStack result = current.split(amount);
            this.druid.setItemSlot(this.equipmentSlot, current);
            return result;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            if (slot != 0 || this.druid == null) {
                return ItemStack.EMPTY;
            }
            ItemStack current = this.druid.getItemBySlot(this.equipmentSlot);
            this.druid.setItemSlot(this.equipmentSlot, ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == 0 && this.druid != null) {
                this.druid.setItemSlot(this.equipmentSlot, stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return this.druid != null && this.druid.isAlive() && player.distanceToSqr(this.druid) <= 64.0D;
        }

        @Override
        public void clearContent() {
            if (this.druid != null) {
                this.druid.setItemSlot(this.equipmentSlot, ItemStack.EMPTY);
            }
        }
    }
}

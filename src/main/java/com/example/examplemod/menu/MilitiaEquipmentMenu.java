package com.example.examplemod.menu;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.entity.VillageMilitiaEntity;
import javax.annotation.Nullable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;

public class MilitiaEquipmentMenu extends AbstractContainerMenu {
    public static final int BUTTON_MODE_IDLE = 0;
    public static final int BUTTON_MODE_FOLLOW = 1;
    public static final int BUTTON_MODE_GUARD = 2;
    public static final int BUTTON_MODE_PATROL = 3;
    public static final int BUTTON_TOGGLE_MOUNT = 4;
    public static final int BUTTON_HIRE = 5;
    public static final int BUTTON_DISMISS = 6;
    public static final int BUTTON_PROMOTE_CAPTAIN = 7;

    public static final MenuType<MilitiaEquipmentMenu> TYPE = net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(
        MilitiaEquipmentMenu::new
    );
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND,
        EquipmentSlot.OFFHAND
    };
    private static final int RATION_SLOT_INDEX = EQUIPMENT_SLOTS.length;
    private static final int MILITIA_SLOT_COUNT = EQUIPMENT_SLOTS.length + 1;

    private final @Nullable VillageMilitiaEntity militia;

    public MilitiaEquipmentMenu(int containerId, Inventory playerInventory, @Nullable VillageMilitiaEntity militia) {
        super(TYPE, containerId);
        this.militia = militia;

        Player viewer = playerInventory.player;
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.HEAD, 8, 8));
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.CHEST, 8, 26));
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.LEGS, 8, 44));
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.FEET, 8, 62));
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.MAINHAND, 77, 26));
        this.addSlot(new EquipmentSlotAdapter(militia, viewer, EquipmentSlot.OFFHAND, 77, 62));
        this.addSlot(new RationSlotAdapter(militia, viewer, 77, 8));

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(playerInventory, column + row * 9 + 9,
                    8 + column * 18, 84 + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(playerInventory, column, 8 + column * 18, 142, Slot.Section.HOTBAR));
        }
    }

    public MilitiaEquipmentMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf data) {
        this(containerId, playerInventory, resolveMilitia(playerInventory, data.readVarInt()));
    }

    private static @Nullable VillageMilitiaEntity resolveMilitia(Inventory playerInventory, int entityId) {
        Entity entity = playerInventory.player.level().getEntity(entityId);
        return entity instanceof VillageMilitiaEntity resolved ? resolved : null;
    }

    public @Nullable VillageMilitiaEntity getMilitia() {
        return militia;
    }

    @Override
    public boolean stillValid(Player player) {
        if (militia == null) {
            return false;
        }
        return militia.isAlive()
            && player.distanceToSqr(militia) <= 64.0D
            && militia.canBeAccessedBy(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!this.stillValid(player) || this.militia == null) {
            return false;
        }
        return switch (buttonId) {
            case BUTTON_MODE_IDLE -> {
                this.militia.applyModeFromGui(player, VillageMilitiaEntity.MilitiaMode.IDLE);
                yield true;
            }
            case BUTTON_MODE_FOLLOW -> {
                this.militia.applyModeFromGui(player, VillageMilitiaEntity.MilitiaMode.FOLLOW);
                yield true;
            }
            case BUTTON_MODE_GUARD -> {
                this.militia.applyModeFromGui(player, VillageMilitiaEntity.MilitiaMode.GUARD);
                yield true;
            }
            case BUTTON_MODE_PATROL -> {
                this.militia.applyModeFromGui(player, VillageMilitiaEntity.MilitiaMode.PATROL);
                yield true;
            }
            case BUTTON_TOGGLE_MOUNT -> {
                this.militia.toggleAllowMountingFromGui(player);
                yield true;
            }
            case BUTTON_HIRE -> this.militia.hireFromPlayer(player);
            case BUTTON_DISMISS -> this.militia.dismissFromPlayer(player);
            case BUTTON_PROMOTE_CAPTAIN -> this.militia.promoteToCaptainFromGui(player);
            default -> false;
        };
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (this.militia == null || !this.militia.isOwnedBy(player)) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack original = slot.getItem().copy();
        ItemStack moving = slot.getItem();
        if (slotIndex < MILITIA_SLOT_COUNT) {
            if (!this.moveItemStackTo(moving, MILITIA_SLOT_COUNT, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            if (moving.has(DataComponents.FOOD)) {
                moved = this.moveItemStackTo(moving, RATION_SLOT_INDEX, RATION_SLOT_INDEX + 1, false);
            }
            if (!moved) {
                for (int equipmentIndex = 0; equipmentIndex < EQUIPMENT_SLOTS.length; equipmentIndex++) {
                    Slot equipmentSlot = this.slots.get(equipmentIndex);
                    if (equipmentSlot.mayPlace(moving) && !equipmentSlot.hasItem()
                        && this.moveItemStackTo(moving, equipmentIndex, equipmentIndex + 1, false)) {
                        moved = true;
                        break;
                    }
                }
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

    private static final class RationSlotAdapter extends Slot {
        private final @Nullable VillageMilitiaEntity militia;
        private final Player viewer;

        private RationSlotAdapter(@Nullable VillageMilitiaEntity militia, Player viewer, int x, int y) {
            super(
                militia != null ? militia.getInventory() : new net.minecraft.world.SimpleContainer(1),
                0,
                x,
                y,
                Slot.Section.CONTAINER
            );
            this.militia = militia;
            this.viewer = viewer;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return this.militia != null
                && this.militia.isOwnedBy(this.viewer)
                && !stack.isEmpty()
                && stack.has(DataComponents.FOOD);
        }

        @Override
        public boolean mayPickup(Player player) {
            return this.militia != null && this.militia.isOwnedBy(player);
        }

        @Override
        public Identifier getNoItemIcon() {
            return Identifier.fromNamespaceAndPath(ExampleMod.MODID, "container/slot/ration");
        }
    }

    private static final class EquipmentSlotAdapter extends Slot {
        private final @Nullable VillageMilitiaEntity militia;
        private final Player viewer;
        private final EquipmentSlot equipmentSlot;

        private EquipmentSlotAdapter(@Nullable VillageMilitiaEntity militia, Player viewer, EquipmentSlot equipmentSlot, int x, int y) {
            super(new EquipmentContainer(militia, equipmentSlot), 0, x, y, Slot.Section.EQUIPMENT);
            this.militia = militia;
            this.viewer = viewer;
            this.equipmentSlot = equipmentSlot;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (militia == null || !militia.isOwnedBy(this.viewer)) {
                return false;
            }
            if (equipmentSlot == EquipmentSlot.MAINHAND
                || equipmentSlot == EquipmentSlot.OFFHAND) {
                return !stack.isEmpty();
            }
            if (equipmentSlot == EquipmentSlot.HEAD && stack.getItem() instanceof BannerItem) {
                return true;
            }
            return stack.has(DataComponents.EQUIPPABLE)
                && stack.canEquip(equipmentSlot, militia);
        }

        @Override
        public boolean mayPickup(Player player) {
            return militia != null && militia.isOwnedBy(player);
        }

        @Override
        public ItemStack getItem() {
            return militia == null ? ItemStack.EMPTY : militia.getItemBySlot(equipmentSlot);
        }

        @Override
        public void set(ItemStack stack) {
            if (militia != null) {
                militia.setItemSlot(equipmentSlot, stack);
            }
        }

        @Override
        public void setByPlayer(ItemStack stack) {
            set(stack);
            setChanged();
        }

        @Override
        public Identifier getNoItemIcon() {
            String slotName = switch (equipmentSlot) {
                case HEAD -> "helmet";
                case CHEST -> "chestplate";
                case LEGS -> "leggings";
                case FEET -> "boots";
                case MAINHAND -> "sword";
                case OFFHAND -> "shield";
                default -> throw new IllegalStateException("Unsupported militia equipment slot");
            };
            return Identifier.withDefaultNamespace("container/slot/" + slotName);
        }

    }

    private static final class EquipmentContainer implements Container {
        private final @Nullable VillageMilitiaEntity militia;
        private final EquipmentSlot equipmentSlot;

        private EquipmentContainer(@Nullable VillageMilitiaEntity militia, EquipmentSlot equipmentSlot) {
            this.militia = militia;
            this.equipmentSlot = equipmentSlot;
        }

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return getItem(0).isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == 0 && militia != null ? militia.getItemBySlot(equipmentSlot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot != 0 || militia == null) {
                return ItemStack.EMPTY;
            }
            ItemStack current = militia.getItemBySlot(equipmentSlot);
            ItemStack result = current.split(amount);
            militia.setItemSlot(equipmentSlot, current);
            return result;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            if (slot != 0 || militia == null) {
                return ItemStack.EMPTY;
            }
            ItemStack current = militia.getItemBySlot(equipmentSlot);
            militia.setItemSlot(equipmentSlot, ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == 0 && militia != null) {
                militia.setItemSlot(equipmentSlot, stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return militia != null && militia.isAlive() && player.distanceToSqr(militia) <= 64.0D;
        }

        @Override
        public void clearContent() {
            if (militia != null) {
                militia.setItemSlot(equipmentSlot, ItemStack.EMPTY);
            }
        }

    }
}

package it.lycoris.automate.npc;

import it.lycoris.automate.processor.annotation.ScriptExposed;
import it.lycoris.automate.processor.annotation.ScriptWrapper;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.function.Predicate;
@ScriptWrapper
public class NpcInventory implements Container, Nameable {
    public static final int INVENTORY_SIZE = 36;
    public static final int SELECTION_SIZE = 9;
    public static final int SLOT_OFFHAND = 40;
    public static final int SLOT_BODY_ARMOR = 41;
    public static final int NOT_FOUND_INDEX = -1;
    public static final Int2ObjectMap<EquipmentSlot> EQUIPMENT_SLOT_MAPPING = new Int2ObjectArrayMap<>(
            Map.of(
                    EquipmentSlot.FEET.getIndex(INVENTORY_SIZE), EquipmentSlot.FEET,
                    EquipmentSlot.LEGS.getIndex(INVENTORY_SIZE), EquipmentSlot.LEGS,
                    EquipmentSlot.CHEST.getIndex(INVENTORY_SIZE), EquipmentSlot.CHEST,
                    EquipmentSlot.HEAD.getIndex(INVENTORY_SIZE), EquipmentSlot.HEAD,
                    SLOT_OFFHAND, EquipmentSlot.OFFHAND,
                    SLOT_BODY_ARMOR, EquipmentSlot.BODY
            )
    );
    private static final Component DEFAULT_NAME = Component.translatable("container.inventory");
    private final NonNullList<ItemStack> items = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int selected;
    private final Npc npc;
    private int timesChanged;

    public NpcInventory(final Npc npc) {
        this.npc = npc;
    }

    public static boolean isUsableForCrafting(final ItemStack item) {
        return !item.isDamaged() && !item.isEnchanted() && !item.has(DataComponents.CUSTOM_NAME);
    }

    public int getSelectedSlot() {
        return this.selected;
    }

    public void setSelectedSlot(final int selected) {
        if (!isHotbarSlot(selected)) throw new IllegalArgumentException("Invalid selected slot");
        this.selected = selected;
    }

    public ItemStack getSelectedItem() {
        return this.items.get(this.selected);
    }

    public ItemStack setSelectedItem(final ItemStack itemStack) {
        return this.items.set(this.selected, itemStack);
    }

    public static int getSelectionSize() {
        return SELECTION_SIZE;
    }

    public NonNullList<ItemStack> getNonEquipmentItems() {
        return this.items;
    }

    public int getFreeSlot() {
        for (int i = 0; i < this.items.size(); i++) {
            if (this.items.get(i).isEmpty()) return i;
        }

        return NOT_FOUND_INDEX;
    }

    public void addAndPickItem(final ItemStack itemStack) {
        this.setSelectedSlot(this.getSuitableHotbarSlot());

        if (!this.items.get(this.selected).isEmpty()) {
            int freeSlot = this.getFreeSlot();
            if (freeSlot != NOT_FOUND_INDEX) {
                this.items.set(freeSlot, this.items.get(this.selected));
            }
        }

        this.items.set(this.selected, itemStack);
    }

    public void pickSlot(final int slot) {
        this.setSelectedSlot(this.getSuitableHotbarSlot());
        ItemStack tmp = this.items.get(this.selected);
        this.items.set(this.selected, this.items.get(slot));
        this.items.set(slot, tmp);
    }

    public boolean isHotbarSlot(final int slot) {
        return slot >= 0 && slot < 9;
    }

    public int findSlotMatchingItem(final ItemStack itemStack) {
        for (int i = 0; i < this.items.size(); i++) {
            if (!this.items.get(i).isEmpty() && ItemStack.isSameItemSameComponents(itemStack, this.items.get(i))) return i;
        }

        return NOT_FOUND_INDEX;
    }

    public int findSlotMatchingCraftingIngredient(final Holder<Item> item, final ItemStack existingItem) {
        for (int i = 0; i < this.items.size(); i++) {
            ItemStack inventoryItemStack = this.items.get(i);
            if (!inventoryItemStack.isEmpty()
                    && inventoryItemStack.is(item)
                    && isUsableForCrafting(inventoryItemStack)
                    && (existingItem.isEmpty() || ItemStack.isSameItemSameComponents(existingItem, inventoryItemStack)))
                return i;
        }

        return NOT_FOUND_INDEX;
    }

    public int getSuitableHotbarSlot() {
        for (int slot = 0; slot < 9; slot++) {
            int index = (this.selected + slot) % 9;
            if (this.items.get(index).isEmpty()) return index;
        }

        for (int slot = 0; slot < 9; slot++) {
            int index = (this.selected + slot) % 9;
            if (!this.items.get(index).isEnchanted()) return index;
        }

        return this.selected;
    }

    public int clearOrCountMatchingItems(final Predicate<ItemStack> predicate, final int amountToRemove, final Container craftSlots) {
        int count = 0;
        boolean countingOnly = amountToRemove == 0;

        count += ContainerHelper.clearOrCountMatchingItems(this, predicate, amountToRemove - count, countingOnly);
        count += ContainerHelper.clearOrCountMatchingItems(craftSlots, predicate, amountToRemove - count, countingOnly);

        return count;
    }

    public int getSlotWithRemainingSpace(final ItemStack newItemStack) {
        if (this.hasRemainingSpaceForItem(this.getItem(this.selected), newItemStack)) return this.selected;
        if (this.hasRemainingSpaceForItem(this.getItem(SLOT_OFFHAND), newItemStack)) return SLOT_OFFHAND;

        for (int i = 0; i < this.items.size(); i++) {
            if (this.hasRemainingSpaceForItem(this.items.get(i), newItemStack)) return i;
        }

        return NOT_FOUND_INDEX;
    }

    @ScriptExposed(exposed = false)
    public void tick() {
        for (int i = 0; i < this.items.size(); i++) {
            ItemStack itemStack = this.getItem(i);

            if (!itemStack.isEmpty()) itemStack.inventoryTick(
                    this.npc.level(),
                    this.npc.entity(),
                    i == this.selected ? EquipmentSlot.MAINHAND : null
            );
        }
    }

    public boolean add(final ItemStack itemStack) {
        return this.add(-1, itemStack);
    }

    public boolean add(int slot, final ItemStack itemStack) {
        if (itemStack.isEmpty()) return false;

        try {
            if (itemStack.isDamaged()) {
                if (slot == -1) slot = this.getFreeSlot();

                if (slot >= 0) {
                    this.items.set(slot, itemStack.copyAndClear());
                    this.items.get(slot).setPopTime(5);
                    return true;
                } else if (this.npc.entity().hasInfiniteMaterials()) {
                    itemStack.setCount(0);
                    return true;
                } else {
                    return false;
                }
            } else {
                int lastSize;

                do {
                    lastSize = itemStack.getCount();
                    if (slot == -1) itemStack.setCount(this.addResource(itemStack));
                    else itemStack.setCount(this.addResource(slot, itemStack));
                } while (!itemStack.isEmpty() && itemStack.getCount() < lastSize);

                if (itemStack.getCount() == lastSize && this.npc.entity().hasInfiniteMaterials()) {
                    itemStack.setCount(0);
                    return true;
                } else {
                    return itemStack.getCount() < lastSize;
                }
            }
        } catch (Throwable t) {
            CrashReport report = CrashReport.forThrowable(t, "Adding item to inventory");
            CrashReportCategory category = report.addCategory("Item being added");
            category.setDetail("Item ID", Item.getId(itemStack.getItem()));
            category.setDetail("Item data", itemStack.getDamageValue());
            category.setDetail("Item name", () -> itemStack.getHoverName().getString());

            throw new ReportedException(report);
        }
    }

    public void placeItemBackInInventory(final ItemStack itemStack) {
        this.placeItemBackInInventory(itemStack, true);
    }

    public void placeItemBackInInventory(final ItemStack itemStack, final boolean shouldSendSetSlotPacket) {
        while (!itemStack.isEmpty()) {
            int slot = this.getSlotWithRemainingSpace(itemStack);
            if (slot == -1) slot = this.getFreeSlot();

            if (slot == -1) {
                this.npc.entity().drop(itemStack, false, true);
                break;
            }

            int slotHasSpaceFor = itemStack.getMaxStackSize() - this.getItem(slot).getCount();
            this.add(slot, itemStack.split(slotHasSpaceFor));
        }
    }

    @Override
    public ItemStack removeItem(final int slot, final int count) {
        if (slot < this.items.size()) return ContainerHelper.removeItem(this.items, slot, count);

        EquipmentSlot equipmentSlot = EQUIPMENT_SLOT_MAPPING.get(slot);

        if (equipmentSlot != null) {
            ItemStack itemStack = this.npc.entity().getItemBySlot(equipmentSlot);

            if (!itemStack.isEmpty()) {
                ItemStack split = itemStack.split(count);
                this.npc.entity().setItemSlot(equipmentSlot, itemStack);
                return split;
            }
        }
        return ItemStack.EMPTY;
    }

    public void removeItem(final ItemStack itemStack) {
        for (int slot = 0; slot < this.items.size(); slot++) {
            if (this.items.get(slot) == itemStack) {
                this.items.set(slot, ItemStack.EMPTY);
                return;
            }
        }

        for (EquipmentSlot equipmentSlot : EQUIPMENT_SLOT_MAPPING.values()) {
            ItemStack stackInSlot = this.npc.entity().getItemBySlot(equipmentSlot);
            if (stackInSlot == itemStack) {
                this.npc.entity().setItemSlot(equipmentSlot, ItemStack.EMPTY);
                return;
            }
        }
    }

    @Override
    @ScriptExposed(exposed = false)
    public ItemStack removeItemNoUpdate(final int slot) {
        if (slot < this.items.size()) {
            ItemStack itemStack = this.items.get(slot);
            this.items.set(slot, ItemStack.EMPTY);
            return itemStack;
        } else {
            EquipmentSlot equipmentSlot = EQUIPMENT_SLOT_MAPPING.get(slot);

            if (equipmentSlot != null) {
                ItemStack old = this.npc.entity().getItemBySlot(equipmentSlot);
                this.npc.entity().setItemSlot(equipmentSlot, ItemStack.EMPTY);
                return old;
            }
            return ItemStack.EMPTY;
        }
    }

    @Override
    public void setItem(final int slot, final ItemStack itemStack) {
        if (slot < this.items.size()) this.items.set(slot, itemStack);

        EquipmentSlot equipmentSlot = EQUIPMENT_SLOT_MAPPING.get(slot);
        if (equipmentSlot != null) this.npc.entity().setItemSlot(equipmentSlot, itemStack);
    }

    @ScriptExposed(exposed = false)
    public ListTag save(RegistryOps<Tag> ops) {
        ListTag listTag = new ListTag();

        for (int i = 0; i < this.getContainerSize(); i++) {
            ItemStack stack = this.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag slotTag = new CompoundTag();
                slotTag.putByte("Slot", (byte) i);

                Tag itemTag = ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).getOrThrow();
                slotTag.put("Item", itemTag);

                listTag.add(slotTag);
            }
        }

        return listTag;
    }

    @ScriptExposed(exposed = false)
    public void load(ListTag listTag, RegistryOps<Tag> ops) {
        this.clearContent();

        if (listTag != null) {
            for (int i = 0; i < listTag.size(); i++) {
                listTag.getCompound(i).ifPresent(slotTag -> {
                    int slot = slotTag.getByte("Slot").orElse((byte) 0) & 255;

                    if (slot < getContainerSize()) {
                        Tag itemTag = slotTag.get("Item");
                        if (itemTag != null) {
                            ItemStack.OPTIONAL_CODEC.parse(ops, itemTag).result().ifPresent(stack -> {
                                setItem(slot, stack);
                            });
                        }
                    }
                });
            }
        }
    }

    @Override
    public int getContainerSize() {
        return this.items.size() + EQUIPMENT_SLOT_MAPPING.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack itemStack : this.items) {
            if (!itemStack.isEmpty()) return false;
        }

        for (EquipmentSlot slot : EQUIPMENT_SLOT_MAPPING.values()) {
            if (!this.npc.entity().getItemBySlot(slot).isEmpty()) return false;
        }

        return true;
    }

    @Override
    public ItemStack getItem(final int slot) {
        if (slot < this.items.size()) return this.items.get(slot);

        EquipmentSlot equipmentSlot = EQUIPMENT_SLOT_MAPPING.get(slot);
        return equipmentSlot != null ? this.npc.entity().getItemBySlot(equipmentSlot) : ItemStack.EMPTY;
    }

    @Override
    public Component getName() {
        return DEFAULT_NAME;
    }

    public void dropAll() {
        for (int i = 0; i < this.items.size(); i++) {
            ItemStack itemStack = this.items.get(i);
            if (!itemStack.isEmpty()) {
                this.npc.entity().drop(itemStack, true, false);
                this.items.set(i, ItemStack.EMPTY);
            }
        }

        for (EquipmentSlot slot : EQUIPMENT_SLOT_MAPPING.values()) {
            ItemStack itemStack = this.npc.entity().getItemBySlot(slot);
            if (!itemStack.isEmpty()) {
                this.npc.entity().drop(itemStack, true, false);
                this.npc.entity().setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    @Override
    @ScriptExposed(exposed = false)
    public void setChanged() {
        this.timesChanged++;
    }

    public int getTimesChanged() {
        return this.timesChanged;
    }

    @Override
    @ScriptExposed(exposed = false)
    public boolean stillValid(final Player player) {
        return true;
    }

    public boolean contains(final ItemStack searchStack) {
        for (ItemStack itemStack : this) {
            if (!itemStack.isEmpty() && ItemStack.isSameItemSameComponents(itemStack, searchStack)) return true;
        }

        return false;
    }

    public boolean contains(final TagKey<Item> tag) {
        for (ItemStack itemStack : this) {
            if (!itemStack.isEmpty() && itemStack.is(tag)) return true;
        }

        return false;
    }

    public boolean contains(final Predicate<ItemStack> predicate) {
        for (ItemStack stack : this) {
            if (predicate.test(stack)) {
                return true;
            }
        }

        return false;
    }

    public void replaceWith(final Inventory other) {
        for (int i = 0; i < this.getContainerSize(); i++) {
            this.setItem(i, other.getItem(i));
        }

        this.setSelectedSlot(other.getSelectedSlot());
    }

    @Override
    @ScriptExposed(exposed = false)
    public void clearContent() {
        this.items.clear();
        for (EquipmentSlot slot : EQUIPMENT_SLOT_MAPPING.values()) {
            this.npc.entity().setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    @ScriptExposed(exposed = false)
    public void fillStackedContents(final StackedItemContents contents) {
        for (ItemStack itemStack : this.items) {
            contents.accountSimpleStack(itemStack);
        }
    }

    public ItemStack removeFromSelected(final boolean all) {
        ItemStack selectedItem = this.getSelectedItem();
        return selectedItem.isEmpty() ? ItemStack.EMPTY : this.removeItem(this.selected, all ? selectedItem.getCount() : 1);
    }

    private boolean hasRemainingSpaceForItem(final ItemStack slotItemStack, final ItemStack newItemStack) {
        return !slotItemStack.isEmpty()
                && ItemStack.isSameItemSameComponents(slotItemStack, newItemStack)
                && slotItemStack.isStackable()
                && slotItemStack.getCount() < this.getMaxStackSize(slotItemStack);
    }

    private int addResource(final ItemStack itemStack) {
        int slot = this.getSlotWithRemainingSpace(itemStack);
        if (slot == -1) slot = this.getFreeSlot();

        return slot == -1 ? itemStack.getCount() : this.addResource(slot, itemStack);
    }

    private int addResource(final int slot, final ItemStack itemStack) {
        int count = itemStack.getCount();
        ItemStack itemStackInSlot = this.getItem(slot);

        if (itemStackInSlot.isEmpty()) {
            itemStackInSlot = itemStack.copyWithCount(0);
            this.setItem(slot, itemStackInSlot);
        }

        int maxToAdd = this.getMaxStackSize(itemStackInSlot) - itemStackInSlot.getCount();
        int toAdd = Math.min(count, maxToAdd);
        if (toAdd == 0) return count;

        count -= toAdd;
        itemStackInSlot.grow(toAdd);
        itemStackInSlot.setPopTime(5);
        return count;
    }
}

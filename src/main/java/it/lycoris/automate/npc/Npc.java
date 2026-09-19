package it.lycoris.automate.npc;

import com.google.common.base.Preconditions;
import it.lycoris.automate.Automate;
import it.lycoris.automate.config.AutomateConfig;
import it.lycoris.automate.npc.data.NpcData;
import it.lycoris.automate.npc.exception.NpcSpawnDuplicateUuidException;
import it.lycoris.automate.npc.exception.NpcSpawnException;
import it.lycoris.automate.npc.exception.NpcSpawnInvalidPositionException;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public class Npc {
    public static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9_]+$");
    private final NpcData data;
    private Mannequin entity;
    private final NpcManager npcManager;
    private final NpcNavigator navigator;
    private final NpcInventory inventory;

    private boolean canPickupItems;
    private boolean isCreative;
    private boolean showDeathMessage;
    private boolean chunkLoading;
    private boolean isInvisibleToMobs;

    private BlockPos respawnPos;
    private ChunkPos lastChunkPos = null;

    private int foodLevel = 20;
    private float saturationLevel = 5.0f;
    private float exhaustionLevel = 0.0f;
    private int foodTickTimer = 0;

    private BlockPos miningPos = null;
    private float miningProgress = 0.0f;
    private int lastMiningStage = -1;

    private boolean inputForward = false;
    private boolean inputBackward = false;
    private boolean inputLeft = false;
    private boolean inputRight = false;
    private boolean isJumping = false;
    private boolean isSneaking = false;
    private boolean isSprinting = false;

    private Npc(
            NpcData data,
            Mannequin entity,
            boolean canPickupItems,
            boolean isCreative,
            boolean chunkLoading,
            boolean invisibleToMobs,
            boolean showDeathMessage
    ) {
        this.data = data;
        this.entity = entity;
        this.npcManager = Automate.getNpcManager();

        this.canPickupItems = canPickupItems;
        this.isCreative = isCreative;
        this.chunkLoading = chunkLoading;
        this.isInvisibleToMobs = invisibleToMobs;
        this.showDeathMessage = showDeathMessage;

        this.inventory = new NpcInventory(this);
        this.navigator = new NpcNavigator(this);

        this.load(data.data());
    }

    public Npc(NpcData data, Mannequin entity) {
        this(data, entity, true, false, true, true, true);
    }

    public static void initEntityStats(Mannequin entity) {
        if (entity.getAttribute(Attributes.MOVEMENT_SPEED) != null) Objects.requireNonNull(entity.getAttribute(Attributes.MOVEMENT_SPEED)).setBaseValue(0.1);
        if (entity.getAttribute(Attributes.ATTACK_DAMAGE) != null) Objects.requireNonNull(entity.getAttribute(Attributes.ATTACK_DAMAGE)).setBaseValue(1.0);
        if (entity.getAttribute(Attributes.ATTACK_SPEED) != null) Objects.requireNonNull(entity.getAttribute(Attributes.ATTACK_SPEED)).setBaseValue(4.0);
        if (entity.getAttribute(Attributes.BLOCK_INTERACTION_RANGE) != null) Objects.requireNonNull(entity.getAttribute(Attributes.BLOCK_INTERACTION_RANGE)).setBaseValue(4.5);
        if (entity.getAttribute(Attributes.ENTITY_INTERACTION_RANGE) != null) Objects.requireNonNull(entity.getAttribute(Attributes.ENTITY_INTERACTION_RANGE)).setBaseValue(3.0);
        entity.setHealth(entity.getMaxHealth());
    }

    /* ==== SYSTEMS ==== */

    public void tick() {
        if (this.entity.isDeadOrDying()) {
            if (this.entity.deathTime >= 19) respawn();
            return;
        }

        if (this.entity.isRemoved()) return;

        this.updateChunkLoading();

        this.inventory.tick();
        this.tickFood();
        this.tickPickup();
        this.tickMining();
        this.navigator.tick();
        this.tickMovement();
    }

    public void respawn() {
        ServerLevel level = level();

        this.entity.remove(Entity.RemovalReason.DISCARDED);
        this.foodLevel = 20;
        this.exhaustionLevel = 0.0f;
        this.saturationLevel = 5.0f;
        this.miningPos = null;
        this.miningProgress = 0.0f;
        this.lastMiningStage = -1;

        BlockPos spawn = this.respawnPos != null ? this.respawnPos : BlockPos.containing(this.data.pos().x(), this.data.pos().y(), this.data.pos().z());

        CompoundTag tag = new CompoundTag();
        tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(this.entity.getType()).toString());
        tag.putBoolean("CustomNameVisible", true);
        tag.putBoolean("hide_description", true);
        if (this.entity.getCustomName() != null) tag.putString("profile", this.entity.getCustomName().getString());

        Entity newEntity = EntityType.loadEntityRecursive(
                tag,
                level,
                new EntitySpawnRequest(EntitySpawnReason.COMMAND, false),
                e -> {
                    e.setUUID(this.data.uuid());
                    e.snapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, this.entity.getYRot(), this.entity.getXRot());
                    if (this.entity.getCustomName() != null) e.setCustomName(this.entity.getCustomName());
                    return e;
                }
        );

        if (newEntity instanceof Mannequin newMannequin) {
            Npc.initEntityStats(newMannequin);
            level.tryAddFreshEntityWithPassengers(newMannequin);

            this.entity = newMannequin;

            for (int i = 0; i < this.inventory.getContainerSize(); i++) {
                ItemStack stack = this.inventory.getItem(i);
                if (!stack.isEmpty()) setInventoryItem(i, stack);
            }
            this.setSelectedSlot(this.inventory.getSelectedSlot());
        }
    }

    @SuppressWarnings("resource")
    public void onDeath(DamageSource source) {
        if (this.showDeathMessage && this.level().getGameRules().get(GameRules.SHOW_DEATH_MESSAGES)) {
            Component deathMessage = source.getLocalizedDeathMessage(this.entity);
            Automate.broadcastSystemMessage(deathMessage);
        }
    }

    private void updateChunkLoading() {
        NpcManager manager = this.npcManager;
        ServerLevel level = level();

        if (!this.chunkLoading) {
            if (this.lastChunkPos != null) {
                manager.unloadChunks(level, this.lastChunkPos);
                this.lastChunkPos = null;
            }
            return;
        }

        ChunkPos currentChunk = this.entity.chunkPosition();
        if (this.lastChunkPos == null || !this.lastChunkPos.equals(currentChunk)) {
            if (this.lastChunkPos != null) manager.unloadChunks(level, this.lastChunkPos);
            manager.loadChunks(level, currentChunk);
            this.lastChunkPos = currentChunk;
        }
    }

    /* ==== DATA PERSISTENCE ==== */

    @SuppressWarnings("resource")
    public void save(CompoundTag tag) {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, level().registryAccess());
        tag.put("Inventory", this.inventory.save(ops));
        tag.putInt("foodLevel", this.foodLevel);
        tag.putFloat("foodSaturationLevel", this.saturationLevel);
        tag.putFloat("foodExhaustionLevel", this.exhaustionLevel);
        tag.putBoolean("isCreative", this.isCreative);
        tag.putBoolean("chunkLoading", this.chunkLoading);
        tag.putBoolean("isInvisibleToMobs", this.isInvisibleToMobs);
        if (this.respawnPos != null) tag.putLong("respawnPos", this.respawnPos.asLong());
    }

    @SuppressWarnings("resource")
    public void load(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return;

        if (tag.contains("Inventory")) {
            RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, level().registryAccess());
            this.inventory.load(tag.getList("Inventory").orElse(null), ops);
        }

        this.foodLevel = tag.getIntOr("foodLevel", 20);
        this.saturationLevel = tag.getFloatOr("foodSaturationLevel", 5.0f);
        this.exhaustionLevel = tag.getFloatOr("foodExhaustionLevel", 0.0f);
        this.isCreative = tag.getBooleanOr("isCreative", false);
        this.chunkLoading = tag.getBooleanOr("chunkLoading", true);
        this.isInvisibleToMobs = tag.getBooleanOr("isInvisibleToMobs", true);
        this.respawnPos = tag.getLong("respawnPos").map(BlockPos::of).orElse(BlockPos.containing(this.data.pos()));
        this.entity.setInvisible(this.isCreative);
    }

    /* ==== COMMON GETTERS ==== */

    public NpcData data() {
        return this.data;
    }

    public LivingEntity entity() {
        return this.entity;
    }

    public void setEntity(@NotNull Mannequin entity) {
        Preconditions.checkNotNull(entity, "entity");
        this.entity = entity;
    }

    public String getId() {
        return this.data.id();
    }

    public UUID getUUID() {
        return this.entity.getUUID();
    }

    public ServerLevel level() {
        return (ServerLevel) this.entity.level();
    }

    public Vec3 getPosition() {
        return this.entity.position();
    }

    public double getX() {
        return this.entity.getX();
    }

    public double getY() {
        return this.entity.getY();
    }

    public double getZ() {
        return this.entity.getZ();
    }

    public float getHealth() {
        return this.entity.getHealth();
    }

    public void heal(float amount) {
        this.entity.heal(amount);
    }

    public void setHealth(float amount) {
        this.entity.setHealth(amount);
    }

    public void die(DamageSource source) {
        this.entity.die(source);
    }

    public RandomSource getRandom() {
        return this.entity.getRandom();
    }

    public boolean canPickupItems() {
        return this.canPickupItems;
    }

    public void setCanPickupItems(boolean canPickupItems) {
        if (!Automate.CONFIG.npcSettings.canPickupItems()) canPickupItems = false;

        this.canPickupItems = canPickupItems;
        this.npcManager.markDirty(this);
    }

    public boolean isCreative() {
        return this.isCreative;
    }

    public void setCreative(boolean isCreative) {
        if (!Automate.CONFIG.npcSettings.isCreative()) isCreative = false;

        this.isCreative = isCreative;
        this.entity.setInvisible(isCreative);
        this.npcManager.markDirty(this);
    }

    public @Nullable BlockPos getRespawnPosition() {
        return respawnPos;
    }

    public void setRespawnPosition(BlockPos respawnPos) {
        this.respawnPos = respawnPos;
        this.npcManager.markDirty(this);
    }

    public boolean showDeathMessage() {
        return this.showDeathMessage;
    }

    public void setShowDeathMessage(boolean showDeathMessage) {
        if (!Automate.CONFIG.npcSettings.showDeathMessage()) showDeathMessage = false;

        this.showDeathMessage = showDeathMessage;
        this.npcManager.markDirty(this);
    }

    public boolean isChunkLoading() {
        return this.chunkLoading;
    }

    public void setChunkLoading(boolean chunkLoading) {
        if (!Automate.CONFIG.npcSettings.chunkLoading()) chunkLoading = false;

        this.chunkLoading = chunkLoading;
        this.npcManager.markDirty(this);
    }

    public boolean hurt(DamageSource source, float amount) {
        if (this.isCreative) return false;
        return this.entity.hurtServer(level(), source, amount);
    }

    public void teleportTo(double x, double y, double z) {
        this.entity.teleportTo(x, y, z);
    }

    public boolean isInvisibleToMobs() {
        return this.isInvisibleToMobs;
    }

    public void setInvisibleToMobs(boolean invisibleToMobs) {
        if (!Automate.CONFIG.npcSettings.invisibleToMobs()) invisibleToMobs = false;

        this.isInvisibleToMobs = invisibleToMobs;
        this.npcManager.markDirty(this);
    }

    /* ==== INVENTORY & HANDS ==== */

    @SuppressWarnings("resource")
    private void tickPickup() {
        if (this.entity.isRemoved() || !this.entity.isAlive() || !this.canPickupItems) return;

        AABB pickupArea = this.entity.getBoundingBox().inflate(1.0, 0.5, 1.0);

        List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, pickupArea, item -> !item.isRemoved() && !item.hasPickUpDelay());

        for (ItemEntity itemEntity : items) {
            ItemStack stack = itemEntity.getItem();
            if (stack.isEmpty()) continue;

            int originalCount = stack.getCount();

            this.inventory.add(stack);

            if (stack.getCount() != originalCount) {
                level().playSound(
                        null,
                        this.entity.getX(),
                        this.entity.getY(),
                        this.entity.getZ(),
                        net.minecraft.sounds.SoundEvents.ITEM_PICKUP,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        0.2f,
                        ((this.entity.getRandom().nextFloat() - this.entity.getRandom().nextFloat()) * 0.7f + 1.0f) * 2.0f
                );

                if (level() instanceof ServerLevel serverLevel) {
                    serverLevel.getChunkSource().sendToTrackingPlayers(
                            this.entity,
                            new ClientboundTakeItemEntityPacket(itemEntity.getId(), this.entity.getId(), originalCount - stack.getCount())
                    );
                }
            }

            if (stack.isEmpty()) itemEntity.discard();
            else itemEntity.setItem(stack);
        }
    }

    public NpcInventory getInventory() {
        return this.inventory;
    }

    public void setInventoryItem(int slot, ItemStack stack) {
        Preconditions.checkArgument(slot >= 0 && slot < this.inventory.getContainerSize(), "Invalid inventory slot: " + slot);
        this.inventory.setItem(slot, stack);

        if (slot == this.inventory.getSelectedSlot()) this.entity.setItemSlot(EquipmentSlot.MAINHAND, stack);
    }

    public void setSelectedSlot(int slot) {
        this.inventory.setSelectedSlot(slot);
        this.entity.setItemSlot(EquipmentSlot.MAINHAND, this.inventory.getSelectedItem());
    }

    public ItemStack getActiveItem() {
        return this.inventory.getSelectedItem();
    }

    public HumanoidArm getMainArm() {
        return this.entity.getMainArm();
    }

    public void setMainArm(HumanoidArm arm) {
        this.entity.setMainArm(arm);
    }

    public ItemStack getItemInHand(InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND) return this.inventory.getSelectedItem();
        else if (hand == InteractionHand.OFF_HAND) return this.inventory.getItem(NpcInventory.SLOT_OFFHAND);
        return ItemStack.EMPTY;
    }

    public ItemStack getItemInMainHand() {
        return getItemInHand(InteractionHand.MAIN_HAND);
    }

    public ItemStack getItemInOffHand() {
        return getItemInHand(InteractionHand.OFF_HAND);
    }

    public void setItemInHand(InteractionHand hand, ItemStack stack) {
        if (hand == InteractionHand.MAIN_HAND) setInventoryItem(this.inventory.getSelectedSlot(), stack);
        else if (hand == InteractionHand.OFF_HAND) setInventoryItem(NpcInventory.SLOT_OFFHAND, stack);
    }

    public void setItemInMainHand(ItemStack stack) {
        setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    public void setItemInOffHand(ItemStack stack) {
        setItemInHand(InteractionHand.OFF_HAND, stack);
    }

    @SuppressWarnings("resource")
    public @Nullable ItemEntity drop(ItemStack itemStack, boolean randomly, boolean thrownFromHand) {
        if (itemStack.isEmpty()) return null;

        double yHandPos = this.entity.getEyeY() - 0.3;
        ItemEntity itemEntity = new ItemEntity(level(), this.entity.getX(), yHandPos, this.entity.getZ(), itemStack);
        itemEntity.setPickUpDelay(40);

        if (thrownFromHand) itemEntity.setThrower(this.entity);

        if (randomly) {
            float f = getRandom().nextFloat() * 0.5f;
            float g = getRandom().nextFloat() * ((float) Math.PI * 2f);
            itemEntity.setDeltaMovement((-Math.sin(g) * f), 0.2, (Math.cos(g) * f));
        } else {
            float sinX = Mth.sin(this.entity.getXRot() * ((float) Math.PI / 180f));
            float cosX = Mth.cos(this.entity.getXRot() * ((float) Math.PI / 180f));
            float sinY = Mth.sin(this.entity.getYRot() * ((float) Math.PI / 180f));
            float cosY = Mth.cos(this.entity.getYRot() * ((float) Math.PI / 180f));

            float randDir = getRandom().nextFloat() * ((float) Math.PI * 2f);
            float randPow = 0.02f * getRandom().nextFloat();

            itemEntity.setDeltaMovement(
                    (double) (-sinY * cosX * 0.3f) + Math.cos(randDir) * randPow,
                    (double) (-sinX * 0.3f + 0.1f + (getRandom().nextFloat() - getRandom().nextFloat()) * 0.1f),
                    (double) (cosY * cosX * 0.3f) + Math.sin(randDir) * randPow
            );
        }

        level().addFreshEntity(itemEntity);
        return itemEntity;
    }

    /* ==== FOOD MECHANICS ==== */

    private void tickFood() {
        if (this.isCreative) return;

        if (this.entity.isUsingItem() && this.entity.getUsedItemHand() == InteractionHand.MAIN_HAND) {
            ItemStack usedItem = this.entity.getUseItem();

            if (usedItem.has(DataComponents.FOOD)) {
                if (this.entity.getUseItemRemainingTicks() == 1) {
                    FoodProperties food = usedItem.get(DataComponents.FOOD);
                    if (food != null) this.eat(food.nutrition(), food.saturation());
                }
            }
        }

        if (this.exhaustionLevel > 4.0f) {
            this.exhaustionLevel -= 4.0f;
            if (this.saturationLevel > 0.0f) this.saturationLevel = Math.max(this.saturationLevel - 1.0f, 0.0f);
            else this.foodLevel = Math.max(this.foodLevel - 1, 0);
        }

        if (this.foodLevel >= 18 && this.entity.getHealth() > 0.0f && this.entity.getHealth() < this.entity.getMaxHealth()) {
            ++this.foodTickTimer;
            if (this.foodTickTimer >= 80) {
                this.entity.heal(1.0f);
                addExhaustion(6.0f);
                this.foodTickTimer = 0;
            }
        } else if (this.foodLevel <= 0) {
            ++this.foodTickTimer;
            if (this.foodTickTimer >= 80) {
                if (this.entity.getHealth() > 1.0f) this.entity.hurtServer(this.level(), this.entity.damageSources().starve(), 1.0f);
                this.foodTickTimer = 0;
            }
        } else {
            this.foodTickTimer = 0;
        }
    }

    public void addExhaustion(float exhaustion) {
        if (this.isCreative) return;

        this.exhaustionLevel = Math.min(this.exhaustionLevel + exhaustion, 40.0f);
    }

    public boolean startEating() {
        ItemStack activeItem = getActiveItem();

        if (!activeItem.isEmpty() && activeItem.has(DataComponents.FOOD)) {
            if (!this.entity.isUsingItem()) {
                this.entity.startUsingItem(InteractionHand.MAIN_HAND);
                return true;
            }
        }

        return false;
    }

    public void eat(int foodValue, float saturationModifier) {
        this.foodLevel = Math.min(this.foodLevel + foodValue, 20);
        this.saturationLevel = Math.min(this.saturationLevel + (float) foodValue * saturationModifier * 2.0f, (float) this.foodLevel);
    }

    /* ==== WORLD INTERACTION & MINING ==== */

    @SuppressWarnings("resource")
    private void tickMining() {
        if (this.miningPos == null) return;

        BlockState state = level().getBlockState(this.miningPos);
        if (state.isAir()) {
            stopMining();
            return;
        }

        if (this.isCreative) {
            this.miningProgress = 1.0f;
        } else {
            float destroySpeed = getDestroySpeed(state);
            float hardness = state.getDestroySpeed(level(), this.miningPos);

            float damage;
            if (hardness == -1.0f) {
                damage = 0.0f;
            } else {
                int multiplier = hasCorrectToolForDrops(state) ? 30 : 100;
                damage = destroySpeed / hardness / (float) multiplier;
            }

            this.miningProgress += damage;
        }

        int stage = (int) (this.miningProgress * 10.0f);
        if (stage != this.lastMiningStage) {
            level().destroyBlockProgress(this.entity.getId(), this.miningPos, stage);
            this.lastMiningStage = stage;
            leftClick();
        }

        if (this.miningProgress >= 1.0f) {
            boolean drop = hasCorrectToolForDrops(state);
            ItemStack weapon = getActiveItem();

            if (!this.isCreative && state.getDestroySpeed(level(), this.miningPos) != 0.0f && weapon.isDamageableItem()) weapon.hurtAndBreak(1, this.entity, EquipmentSlot.MAINHAND);

            level().destroyBlock(this.miningPos, drop, this.entity);
            addExhaustion(0.005f);
            stopMining();
        }
    }

    @SuppressWarnings("resource")
    public HitResult rayTrace(double maxDistance, boolean includeFluids) {
        Vec3 eyePos = entity.getEyePosition();
        Vec3 lookVec = entity.getLookAngle();
        Vec3 endPos = eyePos.add(lookVec.scale(maxDistance));

        ClipContext ctx = new ClipContext(
                eyePos,
                endPos,
                ClipContext.Block.OUTLINE,
                includeFluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,
                this.entity
        );

        return level().clip(ctx);
    }

    public void leftClick() {
        this.entity.swing(InteractionHand.MAIN_HAND, true);
    }

    public void rightClick() {
        this.entity.swing(InteractionHand.MAIN_HAND, true);
    }

    public boolean hasCorrectToolForDrops(BlockState state) {
        return !state.requiresCorrectToolForDrops() || getActiveItem().isCorrectToolForDrops(state);
    }

    public float getDestroySpeed(BlockState state) {
        float speed = getActiveItem().getDestroySpeed(state);
        if (speed > 1.0f) speed += (float) this.entity.getAttributeValue(Attributes.MINING_EFFICIENCY);
        if (MobEffectUtil.hasDigSpeed(this.entity)) speed *= 1.0f + (MobEffectUtil.getDigSpeedAmplification(this.entity) + 1) * 0.2f;
        if (this.entity.hasEffect(MobEffects.MINING_FATIGUE)) {
            float scale = switch (Objects.requireNonNull(this.entity.getEffect(MobEffects.MINING_FATIGUE)).getAmplifier()) {
                case 0 -> 0.3f;
                case 1 -> 0.09f;
                case 2 -> 0.0027f;
                default -> 8.1E-4f;
            };

            speed *= scale;
        }
        speed *= (float) this.entity.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
        if (entity.isEyeInFluid(FluidTags.WATER)) speed *= (float) this.entity.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
        if (!this.entity.onGround()) speed /= 5.0f;

        return speed;
    }

    public void startMining(BlockPos pos) {
        this.miningPos = pos;
        this.miningProgress = 0.0f;
        this.lastMiningStage = -1;
    }

    @SuppressWarnings("resource")
    public void stopMining() {
        if (this.miningPos != null) level().destroyBlockProgress(this.entity.getId(), this.miningPos, -1);
        this.miningPos = null;
        this.miningProgress = 0.0f;
        this.lastMiningStage = -1;
    }

    @SuppressWarnings("resource")
    public void breakBlockInstant(BlockPos pos) {
        ServerLevel level = level();
        BlockState state = level.getBlockState(pos);
        leftClick();

        boolean drop = hasCorrectToolForDrops(state);
        ItemStack weapon = getActiveItem();
        if (state.getDestroySpeed(level(), pos) != 0.0f && weapon.isDamageableItem()) weapon.hurtAndBreak(1, this.entity, EquipmentSlot.MAINHAND);

        level.destroyBlock(pos, drop, this.entity);
        addExhaustion(0.005f);
    }

    public InteractionResult interactWithBlock(BlockPos pos, Direction face) {
        ItemStack heldItem = getActiveItem();
        rightClick();

        Vec3 hitVec = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        BlockHitResult hitResult = new BlockHitResult(hitVec, face, pos, false);
        UseOnContext ctx = new UseOnContext(level(), null, InteractionHand.MAIN_HAND, heldItem, hitResult);

        return heldItem.useOn(ctx);
    }

    public void startUsingItem() {
        if (!this.entity.isUsingItem()) this.entity.startUsingItem(InteractionHand.MAIN_HAND);
    }

    public void releaseUsingItem() {
        if (this.entity.isUsingItem()) this.entity.releaseUsingItem();
    }

    public void stopUsingItem() {
        if (this.entity.isUsingItem()) this.entity.stopUsingItem();
    }

    public int getUseItemRemainingTicks() {
        return this.entity.getUseItemRemainingTicks();
    }

    /* ==== COMBAT ==== */

    @SuppressWarnings("resource")
    public void attack(Entity target) {
        if (!target.isAttackable() || target.skipAttackInteraction(this.entity)) return;

        float baseDamage = (float) this.entity.getAttributeValue(Attributes.ATTACK_DAMAGE);
        ItemStack weapon = getActiveItem();
        DamageSource damageSource = level().damageSources().mobAttack(this.entity);

        float magicBoost = EnchantmentHelper.modifyDamage(level(), weapon, target, damageSource, baseDamage) - baseDamage;

        boolean isCritical = this.entity.fallDistance > 0.0f
                && !this.entity.onGround()
                && !this.entity.onClimbable()
                && !this.entity.isInWater()
                && !this.entity.hasEffect(MobEffects.BLINDNESS)
                && !this.isSprinting;

        if (isCritical) baseDamage *= 1.5f;

        baseDamage += magicBoost;

        boolean wasHurt = target.hurtServer(level(), damageSource, baseDamage);

        if (wasHurt) {
            float knockback = 0.4f;
            knockback = EnchantmentHelper.modifyKnockback(level(), weapon, target, damageSource, knockback);

            if (knockback > 0.0f) {
                if (target instanceof LivingEntity livingTarget) {
                    livingTarget.knockback(knockback, Mth.sin(this.entity.getYRot() * ((float) Math.PI / 180f)), -Mth.cos(this.entity.getYRot() * ((float) Math.PI / 180f)), damageSource, baseDamage, false);
                } else {
                    target.push(-Mth.sin(this.entity.getYRot() * ((float) Math.PI / 180f)) * knockback, 0.1, Mth.cos(this.entity.getYRot() * ((float) Math.PI / 180f)) * knockback);
                }

                this.entity.setDeltaMovement(this.entity.getDeltaMovement().multiply(0.6, 1.0, 0.6));
                setInputs(this.inputForward, this.inputBackward, this.inputLeft, this.inputRight, this.isJumping, this.isSneaking, false);
            }

            if (target instanceof LivingEntity livingTarget) {
                EnchantmentHelper.doPostAttackEffectsWithItemSource(level(), target, damageSource, weapon);
                if (!this.isCreative) weapon.postHurtEnemy(livingTarget, this.entity);
            }

            addExhaustion(0.1f);

            if (isCritical) {
                level().getChunkSource().sendToTrackingPlayersAndSelf(this.entity, new ClientboundAnimatePacket(target, 4));
                level().playSound(null, this.entity.getX(), this.entity.getY(), this.entity.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.0f);
            } else {
                level().playSound(null, this.entity.getX(), this.entity.getY(), this.entity.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
        } else {
            level().playSound(null, this.entity.getX(), this.entity.getY(), this.entity.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 1.0f, 1.0f);
        }

        leftClick();
    }

    /* ==== MOVEMENT & ORIENTATION ==== */

    private void tickMovement() {
        float leftIntent = this.inputLeft == this.inputRight ? 0.0f : (this.inputLeft ? 1.0f : -1.0f);
        float forwardIntent = this.inputForward == this.inputBackward ? 0.0f : (this.inputForward ? 1.0f : -1.0f);

        this.entity.xxa = leftIntent;
        this.entity.zza = forwardIntent;

        boolean inWater = this.entity.isInWater();
        if (inWater && this.isSprinting) {
            this.entity.setPose(Pose.SWIMMING);
            this.entity.setSwimming(true);
        } else if (this.isSneaking) {
            this.entity.setPose(Pose.CROUCHING);
            this.entity.setSwimming(false);
            this.entity.setShiftKeyDown(true);
        } else {
            this.entity.setPose(Pose.STANDING);
            this.entity.setSwimming(false);
            this.entity.setShiftKeyDown(false);
        }

        this.entity.setSprinting(this.isSprinting && !this.isSneaking);

        if (this.isJumping) {
            if (this.entity.onGround()) {
                this.entity.jumpFromGround();
                addExhaustion(this.isSprinting ? 0.2f : 0.05f);
            } else {
                this.entity.setJumping(true);
            }
        } else {
            this.entity.setJumping(false);
        }

        float baseSpeed = (float) this.entity.getAttributeValue(Attributes.MOVEMENT_SPEED);
        this.entity.setSpeed(baseSpeed);

        if (this.isSneaking) {
            float sneakMultiplier = 0.3f;

            try {
                sneakMultiplier = (float) this.entity.getAttributeValue(Attributes.SNEAKING_SPEED);
            } catch (Throwable _) {
            }

            this.entity.xxa *= sneakMultiplier;
            this.entity.zza *= sneakMultiplier;
        }

        double dx = this.entity.getX() - this.entity.xo;
        double dz = this.entity.getZ() - this.entity.zo;

        if (this.entity.onGround() && this.isSprinting) {
            int horizontalDistance = Math.round((float) Math.sqrt(dx * dx + dz * dz) * 100.0f);
            if (horizontalDistance > 0) addExhaustion(0.1f * (float) horizontalDistance * 0.01f);
        }
    }

    public void setInputs(boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean sneak, boolean sprint) {
        this.inputForward = forward;
        this.inputBackward = backward;
        this.inputLeft = left;
        this.inputRight = right;
        this.isJumping = jump;
        this.isSneaking = sneak;
        this.isSprinting = sprint;
    }

    public boolean navigateTo(BlockPos pos) {
        return navigator.navigateTo(pos);
    }

    public boolean navigateTo(Entity target, double distance) {
        return this.navigator.navigateToEntity(target, distance);
    }

    public boolean navigateTo(Entity target) {
        return navigateTo(target, 0);
    }

    public void stopNavigation() {
        this.navigator.stop();
    }

    public boolean isNavigating() {
        return this.navigator.isNavigating();
    }

    public void setYaw(float yaw) {
        this.entity.setYRot(yaw);
        this.entity.setYHeadRot(yaw);
        this.entity.setYBodyRot(yaw);
    }

    public void setPitch(float pitch) {
        this.entity.setXRot(pitch);
    }

    public void setYawAndPitch(float yaw, float pitch) {
        setYaw(yaw);
        setPitch(pitch);
    }

    public void lookAt(double x, double y, double z) {
        double dx = x - this.entity.getX();
        double dy = y - this.entity.getEyeY();
        double dz = z - this.entity.getZ();

        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float targetPitch = (float) (-(Math.atan2(dy, horizontalDistance) * (180.0 / Math.PI)));

        setYawAndPitch(targetYaw, targetPitch);
    }

    public void lookAt(Entity target) {
        lookAt(target.getX(), target.getEyeY(), target.getZ());
    }

    public void lookAt(BlockPos pos) {
        lookAt(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
    }

    /* ==== CHAT & COMMANDS === */

    public void chat(String text) {
        if (this.entity.isRemoved()) return;
        Automate.broadcastSystemMessage(Component.translatable("chat.type.text", this.entity.getDisplayName(), Component.literal(text)));
    }

    public void whisper(ServerPlayer target, String text) {
        if (this.entity.isRemoved() || target == null) return;
        target.sendSystemMessage(Component.translatable("commands.message.display.incoming", this.entity.getDisplayName(), Component.literal(text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
    }

    /* ==== BUILDER ==== */

    public static class Builder {
        private final NpcManager manager;
        private final AutomateConfig config = Automate.CONFIG;
        private String id;
        private Component name;
        private String skin;
        private ServerLevel level;
        private Vec3 pos;
        private boolean canPickupItems = config.npcDefSettings.canPickupItems();
        private boolean isCreative = config.npcDefSettings.isCreative();
        private boolean chunkLoading = config.npcDefSettings.chunkLoading();
        private boolean invisibleToMobs = config.npcDefSettings.invisibleToMobs();
        private boolean showDeathMessage = config.npcDefSettings.showDeathMessage();
        private CompoundTag additionalTags = new CompoundTag();

        public Builder(@NotNull NpcManager manager) {
            Preconditions.checkNotNull(manager, "manager");
            this.manager = manager;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder name(Component name) {
            this.name = name;
            return this;
        }

        public Builder skin(String skin) {
            this.skin = skin;
            return this;
        }

        public Builder level(ServerLevel level) {
            this.level = level;
            return this;
        }

        public Builder level(ResourceKey<Level> dimension) {
            ServerLevel level = Automate.getServer().getLevel(dimension);
            if (level == null) throw new IllegalArgumentException("Level " + dimension.toString() + " is not loaded on the server");

            this.level = level;
            return this;
        }

        public Builder pos(Vec3 pos) {
            this.pos = pos;
            return this;
        }

        public Builder pos(BlockPos pos) {
            this.pos = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            return this;
        }

        public Builder pos(double x, double y, double z) {
            this.pos = new Vec3(x, y, z);
            return this;
        }

        public Builder canPickupItems(boolean canPickupItems) {
            this.canPickupItems = canPickupItems;
            return this;
        }

        public Builder isCreative(boolean isCreative) {
            this.isCreative = isCreative;
            return this;
        }

        public Builder chunkLoading(boolean chunkLoading) {
            this.chunkLoading = chunkLoading;
            return this;
        }

        public Builder invisibleToMobs(boolean invisibleToMobs) {
            this.invisibleToMobs = invisibleToMobs;
            return this;
        }

        public Builder showDeathMessage(boolean showDeathMessage) {
            this.showDeathMessage = showDeathMessage;
            return this;
        }

        public Builder additionalTags(CompoundTag additionalTags) {
            this.additionalTags = additionalTags;
            return this;
        }

        public Npc build() {
            Preconditions.checkNotNull(id, "NPC id must not be null");
            Preconditions.checkArgument(ID_PATTERN.matcher(id).matches(), "NPC id must match pattern: " + ID_PATTERN.pattern());
            Preconditions.checkArgument(!manager.exists(id), "NPC with id '" + id + "' already exists");
            Preconditions.checkNotNull(pos, "NPC position must not be null");

            if (!config.npcSettings.canPickupItems()) this.canPickupItems = false;
            if (!config.npcSettings.isCreative()) this.isCreative = false;
            if (!config.npcSettings.chunkLoading()) this.chunkLoading = false;
            if (!config.npcSettings.invisibleToMobs()) this.invisibleToMobs = false;
            if (!config.npcSettings.showDeathMessage()) this.showDeathMessage = false;

            CompoundTag tag = new CompoundTag();
            if (additionalTags != null) tag.merge(additionalTags);
            tag.putBoolean("CustomNameVisible", true);
            tag.putBoolean("hide_description", true);
            if (skin != null || name != null) tag.putString("profile", skin != null ? skin : name.getString());

            if (level == null) level = Automate.getServer().overworld();

            Mannequin entity;

            manager.loadChunks(level, pos);

            if (!Level.isInSpawnableBounds(BlockPos.containing(pos))) throw new NpcSpawnInvalidPositionException(id, pos);

            tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(EntityTypes.MANNEQUIN).toString());

            entity = (Mannequin) EntityType.loadEntityRecursive(
                    tag,
                    level,
                    new EntitySpawnRequest(EntitySpawnReason.COMMAND, false),
                    e -> {
                        e.snapTo(pos.x(), pos.y(), pos.z(), e.getYRot(), e.getXRot());
                        return e;
                    }
            );

            if (entity == null) throw new NpcSpawnException(id);
            if (!level.tryAddFreshEntityWithPassengers(entity)) throw new NpcSpawnDuplicateUuidException(id);

            if (name != null) entity.setCustomName(name);
            initEntityStats(entity);

            Npc npc = new Npc(
                    new NpcData(id, entity.getUUID(), name, level.dimension(), pos, new CompoundTag()),
                    entity,
                    canPickupItems,
                    isCreative,
                    chunkLoading,
                    invisibleToMobs,
                    showDeathMessage
            );
            manager.registerNpc(npc);

            return npc;
        }
    }
}

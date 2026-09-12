package it.lycoris.automate.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import it.lycoris.automate.Automate;
import it.lycoris.automate.data.NpcData;
import it.lycoris.automate.data.NpcSavedData;
import it.lycoris.automate.npc.Npc;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ComponentArgument;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

public class NpcCommand {
    private static final DynamicCommandExceptionType ERROR_NPC_NOT_FOUND = new DynamicCommandExceptionType(id -> Component.translatable("commands.npc.npcNotFound", id));
    private static final SimpleCommandExceptionType ERROR_CREATE_FAILED = new SimpleCommandExceptionType(Component.translatable("commands.npc.create.failed"));
    private static final DynamicCommandExceptionType ERROR_CREATE_DUPLICATE_ID = new DynamicCommandExceptionType(id -> Component.translatable("commands.npc.create.duplicate", id));
    private static final SimpleCommandExceptionType ERROR_CREATE_DUPLICATE_UUID = new SimpleCommandExceptionType(Component.translatable("commands.summon.failed.uuid"));
    private static final SimpleCommandExceptionType ERROR_CREATE_INVALID_POSITION = new SimpleCommandExceptionType(Component.translatable("commands.npc.create.invalidPosition"));

    public static final SuggestionProvider<CommandSourceStack> SUGGEST_NPCS = (context, builder) ->
            SharedSuggestionProvider.suggest(NpcSavedData.get().getNpcs().keySet(), builder);

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher, final CommandBuildContext context) {
        dispatcher.register(
                Commands.literal("npc")
                        .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))

                        .then(Commands.literal("create")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .then(Commands.argument("name", ComponentArgument.textComponent(context))
                                                .executes(ctx -> createNpc(ctx, false, false, false))
                                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                                        .executes(ctx -> createNpc(ctx, true, false, false))
                                                        .then(Commands.argument("skin", StringArgumentType.word())
                                                                .executes(ctx -> createNpc(ctx, true, true, false))
                                                                .then(Commands.argument("tag", CompoundTagArgument.compoundTag())
                                                                        .executes(ctx -> createNpc(ctx, true, true, true))
                                                                )
                                                        )
                                                        .then(Commands.argument("tag", CompoundTagArgument.compoundTag())
                                                                .executes(ctx -> createNpc(ctx, true, false, true))
                                                        )
                                                )
                                        )
                                )
                        )

                        .then(Commands.literal("give")
                                .then(Commands.argument("npc", StringArgumentType.word())
                                        .suggests(SUGGEST_NPCS)
                                        .then(Commands.argument("item", ItemArgument.item(context))
                                                .executes(ctx -> giveItem(ctx, 1))
                                                .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                        .executes(ctx -> giveItem(ctx, IntegerArgumentType.getInteger(ctx, "count")))
                                                )
                                        )
                                )
                        )

                        .then(Commands.literal("remove")
                                .then(Commands.argument("npc", StringArgumentType.word())
                                        .suggests(SUGGEST_NPCS)
                                        .executes(NpcCommand::removeNpc)
                                )
                        )
        );
    }

    private static int createNpc(CommandContext<CommandSourceStack> ctx, boolean hasPos, boolean hasSkin, boolean hasTag) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();

        if (!hasPos && !src.isPlayer()) throw ERROR_CREATE_INVALID_POSITION.create();

        Component customName = ComponentArgument.getRawComponent(ctx, "name");
        String id = StringArgumentType.getString(ctx, "id").toLowerCase();

        NpcSavedData savedData = NpcSavedData.get();
        if (savedData.containsNpc(id)) throw ERROR_CREATE_DUPLICATE_ID.create(id);

        CompoundTag tag = new CompoundTag();
        if (hasTag) tag.merge(CompoundTagArgument.getCompoundTag(ctx, "tag"));
        tag.putBoolean("CustomNameVisible", true);
        tag.putBoolean("hide_description", true);
        tag.putString("profile", hasSkin ? StringArgumentType.getString(ctx, "skin") : customName.getString());

        ServerLevel level = src.getLevel();
        Vec3 pos = hasPos ? Vec3Argument.getVec3(ctx, "pos") : src.getPosition();
        BlockPos blockPos = BlockPos.containing(pos);

        Mannequin entity;

        if (!Level.isInSpawnableBounds(blockPos)) {
            throw ERROR_CREATE_INVALID_POSITION.create();
        } else {
            tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(EntityTypes.MANNEQUIN).toString());

            entity = (Mannequin) EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.COMMAND, false), (e) -> {
                e.snapTo(pos.x, pos.y, pos.z, e.getYRot(), e.getXRot());
                return e;
            });

            if (entity == null) {
                throw ERROR_CREATE_FAILED.create();
            } else {
                if (!level.tryAddFreshEntityWithPassengers(entity)) throw ERROR_CREATE_DUPLICATE_UUID.create();
            }
        }

        entity.setCustomName(customName);
        Npc.initEntityStats(entity);

        NpcData npcData = new NpcData(id, entity.getUUID(), customName.getString(), level.dimension(), blockPos, new CompoundTag());
        savedData.addNpc(npcData);

        Npc npc = new Npc(npcData, entity);
        Automate.registerNpc(npc);

        src.sendSuccess(() -> Component.translatable("commands.npc.create.success", id), true);
        return 1;
    }

    private static int removeNpc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        String id = StringArgumentType.getString(ctx, "npc");

        NpcSavedData savedData = NpcSavedData.get();
        NpcData npcData = savedData.getNpc(id).orElseThrow(() -> ERROR_NPC_NOT_FOUND.create(id));

        savedData.removeNpc(id);

        Npc activeNpc = Automate.removeNpc(npcData.uuid());

        ServerLevel level = src.getServer().getLevel(npcData.dimension());
        if (level != null) {
            if (activeNpc != null && activeNpc.entity() != null) {
                activeNpc.entity().discard();
            } else {
                ChunkPos chunkPos = new ChunkPos(npcData.pos().getX() >> 4, npcData.pos().getZ() >> 4);
                level.getChunk(chunkPos.x(), chunkPos.z(), ChunkStatus.FULL, true);

                Entity entity = level.getEntity(npcData.uuid());
                if (entity != null) entity.discard();
            }
        }

        src.sendSuccess(() -> Component.translatable("commands.npc.remove.success", id), true);
        return 1;
    }

    @SuppressWarnings("resource")
    private static int giveItem(CommandContext<CommandSourceStack> ctx, int count) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();

        String npcId = StringArgumentType.getString(ctx, "npc").toLowerCase();
        NpcSavedData savedData = NpcSavedData.get();
        NpcData npcData = savedData.getNpc(npcId).orElseThrow(() -> ERROR_NPC_NOT_FOUND.create(npcId));
        Npc npc = Automate.getNpc(npcData.uuid());

        if (npc == null) {
            ServerLevel level = src.getServer().getLevel(npcData.dimension());
            if (level != null) {
                ChunkPos chunkPos = new ChunkPos(npcData.pos().getX() >> 4, npcData.pos().getZ() >> 4);
                level.getChunk(chunkPos.x(), chunkPos.z(), ChunkStatus.FULL, true);

                Entity entity = level.getEntity(npcData.uuid());
                if (entity instanceof Mannequin mannequin) {
                    npc = new Npc(npcData, mannequin);
                    Automate.registerNpc(npc);
                }
            }
        }

        if (npc == null) throw ERROR_NPC_NOT_FOUND.create(npcId);

        ItemInput input = ItemArgument.getItem(ctx, "item");
        ItemStack prototypeItemStack = input.createItemStack(1);
        int maxStackSize = prototypeItemStack.getMaxStackSize();
        int maxAllowedCount = maxStackSize * 100;

        if (count > maxAllowedCount) {
            src.sendFailure(Component.translatable("commands.give.failed.toomanyitems", maxAllowedCount, prototypeItemStack.getDisplayName()));
            return 0;
        }

        int remaining = count;
        while (remaining > 0) {
            int size = Math.min(maxStackSize, remaining);
            remaining -= size;

            ItemStack copyToDrop = prototypeItemStack.copyWithCount(size);
            boolean added = npc.getInventory().add(copyToDrop);

            if (added && copyToDrop.isEmpty()) {
                ItemEntity drop = npc.drop(prototypeItemStack.copy(), false, false);
                if (drop != null) drop.makeFakeItem();

                npc.level().playSound(
                        null,
                        npc.getX(),
                        npc.getY(),
                        npc.getZ(),
                        SoundEvents.ITEM_PICKUP,
                        SoundSource.PLAYERS,
                        0.2f,
                        ((npc.getRandom().nextFloat() - npc.getRandom().nextFloat()) * 0.7f + 1.0f) * 2.0f
                );
            } else {
                ItemEntity drop = npc.drop(copyToDrop, false, false);

                if (drop != null) {
                    drop.setNoPickUpDelay();
                    drop.setTarget(npc.getUUID());
                }
            }
        }

        src.sendSuccess(() -> Component.translatable("commands.give.success.single", count, prototypeItemStack.getDisplayName(), npcId), true);

        return 1;
    }
}

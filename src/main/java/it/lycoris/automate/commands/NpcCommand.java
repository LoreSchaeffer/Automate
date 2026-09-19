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
import it.lycoris.automate.npc.Npc;
import it.lycoris.automate.npc.NpcManager;
import it.lycoris.automate.npc.data.NpcData;
import it.lycoris.automate.npc.data.NpcSavedData;
import it.lycoris.automate.npc.exception.NpcSpawnDuplicateUuidException;
import it.lycoris.automate.npc.exception.NpcSpawnException;
import it.lycoris.automate.npc.exception.NpcSpawnInvalidPositionException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ComponentArgument;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

public class NpcCommand {
    private static final DynamicCommandExceptionType ERROR_NPC_NOT_FOUND = new DynamicCommandExceptionType(id -> Component.translatable("commands.npc.npcNotFound", id));
    private static final SimpleCommandExceptionType ERROR_CREATE_FAILED = new SimpleCommandExceptionType(Component.translatable("commands.npc.create.failed"));
    private static final DynamicCommandExceptionType ERROR_CREATE_DUPLICATE_ID = new DynamicCommandExceptionType(id -> Component.translatable("commands.npc.create.duplicate", id));
    private static final SimpleCommandExceptionType ERROR_CREATE_DUPLICATE_UUID = new SimpleCommandExceptionType(Component.translatable("commands.summon.failed.uuid"));
    private static final SimpleCommandExceptionType ERROR_CREATE_INVALID_POSITION = new SimpleCommandExceptionType(Component.translatable("commands.npc.create.invalidPosition"));

    public static final SuggestionProvider<CommandSourceStack> SUGGEST_NPCS = (_, builder) ->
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
        NpcManager manager = Automate.getNpcManager();

        if (!hasPos && !src.isPlayer()) throw ERROR_CREATE_INVALID_POSITION.create();

        Component customName = ComponentArgument.getRawComponent(ctx, "name");
        String id = StringArgumentType.getString(ctx, "id").toLowerCase();

        if (manager.exists(id)) throw ERROR_CREATE_DUPLICATE_ID.create(id);

        ServerLevel level = src.getLevel();
        Vec3 pos = hasPos ? Vec3Argument.getVec3(ctx, "pos") : src.getPosition();
        String skin = hasSkin ? StringArgumentType.getString(ctx, "skin") : null;
        CompoundTag additionalTags = hasTag ? CompoundTagArgument.getCompoundTag(ctx, "tag") : null;

        try {
            Npc.Builder builder = new Npc.Builder(manager)
                    .id(id)
                    .name(customName)
                    .level(level)
                    .pos(pos);

            if (skin != null) builder.skin(skin);
            if (additionalTags != null) builder.additionalTags(additionalTags);

            builder.build();
        } catch (NpcSpawnInvalidPositionException e) {
            throw ERROR_CREATE_INVALID_POSITION.create();
        } catch (NpcSpawnDuplicateUuidException e) {
            throw ERROR_CREATE_DUPLICATE_UUID.create();
        } catch (NpcSpawnException e) {
            throw ERROR_CREATE_FAILED.create();
        }

        src.sendSuccess(() -> Component.translatable("commands.npc.create.success", id), true);
        return 1;
    }

    private static int removeNpc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        String id = StringArgumentType.getString(ctx, "npc");
        NpcManager manager = Automate.getNpcManager();

        NpcSavedData savedData = NpcSavedData.get();
        if (!savedData.containsNpc(id)) throw ERROR_NPC_NOT_FOUND.create(id);

        manager.destroyNpc(id);

        src.sendSuccess(() -> Component.translatable("commands.npc.remove.success", id), true);
        return 1;
    }

    @SuppressWarnings("resource")
    private static int giveItem(CommandContext<CommandSourceStack> ctx, int count) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        NpcManager manager = Automate.getNpcManager();

        String npcId = StringArgumentType.getString(ctx, "npc").toLowerCase();
        NpcSavedData savedData = NpcSavedData.get();
        NpcData npcData = savedData.getNpc(npcId).orElseThrow(() -> ERROR_NPC_NOT_FOUND.create(npcId));
        Npc npc = manager.getNpc(npcData.uuid()).orElse(null);

        if (npc == null) {
            ServerLevel level = src.getServer().getLevel(npcData.dimension());
            if (level != null) {
                int chunkX = ((int) npcData.pos().x()) >> 4;
                int chunkZ = ((int) npcData.pos().z()) >> 4;
                level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);

                Entity entity = level.getEntity(npcData.uuid());
                if (entity instanceof Mannequin mannequin) {
                    npc = new Npc(npcData, mannequin);
                    manager.registerNpc(npc);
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

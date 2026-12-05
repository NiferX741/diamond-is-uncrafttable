package io.github.halffocused.diamond_is_uncraftable.command.impl;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.halffocused.diamond_is_uncraftable.entity.stand.AbstractStandEntity;
import io.github.halffocused.diamond_is_uncraftable.capability.Stand;
import io.github.halffocused.diamond_is_uncraftable.util.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Op command. {@code /stand set <joueur> <stand>} replaces that player's stand.
 */
public class StandCommand {
    private static final String[] NAMES = {
            "king_crimson",
            "killer_queen",
            "killer_queen_btd",
            "silver_chariot",
            "the_world",
            "sticky_fingers",
            "star_platinum",
            "purple_haze",
            "whitesnake"
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralCommandNode<CommandSourceStack> literalCommandNode = dispatcher.register(Commands.literal("stand")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("set")
                        .then(Commands.argument("joueur", EntityArgument.player())
                                .then(Commands.argument("stand", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(NAMES, builder))
                                        .executes(context -> setPlayerStand(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "joueur"),
                                                StringArgumentType.getString(context, "stand"))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("joueur", EntityArgument.player())
                                .executes(context -> removePlayerStand(context.getSource(), EntityArgument.getPlayer(context, "joueur")))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("joueur", EntityArgument.player())
                                .executes(context -> removePlayerStand(context.getSource(), EntityArgument.getPlayer(context, "joueur"))))));
    }

    private static int setPlayerStand(CommandSourceStack source, Player target, String name) {
        int standID = idOf(name);
        if (standID < 0) {
            source.sendFailure(new TextComponent("Stand inconnu. Choix : " + String.join(", ", NAMES)));
            return 0;
        }
        Stand stand = Stand.getCapabilityFromPlayer(target);
        despawn(target);
        if (stand.getStandID() != standID) {
            stand.removeStand(false);
        }
        stand.setStandID(standID);
        stand.setStandOn(false);
        source.sendSuccess(new TextComponent(target.getDisplayName().getString() + " a maintenant " + label(standID) + "."), true);
        return 1;
    }

    private static int removePlayerStand(CommandSourceStack source, Player target) {
        Stand stand = Stand.getCapabilityFromPlayer(target);
        if (stand.getStandID() == 0) {
            source.sendFailure(new TextComponent(target.getDisplayName().getString() + " n'a pas de stand."));
            return 0;
        }
        despawn(target);
        stand.removeStand(false);
        source.sendSuccess(new TextComponent(target.getDisplayName().getString() + " n'a plus de stand."), true);
        return 1;
    }

    private static void despawn(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        List<Entity> existing = new ArrayList<>();
        for (Entity entity : serverPlayer.getLevel().getAllEntities()) {
            if (entity instanceof AbstractStandEntity stand && player.equals(stand.getMaster())) {
                existing.add(entity);
            }
        }
        existing.forEach(Entity::discard);
    }

    private static int idOf(String name) {
        switch (name.toLowerCase(Locale.ROOT)) {
            case "king_crimson":
                return Util.StandID.KING_CRIMSON;
            case "killer_queen":
                return Util.StandID.KILLER_QUEEN;
            case "killer_queen_btd":
                return Util.StandID.KILLER_QUEEN_BTD;
            case "silver_chariot":
                return Util.StandID.SILVER_CHARIOT;
            case "the_world":
                return Util.StandID.THE_WORLD;
            case "sticky_fingers":
                return Util.StandID.STICKY_FINGERS;
            case "star_platinum":
                return Util.StandID.STAR_PLATINUM;
            case "purple_haze":
                return Util.StandID.PURPLE_HAZE;
            case "whitesnake":
                return Util.StandID.WHITESNAKE;
            default:
                return -1;
        }
    }

    private static String label(int standID) {
        switch (standID) {
            case Util.StandID.KING_CRIMSON:
                return "King Crimson";
            case Util.StandID.KILLER_QUEEN:
                return "Killer Queen";
            case Util.StandID.KILLER_QUEEN_BTD:
                return "Killer Queen Bites the Dust";
            case Util.StandID.SILVER_CHARIOT:
                return "Silver Chariot";
            case Util.StandID.THE_WORLD:
                return "The World";
            case Util.StandID.STICKY_FINGERS:
                return "Sticky Fingers";
            case Util.StandID.STAR_PLATINUM:
                return "Star Platinum";
            case Util.StandID.PURPLE_HAZE:
                return "Purple Haze";
            case Util.StandID.WHITESNAKE:
                return "Whitesnake";
            default:
                return "aucun stand";
        }
    }
}

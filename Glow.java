package com.skyverdict;

import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Синяя обводка: наведение пультом для животных. Прежняя команда моба возвращается на место. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID)
public class Glow {
    private static final class Saved {
        String team;
        boolean glowing;
        int users;
    }

    private static final Map<Entity, Saved> GLOWING = new HashMap<>();
    private static final Map<UUID, Entity> HOVER = new HashMap<>();

    static void add(Entity mob) {
        Saved s = GLOWING.get(mob);
        if (s == null) {
            s = new Saved();
            Scoreboard board = mob.level().getScoreboard();
            PlayerTeam old = board.getPlayersTeam(mob.getScoreboardName());
            s.team = old == null || old.getName().equals("sv_marked") ? null : old.getName();
            s.glowing = mob.isCurrentlyGlowing() && old == null;
            PlayerTeam team = board.getPlayerTeam("sv_marked");
            if (team == null) team = board.addPlayerTeam("sv_marked");
            team.setColor(ChatFormatting.BLUE);
            board.addPlayerToTeam(mob.getScoreboardName(), team);
            mob.setGlowingTag(true);
            GLOWING.put(mob, s);
        }
        s.users++;
    }

    static void remove(Entity mob) {
        Saved s = GLOWING.get(mob);
        if (s == null || --s.users > 0) return;
        GLOWING.remove(mob);
        restore(mob, s);
    }

    private static void restore(Entity mob, Saved s) {
        Scoreboard board = mob.level().getScoreboard();
        board.removePlayerFromTeam(mob.getScoreboardName());
        PlayerTeam old = s.team == null ? null : board.getPlayerTeam(s.team);
        if (old != null) board.addPlayerToTeam(mob.getScoreboardName(), old);
        mob.setGlowingTag(s.glowing);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer player)) return;
        Entity now = null;
        if (SkyVerdict.ENABLED.get() && SkyVerdict.OUTLINE.get()
                && player.getMainHandItem().getItem() instanceof AnimalRemoteItem
                && (player.isCreative() || player.hasPermissions(2)))
            now = StrikeManager.aim(player);
        Entity before = HOVER.get(player.getUUID());
        if (before == now) return;
        if (before != null) remove(before);
        if (now == null) HOVER.remove(player.getUUID());
        else {
            add(now);
            HOVER.put(player.getUUID(), now);
        }
    }

    @SubscribeEvent
    public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        Entity before = HOVER.remove(e.getEntity().getUUID());
        if (before != null) remove(before);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void stop(ServerStoppingEvent e) {
        GLOWING.forEach(Glow::restore);
        GLOWING.clear();
        HOVER.clear();
    }
}

package com.skyverdict;

import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Цикл наград: удар - очки - комбо - новый ранг - быстрее перезарядка - ещё удар. */
public class Rewards {
    private static final int[] RANKS = {0, 1000, 3000, 7000, 15000, 30000};
    /** Комбо живёт минуту после прошлой награды. */
    private static final int COMBO_TICKS = 1200;

    private static CompoundTag data(ServerPlayer p) {
        CompoundTag root = p.getPersistentData();
        CompoundTag saved = root.getCompound(Player.PERSISTED_NBT_TAG); // переживает смерть
        root.put(Player.PERSISTED_NBT_TAG, saved);
        return saved;
    }

    private static int rankOf(int score) {
        int r = 0;
        while (r + 1 < RANKS.length && score >= RANKS[r + 1]) r++;
        return r;
    }

    /** Перезарядка пульта: каждый ранг снимает одну секунду. */
    static int cooldown(ServerPlayer p) {
        int bonus = SkyVerdict.REWARDS.get() ? rankOf(data(p).getInt("svScore")) * 20 : 0;
        return Strike.CUTSCENE + 120 - bonus;
    }

    static void award(ServerPlayer p, int kills, int blocks) {
        int base = kills * 100 + blocks / 200;
        if (!SkyVerdict.REWARDS.get() || base <= 0) return;
        CompoundTag d = data(p);
        long now = p.serverLevel().getGameTime();
        int combo = now - d.getLong("svLast") <= COMBO_TICKS ? Math.min(5, d.getInt("svCombo") + 1) : 1;
        int gained = base * combo;
        int old = d.getInt("svScore");
        int score = old + gained;
        d.putInt("svScore", score);
        d.putInt("svCombo", combo);
        d.putLong("svLast", now);

        int rank = rankOf(score);
        String next = rank + 1 < RANKS.length ? score + " / " + RANKS[rank + 1] : String.valueOf(score);
        p.displayClientMessage(Lang.t("msg.skyverdict.score")
                .append(" +" + gained + "  x" + combo + "  |  " + next), true);
        p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1f, 0.8f + combo * 0.2f);
        if (rank > rankOf(old)) {
            p.connection.send(new ClientboundSetTitleTextPacket(Lang.t("rank.skyverdict." + rank)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Lang.t("msg.skyverdict.rank_up")));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
        }
    }
}

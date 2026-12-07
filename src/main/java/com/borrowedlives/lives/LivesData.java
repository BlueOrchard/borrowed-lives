package com.borrowedlives.lives;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import javax.annotation.Nullable;

import com.borrowedlives.BorrowedLives;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Per-world record of every player's lives, keyed by UUID so offline players can be looked up. */
public class LivesData extends SavedData {
    private static final class Entry {
        int lives;
        /** The soul dropped by this player's most recent final death, if they are still dead. */
        @Nullable
        UUID soulId;
        /** Where a player whose soul has been redeemed should come back, once they are able to. */
        @Nullable
        GlobalPos pendingRevive;
    }

    /** One player's entry as it is written to disk. */
    private record Saved(UUID id, int lives, Optional<UUID> soulId, Optional<GlobalPos> pendingRevive) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Saved::id),
                Codec.INT.fieldOf("lives").forGetter(Saved::lives),
                UUIDUtil.CODEC.optionalFieldOf("soul").forGetter(Saved::soulId),
                GlobalPos.CODEC.optionalFieldOf("pending_revive").forGetter(Saved::pendingRevive))
                .apply(instance, Saved::new));
    }

    private static final Codec<LivesData> CODEC = Saved.CODEC.listOf().fieldOf("players").codec()
            .xmap(LivesData::fromSaved, LivesData::toSaved);
    private static final SavedDataType<LivesData> TYPE =
            new SavedDataType<>(BorrowedLives.id("lives"), LivesData::new, CODEC);

    private final Map<UUID, Entry> players = new HashMap<>();

    public static LivesData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public OptionalInt getLives(UUID player) {
        Entry entry = players.get(player);
        return entry == null ? OptionalInt.empty() : OptionalInt.of(entry.lives);
    }

    public void setLives(UUID player, int value) {
        entry(player).lives = value;
        setDirty();
    }

    @Nullable
    public UUID getSoulId(UUID player) {
        Entry entry = players.get(player);
        return entry == null ? null : entry.soulId;
    }

    public void setSoulId(UUID player, @Nullable UUID soulId) {
        entry(player).soulId = soulId;
        setDirty();
    }

    @Nullable
    public GlobalPos getPendingRevive(UUID player) {
        Entry entry = players.get(player);
        return entry == null ? null : entry.pendingRevive;
    }

    public void setPendingRevive(UUID player, @Nullable GlobalPos pos) {
        entry(player).pendingRevive = pos;
        setDirty();
    }

    private Entry entry(UUID player) {
        return players.computeIfAbsent(player, id -> new Entry());
    }

    private static LivesData fromSaved(List<Saved> saved) {
        LivesData data = new LivesData();
        for (Saved player : saved) {
            Entry entry = data.entry(player.id());
            entry.lives = player.lives();
            entry.soulId = player.soulId().orElse(null);
            entry.pendingRevive = player.pendingRevive().orElse(null);
        }
        return data;
    }

    private List<Saved> toSaved() {
        return players.entrySet().stream()
                .map(e -> new Saved(e.getKey(), e.getValue().lives, Optional.ofNullable(e.getValue().soulId),
                        Optional.ofNullable(e.getValue().pendingRevive)))
                .toList();
    }
}

// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.sound;

import dan200.computercraft.shared.ModRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Tracks only records started by disk drive packets in the current client level. */
public final class DiskDriveMusic {
    private static final Map<BlockPos, Playback> playing = new HashMap<>();

    private DiskDriveMusic() {
    }

    public static void setRecord(ClientLevel level, BlockPos pos, @Nullable JukeboxSong song) {
        var minecraft = Minecraft.getInstance();
        var sounds = minecraft.getSoundManager();
        var old = playing.remove(pos);
        if (old != null && old.sound != null) sounds.stop(old.sound);
        if (song == null) return;

        // Match LevelEventHandler.playJukeboxSong, but keep the sound handle and leave real jukebox notifications alone.
        var sound = SimpleSoundInstance.forJukeboxSong(song.soundEvent().value(), Vec3.atCenterOf(pos));
        var result = sounds.play(sound);
        minecraft.gui.hud.setNowPlaying(song.description());

        // A muted record has no channel to track. Parrots still dance for its advertised duration, as at a jukebox.
        playing.put(pos, new Playback(result == SoundEngine.PlayResult.NOT_STARTED ? null : sound, level.getGameTime() + song.lengthInTicks()));
    }

    public static void tick() {
        if (playing.isEmpty()) return;
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;

        var sounds = minecraft.getSoundManager();
        playing.entrySet().removeIf(entry -> {
            var record = entry.getValue();
            if (record.sound == null ? level.getGameTime() >= record.endTime : !sounds.isActive(record.sound)) return true;
            if (level.getBlockState(entry.getKey()).is(ModRegistry.Blocks.DISK_DRIVE.get())) return false;
            if (record.sound != null) sounds.stop(record.sound);
            return true;
        });
    }

    public static void reset() {
        var sounds = Minecraft.getInstance().getSoundManager();
        for (var record : playing.values()) {
            if (record.sound != null) sounds.stop(record.sound);
        }
        playing.clear();
    }

    public static void notifyParrot(Parrot parrot) {
        if (playing.isEmpty() || parrot.isPartyParrot()) return;
        for (var pos : playing.keySet()) {
            if (pos.closerToCenterThan(parrot.position(), 3.46)) {
                parrot.setRecordPlayingNearby(pos, true);
                return;
            }
        }
    }

    private record Playback(@Nullable SoundInstance sound, long endTime) {
    }
}

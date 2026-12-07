package top.met6.metmusic.bossbar;

import top.met6.metmusic.data.LrcLine;
import top.met6.metmusic.data.SongData;
import top.met6.metmusic.platform.MusicPlayer;
import top.met6.metmusic.platform.MusicServer;
import top.met6.metmusic.platform.MusicServer.Bossbar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LyricBossbarDisplay {
    private final MusicServer server;
    private final Map<UUID, Bossbar> bars = new HashMap<>();
    private Runnable cancelTick;
    private SongData currentSong;

    public LyricBossbarDisplay(MusicServer server) {
        this.server = server;
    }

    public void startDisplay(SongData song, Runnable onFinished) {
        stopDisplay();
        currentSong = song;
        server.onlinePlayers().forEach(this::addPlayer);
        cancelTick = server.repeat(() -> {
            updateProgressAndLyric(song, song.getCurrentTime());
            song.setCurrentTime(song.getCurrentTime() + 50);
            if (song.getCurrentTime() >= song.getDurationMillis()) {
                onFinished.run();
            }
        }, 0, 1);
    }

    public void addPlayer(MusicPlayer player) {
        if (currentSong == null) return;
        removePlayer(player.getUniqueId());
        bars.put(player.getUniqueId(), server.createBossbar(player));
        updateProgressAndLyric(currentSong, currentSong.getCurrentTime());
    }

    public void removePlayer(UUID playerId) {
        Bossbar old = bars.remove(playerId);
        if (old != null) old.remove();
    }

    private void updateProgressAndLyric(SongData song, long time) {
        List<LrcLine> lines = song.getLrcLines();
        String lyric = "§f~暂无歌词~";
        if (lines != null) {
            for (LrcLine line : lines) {
                if (line.getTimeMillis() > time) break;
                lyric = line.getText();
            }
        }
        double progress = song.getDurationMillis() > 0
                ? Math.max(0, Math.min(1, (double) time / song.getDurationMillis())) : 0;
        String title = "§6♫ §f" + lyric + " §6♫";
        bars.values().forEach(bar -> bar.update(title, progress));
    }

    public void stopDisplay() {
        currentSong = null;
        if (cancelTick != null) {
            cancelTick.run();
            cancelTick = null;
        }
        bars.values().forEach(Bossbar::remove);
        bars.clear();
    }

    public void togglePlayerBossbar(MusicPlayer player) {
        if (currentSong == null) {
            player.sendMessage("§c当前没有播放音乐，无法切换歌词状态。");
            return;
        }
        Bossbar bar = bars.get(player.getUniqueId());
        if (bar == null) {
            addPlayer(player);
            player.sendMessage("§a歌词已显示。");
        } else {
            boolean visible = !bar.isVisible();
            bar.setVisible(visible);
            player.sendMessage(visible ? "§a歌词已显示。" : "§e歌词已隐藏。");
        }
    }
}

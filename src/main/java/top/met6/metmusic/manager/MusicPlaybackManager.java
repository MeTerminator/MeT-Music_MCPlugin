package top.met6.metmusic.manager;

import top.met6.metmusic.config.PluginConfig;
import top.met6.metmusic.platform.MusicServer;
import top.met6.metmusic.api.ApiClient;
import top.met6.metmusic.bossbar.LyricBossbarDisplay;
import top.met6.metmusic.data.MusicPlatform;
import top.met6.metmusic.data.SongData;
import top.met6.metmusic.data.SongInfo;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

// Queue and playback state are accessed only on the server thread; HTTP runs in ApiClient/commands.
public class MusicPlaybackManager {
    private final MusicServer server;
    private final PluginConfig config;
    private final ApiClient apiClient;
    private final LyricBossbarDisplay bossbarDisplay;
    private final LinkedList<SongData> playlist = new LinkedList<>();
    private SongData currentSong;
    private Runnable cancelReport;
    private boolean playing;

    public MusicPlaybackManager(MusicServer server, PluginConfig config, ApiClient apiClient, LyricBossbarDisplay bossbarDisplay) {
        this.server = server;
        this.config = config;
        this.apiClient = apiClient;
        this.bossbarDisplay = bossbarDisplay;
    }

    public SongData addSongToPlaylist(String playerName, MusicPlatform platform, String id, SongInfo info) {
        if (info == null || playlist.stream().anyMatch(song -> song.getPlatform() == platform && song.getMid().equals(id))) {
            return null;
        }
        SongData song = new SongData(platform, id, info.getSongUrl(), info.getLrcLines(), info.getDurationMillis(),
                info.getTitle(), info.getSingers(), info.getAlbumName(), playerName);
        playlist.addLast(song);
        return song;
    }

    private void report(boolean status, String event) {
        if (currentSong != null) {
            apiClient.reportPlaybackStatus(config.getSessionId(), currentSong.getPlatform(),
                    currentSong.getMid(), status, currentSong.getCurrentTime() / 1000, event);
        }
    }

    public void checkAndStartPlayback() {
        if (currentSong == null && !playlist.isEmpty()) startPlayback();
    }

    private void startPlayback() {
        if (playlist.isEmpty()) return;
        currentSong = playlist.getFirst();
        currentSong.setCurrentTime(0);
        server.broadcast("§a正在播放歌曲: §e" + currentSong.getFormattedTitle()
                + " §7[" + currentSong.getPlatform().getDisplayName() + "] (由 " + currentSong.getPlayerName() + " 添加)");
        resume();
    }

    private void resume() {
        playing = true;
        report(true, "play");
        bossbarDisplay.startDisplay(currentSong, () -> playNextSong(false));
        if (cancelReport != null) cancelReport.run();
        cancelReport = server.repeat(() -> {
            if (currentSong != null && playing) report(true, "progress");
        }, 20 * 10, 20 * 10);
    }

    public void play(String playerName) {
        if (currentSong != null) {
            server.broadcast("§a音乐继续播放: §e" + currentSong.getFormattedTitle() + " §7(由 " + playerName + " 继续)");
            resume();
        } else if (!playlist.isEmpty()) startPlayback();
        else server.broadcast("§c当前没有可播放的音乐。");
    }

    public void pause(String playerName) {
        if (currentSong == null) {
            server.broadcast("§c当前没有可暂停的音乐。");
            return;
        }
        playing = false;
        report(false, "pause");
        bossbarDisplay.stopDisplay();
        if (cancelReport != null) {
            cancelReport.run();
            cancelReport = null;
        }
        server.broadcast("§e音乐已暂停: §e" + currentSong.getTitle() + " §7(由 " + playerName + " 暂停)");
    }

    public void playNextSong(boolean fromCommand) {
        if (currentSong != null) playlist.remove(currentSong);
        if (playlist.isEmpty()) {
            stopMusic();
            server.broadcast(fromCommand ? "§e播放队列为空，无法播放下一首。" : "§e播放队列已结束。");
            return;
        }
        startPlayback();
    }

    public void clearPlaylist(String playerName) {
        if (playlist.isEmpty()) {
            server.broadcast("§e播放队列已为空，无需清空。");
            return;
        }
        stopMusic();
        playlist.clear();
        server.broadcast("§a播放队列已被 " + playerName + " 清空。");
    }

    public void setSeek(int seconds) {
        if (currentSong == null) return;
        currentSong.setCurrentTime((long) seconds * 1000);
        server.broadcast("§a设置播放进度到: §e" + seconds + " 秒");
        // Seeking while paused keeps both Minecraft and the web player paused.
        report(playing, playing ? "play" : "pause");
        if (playing) bossbarDisplay.startDisplay(currentSong, () -> playNextSong(false));
    }

    public void stopMusic() {
        if (cancelReport != null) {
            cancelReport.run();
            cancelReport = null;
        }
        report(false, "pause");
        playing = false;
        currentSong = null;
        bossbarDisplay.stopDisplay();
    }

    public SongData getCurrentSong() { return currentSong; }
    public boolean isPlaying() { return playing; }
    public List<SongData> getPlaylist() { return new ArrayList<>(playlist); }
}

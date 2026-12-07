package top.met6.metmusic.manager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import top.met6.metmusic.api.ApiClient;
import top.met6.metmusic.bossbar.LyricBossbarDisplay;
import top.met6.metmusic.config.PluginConfig;
import top.met6.metmusic.data.MusicPlatform;
import top.met6.metmusic.data.SongInfo;
import top.met6.metmusic.platform.MusicServer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MusicPlaybackManagerTest {
    ApiClient api;
    MusicPlaybackManager manager;
    LyricBossbarDisplay display;
    Runnable cancelReport;
    static final String SID = "12345678-1234-1234-1234-123456789012";
    final SongInfo info = new SongInfo("https://example.test/a", 120000, "title", List.of("singer"), "album", List.of());

    @BeforeEach void setup() {
        var server = mock(MusicServer.class);
        cancelReport = mock(Runnable.class);
        when(server.repeat(any(Runnable.class), anyLong(), anyLong())).thenReturn(cancelReport);
        var config = new PluginConfig(SID, null);
        display = mock(LyricBossbarDisplay.class);
        api = mock(ApiClient.class);
        manager = new MusicPlaybackManager(server, config, api, display);
    }

    @Test void duplicateIdentityIncludesPlatform() {
        assertNotNull(manager.addSongToPlaylist("player", MusicPlatform.QQ, "123", info));
        assertNotNull(manager.addSongToPlaylist("player", MusicPlatform.NETEASE, "123", info));
        assertNull(manager.addSongToPlaylist("player", MusicPlatform.QQ, "123", info));
        assertEquals(2, manager.getPlaylist().size());
    }

    @Test void nextSongSwitchesFeedbackSourceAndFinishingSendsPause() {
        manager.addSongToPlaylist("player", MusicPlatform.QQ, "123", info);
        manager.addSongToPlaylist("player", MusicPlatform.NETEASE, "123", info);
        manager.checkAndStartPlayback();
        manager.playNextSong(true);
        assertEquals(MusicPlatform.NETEASE, manager.getCurrentSong().getPlatform());
        manager.playNextSong(false);
        var order = inOrder(api);
        order.verify(api).reportPlaybackStatus(SID, MusicPlatform.QQ, "123", true, 0, "play");
        order.verify(api).reportPlaybackStatus(SID, MusicPlatform.NETEASE, "123", true, 0, "play");
        order.verify(api).reportPlaybackStatus(SID, MusicPlatform.NETEASE, "123", false, 0, "pause");
        assertNull(manager.getCurrentSong());
        assertFalse(manager.isPlaying());
    }

    @Test void clearingQueueStopsRemotePlayback() {
        manager.addSongToPlaylist("player", MusicPlatform.NETEASE, "123", info);
        manager.checkAndStartPlayback();
        manager.getCurrentSong().setCurrentTime(12345);
        manager.clearPlaylist("player");
        verify(api).reportPlaybackStatus(SID, MusicPlatform.NETEASE, "123", false, 12, "pause");
        verify(cancelReport).run();
        assertTrue(manager.getPlaylist().isEmpty());
    }

    @Test void seekingWhilePausedDoesNotResumeOrRestartBossbar() {
        manager.addSongToPlaylist("player", MusicPlatform.NETEASE, "123", info);
        manager.checkAndStartPlayback();
        manager.pause("player");
        clearInvocations(display, api);
        manager.setSeek(30);
        verify(api).reportPlaybackStatus(SID, MusicPlatform.NETEASE, "123", false, 30, "pause");
        verifyNoInteractions(display);
        assertFalse(manager.isPlaying());
        manager.play("player");
        verify(api).reportPlaybackStatus(SID, MusicPlatform.NETEASE, "123", true, 30, "play");
        assertTrue(manager.isPlaying());
    }
}

package top.met6.metmusic.command;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import top.met6.metmusic.api.ApiClient;
import top.met6.metmusic.data.MusicPlatform;
import top.met6.metmusic.data.PlaylistSong;
import top.met6.metmusic.data.SearchPage;
import top.met6.metmusic.data.SearchResult;
import top.met6.metmusic.manager.MusicPlaybackManager;
import top.met6.metmusic.bossbar.LyricBossbarDisplay;
import top.met6.metmusic.config.PluginConfig;
import top.met6.metmusic.platform.MusicMessage;
import top.met6.metmusic.platform.MusicPlayer;
import top.met6.metmusic.platform.MusicServer;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MusicCommandTest {
    MusicPlayer player;
    ApiClient api;
    MusicPlaybackManager manager;
    MusicCommand commands;

    @BeforeEach void setup() {
        var server = mock(MusicServer.class);
        doAnswer(invocation -> { invocation.getArgument(0, Runnable.class).run(); return null; })
                .when(server).executeAsync(any(Runnable.class));
        doAnswer(invocation -> { invocation.getArgument(0, Runnable.class).run(); return null; })
                .when(server).execute(any(Runnable.class));
        api = mock(ApiClient.class);
        manager = mock(MusicPlaybackManager.class);
        player = mock(MusicPlayer.class);
        when(player.getName()).thenReturn("player");
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        commands = new MusicCommand(server, api, new PluginConfig("test", null), manager,
                mock(LyricBossbarDisplay.class));
    }

    void run(String... args) { assertTrue(commands.execute(player, args)); }

    @Test void explicitPlatformPlayCommandsFetchCorrectProvider() {
        run("qq", "playmid", "abc123");
        run("netease", "playid", "123");
        verify(api).getSongInfo(MusicPlatform.QQ, "abc123");
        verify(api).getSongInfo(MusicPlatform.NETEASE, "123");
    }

    @Test void invalidIdAndCrossPlatformSubcommandsDoNotFetch() {
        run("netease", "playid", "abc123");
        run("netease", "playmid", "123");
        run("qq", "playid", "123");
        run("playmid", "123");
        verifyNoInteractions(api);
    }

    @Test void playsearchUsesLatestDisplayedPlatformAndGlobalPageIndex() {
        when(api.searchSongs(MusicPlatform.QQ, "first", 1, 10)).thenReturn(new SearchPage(
                List.of(new SearchResult("same", "QQ", List.of("singer"), "album")), 1));
        when(api.searchSongs(MusicPlatform.NETEASE, "two words", 2, 10)).thenReturn(new SearchPage(
                List.of(new SearchResult("123", "NCM", List.of("singer"), "album")), 11));
        run("qq", "search", "first");
        run("netease", "search", "two", "words", "2");
        run("playsearch", "1");
        verify(api, never()).getSongInfo(any(), anyString());
        run("playsearch", "11");
        verify(api).getSongInfo(MusicPlatform.NETEASE, "123");
    }

    @Test void searchSessionIsPerPlayer() {
        when(api.searchSongs(any(), anyString(), anyInt(), anyInt())).thenReturn(new SearchPage(
                List.of(new SearchResult("123", "song", List.of("singer"), "album")), 1));
        run("netease", "search", "keyword");
        MusicPlayer other = mock(MusicPlayer.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        commands.execute(other, new String[]{"playsearch", "1"});
        verify(api, never()).getSongInfo(any(), anyString());
    }

    @Test void playlistSelectionPreservesPlatform() {
        when(api.getPlaylistSongs(MusicPlatform.NETEASE, "7")).thenReturn(List.of(
                new PlaylistSong("123", "song", List.of("singer"), "album")));
        run("netease", "playsonglist", "7", "1");
        verify(api).getSongInfo(MusicPlatform.NETEASE, "123");
    }

    @Test void sessionInfoProvidesSeparateClipboardAndPlayerActions() {
        run("sid");
        var messages = ArgumentCaptor.forClass(MusicMessage.class);
        verify(player, times(2)).sendMessage(messages.capture());
        var copy = messages.getAllValues().get(0).parts().get(0);
        var open = messages.getAllValues().get(1).parts().get(0);
        assertEquals(MusicMessage.Action.COPY_TO_CLIPBOARD, copy.action());
        assertEquals("test", copy.value());
        assertEquals(MusicMessage.Action.OPEN_URL, open.action());
        assertEquals(PluginConfig.DEFAULT_PLAYER_URL.replace("{sid}", "test"), open.value());
    }

    @Test void tabCompletionOffersOnlyCommandsForTheSelectedPlatform() {
        assertEquals(List.of("playmid", "playsonglist"), commands.suggest(new String[]{"qq", "play"}));
        assertEquals(List.of("playid", "playsonglist"), commands.suggest(new String[]{"netease", "play"}));
        assertEquals(List.of("netease", "next"), commands.suggest(new String[]{"ne"}));
    }
}

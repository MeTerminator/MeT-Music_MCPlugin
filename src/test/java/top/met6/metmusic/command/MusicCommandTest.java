package top.met6.metmusic.command;

import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import top.met6.metmusic.MetMusicPlugin;
import top.met6.metmusic.api.ApiClient;
import top.met6.metmusic.data.MusicPlatform;
import top.met6.metmusic.data.PlaylistSong;
import top.met6.metmusic.data.SearchPage;
import top.met6.metmusic.data.SearchResult;
import top.met6.metmusic.manager.MusicPlaybackManager;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MusicCommandTest {
    Player player;
    ApiClient api;
    MusicPlaybackManager manager;
    MusicCommand commands;
    Command command;

    @BeforeEach void setup() {
        MetMusicPlugin plugin = mock(MetMusicPlugin.class);
        Server server = mock(Server.class);
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getScheduler()).thenReturn(scheduler);
        doAnswer(invocation -> { invocation.getArgument(1, Runnable.class).run(); return null; })
                .when(scheduler).runTaskAsynchronously(eq(plugin), any(Runnable.class));
        doAnswer(invocation -> { invocation.getArgument(1, Runnable.class).run(); return null; })
                .when(scheduler).runTask(eq(plugin), any(Runnable.class));
        api = mock(ApiClient.class);
        manager = mock(MusicPlaybackManager.class);
        when(plugin.getApiClient()).thenReturn(api);
        when(plugin.getPlaybackManager()).thenReturn(manager);
        player = mock(Player.class);
        when(player.getName()).thenReturn("player");
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.spigot()).thenReturn(mock(Player.Spigot.class));
        commands = new MusicCommand(plugin);
        command = mock(Command.class);
    }

    void run(String... args) { assertTrue(commands.onCommand(player, command, "mmusic", args)); }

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
        Player other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        commands.onCommand(other, command, "mmusic", new String[]{"playsearch", "1"});
        verify(api, never()).getSongInfo(any(), anyString());
    }

    @Test void playlistSelectionPreservesPlatform() {
        when(api.getPlaylistSongs(MusicPlatform.NETEASE, "7")).thenReturn(List.of(
                new PlaylistSong("123", "song", List.of("singer"), "album")));
        run("netease", "playsonglist", "7", "1");
        verify(api).getSongInfo(MusicPlatform.NETEASE, "123");
    }

    @Test void tabCompletionOffersOnlyCommandsForTheSelectedPlatform() {
        assertEquals(List.of("playmid", "playsonglist"), commands.onTabComplete(player, command, "mmusic", new String[]{"qq", "play"}));
        assertEquals(List.of("playid", "playsonglist"), commands.onTabComplete(player, command, "mmusic", new String[]{"netease", "play"}));
        assertEquals(List.of("netease", "next"), commands.onTabComplete(player, command, "mmusic", new String[]{"ne"}));
    }
}

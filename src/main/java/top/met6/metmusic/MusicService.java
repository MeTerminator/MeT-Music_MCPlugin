package top.met6.metmusic;

import top.met6.metmusic.api.ApiClient;
import top.met6.metmusic.bossbar.LyricBossbarDisplay;
import top.met6.metmusic.command.MusicCommand;
import top.met6.metmusic.config.PluginConfig;
import top.met6.metmusic.manager.MusicPlaybackManager;
import top.met6.metmusic.platform.MusicServer;

import java.util.logging.Logger;

public final class MusicService implements AutoCloseable {
    public final MusicCommand commands;
    public final LyricBossbarDisplay bossbar;
    private final MusicPlaybackManager playback;
    private final ApiClient api;

    public MusicService(MusicServer server, PluginConfig config, Logger logger) {
        api = new ApiClient(logger);
        bossbar = new LyricBossbarDisplay(server);
        playback = new MusicPlaybackManager(server, config, api, bossbar);
        commands = new MusicCommand(server, api, config, playback, bossbar);
    }

    @Override
    public void close() {
        playback.stopMusic();
        api.close();
    }
}

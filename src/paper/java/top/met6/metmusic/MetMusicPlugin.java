package top.met6.metmusic;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import top.met6.metmusic.config.PluginConfig;
import top.met6.metmusic.platform.PaperMusicServer;
import top.met6.metmusic.platform.PaperMusicServer.PaperPlayer;

public final class MetMusicPlugin extends JavaPlugin implements Listener {
    private MusicService music;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        var yaml = getConfig();
        var config = new PluginConfig(yaml.getString("sid"), yaml.getString("player-url", PluginConfig.DEFAULT_PLAYER_URL));
        if (!config.getSessionId().equals(yaml.getString("sid")) || !yaml.isSet("player-url")) {
            yaml.set("sid", config.getSessionId());
            yaml.set("player-url", config.getPlayerUrlTemplate());
            saveConfig();
        }

        music = new MusicService(new PaperMusicServer(this), config, getLogger());
        var command = getCommand("mmusic");
        command.setExecutor((sender, ignored, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c只有玩家才能使用此命令！");
                return true;
            }
            return music.commands.execute(new PaperPlayer(player), args);
        });
        command.setTabCompleter((sender, ignored, alias, args) -> music.commands.suggest(args));
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("MeT-Music 插件已启用！");
    }

    @Override
    public void onDisable() {
        if (music != null) music.close();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        music.bossbar.addPlayer(new PaperPlayer(event.getPlayer()));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        music.bossbar.removePlayer(event.getPlayer().getUniqueId());
    }
}

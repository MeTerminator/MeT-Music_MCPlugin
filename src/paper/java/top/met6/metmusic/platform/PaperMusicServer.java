package top.met6.metmusic.platform;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.UUID;

public record PaperMusicServer(JavaPlugin plugin) implements MusicServer {
    @Override
    public void execute(Runnable work) {
        if (plugin.isEnabled()) plugin.getServer().getScheduler().runTask(plugin, work);
    }

    @Override
    public void executeAsync(Runnable work) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, work);
    }

    @Override
    public Runnable repeat(Runnable work, long delayTicks, long periodTicks) {
        return plugin.getServer().getScheduler().runTaskTimer(plugin, work, delayTicks, periodTicks)::cancel;
    }

    @Override
    public void broadcast(String text) {
        plugin.getServer().broadcastMessage(text);
    }

    @Override
    public Collection<PaperPlayer> onlinePlayers() {
        return plugin.getServer().getOnlinePlayers().stream().map(PaperPlayer::new).toList();
    }

    @Override
    public Bossbar createBossbar(MusicPlayer player) {
        var bar = plugin.getServer().createBossBar("§b正在加载歌词...", BarColor.BLUE, BarStyle.SEGMENTED_10);
        bar.addPlayer(((PaperPlayer) player).player);
        return new Bossbar() {
            @Override
            public void update(String title, double progress) {
                bar.setTitle(title);
                bar.setProgress(progress);
            }
            @Override public boolean isVisible() { return bar.isVisible(); }
            @Override public void setVisible(boolean visible) { bar.setVisible(visible); }
            @Override public void remove() { bar.removeAll(); }
        };
    }

    public record PaperPlayer(Player player) implements MusicPlayer {
        @Override public UUID getUniqueId() { return player.getUniqueId(); }
        @Override public String getName() { return player.getName(); }
        @Override public void sendMessage(String text) { player.sendMessage(text); }

        @Override
        public void sendMessage(MusicMessage message) {
            var line = new TextComponent();
            for (MusicMessage.Part part : message.parts()) {
                var text = new TextComponent(TextComponent.fromLegacyText(part.text()));
                if (part.action() != null) {
                    text.setClickEvent(new ClickEvent(ClickEvent.Action.valueOf(part.action().name()), part.value()));
                    text.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            new ComponentBuilder(part.hover()).create()));
                }
                line.addExtra(text);
            }
            player.spigot().sendMessage(line);
        }
    }
}

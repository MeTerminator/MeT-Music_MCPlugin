package top.met6.metmusic.fabric;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import top.met6.metmusic.platform.MusicMessage;
import top.met6.metmusic.platform.MusicPlayer;
import top.met6.metmusic.platform.MusicServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class FabricMusicServer implements MusicServer, AutoCloseable {
    private final MinecraftServer server;
    private final List<TickTask> tasks = new ArrayList<>();
    private final ExecutorService requests = Executors.newFixedThreadPool(4, work -> {
        Thread thread = new Thread(work, "MeT-Music-request");
        thread.setDaemon(true);
        return thread;
    });
    private long tick;
    private volatile boolean closed;

    FabricMusicServer(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public void execute(Runnable work) {
        if (!closed) server.execute(() -> { if (!closed) work.run(); });
    }

    @Override
    public void executeAsync(Runnable work) {
        requests.execute(work);
    }

    @Override
    public Runnable repeat(Runnable work, long delayTicks, long periodTicks) {
        TickTask task = new TickTask(work, tick + Math.max(1, delayTicks), periodTicks);
        tasks.add(task);
        return () -> tasks.remove(task);
    }

    void tick() {
        tick++;
        for (TickTask task : List.copyOf(tasks)) {
            if (task.next <= tick && tasks.contains(task)) {
                task.next = tick + task.period;
                task.work.run();
            }
        }
    }

    @Override
    public void broadcast(String text) {
        server.getPlayerList().broadcastSystemMessage(FabricText.legacy(text), false);
    }

    @Override
    public Collection<FabricPlayer> onlinePlayers() {
        return server.getPlayerList().getPlayers().stream().map(FabricPlayer::new).toList();
    }

    @Override
    public Bossbar createBossbar(MusicPlayer player) {
        var bar = new ServerBossEvent(UUID.randomUUID(), Component.literal("正在加载歌词..."),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
        bar.addPlayer(((FabricPlayer) player).player());
        return new Bossbar() {
            @Override
            public void update(String title, double progress) {
                bar.setName(FabricText.legacy(title));
                bar.setProgress((float) progress);
            }
            @Override public boolean isVisible() { return bar.isVisible(); }
            @Override public void setVisible(boolean visible) { bar.setVisible(visible); }
            @Override public void remove() { bar.removeAllPlayers(); }
        };
    }

    @Override
    public void close() {
        closed = true;
        tasks.clear();
        requests.shutdownNow();
    }

    private static final class TickTask {
        final Runnable work;
        final long period;
        long next;

        TickTask(Runnable work, long next, long period) {
            this.work = work;
            this.next = next;
            this.period = period;
        }
    }

    record FabricPlayer(ServerPlayer player) implements MusicPlayer {
        @Override public UUID getUniqueId() { return player.getUUID(); }
        @Override public String getName() { return player.getScoreboardName(); }
        @Override public void sendMessage(String text) { player.sendSystemMessage(FabricText.legacy(text)); }
        @Override public void sendMessage(MusicMessage message) {
            player.sendSystemMessage(FabricText.message(message));
        }
    }
}

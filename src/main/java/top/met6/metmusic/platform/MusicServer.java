package top.met6.metmusic.platform;

import java.util.Collection;

public interface MusicServer {
    void execute(Runnable work);
    void executeAsync(Runnable work);
    Runnable repeat(Runnable work, long delayTicks, long periodTicks);
    void broadcast(String text);
    Collection<? extends MusicPlayer> onlinePlayers();
    Bossbar createBossbar(MusicPlayer player);

    interface Bossbar {
        void update(String title, double progress);
        boolean isVisible();
        void setVisible(boolean visible);
        void remove();
    }
}

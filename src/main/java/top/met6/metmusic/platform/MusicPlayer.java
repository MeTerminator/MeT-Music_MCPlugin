package top.met6.metmusic.platform;

import java.util.UUID;

public interface MusicPlayer {
    UUID getUniqueId();
    String getName();
    void sendMessage(String text);
    void sendMessage(MusicMessage message);
}

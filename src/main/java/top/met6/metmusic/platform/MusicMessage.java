package top.met6.metmusic.platform;

import java.util.ArrayList;
import java.util.List;

public final class MusicMessage {
    public enum Action { RUN_COMMAND, OPEN_URL, COPY_TO_CLIPBOARD }

    public record Part(String text, Action action, String value, String hover) {}

    private final List<Part> parts = new ArrayList<>();

    public void add(String text) {
        parts.add(new Part(text, null, null, null));
    }

    public void add(String text, Action action, String value, String hover) {
        parts.add(new Part(text, action, value, hover));
    }

    public List<Part> parts() {
        return List.copyOf(parts);
    }

    public static MusicMessage link(String text, Action action, String value, String hover) {
        MusicMessage message = new MusicMessage();
        message.add(text, action, value, hover);
        return message;
    }
}

package top.met6.metmusic.config;

import java.util.UUID;

public final class PluginConfig {
    public static final String DEFAULT_PLAYER_URL = "https://music.met6.top:444/player/?sid={sid}";

    private final String sessionId;
    private final String playerUrlTemplate;

    public PluginConfig(String sessionId, String playerUrlTemplate) {
        this.sessionId = sessionId == null || sessionId.isBlank() ? UUID.randomUUID().toString() : sessionId;
        this.playerUrlTemplate = playerUrlTemplate == null ? DEFAULT_PLAYER_URL : playerUrlTemplate;
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getPlayerUrlTemplate() {
        return playerUrlTemplate;
    }

    public String getPlayerUrl() {
        return playerUrlTemplate.replace("{sid}", sessionId);
    }
}

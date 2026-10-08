package top.met6.metmusic.data;

public enum MusicPlatform {
    QQ("qq", "qqmusic", "QQ音乐", "playmid", "hq"),
    NETEASE("netease", "netease", "网易云音乐", "playid", "exhigh");

    private final String apiName;
    private final String source;
    private final String displayName;
    private final String playCommand;
    private final String level;

    MusicPlatform(String apiName, String source, String displayName, String playCommand, String level) {
        this.apiName = apiName;
        this.source = source;
        this.displayName = displayName;
        this.playCommand = playCommand;
        this.level = level;
    }

    public String getApiName() { return apiName; }
    public String getSource() { return source; }
    public String getDisplayName() { return displayName; }
    public String getLevel() { return level; }
    public String getPlayCommand() { return playCommand; }
    public String cacheKey(String id) { return apiName + ":" + id; }
    public boolean isValidSongId(String id) {
        return id != null && id.matches(this == NETEASE ? "[0-9]+" : "[0-9A-Za-z]+");
    }
}

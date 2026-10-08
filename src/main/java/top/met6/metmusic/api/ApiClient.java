package top.met6.metmusic.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import top.met6.metmusic.data.LrcLine;
import top.met6.metmusic.data.MusicPlatform;
import top.met6.metmusic.data.PlaylistSong;
import top.met6.metmusic.data.SearchPage;
import top.met6.metmusic.data.SearchResult;
import top.met6.metmusic.data.SongInfo;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ApiClient {
    private static final String API_ROOT = "https://music.met6.top:444";
    private static final int PLAYLIST_BATCH_SIZE = 100;
    private static final Pattern LRC_TIMESTAMP = Pattern.compile("\\[(\\d+):(\\d{2})(?:\\.(\\d{1,3}))?\\]");
    private final String apiRoot;
    private final Logger logger;
    // Serialize reports so a delayed progress request cannot overtake a pause or next-song event.
    private final ExecutorService reports = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MeT-Music-feedback");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, List<PlaylistSong>> playlistCache = new ConcurrentHashMap<>();
    private final Map<String, List<LrcLine>> lyricCache = new ConcurrentHashMap<>();

    public ApiClient(Logger logger) { this(logger, API_ROOT); }

    public ApiClient(Logger logger, String apiRoot) {
        this.logger = logger;
        this.apiRoot = apiRoot;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private HttpURLConnection connect(String path) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(apiRoot + path).toURL().openConnection();
        connection.setRequestProperty("User-Agent", "MeT-Music_MCPlugin");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }

    private String get(String path) throws IOException {
        HttpURLConnection connection = connect(path);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            try (var stream = connection.getInputStream()) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private JsonObject getJson(String path) throws IOException {
        return JsonParser.parseString(get(path)).getAsJsonObject();
    }

    public void reportPlaybackStatus(String sessionId, MusicPlatform platform, String songId,
                                     boolean status, long currentTime, String event) {
        JsonObject data = new JsonObject();
        data.addProperty("event", event);
        data.addProperty("sessionId", sessionId);
        data.addProperty("songSource", platform.getSource());
        data.addProperty("userId", (String) null);
        data.addProperty("songMid", songId);
        data.addProperty("status", status);
        data.addProperty("currentTime", currentTime);
        data.addProperty("systemTime", System.currentTimeMillis());
        JsonObject body = new JsonObject();
        body.add("data", data);
        reports.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = connect("/api/v1/collect/feedback/mcplugin");
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                connection.setDoOutput(true);
                try (var stream = connection.getOutputStream()) {
                    stream.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = connection.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) logger.warning("上报播放状态失败，HTTP " + code);
                else try (var stream = connection.getInputStream()) { stream.readAllBytes(); }
            } catch (Exception e) {
                logger.warning("上报播放状态失败: " + e.getMessage());
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    public void close() {
        reports.shutdown();
        try {
            if (!reports.awaitTermination(5, TimeUnit.SECONDS)) reports.shutdownNow();
        } catch (InterruptedException e) {
            reports.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public SongInfo getSongInfo(MusicPlatform platform, String id) {
        if (!platform.isValidSongId(id)) return null;
        try {
            // Playback URLs are temporary; refresh them instead of keeping an indefinite cache.
            JsonArray items = getJson("/api/web/song/url/v1?id=" + encode(id)
                    + "&level=" + platform.getLevel() + "&platform=" + platform.getApiName()).getAsJsonArray("data");
            if (items == null || items.isEmpty()) return null;
            JsonObject item = items.get(0).getAsJsonObject();
            JsonObject track = object(item, "track_info");
            String url = string(item, "url", "");
            long duration = item.has("time") && !item.get("time").isJsonNull() ? item.get("time").getAsLong() : 0;
            if (url.isBlank() || duration <= 0 || "0".equals(string(track, "id", ""))) {
                logger.warning(platform.getDisplayName() + "歌曲不可播放: " + id);
                return null;
            }
            url = URI.create(apiRoot + "/").resolve(url).toString();
            return new SongInfo(url, duration, string(track, "title", "未知歌曲"), singers(track, "singer"),
                    string(object(track, "album"), "name", "未知专辑"), getLyric(platform, id));
        } catch (Exception e) {
            logger.warning("获取歌曲失败 (" + platform.getApiName() + ":" + id + "): " + e.getMessage());
            return null;
        }
    }

    public List<LrcLine> getLyric(MusicPlatform platform, String id) {
        String key = platform.cacheKey(id);
        List<LrcLine> cached = lyricCache.get(key);
        if (cached != null) return cached;
        try {
            List<LrcLine> lines = parseLyrics(get("/api/v1/lrc?mid=" + encode(id) + "&platform=" + platform.getApiName()));
            lyricCache.put(key, lines);
            return lines;
        } catch (Exception e) {
            // Do not cache a network failure as permanently missing lyrics.
            logger.warning("获取歌词失败 (" + key + "): " + e.getMessage());
            return List.of();
        }
    }

    static List<LrcLine> parseLyrics(String text) {
        List<LrcLine> lines = new ArrayList<>();
        for (String line : text.split("\\R")) {
            Matcher matcher = LRC_TIMESTAMP.matcher(line);
            List<Long> timestamps = new ArrayList<>();
            int end = 0;
            while (matcher.find()) {
                if (!line.substring(end, matcher.start()).isBlank()) break;
                String fraction = matcher.group(3);
                long millis = fraction == null ? 0 : Integer.parseInt((fraction + "000").substring(0, 3));
                timestamps.add(Long.parseLong(matcher.group(1)) * 60000 + Long.parseLong(matcher.group(2)) * 1000 + millis);
                end = matcher.end();
            }
            String lyric = line.substring(end).trim();
            if (!lyric.isEmpty()) for (long time : timestamps) lines.add(new LrcLine(time, lyric));
        }
        lines.sort(Comparator.comparingLong(LrcLine::getTimeMillis));
        return List.copyOf(lines);
    }

    public SearchPage searchSongs(MusicPlatform platform, String keyword, int page, int limit) {
        if (page < 1 || limit < 1 || limit > 30) throw new IllegalArgumentException("Invalid pagination");
        long offset = (long) (page - 1) * limit;
        try {
            JsonObject result = getJson("/api/web/cloudsearch?keywords=" + encode(keyword) + "&limit=" + limit
                    + "&offset=" + offset + "&type=1&platform=" + platform.getApiName()).getAsJsonObject("result");
            List<SearchResult> songs = new ArrayList<>();
            for (JsonElement entry : array(result, "songs")) {
                JsonObject song = entry.getAsJsonObject();
                String id = string(song, "id", "");
                if (!platform.isValidSongId(id)) continue;
                songs.add(new SearchResult(id, string(song, "name", "未知歌曲"), singers(song, "ar"),
                        string(object(song, "al"), "name", "未知专辑")));
            }
            int count = result.has("songCount") ? result.get("songCount").getAsInt() : 0;
            return new SearchPage(songs, count);
        } catch (Exception e) {
            logger.warning("搜索失败 (" + platform.getApiName() + "): " + e.getMessage());
            return null;
        }
    }

    public List<PlaylistSong> getPlaylistSongs(MusicPlatform platform, String id) {
        String key = platform.cacheKey(id);
        List<PlaylistSong> cached = playlistCache.get(key);
        if (cached != null) return cached;
        try {
            JsonObject detail = getJson("/api/web/playlist/detail?id=" + encode(id) + "&platform=" + platform.getApiName());
            JsonObject playlist = object(detail, "playlist");
            if (!playlist.has("trackCount") || playlist.get("trackCount").isJsonNull()) return null;
            int total = playlist.get("trackCount").getAsInt();
            List<PlaylistSong> songs = new ArrayList<>();
            int offset = 0;
            while (offset < total) {
                JsonArray batch = getJson("/api/web/playlist/track/all?id=" + encode(id) + "&limit="
                        + Math.min(PLAYLIST_BATCH_SIZE, total - offset) + "&offset=" + offset
                        + "&platform=" + platform.getApiName()).getAsJsonArray("songs");
                if (batch == null || batch.isEmpty()) break;
                for (JsonElement entry : batch) {
                    JsonObject song = entry.getAsJsonObject();
                    String songId = string(song, "id", "");
                    if (!platform.isValidSongId(songId)) continue;
                    songs.add(new PlaylistSong(songId, string(song, "name", "未知歌曲"), singers(song, "ar"),
                            string(object(song, "al"), "name", "未知专辑")));
                }
                offset += batch.size();
            }
            List<PlaylistSong> result = List.copyOf(songs);
            playlistCache.put(key, result);
            return result;
        } catch (Exception e) {
            logger.warning("获取歌单失败 (" + key + "): " + e.getMessage());
            return null;
        }
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject()
                ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static JsonArray array(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonArray()
                ? parent.getAsJsonArray(key) : new JsonArray();
    }

    private static String string(JsonObject parent, String key, String fallback) {
        if (parent == null || !parent.has(key) || parent.get(key).isJsonNull()) return fallback;
        String value = parent.get(key).getAsString();
        return value.isBlank() ? fallback : value;
    }

    private static List<String> singers(JsonObject parent, String key) {
        List<String> names = new ArrayList<>();
        for (JsonElement entry : array(parent, key)) {
            if (entry.isJsonObject()) names.add(string(entry.getAsJsonObject(), "name", "未知歌手"));
        }
        return names.isEmpty() ? List.of("未知歌手") : List.copyOf(names);
    }
}

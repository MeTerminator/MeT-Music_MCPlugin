package top.met6.metmusic.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import top.met6.metmusic.data.MusicPlatform;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class ApiClientTest {
    HttpServer server;
    ApiClient api;
    String root;
    List<String> requests;
    List<JsonObject> reports;
    Function<String, String> response;

    @BeforeEach void setup() throws Exception {
        requests = new CopyOnWriteArrayList<>();
        reports = new CopyOnWriteArrayList<>();
        response = path -> path.contains("/lrc?") ? "[00:01.00]歌词" : "{}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().toString();
            requests.add(path);
            if (exchange.getRequestMethod().equals("POST")) {
                reports.add(JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject());
            }
            byte[] body = response.apply(path).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var stream = exchange.getResponseBody()) { stream.write(body); }
        });
        server.start();
        root = "http://127.0.0.1:" + server.getAddress().getPort();
        api = new ApiClient(Logger.getAnonymousLogger(), root);
    }

    @AfterEach void teardown() { api.close(); server.stop(0); }

    private String playback(String trackId, String url) {
        return "{\"data\":[{\"url\":" + url + ",\"time\":120000,\"track_info\":{\"id\":" + trackId
                + ",\"title\":null,\"album\":{\"name\":null},\"singer\":[{\"name\":null}]}}],\"code\":200}";
    }

    @Test void localStringIdsNullableMetadataAndRelativeUrlsAreAccepted() {
        response = path -> path.contains("song/url") ? playback("\"localMID\"", "\"/api/web/local/music/file/localMID.flac\"") : "";
        var song = api.getSongInfo(MusicPlatform.QQ, "localMID");
        assertNotNull(song);
        assertEquals(root + "/api/web/local/music/file/localMID.flac", song.getSongUrl());
        assertEquals("未知歌曲", song.getTitle());
        assertEquals("未知专辑", song.getAlbumName());
        assertEquals(List.of("未知歌手"), song.getSingers());
    }

    @Test void nullTrackIdIsNotTreatedAsAnInvalidSong() {
        response = path -> path.contains("song/url") ? playback("null", "\"https://example.test/a\"") : "";
        assertNotNull(api.getSongInfo(MusicPlatform.QQ, "123"));
    }

    @Test void unavailableSongsAreRejectedAndUrlsAreRefreshed() {
        response = path -> path.contains("song/url") ? playback("123", "null") : "";
        assertNull(api.getSongInfo(MusicPlatform.NETEASE, "123"));
        response = path -> path.contains("song/url") ? playback("123", "\"https://example.test/a\"") : "";
        assertNotNull(api.getSongInfo(MusicPlatform.NETEASE, "123"));
        assertNotNull(api.getSongInfo(MusicPlatform.NETEASE, "123"));
        assertEquals(3, requests.stream().filter(p -> p.contains("song/url")).count());
        assertTrue(requests.contains("/api/web/song/url/v1?id=123&level=exhigh&platform=netease"));
    }

    @Test void lyricCachesAreSeparatedByPlatform() {
        response = path -> path.contains("platform=netease") ? "[00:01]网易云" : "[00:02.5]QQ";
        assertEquals("QQ", api.getLyric(MusicPlatform.QQ, "123").get(0).getText());
        assertEquals("网易云", api.getLyric(MusicPlatform.NETEASE, "123").get(0).getText());
        api.getLyric(MusicPlatform.NETEASE, "123");
        assertEquals(2, requests.size());
    }

    @Test void lyricsSupportMultipleTagsFractionsAndChronologicalOrder() {
        var lines = ApiClient.parseLyrics("[ti:test]\n[00:02][00:01.5]重复\n[00:00.12]开头\n[00:03.123]结束");
        assertEquals(List.of(120L, 1500L, 2000L, 3123L), lines.stream().map(l -> l.getTimeMillis()).toList());
        assertEquals("重复", lines.get(1).getText());
    }

    @Test void searchEncodesKeywordsAndPreservesNeteaseNumericIds() {
        response = path -> "{\"result\":{\"songs\":[{\"id\":123,\"name\":null,\"al\":{\"name\":null},\"ar\":[]}],\"songCount\":15}}";
        var result = api.searchSongs(MusicPlatform.NETEASE, "a & b", 2, 10);
        assertNotNull(result);
        assertEquals("123", result.getResults().get(0).getMid());
        assertEquals(15, result.getTotalCount());
        assertTrue(requests.get(0).contains("keywords=a+%26+b&limit=10&offset=10&type=1&platform=netease"));
    }

    @Test void emptyPlaylistsDoNotSendZeroLimitAndDoNotRequireCreateTime() {
        response = path -> "{\"playlist\":{\"trackCount\":0,\"createTime\":0}}";
        assertEquals(List.of(), api.getPlaylistSongs(MusicPlatform.QQ, "7"));
        assertEquals(1, requests.size());
    }

    @Test void playlistPaginationHandlesProviderCapsAndPlatformCacheIsolation() {
        response = path -> {
            if (path.contains("detail")) return "{\"playlist\":{\"trackCount\":5,\"createTime\":null}}";
            int offset = Integer.parseInt(path.split("offset=")[1].split("&")[0]);
            List<String> songs = new ArrayList<>();
            for (int i = offset; i < Math.min(offset + 2, 5); i++) {
                songs.add("{\"id\":" + (i + 1) + ",\"name\":\"song\",\"al\":{},\"ar\":[]}");
            }
            return "{\"songs\":[" + String.join(",", songs) + "]}";
        };
        assertEquals(5, api.getPlaylistSongs(MusicPlatform.NETEASE, "7").size());
        assertEquals(4, requests.size());
        assertEquals(5, api.getPlaylistSongs(MusicPlatform.QQ, "7").size());
        assertEquals(8, requests.size());
        assertEquals(5, api.getPlaylistSongs(MusicPlatform.QQ, "7").size());
        assertEquals(8, requests.size());
    }

    @Test void reportsPreservePlatformUnitsAndEventOrder() {
        String sid = "12345678-1234-1234-1234-123456789012";
        api.reportPlaybackStatus(sid, MusicPlatform.QQ, "123", true, 12, "progress");
        api.reportPlaybackStatus(sid, MusicPlatform.NETEASE, "123", false, 14, "pause");
        api.close();
        assertEquals(2, reports.size());
        JsonObject qq = reports.get(0).getAsJsonObject("data");
        JsonObject ncm = reports.get(1).getAsJsonObject("data");
        assertEquals("qqmusic", qq.get("songSource").getAsString());
        assertEquals("netease", ncm.get("songSource").getAsString());
        assertEquals("pause", ncm.get("event").getAsString());
        assertEquals(14, ncm.get("currentTime").getAsLong());
        assertFalse(ncm.get("status").getAsBoolean());
        assertEquals(sid, ncm.get("sessionId").getAsString());
        assertTrue(ncm.get("systemTime").getAsLong() > 1_000_000_000_000L);
        assertEquals(8, ncm.size());
        assertTrue(ncm.get("userId").isJsonNull());
    }
}

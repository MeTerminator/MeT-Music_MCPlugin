package top.met6.metmusic.fabric;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import top.met6.metmusic.config.PluginConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

final class FabricMusicConfig {
    private FabricMusicConfig() {}

    static PluginConfig load(Path file, Path legacyFile) throws IOException {
        Yaml reader = new Yaml(new SafeConstructor(new LoaderOptions()));
        Map<Object, Object> entries = new LinkedHashMap<>();
        boolean existing = Files.exists(file);
        Path source = existing ? file : legacyFile;
        if (Files.exists(source)) {
            try (var input = Files.newBufferedReader(source)) {
                Object value = reader.load(input);
                if (value instanceof Map<?, ?> map) {
                    entries.putAll(map);
                } else if (value != null) {
                    throw new IOException("预期配置是 YAML 键值表: " + source);
                }
            }
        }
        String sid = entries.get("sid") instanceof String value ? value : null;
        String url = entries.get("player-url") instanceof String value ? value : null;
        var config = new PluginConfig(sid, url);
        if (!existing || !config.getSessionId().equals(sid) || url == null) {
            entries.put("sid", config.getSessionId());
            entries.put("player-url", config.getPlayerUrlTemplate());
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "config-", ".tmp");
            try {
                try (var output = Files.newBufferedWriter(temp)) {
                    new Yaml().dump(entries, output);
                }
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        return config;
    }
}

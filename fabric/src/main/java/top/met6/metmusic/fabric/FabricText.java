package top.met6.metmusic.fabric;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import top.met6.metmusic.platform.MusicMessage;

import java.net.URI;

final class FabricText {
    private FabricText() {}

    static MutableComponent legacy(String text) {
        var line = Component.empty();
        Style style = Style.EMPTY;
        int start = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '§') continue;
            ChatFormatting format = ChatFormatting.getByCode(text.charAt(i + 1));
            if (format == null) continue;
            if (i > start) line.append(Component.literal(text.substring(start, i)).setStyle(style));
            style = style.applyLegacyFormat(format);
            i++;
            start = i + 1;
        }
        if (start < text.length()) line.append(Component.literal(text.substring(start)).setStyle(style));
        return line;
    }

    static Component message(MusicMessage message) {
        var line = Component.empty();
        for (var part : message.parts()) {
            var text = legacy(part.text());
            if (part.action() != null) {
                ClickEvent click = switch (part.action()) {
                    case RUN_COMMAND -> new ClickEvent.RunCommand(part.value());
                    case OPEN_URL -> openUrl(part.value());
                    case COPY_TO_CLIPBOARD -> new ClickEvent.CopyToClipboard(part.value());
                };
                if (click != null) {
                    text.withStyle(style -> style.withClickEvent(click)
                            .withHoverEvent(new HoverEvent.ShowText(legacy(part.hover()))));
                }
            }
            line.append(text);
        }
        return line;
    }

    private static ClickEvent openUrl(String value) {
        try {
            URI uri = URI.create(value);
            if (uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))) {
                return new ClickEvent.OpenUrl(uri);
            }
        } catch (IllegalArgumentException ignored) {
            // Keep an invalid configured link readable as plain text.
        }
        return null;
    }
}

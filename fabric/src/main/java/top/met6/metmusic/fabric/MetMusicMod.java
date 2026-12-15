package top.met6.metmusic.fabric;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import top.met6.metmusic.MusicService;
import top.met6.metmusic.fabric.FabricMusicServer.FabricPlayer;

import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class MetMusicMod implements DedicatedServerModInitializer {
    private static final Logger LOGGER = Logger.getLogger("MeT-Music");
    private FabricMusicServer platform;
    private MusicService music;

    @Override
    public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try {
                FabricLoader loader = FabricLoader.getInstance();
                Path file = loader.getConfigDir().resolve("metmusic/config.yml");
                Path legacy = loader.getGameDir().resolve("plugins/MeT-Music/config.yml");
                var config = FabricMusicConfig.load(file, legacy);
                platform = new FabricMusicServer(server);
                music = new MusicService(platform, config, LOGGER);
                LOGGER.info("MeT-Music Fabric 模组已启用！");
            } catch (Exception error) {
                LOGGER.log(Level.SEVERE, "MeT-Music 无法加载配置，点歌功能未启用。", error);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (platform != null) platform.close();
            if (music != null) music.close();
            platform = null;
            music = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (platform != null) platform.tick();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (music != null) music.bossbar.addPlayer(new FabricPlayer(handler.getPlayer()));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (music != null) music.bossbar.removePlayer(handler.getPlayer().getUUID());
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            for (String root : new String[]{"mmusic", "music"}) {
                dispatcher.register(Commands.literal(root)
                        .executes(context -> execute(context, new String[0]))
                        .then(Commands.argument("args", StringArgument.greedyString())
                                .executes(context -> execute(context, args(StringArgument.getString(context, "args"))))
                                .suggests(SuggestionProviders.serverOnly((server, context, builder) -> {
                                    if (music == null) return builder.buildFuture();
                                    String input = builder.getRemaining();
                                    var token = builder.createOffset(builder.getStart() + input.lastIndexOf(' ') + 1);
                                    music.commands.suggest(input.split(" +", -1)).forEach(token::suggest);
                                    return token.buildFuture();
                                }))));
            }
        });
    }

    private int execute(CommandContext<CommandSourceStack> context, String[] args) {
        if (music == null) {
            context.getSource().sendFailure(FabricText.legacy("§cMeT-Music 尚未启用，请检查服务器日志。"));
            return 0;
        }
        var player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(FabricText.legacy("§c只有玩家才能使用此命令！"));
            return 0;
        }
        return music.commands.execute(new FabricPlayer(player), args) ? 1 : 0;
    }

    private static String[] args(String input) {
        return input.isBlank() ? new String[0] : input.strip().split(" +");
    }
}

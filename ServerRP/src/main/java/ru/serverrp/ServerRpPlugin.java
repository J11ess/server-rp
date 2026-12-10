package ru.serverrp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * ServerRP — выдача серверного ресурспака строго по команде.
 *
 * Принудительной отправки при входе нет: игрок сам вызывает /rp, когда захочет.
 * Если sha1 в конфиге пуст, пак уходит без проверки хеша, иначе клиент может
 * залипнуть на «Applying resource pack» при несовпадении.
 */
public final class ServerRpPlugin extends JavaPlugin {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    /** Постоянный id пака: повторный /rp заменяет уже наложенный пак, а не плодит новый. */
    private final UUID packId = UUID.nameUUIDFromBytes("serverrp-pack".getBytes(StandardCharsets.UTF_8));

    private String url = "";
    private byte[] hash = new byte[0];
    private boolean force;
    private Component prompt = Component.empty();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();
        getLogger().info("ServerRP включён: " + (url.isBlank() ? "URL не задан" : url));
    }

    public void reloadSettings() {
        reloadConfig();
        var config = getConfig();
        this.url = config.getString("url", "").trim();
        this.force = config.getBoolean("force", false);
        this.hash = parseSha1(config.getString("sha1", ""));
        this.prompt = colorize(config.getString("prompt-message", ""));
    }

    /** 40 hex-символов → 20 байт. Пусто или мусор — пустой массив (без проверки). */
    private byte[] parseSha1(String raw) {
        if (raw == null) {
            return new byte[0];
        }
        String hex = raw.trim().toLowerCase();
        if (hex.isEmpty()) {
            return new byte[0];
        }
        if (hex.length() != 40 || !hex.matches("[0-9a-f]{40}")) {
            getLogger().warning("sha1 в config.yml некорректен (нужно 40 hex-символов), отправляю без хеша.");
            return new byte[0];
        }
        byte[] out = new byte[20];
        for (int i = 0; i < 20; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("serverrp.admin")) {
                message(sender, "messages.no-permission");
                return true;
            }
            reloadSettings();
            message(sender, "messages.reloaded");
            getLogger().info("Конфигурация перезагружена: " + (url.isBlank() ? "URL не задан" : url));
            return true;
        }

        if (!(sender instanceof Player player)) {
            message(sender, "messages.player-only");
            return true;
        }
        if (!player.hasPermission("serverrp.use")) {
            message(sender, "messages.no-permission");
            return true;
        }
        if (url.isBlank()) {
            message(player, "messages.no-url");
            return true;
        }

        try {
            player.setResourcePack(packId, url, hash, prompt, force);
            message(player, "messages.sent");
        } catch (Exception exception) {
            getLogger().warning("Не удалось отправить ресурспак игроку " + player.getName()
                    + ": " + exception.getMessage());
            message(player, "messages.failed");
        }
        return true;
    }

    private void message(CommandSender sender, String key) {
        String raw = getConfig().getString(key, "");
        if (raw == null || raw.isBlank()) {
            return;
        }
        sender.sendMessage(LEGACY.deserialize(raw));
    }

    private static Component colorize(String raw) {
        return raw == null || raw.isBlank() ? Component.empty() : LEGACY.deserialize(raw);
    }
}

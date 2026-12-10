package ru.serverrp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * ServerRP — ресурспак сервера.
 *
 * /rp отдаёт игроку личную кликабельную ссылку на скачивание.
 * Запрос на установку (/rp apply) уходит только если пак ещё не стоит —
 * повторно клиент ничего не качает.
 */
public final class ServerRpPlugin extends JavaPlugin implements Listener {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    /** Постоянный id пака: повторная отправка заменяет пак, а не плодит новый. */
    private final UUID packId = UUID.nameUUIDFromBytes("serverrp-pack".getBytes(StandardCharsets.UTF_8));

    /** Кто уже успешно применил пак с текущим хешем. */
    private final Set<UUID> installed = new HashSet<>();

    private org.bukkit.configuration.file.FileConfiguration data;
    private java.io.File dataFile;

    private String packName = "DOPRES";
    private String url = "";
    private String sha1Hex = "";
    private byte[] hash = new byte[0];
    private boolean force;
    private boolean sendOnJoin;
    private int joinDelayTicks;
    private Component prompt = Component.empty();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.dataFile = new java.io.File(getDataFolder(), "data.yml");
        this.data = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(dataFile);
        reloadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ServerRP включён: пак \"" + packName + "\", "
                + (url.isBlank() ? "URL не задан" : url));
    }

    public void reloadSettings() {
        reloadConfig();
        var config = getConfig();
        this.packName = config.getString("pack-name", "DOPRES").trim();
        this.url = config.getString("url", "").trim();
        this.force = config.getBoolean("force", false);
        this.sendOnJoin = config.getBoolean("send-on-join", true);
        this.joinDelayTicks = Math.max(1, config.getInt("join-delay-ticks", 40));
        this.sha1Hex = config.getString("sha1", "").trim().toLowerCase();
        this.hash = parseSha1(sha1Hex);
        this.prompt = colorize(config.getString("prompt-message", ""));
        this.installed.clear();
    }

    /** 40 hex → 20 байт. Пусто или мусор — пустой массив (без проверки хеша). */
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
        String sub = args.length == 0 ? "link" : args[0].toLowerCase();

        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("serverrp.admin")) {
                    message(sender, "messages.no-permission");
                    return true;
                }
                reloadSettings();
                message(sender, "messages.reloaded");
                getLogger().info("Конфигурация перезагружена: " + (url.isBlank() ? "URL не задан" : url));
                return true;
            }
            case "apply", "push" -> {
                if (!(sender instanceof Player player)) {
                    message(sender, "messages.player-only");
                    return true;
                }
                if (!player.hasPermission("serverrp.use")) {
                    message(sender, "messages.no-permission");
                    return true;
                }
                sendPack(player);
                return true;
            }
            default -> {
                if (!(sender instanceof Player player)) {
                    message(sender, "messages.player-only");
                    return true;
                }
                if (!player.hasPermission("serverrp.use")) {
                    message(sender, "messages.no-permission");
                    return true;
                }
                sendLink(player);
                return true;
            }
        }
    }

    /**
     * /rp — личная кликабельная ссылка в чат. Пак не навязывается.
     * Клик собирается в коде, а не тегом MiniMessage: вложенный плейсхолдер
     * внутри аргумента <click:open_url:...> не подставляется.
     */
    private void sendLink(Player player) {
        if (url.isBlank()) {
            message(player, "messages.no-url");
            return;
        }
        var config = getConfig();
        String prefix = config.getString("messages.link", "");
        if (prefix == null || prefix.isBlank()) {
            prefix = "<yellow>Ваша ссылка на ресурспак: ";
        }
        String linkStyle = config.getString("messages.link-text", "<aqua><u><url></u></aqua>");
        String hover = config.getString("messages.link-hover", "");

        Component linkText = MINI.deserialize(linkStyle, Placeholder.unparsed("url", url));
        var click = linkText.clickEvent(ClickEvent.openUrl(url));
        if (hover != null && !hover.isBlank()) {
            click = click.hoverEvent(HoverEvent.showText(MINI.deserialize(hover)));
        }
        player.sendMessage(MINI.deserialize(prefix).append(click));
    }

    /** Запрос на установку: только если актуальный пак ещё не применён. */
    private void sendPack(Player player) {
        if (url.isBlank()) {
            message(player, "messages.no-url");
            return;
        }
        if (isUpToDate(player)) {
            message(player, "messages.already-installed");
            return;
        }
        try {
            player.setResourcePack(packId, url, hash, prompt, force);
            message(player, "messages.sent");
        } catch (Exception exception) {
            getLogger().warning("Не удалось отправить ресурспак игроку " + player.getName()
                    + ": " + exception.getMessage());
            message(player, "messages.failed");
        }
    }

    /**
     * Уже стоит актуальный пак? Смотрим подтверждённый статус в этой сессии
     * и сохранённую отметку с прошлых заходов (data.yml, привязка к хешу).
     */
    private boolean isUpToDate(Player player) {
        if (sha1Hex.isEmpty()) {
            return false;
        }
        if (installed.contains(player.getUniqueId())) {
            return true;
        }
        String saved = getData().getString("installed." + player.getUniqueId());
        if (sha1Hex.equalsIgnoreCase(saved)) {
            installed.add(player.getUniqueId());
            return true;
        }
        return false;
    }

    private org.bukkit.configuration.file.FileConfiguration getData() {
        return data;
    }

    private void saveData() {
        try {
            data.save(dataFile);
        } catch (java.io.IOException exception) {
            getLogger().warning("Не удалось сохранить data.yml: " + exception.getMessage());
        }
    }

    /** При входе сами предлагаем пак, но только если актуальной версии у игрока нет. */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        if (!sendOnJoin) {
            return;
        }
        org.bukkit.entity.Player player = event.getPlayer();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && !isUpToDate(player)) {
                sendPack(player);
            }
        }, joinDelayTicks);
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                installed.add(id);
                data.set("installed." + id, sha1Hex);
                saveData();
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                installed.remove(id);
                data.set("installed." + id, null);
                saveData();
            }
            default -> {
            }
        }
    }

    private void message(CommandSender sender, String key) {
        String raw = getConfig().getString(key, "");
        if (raw != null && !raw.isBlank()) {
            sender.sendMessage(MINI.deserialize(raw));
        }
    }

    private static Component colorize(String raw) {
        return raw == null || raw.isBlank() ? Component.empty() : MINI.deserialize(raw);
    }
}

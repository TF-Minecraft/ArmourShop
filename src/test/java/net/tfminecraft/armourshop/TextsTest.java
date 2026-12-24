package net.tfminecraft.armourshop;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.*;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

@ExtendWith(Said.class)
class TextsTest {
    static final Set<String> SETTINGS = Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");
    static final Set<String> STAFF = Set.of("reload", "model", "token", "delete", "pack", "catalog");
    static final Set<String> PARTS = Set.of("command.unknown-error", "model.no-pieces", "model.helmet", "model.chestplate", "model.leggings", "model.boots", "token.delete-button", "token.delete-hover", "token.copy-hover");
    static final Set<String> ALWAYS = Set.of("book.failed", "reload.problems", "delete.website-failed");

    @TempDir Path dir;
    final Plugin plugin = mock(Plugin.class);
    final Player player = mock(Player.class);

    void load(String live) throws IOException {
        when(plugin.getName()).thenReturn("ArmourShop"); when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("ArmourShopTextsTest"));
        when(plugin.getResource(anyString())).thenAnswer(call -> TextsTest.class.getResourceAsStream("/" + call.getArgument(0)));
        if (live != null) Files.writeString(dir.resolve("messages.yml"), live);
        Texts.load(plugin);
    }
    static YamlConfiguration shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
    }
    static Set<String> keys() {
        YamlConfiguration yaml = shipped(); Set<String> keys = new TreeSet<>();
        for (String group : yaml.getKeys(false)) for (String key : yaml.getConfigurationSection(group).getKeys(false)) keys.add(group + "." + key);
        return keys;
    }

    @Test void everyKeyInCodeExistsAndEveryKeyInTheFileIsUsed() throws IOException {
        Pattern key = Pattern.compile("\"((?:" + String.join("|", shipped().getKeys(false)) + ")\\.[a-z-]+)\""); Set<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher found = key.matcher(Files.readString(file)); while (found.find()) used.add(found.group(1));
            }
        }
        assertEquals(keys(), used); assertTrue(keys().containsAll(ALWAYS));
    }

    @Test void everySentTextHasATypeAndStaysInChatWithoutThePluginName() {
        YamlConfiguration yaml = shipped();
        for (String key : keys()) {
            boolean sent = !key.startsWith("menu.") && !PARTS.contains(key); assertEquals(sent, yaml.isSet(key + ".type"), key);
            Message message = Texts.messages.get(key, MessageType.INFO); assertEquals(Set.of(Channel.CHAT), message.channels(), key);
            assertFalse(message.plain().contains("[ArmourShop]"), key);
            // No text had a sound of its own; the plugin plays them.
            if (message.type() == MessageType.ERROR) assertEquals("none", yaml.getString(key + ".sound"), key);
            if (sent) assertEquals(STAFF.contains(key.substring(0, key.indexOf('.'))), Set.of(MessageType.STAFF, MessageType.LIST).contains(message.type()), key);
        }
        for (String key : yaml.getKeys(true)) {
            ConfigurationSection section = yaml.getConfigurationSection(key);
            if (section != null && !section.isSet("text")) assertTrue(Collections.disjoint(SETTINGS, section.getKeys(false)), key);
        }
    }

    @Test void aFirstStartWritesOnlyTheHeaderAndTheReferenceFile() throws IOException {
        load(null); assertEquals(List.of(), Texts.problems());
        assertTrue(Files.readAllLines(dir.resolve("messages.yml")).stream().allMatch(line -> line.startsWith("#")));
        assertTrue(Files.readString(dir.resolve("messages-default.yml")).contains("nothing-fits"));
    }

    @Test void theServersWordingWinsAndABrokenFileKeepsIt() throws IOException {
        load("skin: {reset: 'Gone.'}"); Texts.send(player, "skin.reset"); assertEquals("Gone.", Said.next(player));
        Files.writeString(dir.resolve("messages.yml"), "skin: [broken"); Texts.reload(); assertEquals(1, Texts.problems().size());
        Texts.send(player, "skin.reset"); assertEquals("Gone.", Said.next(player));
        Files.writeString(dir.resolve("messages.yml"), ""); Texts.reload(); assertEquals(List.of(), Texts.problems());
        Texts.send(player, "skin.reset"); assertEquals("The skin is off: it wears its own look again.", Said.next(player));
    }

    @Test void blankTextsAreNotShownUnlessSomethingWentWrong() throws IOException {
        YamlConfiguration live = new YamlConfiguration(); for (String key : keys()) live.set(key, " "); load(live.saveToString());
        for (String key : keys()) {
            Said.sent().clear(); Texts.send(player, key, Arg.text("count", 2), Arg.text("reason", "offline"));
            assertEquals(ALWAYS.contains(key) ? 1 : 0, Said.to(player).size(), key);
        }
        assertEquals(List.of(), Texts.lore("menu.reset-lore")); assertEquals(List.of(), Texts.click("menu.view"));
    }

    @Test void aTextThatFailsNeverStopsWhatCameWithIt() throws IOException {
        Arg broken = null;
        assertDoesNotThrow(() -> Texts.send(player, "skin.reset", broken)); assertEquals(List.of(), Said.to(player));
        assertEquals(Component.empty(), Texts.item("menu.armour", broken)); assertEquals(List.of(), Texts.lore("menu.tier", broken));
        Plugin failing = mock(Plugin.class); when(failing.getDataFolder()).thenThrow(new IllegalStateException("no folder"));
        assertDoesNotThrow(() -> Texts.load(failing)); Texts.send(player, "skin.changed"); assertEquals("That item has changed. Pick it again.", Said.next(player));
        Texts.messages = mock(PluginMessages.class); doThrow(new IllegalStateException("disk")).when(Texts.messages).reload(); assertDoesNotThrow(Texts::reload);
    }

    @Test void namesKeepTheirColoursAndNothingElseInThemCounts() {
        Component title = Texts.title("menu.category", Texts.coloured("category", "§x§d§0§b§3§7§f§lMedieval <red>&c"));
        assertEquals("Medieval <red>&c", Said.plain(title)); assertTrue(Said.coloured(title).contains("§x§d§0§b§3§7§f§lMedieval"), Said.coloured(title));
        assertTrue(Said.coloured(Texts.title("menu.shop")).startsWith("§x§4§0§4§0§4§0"));
    }
}

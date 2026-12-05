package dev.kizuna.meridian.witch.verification;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.protobuf.Descriptors.FieldDescriptor;
import com.google.protobuf.Message;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueCatalog;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueDefinition;
import dev.kizuna.meridian.technique.server.TechniqueScrollCatalog;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 目录引用的声音、语言条目都在正式包里：声音有事件和中英字幕，书、卷、卷轴物品、式都有中英名字。 */
public final class WitchResourcesTest {
    private static final String NAMESPACE = "meridian_witch";
    private static final String PREFIX = NAMESPACE + ":";
    private static final String ASSETS = "assets/" + NAMESPACE + "/";
    private static final String FABRIC_RESOURCES = "witch.fabricResources";
    private static final String SOUND_FIELD = "sound_id";
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");

    @Test
    public void everyCatalogSoundResolvesWithSubtitles() throws IOException {
        // 目录里每个本仓声音（含揉药这类准备声）在 sounds.json 里有事件，事件至少一条声音，字幕键中英都有。
        JsonObject sounds = json(ASSETS + "sounds.json");
        Set<String> events = new TreeSet<>();
        collectSounds(WitchCatalog.load(), events);
        assertFalse("目录里一个声音都没找到", events.isEmpty());
        for (String event : events) {
            assertTrue("声音不在本仓命名空间：" + event, event.startsWith(PREFIX));
            String path = event.substring(PREFIX.length());
            assertTrue("sounds.json 缺少 " + path, sounds.has(path));
            JsonObject entry = sounds.getAsJsonObject(path);
            assertFalse(path + " 没有声音", entry.getAsJsonArray("sounds").isEmpty());
            for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                String name = sound.getAsJsonObject().get("name").getAsString();
                assertTrue(path + " 的声音名不是完整 ID：" + name, name.contains(":"));
            }
            assertLanguageKey(entry.get("subtitle").getAsString());
        }
    }

    @Test
    public void namesCoverBooksVolumesScrollsAndTechniques() throws IOException {
        // 书、卷、卷轴物品、式名和式的卷轴提示都有中英条目；缺了英文客户端就回落到目录里的中文名。
        TechniqueCatalog catalog = WitchCatalog.load();
        for (var book : catalog.getBooksList()) {
            assertLanguageKey("book." + translationPath(book.getId()));
        }
        for (var volume : catalog.getVolumesList()) {
            assertLanguageKey("volume." + translationPath(volume.getId()));
            if (TechniqueScrollCatalog.hasScrollItem(volume)) {
                assertLanguageKey("item." + translationPath(volume.getId()) + "_scroll");
            }
        }
        for (TechniqueDefinition definition : catalog.getDefinitionsList()) {
            assertLanguageKey("technique." + translationPath(definition.getId()));
            assertLanguageKey("technique." + translationPath(definition.getId()) + ".note");
        }
    }

    private static void collectSounds(Message message, Set<String> events) {
        // 逐字段走整个目录：凡是叫 sound_id 的字符串都收下，新加的声音字段不用再改测试。
        for (var entry : message.getAllFields().entrySet()) {
            FieldDescriptor field = entry.getKey();
            List<?> values = field.isRepeated() ? (List<?>) entry.getValue() : List.of(entry.getValue());
            for (Object value : values) {
                if (value instanceof Message nested) {
                    collectSounds(nested, events);
                } else if (field.getName().equals(SOUND_FIELD) && value instanceof String id && !id.isEmpty()) {
                    events.add(id);
                }
            }
        }
    }

    private static void assertLanguageKey(String key) throws IOException {
        // 中英两份语言文件都要有同一条目，且不是空串。
        for (String language : LANGUAGES) {
            JsonObject lang = json(ASSETS + "lang/" + language + ".json");
            assertTrue(language + " 缺少 " + key, lang.has(key));
            assertFalse(language + " 空条目 " + key, lang.get(key).getAsString().isBlank());
        }
    }

    private static String translationPath(String id) {
        // 语言键把命名空间和路径之间的冒号换成点。
        return id.replace(':', '.');
    }

    private static JsonObject json(String path) throws IOException {
        // 读 fabric 模块的源资源，与正式包打进去的是同一份。
        Path file = Path.of(System.getProperty(FABRIC_RESOURCES)).resolve(path);
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}

package com.circulation.prototype_eng.client.research;

import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import com.circulation.prototype_eng.research.content.ResearchContentLoader;
import net.minecraft.client.resources.FallbackResourceManager;
import net.minecraft.client.resources.FileResourcePack;
import net.minecraft.client.resources.FolderResourcePack;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientResearchTranslationsTest {
    private static final ResourceLocation ID = new ResourceLocation("addon", "network/basic");
    private static final String NAME = "assets/addon/prototype_eng/research/zh_cn/network/basic.json";
    @TempDir
    Path temporary;

    @Test
    void nativePackOrderMergesTextAndConfigWinsWithoutChangingServerIcon() throws Exception {
        var lowerFile = temporary.resolve("lower.zip");
        try (var output = new ZipOutputStream(Files.newOutputStream(lowerFile))) {
            output.putNextEntry(new ZipEntry(NAME));
            output.write("""
                {"title":"模组翻译","summary":"保留说明","description":["原说明"],
                 "rewards":{"addon:reward":{"title":"翻译奖励","description":"保留奖励说明"}}}
                """.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        var higherRoot = temporary.resolve("higher");
        var higherFile = higherRoot.resolve(NAME);
        Files.createDirectories(higherFile.getParent());
        Files.writeString(higherFile, """
            {"title":"资源包翻译","description":["第一行","第二行"],
             "icon":{"kind":"item","id":"minecraft:diamond"},
             "rewards":{"addon:reward":{"title":"资源包奖励"}}}
            """);
        try (var lower = new FileResourcePack(lowerFile.toFile())) {
            var manager = new FallbackResourceManager(new MetadataSerializer());
            manager.addResourcePack(lower);
            manager.addResourcePack(new FolderResourcePack(higherRoot.toFile()));
            var translations = new ClientResearchTranslations(manager);
            var loader = new ResearchContentLoader(temporary.resolve("config"), ResearchContentResources.EMPTY, translations);
            String base = """
                {"title":"Server","summary":"Server summary","description":["Server line"],
                 "icon":{"kind":"item","id":"minecraft:redstone"},
                 "rewards":{"addon:reward":{"title":"Server reward","description":"Server reward description"}}}
                """;
            assertEquals("资源包翻译", loader.localizedTitle(ID, "zh_cn", "Server"));
            var content = loader.loadLocalized(ID, "zh_cn", base);
            assertEquals("保留说明", content.summary());
            assertEquals(List.of("第一行", "第二行"), content.description());
            var icon = content.icon();
            assertNotNull(icon);
            assertEquals("minecraft:redstone", icon.get("id").getAsString());
            var reward = content.reward(new ResourceLocation("addon", "reward"));
            assertEquals("资源包奖励", reward.title());
            assertEquals("保留奖励说明", reward.description());
            assertEquals("Server", loader.localizedTitle(ID, "fr_fr", "Server"));
            loader.saveLocalized(ID, "zh_cn", "{\"title\":\"本地编辑\"}", base);
            assertEquals("本地编辑", loader.loadLocalized(ID, "zh_cn", base).title());
            Files.delete(loader.contentPath("zh_cn", ID));
            assertEquals("资源包翻译", loader.loadLocalized(ID, "zh_cn", base).title());
            Files.writeString(higherFile, "{\"title\":\"重载后\"}");
            assertEquals("资源包翻译", loader.localizedTitle(ID, "zh_cn", "Server"));
            translations.clear();
            assertEquals("重载后", loader.localizedTitle(ID, "zh_cn", "Server"));
            assertEquals("Server", loader.localizedTitle(ID, "fr_fr", "Server"));
            var french = higherRoot.resolve("assets/addon/prototype_eng/research/fr_fr/network/basic.json");
            Files.createDirectories(french.getParent());
            Files.writeString(french, "{\"title\":\"Nouveau\"}");
            assertEquals("Server", loader.localizedTitle(ID, "fr_fr", "Server"));
            translations.clear();
            assertEquals("Nouveau", loader.localizedTitle(ID, "fr_fr", "Server"));
        }
    }

    @Test
    void malformedPackClosesEveryOpenedResourceAndReportsPackAndPath() throws Exception {
        var low = temporary.resolve("low");
        var high = temporary.resolve("high");
        Files.createDirectories(low.resolve(NAME).getParent());
        Files.createDirectories(high.resolve(NAME).getParent());
        Files.writeString(low.resolve(NAME), "{broken");
        Files.writeString(high.resolve(NAME), "{}");
        var first = new CountingPack(low);
        var second = new CountingPack(high);
        var manager = new FallbackResourceManager(new MetadataSerializer());
        manager.addResourcePack(first);
        manager.addResourcePack(second);
        var translations = new ClientResearchTranslations(manager);
        var failure = assertThrows(IllegalStateException.class, () -> translations.read(ID, "zh_cn"));
        assertTrue(failure.getCause().getMessage().contains("low"));
        assertTrue(failure.getCause().getMessage().contains("prototype_eng/research/zh_cn/network/basic.json"));
        assertEquals(first.opens, first.closes);
        assertEquals(second.opens, second.closes);
        assertTrue(second.opens > 0);
    }

    private static final class CountingPack extends FolderResourcePack {
        private int opens;
        private int closes;

        private CountingPack(Path root) {
            super(root.toFile());
        }

        @Override
        @SuppressWarnings("ReturnOfInnerClass")
        public @NotNull InputStream getInputStream(@NotNull ResourceLocation location) throws IOException {
            opens++;
            return new FilterInputStream(super.getInputStream(location)) {
                @Override
                public void close() throws IOException {
                    closes++;
                    super.close();
                }
            };
        }
    }
}

package com.circulation.prototype_eng.research.content;

import com.circulation.prototype_eng.api.research.ResearchDefinition;
import com.circulation.prototype_eng.api.research.ResearchLevelStage;
import com.circulation.prototype_eng.api.research.ResearchResourceFormula;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.research.ResearchVisibility;
import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import com.circulation.prototype_eng.api.research.content.ResearchPage;
import com.circulation.prototype_eng.api.resource.JsonResource;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import com.circulation.prototype_eng.testsupport.ModResourceJar;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BundledResearchContentTest {
    private static final ResourceLocation ID = new ResourceLocation("addon", "network/basic");
    @TempDir Path temporary;

    @Test
    void jarProvidesServerContentLocalizationPagesAndEditableOverridesWithoutExtraction() throws Exception {
        try (var jar = new ModResourceJar(temporary.resolve("addon.jar"), Map.of(
            "assets/addon/research/base.json", """
                {"title":"Bundled title","summary":"Bundled summary","description":["one"],
                 "visibility":"after_completion","icon":{"kind":"custom","value":17},
                 "rewards":{"addon:reward":{"title":"Bundled reward","description":"Original reward"}}}
                """,
            "assets/addon/research/zh_cn.json", """
                {"title":"模组研究","summary":"模组说明","icon":{"value":999}}
                """,
            "assets/addon/research/projects.json", """
                {"title":"Bundled page","researches":["addon:network/basic"],"layout":"manual",
                 "positions":{"addon:network/basic":[12,-7]}}
                """))) {
            var resources = resources(jar);
            resources.freeze();
            var config = temporary.resolve("config");
            var loader = new ResearchContentLoader(config, resources);
            var base = loader.loadBase(ID, ResearchVisibility.ALWAYS);
            assertEquals("Bundled title", base.node().title());
            assertEquals(ResearchVisibility.AFTER_COMPLETION, base.visibility());
            var localized = loader.loadLocalized(ID, "zh_cn", base.json());
            assertEquals("模组研究", localized.title());
            assertEquals("模组说明", localized.summary());
            var icon = localized.icon();
            assertNotNull(icon);
            assertEquals(17, icon.get("value").getAsInt());
            assertEquals("模组研究", loader.localizedTitle(ID, "zh_cn", "server"));
            assertEquals(List.of("addon"), loader.pageIds());
            var page = loader.loadPage("addon");
            assertEquals(List.of(ID), page.researches());
            assertEquals(-7, page.positions().get(ID.toString()).y());
            assertFalse(Files.exists(config));

            loader.saveContentJson(ID, null, """
                {"title":"Pack title","icon":{"value":23},
                 "rewards":{"addon:reward":{"title":"Pack reward"}}}
                """);
            var overridden = loader.load(ID, "data").content();
            assertNotNull(overridden);
            assertEquals("Bundled summary", overridden.summary());
            assertEquals("Pack title", loader.loadBase(ID, ResearchVisibility.ALWAYS).node().title());
            var overriddenIcon = overridden.icon();
            assertNotNull(overriddenIcon);
            assertEquals("custom", overriddenIcon.get("kind").getAsString());
            assertEquals(23, overriddenIcon.get("value").getAsInt());
            var rewardId = new ResourceLocation("addon", "reward");
            assertEquals("Pack reward", overridden.reward(rewardId).title());
            assertEquals("Original reward", overridden.reward(rewardId).description());
            loader.saveContentJson(ID, "zh_cn", "{\"title\":\"覆盖名称\"}");
            var effective = loader.loadLocalized(ID, "zh_cn", loader.loadBase(ID, ResearchVisibility.ALWAYS).json());
            assertEquals("覆盖名称", effective.title());
            assertEquals("模组说明", effective.summary());
            assertTrue(loader.readContentJson(ID, "zh_cn").contains("覆盖名称"));
            Files.delete(loader.contentPath("zh_cn", ID));
            assertEquals("模组研究", loader.localizedTitle(ID, "zh_cn", "server"));
            Files.delete(loader.contentPath("data", ID));
            assertEquals("Bundled title", loader.loadBase(ID, ResearchVisibility.ALWAYS).node().title());
            var restored = loader.load(ID, "data").content();
            assertNotNull(restored);
            var restoredIcon = restored.icon();
            assertNotNull(restoredIcon);
            assertEquals(17, restoredIcon.get("value").getAsInt());
            assertEquals("Bundled reward", restored.reward(rewardId).title());
        }
    }

    @Test
    void failedReadDoesNotReplacePublishedCatalogAndRemovingOverrideRestoresJar() throws Exception {
        try (var jar = new ModResourceJar(temporary.resolve("addon.jar"), Map.of(
            "assets/addon/research/base.json", "{\"title\":\"From Jar\"}",
            "assets/addon/research/zh_cn.json", "{}",
            "assets/addon/research/projects.json", "{\"researches\":[\"addon:network/basic\"]}"))) {
            var resources = resources(jar);
            resources.freeze();
            var registry = new ResearchRegistry();
            registry.register(ResearchDefinition.builder(ID).maxLevel(1).stage(ResearchLevelStage.builder(1, 1)
                .durationTicks(10).researchTier(0).resourceFormula(ResearchResourceFormula.builder().build()).build()).build());
            registry.freeze();
            var config = temporary.resolve("config");
            var catalog = new ServerResearchCatalog(config, registry, resources);
            assertEquals("From Jar", catalog.layout(Set.of(ID), false).nodes().get(ID).title());
            long revision = catalog.revision();
            var path = new ResearchContentLoader(config, resources).contentPath("data", ID);
            Files.createDirectories(path.getParent());
            Files.writeString(path, "{bad json");
            assertThrows(IllegalStateException.class, catalog::reload);
            assertEquals(revision, catalog.revision());
            assertEquals("From Jar", catalog.layout(Set.of(ID), false).nodes().get(ID).title());
            Files.writeString(path, "{\"title\":\"Changed\"}");
            catalog.reload();
            assertEquals("Changed", catalog.layout(Set.of(ID), false).nodes().get(ID).title());
            Files.delete(path);
            catalog.reload();
            assertEquals("From Jar", catalog.layout(Set.of(ID), false).nodes().get(ID).title());
        }
    }

    private static ResearchContentResources resources(ModResourceJar jar) {
        var resources = new ResearchContentResources();
        resources.content(ID, "data", jar.owner(), new ResourceLocation("addon", "research/base.json"));
        resources.content(ID, "zh_cn", jar.owner(), new ResourceLocation("addon", "research/zh_cn.json"));
        resources.page("addon", jar.owner(), new ResourceLocation("addon", "research/projects.json"));
        return resources;
    }

    @Test
    void registrationRejectsMissingMalformedDuplicateAndLateResources() throws Exception {
        try (var jar = new ModResourceJar(temporary.resolve("addon.jar"), Map.of(
            "assets/addon/good.json", "{\"title\":\"有效\"}",
            "assets/addon/bad.json", "[broken"))) {
            var good = new ResourceLocation("addon", "good.json");
            var resources = new ResearchContentResources();
            resources.content(ID, "data", jar.owner(), good);
            assertThrows(IllegalArgumentException.class, () -> resources.content(ID, "data", jar.owner(), good));
            resources.page("addon", jar.owner(), good);
            assertThrows(IllegalArgumentException.class, () -> resources.page("addon", jar.owner(), good));
            resources.freeze();
            assertThrows(IllegalStateException.class, () -> resources.page("late", jar.owner(), good));

            var absent = new ResearchContentResources();
            absent.content(ID, "data", jar.owner(), new ResourceLocation("addon", "missing.json"));
            assertThrows(IllegalStateException.class, absent::freeze);
            var malformed = new ResearchContentResources();
            malformed.content(ID, "data", jar.owner(), new ResourceLocation("addon", "bad.json"));
            assertThrows(IllegalStateException.class, malformed::freeze);
            assertThrows(IllegalArgumentException.class, () -> new JsonResource(jar.owner(), new ResourceLocation("addon", "../outside.json")));
        }
    }

    @Test
    void pageWriteFailureRestoresOriginalConfigBytesWithoutCopyingBundledPages() throws Exception {
        try (var jar = new ModResourceJar(temporary.resolve("addon.jar"), Map.of(
            "assets/addon/page.json", "{\"title\":\"Bundled\"}"))) {
            var resources = new ResearchContentResources();
            resources.page("bundled", jar.owner(), new ResourceLocation("addon", "page.json"));
            resources.freeze();
            var config = temporary.resolve("config");
            var loader = new ResearchContentLoader(config, resources);
            var directory = config.resolve("prototype_eng/research_content/data");
            Files.createDirectories(directory);
            var original = directory.resolve("existing.json");
            byte[] bytes = "{ \"title\": \"Original formatting\" }".getBytes(StandardCharsets.UTF_8);
            Files.write(original, bytes);
            var replacement = new ResearchPage(0, false, "Changed", null, new Object2ObjectOpenHashMap<>());
            var updates = Map.of("existing", replacement, "bundled", replacement);
            assertThrows(NullPointerException.class, () -> loader.exportPages(updates, List.of("existing", "bundled", "unavailable")));
            assertArrayEquals(bytes, Files.readAllBytes(original));
            assertFalse(Files.exists(directory.resolve("bundled.json")));
            assertEquals("Bundled", loader.loadPage("bundled").title());
        }
    }
}

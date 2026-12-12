package com.circulation.prototype_eng.client.gui;

import com.circulation.prototype_eng.api.research.ResearchDownloadDeliveryPolicy;
import com.circulation.prototype_eng.api.research.content.ResearchPage.Position;
import com.circulation.prototype_eng.container.ResearchOverviewClientView;
import com.circulation.prototype_eng.container.ResearchOverviewPacket;
import com.circulation.prototype_eng.container.ResearchOverviewPacket.Definition;
import com.circulation.prototype_eng.container.ResearchOverviewPacket.Required;
import com.circulation.prototype_eng.container.ResearchOverviewPacket.Stage;
import com.circulation.prototype_eng.container.ResearchOverviewPacket.State;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchPageLayoutTest {
    private static ResourceLocation id(String path) {
        return new ResourceLocation("layout", path);
    }

    private static Stage stage(int level, Required... prerequisites) {
        return new Stage(level, level, 1, 100, List.of(prerequisites), List.of(), List.of(), List.of(), List.of());
    }

    private static Definition definition(ResourceLocation id, Stage... stages) {
        return new Definition(id, stages.length, false, ResearchDownloadDeliveryPolicy.ITEM_ONLY, List.of(stages));
    }

    private static State learned(ResourceLocation id, int personal, int teammate) {
        return new State(id, personal, Math.max(personal, teammate), 0, 0, "", false, false, true, false, 0, null,
            List.of(), teammate, ResearchOverviewPacket.Availability.EMPTY);
    }

    private static ResearchOverviewClientView view(List<Definition> definitions) {
        var view = new ResearchOverviewClientView();
        view.receive(1, new ResearchOverviewPacket(true, definitions, List.of(), List.of(), List.of(), false, null, null));
        return view;
    }

    @Test
    void branchesUseTheEarliestParentRowWithTiesInPageOrderAndIgnoreOtherPages() {
        var first = id("first");
        var second = id("second");
        var join = id("join");
        var child = id("child");
        var sibling = id("sibling");
        var isolated = id("isolated");
        var remote = id("remote");
        var ids = List.of(sibling, join, child, first, second, isolated);
        var view = view(List.of(definition(first, stage(1)), definition(second, stage(1)),
            definition(sibling, stage(1, new Required(second, 1))),
            definition(join, stage(1, new Required(second, 1), new Required(first, 1))),
            definition(child, stage(1, new Required(first, 1))),
            definition(isolated, stage(1, new Required(remote, 1)), stage(2, new Required(child, 1))),
            definition(remote, stage(1))));
        var positions = new Object2ObjectOpenHashMap<ResourceLocation, Position>();
        ResearchPageLayout.arrange(view, ids, positions);
        assertEquals(positions.get(first).y(), positions.get(join).y());
        assertTrue(positions.get(join).y() < positions.get(child).y());
        assertTrue(positions.get(child).y() < positions.get(sibling).y());
        assertTrue(positions.get(sibling).y() < positions.get(isolated).y());
        assertEquals(positions.get(first).x(), positions.get(isolated).x());

        long layout = view.layoutInputsRevision();
        var unlocked = new ResearchOverviewPacket.State(isolated, 1, 1, 2, 0, "", true, false, false, false, 0, null,
            List.of(), 0, ResearchOverviewPacket.Availability.EMPTY);
        view.receive(1, new ResearchOverviewPacket(false, null, List.of(unlocked), null, null, false, null, null));
        assertTrue(view.layoutInputsRevision() > layout);
        ResearchPageLayout.arrange(view, ids, positions);
        assertTrue(positions.get(isolated).x() > positions.get(child).x());
        assertEquals(positions.get(child).y(), positions.get(isolated).y());
    }

    @Test
    void forgettingRetainsOtherMembersLevelsAndRechecksPrerequisitesOfLowerStages() {
        var source = id("source");
        var child = id("child");
        var leaf = id("leaf");
        var view = view(List.of(definition(leaf, stage(1, new Required(child, 2))),
            definition(child, stage(1, new Required(source, 1)), stage(2, new Required(source, 2))),
            definition(source, stage(1), stage(2))));
        view.receive(1, new ResearchOverviewPacket(false, null,
            List.of(learned(leaf, 1, 0), learned(child, 2, 0), learned(source, 2, 1)), null, null, false, null, null));
        var after = view.levelsAfterForgetting(source, 0);
        assertEquals(1, after.getInt(source));
        assertEquals(1, after.getInt(child));
        assertEquals(0, after.getInt(leaf));
        assertEquals(2, view.entries().getLast().teamLevel());

        view.receive(1, new ResearchOverviewPacket(false, null, List.of(learned(source, 2, 0)), null, null, false, null, null));
        assertEquals(0, view.levelsAfterForgetting(source, 0).getInt(child));
    }

    @Test
    void reverseOrderedLongPrerequisiteChainSupportsLayoutAndForgetting() {
        var ids = new ObjectArrayList<ResourceLocation>();
        var definitions = new ObjectArrayList<Definition>();
        var states = new ObjectArrayList<State>();
        for (int i = 0; i < 12000; i++) {
            var next = id("node_" + i);
            definitions.add(definition(next, i == 0 ? stage(1) : stage(1, new Required(ids.getLast(), 1))));
            ids.add(next);
            states.add(learned(next, 1, 0));
        }
        var view = view(definitions.reversed());
        view.receive(1, new ResearchOverviewPacket(false, null, states, null, null, false, null, null));
        var after = view.levelsAfterForgetting(ids.getFirst(), 0);
        assertEquals(ids.size(), after.size());
        assertEquals(0, after.getInt(ids.getLast()));
        var positions = new Object2ObjectOpenHashMap<ResourceLocation, Position>();
        ResearchPageLayout.arrange(view, ids.reversed(), positions);
        assertEquals(ids.size(), positions.size());
        for (int i = 1; i < ids.size(); i++) {
            var previous = positions.get(ids.get(i - 1));
            var current = positions.get(ids.get(i));
            assertTrue(previous.x() < current.x());
            assertEquals(previous.y(), current.y());
        }
    }
}

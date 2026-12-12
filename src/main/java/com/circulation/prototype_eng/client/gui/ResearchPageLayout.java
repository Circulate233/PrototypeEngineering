package com.circulation.prototype_eng.client.gui;

import com.circulation.prototype_eng.api.research.content.ResearchPage.Position;
import com.circulation.prototype_eng.container.ResearchOverviewClientView;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.ints.IntComparator;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.minecraft.util.ResourceLocation;

import java.util.List;

import static java.util.Objects.requireNonNull;

final class ResearchPageLayout {
    private ResearchPageLayout() {
    }

    static void arrange(ResearchOverviewClientView view, List<ResourceLocation> ids, Object2ObjectMap<ResourceLocation, Position> positions) {
        int size = ids.size();
        var indices = new Object2IntOpenHashMap<ResourceLocation>(size);
        indices.defaultReturnValue(-1);
        for (int i = 0; i < size; i++) indices.put(ids.get(i), i);

        int[] remaining = new int[size];
        int[] preferred = new int[size];
        var followers = new IntArrayList[size];
        for (int i = 0; i < size; i++) {
            var entry = requireNonNull(view.entry(ids.get(i)));
            var requirements = entry.stage(entry.targetLevel()).prerequisites();
            for (int j = 0; j < requirements.size(); j++) {
                int source = indices.getInt(requirements.get(j).id());
                if (source < 0) continue;
                if (followers[source] == null) followers[source] = new IntArrayList(1);
                followers[source].add(i);
                remaining[i]++;
                preferred[i] = Integer.MAX_VALUE;
            }
        }

        int[] ready = new int[size];
        int end = 0, isolated = size;
        for (int i = 0; i < size; i++) {
            if (remaining[i] != 0) continue;
            if (followers[i] == null) ready[--isolated] = i;
            else ready[end++] = i;
        }

        // Each frontier is one column. Ties retain the page's original order.
        IntComparator byRow = (a, b) -> preferred[a] == preferred[b] ? Integer.compare(a, b) : Integer.compare(preferred[a], preferred[b]);
        int maxRow = -2, column = 0;
        for (int start = 0; start < end; column++) {
            int limit = end;
            if (column > 0 && limit - start > 1) IntArrays.quickSort(ready, start, limit, byRow);
            int row = -1;
            while (start < limit) {
                int node = ready[start++];
                row = Math.max(row + 1, preferred[node]);
                positions.put(ids.get(node), new Position(column * 92, row * 40));
                var children = followers[node];
                if (children == null) continue;
                for (int j = 0; j < children.size(); j++) {
                    int child = children.getInt(j);
                    preferred[child] = Math.min(preferred[child], row);
                    if (--remaining[child] == 0) ready[end++] = child;
                }
            }
            maxRow = Math.max(maxRow, row);
        }
        if (end != isolated) throw new IllegalArgumentException("Research prerequisite graph contains a cycle");
        for (int i = 0; i < size - isolated; i++)
            positions.put(ids.get(ready[size - 1 - i]), new Position(i % 6 * 92, (maxRow + 2 + i / 6) * 40));
    }
}

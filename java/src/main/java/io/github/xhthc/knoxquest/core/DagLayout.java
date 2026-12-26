package io.github.xhthc.knoxquest.core;

import java.util.*;
import static io.github.xhthc.knoxquest.core.QuestModel.*;

/** Stable longest-path layers. Manual positions and cross-chapter references stay fixed. */
public final class DagLayout {
    private DagLayout() {}
    public record Order(List<String> sorted, Map<String,List<String>> children, Map<String,Integer> depth) {}

    public static Order order(Map<String,Quest> quests) {
        var children = new LinkedHashMap<String,List<String>>();
        var remaining = new HashMap<String,Integer>();
        var depth = new HashMap<String,Integer>();
        var ids = new ArrayList<String>();
        for (var q : quests.values()) {
            remaining.put(q.id(), q.dependencies().size());
            if (q.dependencies().isEmpty()) ids.add(q.id());
            depth.put(q.id(), 1);
            for (String parent : q.dependencies()) {
                if (!quests.containsKey(parent)) throw new IllegalArgumentException(q.id() + ": missing dependency " + parent);
                children.computeIfAbsent(parent, k -> new ArrayList<>()).add(q.id());
            }
        }
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            for (String child : children.getOrDefault(id, List.of())) {
                depth.merge(child, depth.get(id) + 1, Math::max);
                if (remaining.merge(child, -1, Integer::sum) == 0) ids.add(child);
            }
        }
        if (ids.size() != quests.size()) throw new IllegalArgumentException("Dependency cycle: " +
                remaining.entrySet().stream().filter(e -> e.getValue() > 0).findFirst().orElseThrow().getKey());
        children.replaceAll((id, list) -> List.copyOf(list));
        return new Order(List.copyOf(ids), Map.copyOf(children), Map.copyOf(depth));
    }

    public static List<Node> place(List<Node> nodes, float diameter) {
        if (nodes.stream().noneMatch(n -> Float.isNaN(n.x()))) return List.copyOf(nodes);
        var layers = new TreeMap<Integer,List<Node>>();
        var depth = new HashMap<String,Integer>();
        var placed = new LinkedHashMap<String,Node>();
        float max = 1;
        // Input is topological, with fixed reference nodes first.
        for (var n : nodes) {
            var q = n.quest();
            int level = 0;
            if (!n.link()) for (String dep : q.dependencies()) level = Math.max(level, depth.getOrDefault(dep, -1) + 1);
            depth.put(q.id(), level);
            if (Float.isNaN(n.x())) layers.computeIfAbsent(level, k -> new ArrayList<>()).add(n);
            else placed.put(q.id(), n);
            max = Math.max(max, q.scale());
        }
        float step = Math.max(2, max * diameter / GraphCamera.WORLD_UNIT_PX + .9f);
        for (var layer : layers.entrySet()) {
            var row = layer.getValue();
            row.sort(Comparator.comparingDouble((Node n) -> n.quest().dependencies().stream()
                    .map(placed::get).filter(Objects::nonNull).mapToDouble(Node::y).average().orElse(0))
                    .thenComparing(n -> n.quest().id()));
            float x = layer.getKey() * step, y = -(row.size()-1) * step / 2;
            for (Node n : row) {
                while (occupied(placed.values(), x, y, step)) y += step;
                placed.put(n.quest().id(), new Node(n.quest(), x, y, false));
                y += step;
            }
        }
        return List.copyOf(placed.values());
    }

    private static boolean occupied(Collection<Node> placed, float x, float y, float step) {
        for (var n : placed) if (Math.abs(n.x()-x) < step-.01f && Math.abs(n.y()-y) < step-.01f) return true;
        return false;
    }
}

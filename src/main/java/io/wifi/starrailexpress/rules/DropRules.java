// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
public class DropRules {
    private static final class TrackedStringList extends ArrayList<String> {
        private volatile Set<String> lookupSet = Set.of();

        private void rebuild() {
            this.lookupSet = super.isEmpty() ? Set.of() : new HashSet<>(this);
        }

        boolean containsFast(String key) {
            return this.lookupSet.contains(key);
        }

        @Override
        public boolean add(String s) {
            boolean c = super.add(s);
            rebuild();
            return c;
        }

        @Override
        public void add(int index, String element) {
            super.add(index, element);
            rebuild();
        }

        @Override
        public boolean addAll(Collection<? extends String> c) {
            boolean changed = super.addAll(c);
            if (changed) rebuild();
            return changed;
        }

        @Override
        public boolean addAll(int index, Collection<? extends String> c) {
            boolean changed = super.addAll(index, c);
            if (changed) rebuild();
            return changed;
        }

        @Override
        public String set(int index, String element) {
            String prev = super.set(index, element);
            rebuild();
            return prev;
        }

        @Override
        public String remove(int index) {
            String prev = super.remove(index);
            rebuild();
            return prev;
        }

        @Override
        public boolean remove(Object o) {
            boolean changed = super.remove(o);
            if (changed) rebuild();
            return changed;
        }

        @Override
        public void clear() {
            if (!super.isEmpty()) {
                super.clear();
                rebuild();
            }
        }
    }

    private static final TrackedStringList TRACKED_DROP_ITEMS = new TrackedStringList();
    public static ArrayList<String> canDropItem = TRACKED_DROP_ITEMS;
    public static ArrayList<Predicate<Player>> canDrop = new ArrayList<>();

    public static boolean isDroppableItemId(String itemId) {
        if (itemId == null) {
            return false;
        }
        return canDropItem == TRACKED_DROP_ITEMS ? TRACKED_DROP_ITEMS.containsFast(itemId) : canDropItem.contains(itemId);
    }

    public static boolean canPlayerDrop(Player player) {
        if (player == null) {
            return false;
        }
        ArrayList<Predicate<Player>> rules = canDrop;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<Player> p = rules.get(i);
            if (p != null && p.test(player)) {
                return true;
            }
        }
        return false;
    }
}

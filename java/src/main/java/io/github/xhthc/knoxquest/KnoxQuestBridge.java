package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import io.github.xhthc.knoxquest.core.PackLoader;
import io.github.xhthc.knoxquest.core.ClientPrefs;
import io.github.xhthc.knoxquest.runtime.ModPathResolver;
import io.github.xhthc.knoxquest.runtime.ItemLookup;
import io.github.xhthc.knoxquest.editor.MiniJsonWriter;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import zombie.characters.IsoPlayer;
import me.zed_0xff.zombie_buddy.Exposer;

/**
 * Queue immutable strings only. Lua tables and game objects stay on the MainThread.
 * Resides in exact {@code javaPkgName} because ZombieBuddy 2.3.4 {@code @LuaClass} skips subpackages.
 */
@Exposer.LuaClass
public final class KnoxQuestBridge {
    private static final AtomicBoolean LOGGED_PACK_FOLDERS = new AtomicBoolean();
    private KnoxQuestBridge() {
    }

    public static boolean isOverlayOpen() {
        return KnoxQuestOverlay.isOpen();
    }

    public static void requestClose() {
        KnoxQuestOverlay.setOpen(false);
    }

    public static void requestToggle() {
        KnoxQuestOverlay.toggleOpen();
    }

    public static boolean pauseInSingleplayer() { return KnoxQuestOverlay.pauseBook; }
    public static String installedRevision() { return Long.toString(KnoxQuestOverlay.STORE.installedRevision()); }
    public static boolean suppressAllAutoclaim() {
        Boolean cached = KnoxQuestOverlay.STORE.suppressAutoclaimState();
        if (cached != null) return cached;
        try {
            boolean loaded = ClientPrefs.load(java.nio.file.Path.of(zombie.ZomboidFileSystem.instance.getCacheDir(),"KnoxQuest","prefs.json")).suppressAllAutoclaim;
            KnoxQuestOverlay.STORE.suppressAutoclaim(loaded);
            return loaded;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }
    public static String pollIntent() {
        String intent=KnoxQuestOverlay.STORE.poll();
        if (intent!=null && intent.startsWith("local_editor_")) {
            try {
                var player=IsoPlayer.getInstance();
                if (player!=null && !player.isDead()) editorRead(intent,player);
                else receive("editor_result","Local player data unavailable");
            } catch (RuntimeException | LinkageError unavailable) { receive("editor_result","Local player data unavailable"); }
            return null;
        }
        if (intent==null || !intent.startsWith("local_chat:")) return intent;
        try {
            zombie.chat.ChatManager.getInstance().showInfoMessage("KnoxQuest",intent.substring(11).replace('<',' ').replace('>',' '));
        } catch (RuntimeException | LinkageError unavailable) { System.err.println("[KnoxQuest] Chat unavailable"); }
        return null;
    }
    private static void editorRead(String intent,IsoPlayer player) {
        switch (intent) {
            case "local_editor_catalog:" -> {
                var items=new TreeMap<String,String>();
                for (var item:zombie.scripting.ScriptManager.instance.getAllItems()) {
                    String type=item.getFullName();
                    if (type!=null && !type.isBlank()) items.put(type,Objects.requireNonNullElse(item.getDisplayName(),type));
                }
                var perks=new TreeSet<String>();
                for (var perk:zombie.characters.skills.PerkFactory.PerkList) if (perk.getParent()!=null) perks.add(perk.getId());
                receive("editor_catalog",MiniJsonWriter.write(Map.of("items",items,"perks",List.copyOf(perks))));
            }
            case "local_editor_here:" -> receive("editor_here",(int)player.getX()+":"+(int)player.getY()+":"+(int)player.getZ());
            case "local_editor_inventory:" -> {
                var items=new TreeMap<String,String>();
                var queue=new ArrayDeque<zombie.inventory.ItemContainer>();
                var seen=new HashSet<zombie.inventory.ItemContainer>();
                queue.add(player.getInventory());
                while (!queue.isEmpty()) {
                    var container=queue.remove();
                    if (!seen.add(container)) continue;
                    for (var item:container.getItems()) {
                        String type=item.getFullType();
                        items.putIfAbsent(type,Objects.requireNonNullElse(item.getDisplayName(),type));
                        if (item instanceof zombie.inventory.types.InventoryContainer bag && bag.getInventory()!=null) queue.add(bag.getInventory());
                    }
                }
                receive("editor_inventory",MiniJsonWriter.write(items));
            }
        }
    }
    public static String packFolders() {
        try {
            var snap = ModPathResolver.refreshSnapshot();
            return PackLoader.folderHints(snap.modRoot(), snap.roots());
        } catch (java.io.IOException | RuntimeException unavailable) {
            if (LOGGED_PACK_FOLDERS.compareAndSet(false, true)) {
                System.err.println("[KnoxQuest] Failed to collect pack folder hints: " + unavailable);
            }
            return "";
        }
    }
    public static void receive(String command, String data) {
        if ("reward_delivered".equals(command)) KnoxQuestOverlay.warmReceiptNames(data);
        KnoxQuestOverlay.STORE.receive(command,data);
    }
    public static String pollLoot() { return ItemLookup.current.poll(); }
    public static void receiveLoot(String id,String data) { ItemLookup.current.receive(id,data); }
    public static void disconnect() {
        ItemLookup.current=new ItemLookup();
        KnoxQuestOverlay.clearTextures();
        KnoxQuestOverlay.STORE.disconnect();
    }
}

package io.github.xhthc.knoxquest.runtime;

import zombie.core.textures.Texture;
import zombie.scripting.ScriptManager;
import zombie.scripting.objects.Item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lazy, fail-closed item icon texture cache mapping PZ item IDs (e.g. {@code Base.Hammer})
 * to OpenGL texture IDs and atlas UVs for {@code ImDrawList.addImage}.
 */
public final class ItemTextureCache {
    public static final class IconTex {
        public final int texId;
        public final float u0;
        public final float v0;
        public final float u1;
        public final float v1;
        public final float aspect;

        public IconTex(int texId, float u0, float v0, float u1, float v1, float aspect) {
            this.texId = texId;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.aspect = aspect;
        }
    }

    private final Map<String, Long> retryAfter = new ConcurrentHashMap<>();
    private final Map<String, IconTex> cache = new ConcurrentHashMap<>();
    private final Map<String,String> names = new ConcurrentHashMap<>();

    public String name(String itemId) {
        String value=names.get(itemId);
        if (value==null) value=ItemLookup.current.name("ITEM",itemId);
        return value.equals(itemId)?RecipeIndex.LootSpotInfo.humanize(itemId.substring(itemId.lastIndexOf('.')+1)):value;
    }

    /** A chat receipt is sent once and cannot wait for the next UI poll. */
    public String receiptName(String itemId) {
        try {
            names.computeIfAbsent(itemId,id -> {
                Item item=ScriptManager.instance.FindItem(id);
                String value=item==null?null:item.getDisplayName();
                return value==null || value.isBlank()?null:value;
            });
        } catch (Throwable unavailable) { /* Fall back to the same short name as the inspector. */ }
        return name(itemId);
    }

    public void clear() {
        cache.clear();
        names.clear();
        retryAfter.clear();
    }

    /**
     * Returns a valid {@link IconTex} with {@code texId > 0}, or {@code null} if unavailable.
     */
    public IconTex get(String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return null;
        }
        IconTex cached = cache.get(itemId);
        if (cached != null) {
            return cached;
        }
        long now = System.nanoTime();
        Long retry = retryAfter.get(itemId);
        if (retry != null && now - retry < 0) return null;
        IconTex resolved = resolve(itemId);
        if (resolved == null) retryAfter.put(itemId, now + 750_000_000L);
        else {
            retryAfter.remove(itemId);
            cache.put(itemId, resolved);
        }
        return resolved;
    }

    private IconTex resolve(String itemId) {
        try {
            Texture tex = null;
            if (ScriptManager.instance != null) {
                Item item = ScriptManager.instance.FindItem(itemId);
                if (item != null) {
                    String name = item.getDisplayName();
                    if (name != null && !name.isBlank()) names.put(itemId,name);
                    tex = item.getNormalTexture();
                    if (tex == null) {
                        String icon = item.getIcon();
                        if (icon != null && !icon.isEmpty()) {
                            tex = Texture.getSharedTexture("Item_" + icon);
                        }
                    }
                }
            }
            if (tex == null) {
                int dot = itemId.lastIndexOf('.');
                String shortName = dot >= 0 ? itemId.substring(dot + 1) : itemId;
                tex = Texture.getSharedTexture("Item_" + shortName);
            }
            if (tex != null && tex.isReady() && tex.getID() > 0) {
                // UVs cover the trimmed sprite. Original dimensions and offsets would restore transparent padding.
                int width=tex.getWidth(),height=tex.getHeight();
                if (width>0 && height>0) return new IconTex(tex.getID(),tex.getXStart(),tex.getYStart(),tex.getXEnd(),tex.getYEnd(),(float)width/height);
            }
        } catch (Throwable ignored) {
            // Fail closed: render '?' placeholder instead of crashing UI.
        }
        return null;
    }
}

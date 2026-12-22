package corvid.gui;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Each module's icon in the mod menu: a Minecraft item that fits what it does. */
final class Icons {
    private static final Map<String, String> ITEMS = new HashMap<String, String>();
    private static final Map<String, ItemStack> STACKS = new HashMap<String, ItemStack>();

    static {
        String[] pairs = {
            "backgroundfps", "redstone_torch", "outline", "glass", "bossbar", "nether_star", "cape", "banner:1",
            "chat", "writable_book", "chatanimations", "feather", "chatcopy", "paper", "chatfilter", "hopper",
            "mentions", "name_tag", "timestamps", "clock", "chattoggle", "iron_door", "cleanscreen", "glass_pane",
            "compactchat", "book", "crosshair", "arrow", "damagetint", "fermented_spider_eye", 
            "discord", "noteblock", "durability", "anvil", "durabilitywarn", "iron_pickaxe", "fog", "web", "skinlayers", "leather_chestplate",
            "foodtooltip", "bread", "friends", "cake", "fullbright", "glowstone", "dynamiclights", "torch", "hdfont", "sign",
            "particles", "blaze_powder", "hitsounds", "jukebox", 
            "menublur", "ice", "backgroundblur", "packed_ice", "motionblur", "sugar", "nickhider", "name_tag",
            "oldanimations", "golden_sword", "ownnametag", "armor_stand", "reconnect", "ender_pearl",
            "roundedchat", "slime_ball", "scoreboard", "item_frame", "sharecoords", "map",
            "soundfilter", "record_cat", "staticfov", "fishing_rod", "tablist", "bookshelf", "time",
            "yellow_flower", "tnttimer", "tnt", "togglesprint", "leather_boots", "waypoints", "beacon",
            "zoom", "ender_eye", "armor", "diamond_chestplate", 
            "clock", "clock", "combo", "diamond_sword", "compass", "compass", "coords", "map",
            "cps", "lever", "customtext", "sign", "day", "bed", "fps",
            "redstone_lamp", "inventory", "chest",
            "items", "chest_minecart", "keystrokes", "tripwire_hook", "memory", "redstone",
            "pack", "painting", "ping", "repeater", "players", "skull:3", "potions", "potion:8193", "reach",
            "stick", "saturation", "cooked_beef", "server", "nether_star", "session", "experience_bottle",
            "speed", "sugar", "stopwatch", "clock", "hud", "item_frame", "theme", "dye:5", "autogg", "emerald",
            "autotext", "sign", "chunkborders", "iron_bars", "cooldowns", "ender_pearl", "shinypots", "potion:8193", "glintcolour", "enchanted_book", "itemsize", "iron_sword", "killeffects", "skull:1", "pickups", "hopper", "nametags", "name_tag", "mousestrokes", "lead", "invites", "name_tag",
        };
        for (int i = 0; i < pairs.length; i += 2) {
            ITEMS.put(pairs[i], pairs[i + 1]);
        }
        String[] categories = {"All", "nether_star", "HUD", "item_frame", "PvP", "diamond_sword", "Visual", "ender_eye", "Chat", "writable_book",
            "Utility", "redstone"};
        for (int i = 0; i < categories.length; i += 2) {
            ITEMS.put("+" + categories[i], categories[i + 1]);
        }
        ITEMS.put("+settings", "comparator");
        ITEMS.put("+disable", "barrier");
    }

    /** Not modules: the HUD editor's settings and switch-off buttons. */
    static final String SETTINGS = "+settings", DISABLE = "+disable";

    private Icons() {
    }

    private static ItemStack stack(String module) {
        if (STACKS.containsKey(module)) {
            return STACKS.get(module);
        }
        String spec = ITEMS.containsKey(module) ? ITEMS.get(module) : "paper";
        String[] parts = spec.split(":");
        Item item = Item.getByNameOrId("minecraft:" + parts[0]);
        ItemStack stack = item == null ? null : new ItemStack(item, 1, parts.length > 1 ? Integer.parseInt(parts[1]) : 0);
        STACKS.put(module, stack);
        return stack;
    }

    /** The icon centred on cx, cy, size pixels wide. */
    static void draw(String module, int cx, int cy, int size) {
        ItemStack stack = stack(module);
        if (stack == null) {
            return;
        }
        float scale = size / 16f;
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx - size / 2f, cy - size / 2f, 0);
        GlStateManager.scale(scale, scale, 1);
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        Minecraft.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
        GlStateManager.disableDepth();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        GlStateManager.enableBlend();
    }
}

package corvid.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import corvid.HudModule;
import corvid.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;

/** "+3 Iron Ingot" for a few seconds when items come into your inventory, the same item adding up. */
public final class PickupHud extends HudModule {
    private final Setting seconds = add(Setting.number("seconds", "Shown for (seconds)", 3, 1, 10, 0.5));
    private final Setting lines = add(Setting.number("lines", "At most", 5, 1, 10, 1));
    private final List<Pickup> shown = new ArrayList<>();
    private Map<String, Integer> counts;
    private Object player;
    private int settle;
    /** Self-test: pickups seen. */
    public static int seen;

    private static final class Pickup {
        final String key;
        final ItemStack stack;
        int count;
        long time;

        Pickup(String key, ItemStack stack, int count) {
            this.key = key;
            this.stack = stack;
            this.count = count;
            this.time = System.currentTimeMillis();
        }
    }

    public PickupHud() {
        super("pickups", "Item Pickups", "\"+3 Iron Ingot\" when items come into your inventory", false, 0.5f, 0.66f);
    }

    private static String key(ItemStack stack) {
        return net.minecraft.item.Item.getIdFromItem(stack.getItem()) + ":" + stack.getMetadata();
    }

    @Override
    public void tick() {
        if (mc.thePlayer == null || mc.playerController.isInCreativeMode()) {
            counts = null;
            player = mc.thePlayer;
            return;
        }
        // A new player (another world or server, a respawn) is empty until the server sends the inventory: not pickups.
        if (mc.thePlayer != player) {
            player = mc.thePlayer;
            settle = 20;
        }
        if (settle > 0) {
            settle--;
            counts = null;
        }
        Map<String, Integer> now = new HashMap<>();
        Map<String, ItemStack> stacks = new HashMap<>();
        List<ItemStack> all = new ArrayList<>(java.util.Arrays.asList(mc.thePlayer.inventory.mainInventory));
        all.addAll(java.util.Arrays.asList(mc.thePlayer.inventory.armorInventory));
        all.add(mc.thePlayer.inventory.getItemStack());
        for (ItemStack stack : all) {
            if (stack != null) {
                now.merge(key(stack), stack.stackSize, Integer::sum);
                stacks.putIfAbsent(key(stack), stack);
            }
        }
        if (counts != null) {
            for (Map.Entry<String, Integer> e : now.entrySet()) {
                int more = e.getValue() - counts.getOrDefault(e.getKey(), 0);
                if (more > 0) {
                    add(e.getKey(), stacks.get(e.getKey()), more);
                }
            }
        }
        counts = now;
        long cutoff = System.currentTimeMillis() - (long) (seconds.get() * 1000);
        shown.removeIf(p -> p.time < cutoff);
    }

    /** An item that came in: added to its line if it is still shown. */
    public void add(String key, ItemStack stack, int count) {
        seen++;
        for (Pickup p : shown) {
            if (p.key.equals(key)) {
                p.count += count;
                p.time = System.currentTimeMillis();
                return;
            }
        }
        shown.add(0, new Pickup(key, stack.copy(), count));
        while (shown.size() > lines.get()) {
            shown.remove(shown.size() - 1);
        }
    }

    private List<Pickup> lines(boolean editing) {
        if (editing && shown.isEmpty()) {
            List<Pickup> sample = new ArrayList<>();
            sample.add(new Pickup("", new ItemStack(net.minecraft.init.Items.iron_ingot), 3));
            sample.add(new Pickup("", new ItemStack(net.minecraft.init.Items.ender_pearl), 1));
            return sample;
        }
        return shown;
    }

    private static String label(Pickup p) {
        return "+" + p.count + " " + p.stack.getDisplayName();
    }

    @Override
    public boolean visible() {
        return !shown.isEmpty();
    }

    @Override
    public int width() {
        int w = 40;
        for (Pickup p : lines(true)) {
            w = Math.max(w, 18 + mc.fontRendererObj.getStringWidth(label(p)));
        }
        return w + (hasBackground() ? 6 : 0);
    }

    @Override
    public int height() {
        return Math.max(1, lines(true).size()) * 16 + (hasBackground() ? 4 : 0);
    }

    @Override
    public void draw(boolean editing) {
        List<Pickup> list = lines(editing);
        if (list.isEmpty()) {
            return;
        }
        if (hasBackground()) {
            background(width(), height());
        }
        int pad = hasBackground() ? 3 : 0;
        long now = System.currentTimeMillis();
        double life = seconds.get() * 1000;
        for (int i = 0; i < list.size(); i++) {
            Pickup p = list.get(i);
            int y = pad + i * 16;
            float left = editing ? 1 : (float) Math.max(0, Math.min(1, (life - (now - p.time)) / 400));
            GlStateManager.pushMatrix();
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(p.stack, pad, y);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            GlStateManager.enableBlend();
            int alpha = Math.max(8, Math.round(255 * left));
            text(label(p), pad + 18, y + 4, corvid.Render.withAlpha(textColor(), alpha));
        }
        GlStateManager.enableDepth();
    }
}

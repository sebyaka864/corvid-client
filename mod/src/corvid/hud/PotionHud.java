package corvid.hud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import corvid.HudModule;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

public final class PotionHud extends HudModule {
    private static final ResourceLocation INVENTORY = new ResourceLocation("textures/gui/container/inventory.png");
    private final Setting icons = add(Setting.bool("icons", "Icons", true));
    private final Setting blink = add(Setting.bool("blink", "Blink in the last 10 seconds", true));
    private final Gui gui = new Gui();

    public PotionHud() {
        super("potions", "Potion Effects", "Active effects, their level and time left", true, 0.0f, 0.75f);
    }

    private List<PotionEffect> effects(boolean editing) {
        List<PotionEffect> list = new ArrayList<PotionEffect>();
        if (mc.thePlayer != null) {
            Collection<PotionEffect> active = mc.thePlayer.getActivePotionEffects();
            list.addAll(active);
        }
        if (list.isEmpty() && editing) {
            list.add(new PotionEffect(Potion.moveSpeed.id, 20 * 95, 1));
            list.add(new PotionEffect(Potion.fireResistance.id, 20 * 300, 0));
        }
        return list;
    }

    @Override
    public boolean visible() {
        return !effects(false).isEmpty();
    }

    private static String name(PotionEffect effect) {
        String name = I18n.format(Potion.potionTypes[effect.getPotionID()].getName());
        int level = effect.getAmplifier();
        return level > 0 && level < 4 ? name + " " + I18n.format("enchantment.level." + (level + 1)) : level >= 4 ? name + " " + (level + 1) : name;
    }

    private int iconSpace() {
        return icons.on() ? 20 : 0;
    }

    @Override
    public int width() {
        int w = 60;
        for (PotionEffect effect : effects(true)) {
            w = Math.max(w, Math.max(mc.fontRendererObj.getStringWidth(name(effect)),
                    mc.fontRendererObj.getStringWidth(Potion.getDurationString(effect))));
        }
        return w + iconSpace() + (hasBackground() ? 6 : 0);
    }

    @Override
    public int height() {
        return Math.max(1, effects(true).size()) * 22;
    }

    @Override
    public void draw(boolean editing) {
        List<PotionEffect> effects = effects(editing);
        if (effects.isEmpty()) {
            return;
        }
        background(width(), height());
        int y = 2;
        int pad = hasBackground() ? 3 : 0;
        for (PotionEffect effect : effects) {
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (icons.on() && potion.hasStatusIcon()) {
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.enableBlend();
                mc.getTextureManager().bindTexture(INVENTORY);
                int index = potion.getStatusIconIndex();
                gui.drawTexturedModalRect(pad, y, index % 8 * 18, 198 + index / 8 * 18, 18, 18);
            }
            boolean ending = effect.getDuration() < 200;
            boolean hide = blink.on() && ending && effect.getDuration() / 10 % 2 == 0;
            int x = pad + iconSpace();
            text(name(effect), x, y, potion.isBadEffect() ? 0xFFFF5555 : textColor());
            if (!hide) {
                text(Potion.getDurationString(effect), x, y + 10, ending ? 0xFFFF5555 : 0xFFAAAAAA);
            }
            y += 22;
        }
    }
}

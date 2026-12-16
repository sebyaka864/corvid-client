package corvid.hud;

import java.util.List;

import corvid.TextHud;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;

public final class PackHud extends TextHud {
    private ResourceLocation defaultIcon;

    public PackHud() {
        super("pack", "Pack Display", "The resource pack you use, with its icon", false, 1.0f, 1.0f);
    }

    @Override
    protected String text(boolean editing) {
        List<ResourcePackRepository.Entry> packs = mc.getResourcePackRepository().getRepositoryEntries();
        if (packs.isEmpty()) {
            return "Default";
        }
        String name = packs.get(0).getResourcePackName().replaceAll("\\.zip$", "").replaceAll("\u00a7.", "");
        return name + (packs.size() > 1 ? " +" + (packs.size() - 1) : "");
    }

    private int icon() {
        return height() - (hasBackground() ? 4 : 0);
    }

    @Override
    public int width() {
        return super.width() + icon() + 3;
    }

    @Override
    public void draw(boolean editing) {
        List<Part> parts = shown(editing);
        if (parts == null) {
            return;
        }
        int pad = hasBackground() ? 2 : 0, size = icon();
        if (hasBackground()) {
            background(width(), height());
        }
        bindIcon();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        Gui.drawModalRectWithCustomSizedTexture(pad + (hasBackground() ? 1 : 0), pad, 0, 0, size, size, size, size);
        float x = pad + size + 3 + (hasBackground() ? 1 : 0);
        for (Part p : parts) {
            text(p.text, x, hasBackground() ? 4 : 0, p.color);
            x += mc.fontRendererObj.getStringWidth(p.text);
        }
    }

    private void bindIcon() {
        List<ResourcePackRepository.Entry> packs = mc.getResourcePackRepository().getRepositoryEntries();
        if (!packs.isEmpty()) {
            packs.get(0).bindTexturePackIcon(mc.getTextureManager());
            return;
        }
        if (defaultIcon == null) {
            try {
                defaultIcon = mc.getTextureManager().getDynamicTextureLocation("corvid_pack_icon",
                        new DynamicTexture(mc.getResourcePackRepository().rprDefaultResourcePack.getPackImage()));
            } catch (java.io.IOException e) {
                defaultIcon = new ResourceLocation("textures/misc/unknown_pack.png");
            }
        }
        mc.getTextureManager().bindTexture(defaultIcon);
    }
}

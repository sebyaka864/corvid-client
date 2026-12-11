package corvid.hud;

import java.util.List;

import corvid.TextHud;
import net.minecraft.client.resources.ResourcePackRepository;

public final class PackHud extends TextHud {
    public PackHud() {
        super("pack", "Pack Display", "The resource pack you use", false, 1.0f, 1.0f);
    }

    @Override
    protected String text(boolean editing) {
        List<ResourcePackRepository.Entry> packs = mc.getResourcePackRepository().getRepositoryEntries();
        if (packs.isEmpty()) {
            return "Pack: Default";
        }
        String name = packs.get(0).getResourcePackName().replaceAll("\\.zip$", "").replaceAll("§.", "");
        return "Pack: " + name + (packs.size() > 1 ? " +" + (packs.size() - 1) : "");
    }
}

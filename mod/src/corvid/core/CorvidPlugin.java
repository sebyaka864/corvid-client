package corvid.core;

import java.util.Map;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

/** Loads ScreenTransformer; the mod itself (corvid.CorvidMod) is found in the same jar as usual. */
@IFMLLoadingPlugin.Name("Corvid")
@IFMLLoadingPlugin.MCVersion("1.8.9")
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions("corvid.core.")
public class CorvidPlugin implements IFMLLoadingPlugin {
    @Override
    public String[] getASMTransformerClass() {
        return Boolean.getBoolean("corvid.glcount") ? new String[] {"corvid.core.ScreenTransformer", "corvid.core.GlCountTransformer"}
                : new String[] {"corvid.core.ScreenTransformer"};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}

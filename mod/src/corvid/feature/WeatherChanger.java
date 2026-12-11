package corvid.feature;

import corvid.Module;
import corvid.Setting;

/** Rain and thunder on your screen only; the server's weather is unchanged. */
public final class WeatherChanger extends Module {
    private final Setting weather = add(Setting.choice("weather", "Weather", 0, "Clear", "Rain", "Thunder"));

    public WeatherChanger() {
        super("weather", "Weather Changer", "Clear skies (or rain) on your screen", false);
    }

    @Override
    protected void onDisable() {
        if (mc.theWorld != null) {
            mc.theWorld.setRainStrength(mc.theWorld.getWorldInfo().isRaining() ? 1 : 0);
            mc.theWorld.setThunderStrength(mc.theWorld.getWorldInfo().isThundering() ? 1 : 0);
        }
    }

    public void apply() {
        if (mc.theWorld != null) {
            mc.theWorld.setRainStrength(weather.index() == 0 ? 0 : 1);
            mc.theWorld.setThunderStrength(weather.index() == 2 ? 1 : 0);
        }
    }
}

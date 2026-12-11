package corvid.hud;

import corvid.HudModule;
import corvid.Modules;
import corvid.Setting;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.MathHelper;

public final class CompassHud extends HudModule {
    private static final String[] MARKS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private static final int WIDTH = 140;
    private final Setting degrees = add(Setting.bool("degrees", "Degrees", true));

    public CompassHud() {
        super("compass", "Compass", "A compass strip showing where you face", false, 0.5f, 0.0f);
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return degrees.on() ? 24 : 14;
    }

    @Override
    public void draw(boolean editing) {
        float yaw = mc.thePlayer == null ? 0 : mc.thePlayer.rotationYaw;
        float heading = ((yaw + 180) % 360 + 360) % 360;
        if (Modules.style.background.on()) {
            Gui.drawRect(0, 0, WIDTH, 14, Modules.style.backgroundColor());
        }
        float perDegree = 1.4f;
        for (int i = 0; i < 24; i++) {
            float deg = i * 15;
            float diff = MathHelper.wrapAngleTo180_float(deg - heading);
            float x = WIDTH / 2f + diff * perDegree;
            if (x < 4 || x > WIDTH - 4) {
                continue;
            }
            if (i % 3 == 0) {
                String mark = MARKS[i / 3];
                int color = mark.equals("N") ? 0xFFFF5555 : Modules.style.color.color();
                Modules.style.text(mark, x - mc.fontRendererObj.getStringWidth(mark) / 2f, 3, color);
            } else {
                Gui.drawRect((int) x, 5, (int) x + 1, 9, 0x90FFFFFF);
            }
        }
        Gui.drawRect(WIDTH / 2, 0, WIDTH / 2 + 1, 2, Modules.theme.accent());
        Gui.drawRect(WIDTH / 2, 12, WIDTH / 2 + 1, 14, Modules.theme.accent());
        if (degrees.on()) {
            String d = Math.round(heading) % 360 + "°";
            Modules.style.text(d, WIDTH / 2f - mc.fontRendererObj.getStringWidth(d) / 2f, 15, Modules.style.color.color());
        }
    }
}

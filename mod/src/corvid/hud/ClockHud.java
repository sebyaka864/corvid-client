package corvid.hud;

import java.text.SimpleDateFormat;
import java.util.Date;

import corvid.Setting;
import corvid.TextHud;

public final class ClockHud extends TextHud {
    private final Setting twelve = add(Setting.bool("twelve", "12-hour clock", false));
    private final SimpleDateFormat h24 = new SimpleDateFormat("HH:mm"), h12 = new SimpleDateFormat("h:mm a");

    public ClockHud() {
        super("clock", "Clock", "The time on your computer", false, 1.0f, 0.0f);
    }

    @Override
    protected String text(boolean editing) {
        return (twelve.on() ? h12 : h24).format(new Date());
    }
}

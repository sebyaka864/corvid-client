package corvid.feature;

import corvid.Module;
import corvid.Setting;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

/** A sound when you hit a player or mob, so you hear every landed hit. */
public final class HitSounds extends Module {
    private static final String[] SOUNDS = {"random.orb", "note.hat", "note.pling", "random.click", "random.successful_hit"};
    private final Setting sound = add(Setting.choice("sound", "Sound", 0, "Ding", "Tick", "Pling", "Click", "Arrow hit"));
    private final Setting pitch = add(Setting.number("pitch", "Pitch", 1, 0.5, 2, 0.1));

    public HitSounds() {
        super("hitsounds", "Hit Sounds", "A sound for every hit you land", false);
        category = "PvP";
    }

    public void hit() {
        mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation(SOUNDS[sound.index()]),
                (float) pitch.get()));
    }
}

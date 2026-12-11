package corvid.feature;

import corvid.Module;

/** Achievement pop-ups in the top right corner are dismissed right away. */
public final class HideAchievements extends Module {
    public HideAchievements() {
        super("hideachievements", "Hide Achievements", "No achievement pop-ups in the corner", false);
        category = "Visual";
    }

    @Override
    public void tick() {
        mc.guiAchievement.clearAchievements();
    }
}

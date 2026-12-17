package corvid.feature;

import corvid.Module;

/**
 * OptiFine's cape editor, which was the "OptiFine Cape..." button in Skin Customization: switching this on opens it
 * (it signs in to optifine.net with your Minecraft account in the browser), then the switch goes back off.
 */
public final class OptiFineCape extends Module {
    private static final String SCREEN = "net.optifine.gui.GuiScreenCapeOF";

    public OptiFineCape() {
        super("optifinecape", "OptiFine Cape", "Opens OptiFine's cape editor", false);
        category = "Visual";
        try {
            Class.forName(SCREEN, false, OptiFineCape.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            listed = false;
        }
    }

    @Override
    protected void onEnable() {
        try {
            mc.displayGuiScreen((net.minecraft.client.gui.GuiScreen) Class.forName(SCREEN)
                    .getConstructor(net.minecraft.client.gui.GuiScreen.class).newInstance(mc.currentScreen));
        } catch (ReflectiveOperationException | LinkageError e) {
            corvid.Toasts.show("OptiFine Cape", "Needs OptiFine");
        }
        setEnabled(false);
    }

    /** Skin Customization: OptiFine's button gives way to this module. */
    public static void skinScreen(java.util.List<net.minecraft.client.gui.GuiButton> buttons) {
        String label = net.minecraft.client.resources.I18n.format("of.options.skinCustomisation.ofCape").replace("...", "").trim();
        java.util.Iterator<net.minecraft.client.gui.GuiButton> it = buttons.iterator();
        while (it.hasNext()) {
            String text = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(it.next().displayString);
            if (text != null && (text.startsWith(label) || text.contains("OptiFine Cape"))) {
                it.remove();
            }
        }
    }
}

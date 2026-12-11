package corvid.feature;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.File;

import javax.imageio.ImageIO;

import corvid.Module;
import net.minecraft.event.ClickEvent;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

/** F2 also puts the screenshot on the clipboard, ready to paste in Discord. */
public final class ScreenshotClipboard extends Module {
    public static volatile String lastCopied;

    public ScreenshotClipboard() {
        super("clipboard", "Screenshot to Clipboard", "F2 copies the screenshot, ready to paste", false);
    }

    /** "Saved screenshot as <file>": the file is in the message's click event; it may still be being written. */
    public void chat(IChatComponent message) {
        if (!(message instanceof ChatComponentTranslation)
                || !"screenshot.success".equals(((ChatComponentTranslation) message).getKey())) {
            return;
        }
        Object[] args = ((ChatComponentTranslation) message).getFormatArgs();
        if (args.length == 0 || !(args[0] instanceof IChatComponent)) {
            return;
        }
        ClickEvent click = ((IChatComponent) args[0]).getChatStyle().getChatClickEvent();
        if (click == null || click.getAction() != ClickEvent.Action.OPEN_FILE) {
            return;
        }
        final File file = new File(click.getValue());
        Thread copy = new Thread(new Runnable() {
            @Override
            public void run() {
                copy(file);
            }
        }, "corvid screenshot copy");
        copy.setDaemon(true);
        copy.start();
    }

    static void copy(File file) {
        try {
            long size = -1;
            for (int i = 0; i < 50 && (!file.isFile() || file.length() != size || size <= 0); i++) {
                size = file.length();
                Thread.sleep(100);
            }
            final Image image = ImageIO.read(file);
            if (image == null) {
                return;
            }
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Transferable() {
                @Override
                public DataFlavor[] getTransferDataFlavors() {
                    return new DataFlavor[] {DataFlavor.imageFlavor};
                }

                @Override
                public boolean isDataFlavorSupported(DataFlavor flavor) {
                    return DataFlavor.imageFlavor.equals(flavor);
                }

                @Override
                public Object getTransferData(DataFlavor flavor) {
                    return image;
                }
            }, null);
            lastCopied = file.getName();
            corvid.Toasts.show("Screenshot copied", "Ready to paste: " + file.getName());
        } catch (Exception | Error e) {
            System.out.println("[corvid] screenshot not copied: " + e);
        }
    }
}

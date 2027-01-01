package org.lwjgl;

import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.Display;

/** The clipboard's text on macOS, where Java's own windows cannot run beside the game's: through the game's window. */
public final class MacClipboard extends Clipboard {
    private static final MacClipboard CLIPBOARD = new MacClipboard();

    private MacClipboard() {
        super("System");
    }

    /** In place of Toolkit.getSystemClipboard (the agent's MethodRedirects). */
    public static Clipboard of(Toolkit toolkit) {
        return CLIPBOARD;
    }

    @Override
    public Transferable getContents(Object requestor) {
        String text = Sys.getClipboard();
        return text == null ? null : new StringSelection(text);
    }

    @Override
    public void setContents(Transferable contents, ClipboardOwner owner) {
        try {
            GLFW.glfwSetClipboardString(Display.getHandle(), (String) contents.getTransferData(DataFlavor.stringFlavor));
        } catch (UnsupportedFlavorException | IOException e) {
            throw new IllegalStateException("only text can be copied", e);
        }
    }
}

import com.google.common.collect.ListMultimap;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import javax.vecmath.Matrix4f;
import net.minecraftforge.client.model.TRSRTransformation;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.IEventListener;
import net.minecraftforge.fml.common.eventhandler.ListenerList;
import net.minecraftforge.fml.common.patcher.ClassPatchManager;
import net.minecraftforge.fml.relauncher.FMLRelaunchLog;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Run by build-forge.ps1 on the jar it built: the patches that can be checked without the game. */
public class ForgeCheck {
    public static void main(String[] args) throws Exception {
        ListenerList.resize(1);
        ListenerList parent = new ListenerList(), child = new ListenerList(parent), grandchild = new ListenerList(child);
        IEventListener late = new IEventListener() {
            public void invoke(Event event) {
            }
        };
        check(grandchild.getListeners(0).length == 0, "no listeners yet");
        parent.register(0, EventPriority.NORMAL, late);
        // The parent's own event is posted first: its children must still notice.
        check(Arrays.asList(parent.getListeners(0)).contains(late), "parent event");
        check(Arrays.asList(child.getListeners(0)).contains(late), "child event, late listener");
        check(Arrays.asList(grandchild.getListeners(0)).contains(late), "grandchild event, late listener");
        parent.unregister(0, late);
        check(parent.getListeners(0).length == 0 && grandchild.getListeners(0).length == 0, "unregistered");

        Matrix4f m = new Matrix4f(1, 2, 3, 4, 0, 1, 5, 6, 0, 0, 2, 7, 0, 0, 0, 1), to = new Matrix4f(), back = new Matrix4f();
        to.setIdentity();
        back.setIdentity();
        to.m03 = to.m13 = to.m23 = -.5f;
        back.m03 = back.m13 = back.m23 = .5f;
        Matrix4f expected = new Matrix4f();
        expected.mul(to, m);
        expected.mul(back);
        TRSRTransformation t = new TRSRTransformation(m);
        for (int i = 0; i < 2; i++) {
            Matrix4f got = TRSRTransformation.blockCornerToCenter(t).getMatrix();
            check(got.equals(expected), "item transform " + i);
            got.setZero(); // a caller changing its copy must not change the kept one
        }
        // tools/PlainPatches.java's file, read as at the start of the game.
        Field side = FMLRelaunchLog.class.getDeclaredField("side");
        side.setAccessible(true);
        side.set(null, Side.CLIENT);
        ClassPatchManager patches = ClassPatchManager.INSTANCE;
        Method plain = ClassPatchManager.class.getDeclaredMethod("setupPlain", Side.class);
        plain.setAccessible(true);
        check((Boolean) plain.invoke(patches, Side.CLIENT), "plain patches");
        Field read = ClassPatchManager.class.getDeclaredField("patches");
        read.setAccessible(true);
        check(((ListMultimap<?, ?>) read.get(patches)).size() > 800, "all plain patches");
        check(!(Boolean) plain.invoke(patches, Side.SERVER), "the server uses the packed ones");
        // What an old Mixin does to Forge's logger: its appender comes and goes, and Forge's own lines must still be written.
        for (String file : new String[] {"log4j2.xml", "log4j2_server.xml"}) {
            LoggerContext context = new LoggerContext(file, null, ForgeCheck.class.getResource("/" + file).toURI());
            context.start();
            int[] lines = {0};
            AbstractAppender root = counter("Root", lines), watcher = counter("Watcher", new int[1]);
            context.getConfiguration().getRootLogger().addAppender(root, Level.ALL, null);
            Logger fml = context.getLogger("FML");
            fml.addAppender(watcher);
            fml.removeAppender(watcher);
            fml.error("after Mixin");
            check(lines[0] == 1, "Forge's log after Mixin, " + file);
        }
        System.out.println("RESULT forge PASS");
    }

    private static AbstractAppender counter(String name, int[] lines) {
        AbstractAppender appender = new AbstractAppender(name, null, null, true, Property.EMPTY_ARRAY) {
            public void append(LogEvent event) {
                lines[0]++;
            }
        };
        appender.start();
        return appender;
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}

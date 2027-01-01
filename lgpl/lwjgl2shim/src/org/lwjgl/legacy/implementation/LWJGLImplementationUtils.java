package org.lwjgl.legacy.implementation;

import org.lwjgl.legacy.implementation.glfw.GLFWKeyboardImplementation;
import org.lwjgl.legacy.implementation.glfw.GLFWMouseImplementation;
import org.lwjgl.legacy.implementation.input.CombinedInputImplementation;
import org.lwjgl.legacy.implementation.input.InputImplementation;

/**
 * @author Zarzelcow
 * @created 28/09/2022 - 3:12 PM
 */
public class LWJGLImplementationUtils {
    private static InputImplementation _inputImplementation;

    public static InputImplementation getOrCreateInputImplementation() {
        if (_inputImplementation == null) {
            _inputImplementation = createImplementation();
        }
        return _inputImplementation;
    }

    private static InputImplementation createImplementation() {
        return new CombinedInputImplementation(new GLFWKeyboardImplementation(), new GLFWMouseImplementation());
    }

}

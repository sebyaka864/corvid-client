Files under `lwjgl2shim/src` that come from legacy-lwjgl3 (https://github.com/Zarzelcow/legacy-lwjgl3,
package relocated from `com.github.zarzelcow.legacylwjgl3` to `org.lwjgl.legacy`) are licensed under the
GNU LGPL 2.1: see LICENSE-legacy-lwjgl3. The files written for this project are:
org/lwjgl/LWJGLUtil.java, org/lwjgl/opengl/{Display,Drawable,SharedDrawable,PixelFormat,GLContext}.java,
org/lwjgl/legacy/{ALExtensions,GLCompat}.java.

`tools/build-shim.ps1` adds the utility classes of LWJGL 2.9.4 (`lwjgl_util`: `org.lwjgl.util.*`) that are not in
`lwjgl2shim/src`, unchanged. LWJGL 2 is under the BSD licence that heads `org/lwjgl/Sys.java`.

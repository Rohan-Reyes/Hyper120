package com.custom.game120hz;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Shizuku user service: runs as shell (uid 2000) inside Shizuku's process, so it can call
 * dumpsys, pm and settings the way "adb shell" does. Started and bound by {@link Shell}.
 */
public class ShellService extends IShellService.Stub {
    private static final int MAX_OUTPUT = 512 * 1024;

    public ShellService() {}

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String command) {
        Process p = null;
        try {
            p = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                char[] buf = new char[8192];
                int n;
                while ((n = r.read(buf)) > 0) {
                    if (out.length() < MAX_OUTPUT) out.append(buf, 0, Math.min(n, MAX_OUTPUT - out.length()));
                }
            }
            int code = p.waitFor();
            return code + "\n" + out;
        } catch (Exception e) {
            return "-1\n" + e;
        } finally {
            if (p != null) p.destroy();
        }
    }
}

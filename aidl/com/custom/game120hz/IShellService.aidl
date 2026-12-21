package com.custom.game120hz;

/** Runs inside Shizuku's process as the shell user (uid 2000), or root when Shizuku runs as root. */
interface IShellService {
    /** Shizuku calls this when the service is unbound for good. */
    void destroy() = 16777114;

    /** Runs a command with sh -c; returns exit code on the first line, then stdout+stderr. */
    String exec(String command) = 1;
}

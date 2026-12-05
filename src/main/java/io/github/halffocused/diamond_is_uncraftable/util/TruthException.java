package io.github.halffocused.diamond_is_uncraftable.util;

import net.minecraft.CrashReport;

public class TruthException extends RuntimeException {
    private final CrashReport crashReport;

    public TruthException(CrashReport crashReport) {
        this.crashReport = crashReport;
    }

    public CrashReport getCrashReport() {
        return this.crashReport;
    }

    public Throwable getCause() {
        return this.crashReport.getException();
    }

    public String getMessage() {
        return this.crashReport.getTitle();
    }
}

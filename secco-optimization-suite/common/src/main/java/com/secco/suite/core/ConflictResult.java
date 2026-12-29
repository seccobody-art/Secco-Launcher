package com.secco.suite.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Result of checking a module against the mods installed in this game. */
public final class ConflictResult {
    private final boolean allowed;
    private final List<String> conflicts;
    private final List<String> missingRequired;
    private final String reason;

    private ConflictResult(boolean allowed, List<String> conflicts, List<String> missingRequired, String reason) {
        this.allowed = allowed;
        this.conflicts = Collections.unmodifiableList(new ArrayList<String>(conflicts));
        this.missingRequired = Collections.unmodifiableList(new ArrayList<String>(missingRequired));
        this.reason = reason;
    }

    public static ConflictResult analyze(ModuleDescriptor descriptor, Map<String, String> detectedMods) {
        List<String> conflicts = new ArrayList<String>();
        List<String> missing = new ArrayList<String>();
        if (descriptor != null) {
            for (String id : descriptor.getConflicts()) {
                if (detectedMods != null && detectedMods.containsKey(id)) {
                    conflicts.add(id);
                }
            }
            for (String id : descriptor.getRequiredMods()) {
                if (detectedMods == null || !detectedMods.containsKey(id)) {
                    missing.add(id);
                }
            }
        }
        if (descriptor != null && descriptor.isOptimization() && !conflicts.isEmpty()) {
            return new ConflictResult(false, conflicts, missing, "conflict with installed mods");
        }
        if (!missing.isEmpty()) {
            return new ConflictResult(false, conflicts, missing, "missing required mods");
        }
        String reason = conflicts.isEmpty() ? "no conflict" : "conflict allowed for infrastructure module";
        return new ConflictResult(true, conflicts, missing, reason);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public List<String> getConflicts() {
        return conflicts;
    }

    public List<String> getMissingRequired() {
        return missingRequired;
    }

    public String getReason() {
        return reason;
    }
}

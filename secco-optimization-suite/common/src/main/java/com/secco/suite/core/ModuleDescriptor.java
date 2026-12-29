package com.secco.suite.core;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Immutable module metadata used by registration, commands and conflict analysis. */
public final class ModuleDescriptor {
    private final String id;
    private final String name;
    private final String version;
    private final ModuleKind kind;
    private final boolean defaultEnabled;
    private final Set<String> conflicts;
    private final Set<String> requiredMods;

    private ModuleDescriptor(Builder b) {
        this.id = b.id;
        this.name = b.name;
        this.version = b.version;
        this.kind = b.kind;
        this.defaultEnabled = b.defaultEnabled;
        this.conflicts = Collections.unmodifiableSet(new LinkedHashSet<String>(b.conflicts));
        this.requiredMods = Collections.unmodifiableSet(new LinkedHashSet<String>(b.requiredMods));
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getVersion() {
        return version;
    }

    public ModuleKind getKind() {
        return kind;
    }

    public boolean isDefaultEnabled() {
        return defaultEnabled;
    }

    public Set<String> getConflicts() {
        return conflicts;
    }

    public Set<String> getRequiredMods() {
        return requiredMods;
    }

    public boolean isOptimization() {
        return kind == ModuleKind.OPTIMIZATION;
    }

    public static Builder builder(String id, String name, String version, ModuleKind kind) {
        return new Builder(id, name, version, kind);
    }

    public static final class Builder {
        private final String id;
        private final String name;
        private final String version;
        private final ModuleKind kind;
        private boolean defaultEnabled = true;
        private final Set<String> conflicts = new LinkedHashSet<String>();
        private final Set<String> requiredMods = new LinkedHashSet<String>();

        private Builder(String id, String name, String version, ModuleKind kind) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.kind = kind;
        }

        public Builder defaultEnabled(boolean value) {
            this.defaultEnabled = value;
            return this;
        }

        public Builder conflicts(String... modIds) {
            if (modIds != null) {
                for (String modId : modIds) {
                    if (modId != null && !modId.isEmpty()) {
                        conflicts.add(modId);
                    }
                }
            }
            return this;
        }

        public Builder requires(String... modIds) {
            if (modIds != null) {
                for (String modId : modIds) {
                    if (modId != null && !modId.isEmpty()) {
                        requiredMods.add(modId);
                    }
                }
            }
            return this;
        }

        public ModuleDescriptor build() {
            return new ModuleDescriptor(this);
        }
    }
}

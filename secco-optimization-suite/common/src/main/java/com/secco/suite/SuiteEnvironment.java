package com.secco.suite;

import com.secco.suite.util.Json;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Immutable facts about the running game, OS and detected mods. */
public final class SuiteEnvironment {
    private final Path gameDir;
    private final Path configDir;
    private final Path logDir;
    private final Path benchmarkDir;
    private final String minecraftVersion;
    private final String loaderVersion;
    private final String fabricApiVersion;
    private final String javaVersion;
    private final String osName;
    private final String osArch;
    private final int availableProcessors;
    private final long maxHeapBytes;
    private final boolean android;
    private final Map<String, String> detectedMods;

    private SuiteEnvironment(Builder b) {
        this.gameDir = b.gameDir;
        this.configDir = b.configDir;
        this.logDir = b.logDir;
        this.benchmarkDir = b.benchmarkDir;
        this.minecraftVersion = b.minecraftVersion;
        this.loaderVersion = b.loaderVersion;
        this.fabricApiVersion = b.fabricApiVersion;
        this.javaVersion = b.javaVersion;
        this.osName = b.osName;
        this.osArch = b.osArch;
        this.availableProcessors = b.availableProcessors;
        this.maxHeapBytes = b.maxHeapBytes;
        this.android = b.android;
        this.detectedMods = Collections.unmodifiableMap(new TreeMap<String, String>(b.detectedMods));
    }

    public Path getGameDir() {
        return gameDir;
    }

    public Path getConfigDir() {
        return configDir;
    }

    public Path getLogDir() {
        return logDir;
    }

    public Path getBenchmarkDir() {
        return benchmarkDir;
    }

    public String getMinecraftVersion() {
        return minecraftVersion;
    }

    public String getLoaderVersion() {
        return loaderVersion;
    }

    public String getFabricApiVersion() {
        return fabricApiVersion;
    }

    public String getJavaVersion() {
        return javaVersion;
    }

    public String getOsName() {
        return osName;
    }

    public String getOsArch() {
        return osArch;
    }

    public int getAvailableProcessors() {
        return availableProcessors;
    }

    public long getMaxHeapBytes() {
        return maxHeapBytes;
    }

    public boolean isAndroid() {
        return android;
    }

    public Map<String, String> getDetectedMods() {
        return detectedMods;
    }

    public String modsJson() {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : detectedMods.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append(Json.quote(entry.getKey())).append(':').append(Json.quote(entry.getValue()));
        }
        return out.append('}').toString();
    }

    public String toJson(String indent) {
        String i = indent == null ? "" : indent;
        StringBuilder out = new StringBuilder(512);
        out.append("{\n");
        out.append(i).append("  \"minecraft\": ").append(Json.quote(minecraftVersion)).append(",\n");
        out.append(i).append("  \"fabric_loader\": ").append(Json.quote(loaderVersion)).append(",\n");
        out.append(i).append("  \"fabric_api\": ").append(Json.quote(fabricApiVersion)).append(",\n");
        out.append(i).append("  \"java\": ").append(Json.quote(javaVersion)).append(",\n");
        out.append(i).append("  \"os\": ").append(Json.quote(osName)).append(",\n");
        out.append(i).append("  \"arch\": ").append(Json.quote(osArch)).append(",\n");
        out.append(i).append("  \"android\": ").append(android).append(",\n");
        out.append(i).append("  \"processors\": ").append(availableProcessors).append(",\n");
        out.append(i).append("  \"max_heap_mb\": ").append(maxHeapBytes / (1024L * 1024L)).append(",\n");
        out.append(i).append("  \"mods\": ").append(modsJson()).append('\n');
        out.append(indent == null ? "" : indent).append('}');
        return out.toString();
    }

    public String summary() {
        return String.format(Locale.ROOT, "mc=%s loader=%s api=%s java=%s os=%s arch=%s android=%s cpus=%d maxHeapMb=%d mods=%d",
                minecraftVersion, loaderVersion, fabricApiVersion, javaVersion, osName, osArch,
                android, availableProcessors, maxHeapBytes / (1024L * 1024L), detectedMods.size());
    }

    public static final class Builder {
        private final Path gameDir;
        private final Path configDir;
        private Path logDir;
        private Path benchmarkDir;
        private String minecraftVersion = "unknown";
        private String loaderVersion = "unknown";
        private String fabricApiVersion = "unknown";
        private String javaVersion = System.getProperty("java.version", "unknown");
        private String osName = System.getProperty("os.name", "unknown");
        private String osArch = System.getProperty("os.arch", "unknown");
        private int availableProcessors = Runtime.getRuntime().availableProcessors();
        private long maxHeapBytes = Runtime.getRuntime().maxMemory();
        private boolean android = false;
        private final Map<String, String> detectedMods = new TreeMap<String, String>();

        public Builder(Path gameDir, Path configDir) {
            this.gameDir = gameDir;
            this.configDir = configDir;
            this.logDir = gameDir.resolve("logs").resolve("secco-suite");
            this.benchmarkDir = configDir.resolve("benchmark");
        }

        public Builder logDir(Path value) {
            this.logDir = value;
            return this;
        }

        public Builder benchmarkDir(Path value) {
            this.benchmarkDir = value;
            return this;
        }

        public Builder minecraftVersion(String value) {
            this.minecraftVersion = value;
            return this;
        }

        public Builder loaderVersion(String value) {
            this.loaderVersion = value;
            return this;
        }

        public Builder fabricApiVersion(String value) {
            this.fabricApiVersion = value;
            return this;
        }

        public Builder javaVersion(String value) {
            this.javaVersion = value;
            return this;
        }

        public Builder os(String name, String arch) {
            this.osName = name;
            this.osArch = arch;
            return this;
        }

        public Builder availableProcessors(int value) {
            this.availableProcessors = value;
            return this;
        }

        public Builder maxHeapBytes(long value) {
            this.maxHeapBytes = value;
            return this;
        }

        public Builder android(boolean value) {
            this.android = value;
            return this;
        }

        public Builder detectedMod(String id, String version) {
            if (id != null && !id.isEmpty()) {
                this.detectedMods.put(id, version == null ? "unknown" : version);
            }
            return this;
        }

        public Builder detectedMods(Map<String, String> mods) {
            if (mods != null) {
                for (Map.Entry<String, String> entry : mods.entrySet()) {
                    detectedMod(entry.getKey(), entry.getValue());
                }
            }
            return this;
        }

        public SuiteEnvironment build() {
            return new SuiteEnvironment(this);
        }
    }
}

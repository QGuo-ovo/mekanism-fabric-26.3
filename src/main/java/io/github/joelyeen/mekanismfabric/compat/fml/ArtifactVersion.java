package io.github.joelyeen.mekanismfabric.compat.fml;

/** Version split into major, minor and incremental numbers; non-numeric prefixes/suffixes are tolerated. */
public final class ArtifactVersion {

    private final int major;
    private final int minor;
    private final int incremental;
    private final String raw;

    public ArtifactVersion(String raw) {
        this.raw = raw == null ? "" : raw;
        String[] parts = this.raw.split("[.+-]");
        this.major = number(parts, 0);
        this.minor = number(parts, 1);
        this.incremental = number(parts, 2);
    }

    private static int number(String[] parts, int index) {
        if (index >= parts.length) {
            return 0;
        }
        String part = parts[index];
        int end = 0;
        while (end < part.length() && part.charAt(end) >= '0' && part.charAt(end) <= '9') {
            end++;
        }
        if (end == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(part.substring(0, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public int getMajorVersion() {
        return major;
    }

    public int getMinorVersion() {
        return minor;
    }

    public int getIncrementalVersion() {
        return incremental;
    }

    @Override
    public String toString() {
        return raw;
    }
}

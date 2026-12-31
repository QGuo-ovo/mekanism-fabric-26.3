package io.github.joelyeen.mekanismfabric.compat.util;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Version comparator splitting dotted/dashed versions into numeric and qualifier tokens. */
public class ComparableVersion implements Comparable<ComparableVersion> {

    private static final Pattern SEPARATORS = Pattern.compile("[.\\-+_\\s]+");
    private static final String ZERO = "0";

    private final String version;
    private final List<String> parts;

    public ComparableVersion(String version) {
        this.version = version;
        List<String> tokens = new ArrayList<>();
        for (String token : SEPARATORS.split(version.trim())) {
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        int end = tokens.size();
        while (end > 1 && isNumeric(tokens.get(end - 1)) && new BigInteger(tokens.get(end - 1)).signum() == 0) {
            end--;
        }
        this.parts = List.copyOf(tokens.subList(0, end));
    }

    @Override
    public int compareTo(ComparableVersion other) {
        int count = Math.max(parts.size(), other.parts.size());
        for (int i = 0; i < count; i++) {
            String left = i < parts.size() ? parts.get(i) : ZERO;
            String right = i < other.parts.size() ? other.parts.get(i) : ZERO;
            int cmp = compareToken(left, right);
            if (cmp != 0) {
                return cmp;
            }
        }
        return 0;
    }

    private static int compareToken(String a, String b) {
        boolean numA = isNumeric(a);
        boolean numB = isNumeric(b);
        if (numA && numB) {
            return new BigInteger(a).compareTo(new BigInteger(b));
        }
        if (numA) {
            return 1;
        }
        if (numB) {
            return -1;
        }
        return a.compareToIgnoreCase(b);
    }

    private static boolean isNumeric(String token) {
        if (token.isEmpty()) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            if (!Character.isDigit(token.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof ComparableVersion other && compareTo(other) == 0;
    }

    @Override
    public int hashCode() {
        List<String> normalized = new ArrayList<>(parts.size());
        for (String part : parts) {
            normalized.add(isNumeric(part) ? new BigInteger(part).toString() : part.toLowerCase(java.util.Locale.ROOT));
        }
        int hash = 1;
        for (int i = 0; i < normalized.size(); i++) {
            if (i == normalized.size() - 1 && "0".equals(normalized.get(i))) {
                break;
            }
            hash = 31 * hash + normalized.get(i).hashCode();
        }
        return hash;
    }

    @Override
    public String toString() {
        return version;
    }
}

package io.github.joelyeen.mekanismfabric.compat.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A reader and writer for the subset of TOML that mod configs use: tables, comments, booleans, numbers, basic and literal
 * strings, and single- or multi-line lists. Keys are returned by their full dotted path.
 */
final class Toml {

    private Toml() {
    }

    /** Reads the file's contents into a map from full key path (a list of names) to raw value. Unparseable lines are skipped. */
    static Map<List<String>, Object> read(List<String> lines) {
        Map<List<String>, Object> values = new LinkedHashMap<>();
        List<String> table = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        for (String raw : lines) {
            String stripped = stripComment(raw).trim();
            if (stripped.isEmpty() && pending.length() == 0) {
                continue;
            }
            if (pending.length() > 0) {
                pending.append('\n').append(stripped);
            } else {
                pending.append(stripped);
            }
            String line = pending.toString();
            if (isTableHeader(line)) {
                pending.setLength(0);
                table = splitPath(line.substring(1, line.length() - 1).trim());
                continue;
            }
            int eq = indexOfEquals(line);
            if (eq <= 0) {
                pending.setLength(0);
                continue;
            }
            String valueText = line.substring(eq + 1).trim();
            if (!isCompleteValue(valueText)) {
                pending.setLength(0);
                pending.append(line);
                continue;
            }
            pending.setLength(0);
            String key = line.substring(0, eq).trim();
            Object value = parseValue(valueText);
            if (value != null) {
                List<String> path = new ArrayList<>(table);
                path.addAll(splitPath(key));
                values.put(path, value);
            }
        }
        if (pending.length() > 0) {
            String line = pending.toString();
            int eq = indexOfEquals(line);
            if (eq > 0) {
                Object value = parseValue(line.substring(eq + 1).trim());
                if (value != null) {
                    List<String> path = new ArrayList<>(table);
                    path.addAll(splitPath(line.substring(0, eq).trim()));
                    values.put(path, value);
                }
            }
        }
        return values;
    }

    private static boolean isTableHeader(String line) {
        return line.startsWith("[") && line.endsWith("]") && !line.startsWith("[[");
    }

    private static int indexOfEquals(String line) {
        boolean inBasic = false;
        boolean inLiteral = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && inBasic) {
                i++;
            } else if (c == '"' && !inLiteral) {
                inBasic = !inBasic;
            } else if (c == '\'' && !inBasic) {
                inLiteral = !inLiteral;
            } else if (c == '=' && !inBasic && !inLiteral) {
                return i;
            }
        }
        return -1;
    }

    /** True when quotes are closed and square brackets are balanced. */
    private static boolean isCompleteValue(String text) {
        int depth = 0;
        boolean inBasic = false;
        boolean inLiteral = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && inBasic) {
                i++;
            } else if (c == '"' && !inLiteral) {
                inBasic = !inBasic;
            } else if (c == '\'' && !inBasic) {
                inLiteral = !inLiteral;
            } else if (!inBasic && !inLiteral) {
                if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                }
            }
        }
        return !inBasic && !inLiteral && depth <= 0;
    }

    private static List<String> splitPath(String path) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inBasic = false;
        boolean inLiteral = false;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '\\' && inBasic && i + 1 < path.length()) {
                current.append(path.charAt(++i));
            } else if (c == '"' && !inLiteral) {
                inBasic = !inBasic;
            } else if (c == '\'' && !inBasic) {
                inLiteral = !inLiteral;
            } else if (c == '.' && !inBasic && !inLiteral) {
                parts.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String last = current.toString().trim();
        if (!last.isEmpty() || !parts.isEmpty()) {
            parts.add(last);
        }
        return parts;
    }

    private static String stripComment(String line) {
        boolean inBasic = false;
        boolean inLiteral = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && inBasic) {
                i++;
            } else if (c == '"' && !inLiteral) {
                inBasic = !inBasic;
            } else if (c == '\'' && !inBasic) {
                inLiteral = !inLiteral;
            } else if (c == '#' && !inBasic && !inLiteral) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static Object parseValue(String text) {
        text = text.trim();
        if (text.isEmpty()) {
            return null;
        } else if (text.equals("true")) {
            return Boolean.TRUE;
        } else if (text.equals("false")) {
            return Boolean.FALSE;
        } else if (text.charAt(0) == '"') {
            int[] end = new int[1];
            String string = parseString(text, 0, end);
            return string != null && text.substring(end[0]).trim().isEmpty() ? string : null;
        } else if (text.charAt(0) == '\'') {
            int close = text.indexOf('\'', 1);
            if (close < 0 || !text.substring(close + 1).trim().isEmpty()) {
                return null;
            }
            return text.substring(1, close);
        } else if (text.charAt(0) == '[') {
            return parseList(text);
        }
        String number = text.replace("_", "");
        try {
            if (number.startsWith("0x") || number.startsWith("0X")) {
                long parsed = Long.parseLong(number.substring(2), 16);
                return parsed >= Integer.MIN_VALUE && parsed <= Integer.MAX_VALUE ? (Object) Integer.valueOf((int) parsed) : (Object) Long.valueOf(parsed);
            } else if (number.contains(".") || number.contains("e") || number.contains("E") || number.contains("n")) {
                return Double.valueOf(number.equals("inf") || number.equals("+inf") ? "Infinity" : number.equals("-inf") ? "-Infinity" : number);
            }
            long parsed = Long.parseLong(number);
            return parsed >= Integer.MIN_VALUE && parsed <= Integer.MAX_VALUE ? (Object) Integer.valueOf((int) parsed) : (Object) Long.valueOf(parsed);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<Object> parseList(String text) {
        List<Object> list = new ArrayList<>();
        int i = 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ']') {
                return text.substring(i + 1).trim().isEmpty() ? list : null;
            } else if (c == ',' || Character.isWhitespace(c)) {
                i++;
            } else if (c == '"') {
                int[] end = new int[1];
                String parsed = parseString(text, i, end);
                if (parsed == null) {
                    return null;
                }
                list.add(parsed);
                i = end[0];
            } else if (c == '\'') {
                int close = text.indexOf('\'', i + 1);
                if (close < 0) {
                    return null;
                }
                list.add(text.substring(i + 1, close));
                i = close + 1;
            } else {
                int next = i;
                while (next < text.length() && text.charAt(next) != ',' && text.charAt(next) != ']') {
                    next++;
                }
                Object element = parseValue(text.substring(i, next).trim());
                if (element == null) {
                    return null;
                }
                list.add(element);
                i = next;
            }
        }
        return null;
    }

    /** Parses the basic (double-quoted) string starting at {@code start}, storing the index after its closing quote in {@code end}. */
    private static String parseString(String text, int start, int[] end) {
        StringBuilder builder = new StringBuilder();
        for (int i = start + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                end[0] = i + 1;
                return builder.toString();
            } else if (c == '\\' && i + 1 < text.length()) {
                char escaped = text.charAt(++i);
                switch (escaped) {
                    case 'n' -> builder.append('\n');
                    case 't' -> builder.append('\t');
                    case 'r' -> builder.append('\r');
                    case 'b' -> builder.append('\b');
                    case 'f' -> builder.append('\f');
                    case '\\' -> builder.append('\\');
                    case '"' -> builder.append('"');
                    case 'u' -> {
                        if (i + 4 < text.length()) {
                            try {
                                builder.append((char) Integer.parseInt(text.substring(i + 1, i + 5), 16));
                            } catch (NumberFormatException e) {
                                return null;
                            }
                            i += 4;
                        } else {
                            return null;
                        }
                    }
                    default -> builder.append(escaped);
                }
            } else {
                builder.append(c);
            }
        }
        return null;
    }

    static String format(Object value) {
        if (value instanceof String string) {
            return quote(string);
        } else if (value instanceof Enum<?> constant) {
            return quote(constant.name());
        } else if (value instanceof Double d) {
            return d.isInfinite() ? (d > 0 ? "inf" : "-inf") : d.isNaN() ? "nan" : d.toString();
        } else if (value instanceof Float f) {
            return f.isInfinite() ? (f > 0 ? "inf" : "-inf") : f.isNaN() ? "nan" : f.toString();
        } else if (value instanceof List<?> list) {
            StringBuilder builder = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    builder.append(", ");
                }
                builder.append(format(list.get(i)));
            }
            return builder.append(']').toString();
        }
        return String.valueOf(value);
    }

    private static String quote(String string) {
        StringBuilder builder = new StringBuilder("\"");
        for (char c : string.toCharArray()) {
            switch (c) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\t' -> builder.append("\\t");
                case '\r' -> builder.append("\\r");
                default -> builder.append(c);
            }
        }
        return builder.append('"').toString();
    }
}

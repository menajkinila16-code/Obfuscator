import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
public class Obfuscator {
    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
            "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
            "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private", "protected", "public",
            "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while",
            "true", "false", "null", "var", "record", "yield", "sealed", "permits"));
    private static final Set<String> JAVA_LANG = new HashSet<>(Arrays.asList(
            "String", "System", "Object", "Class", "Integer", "Long", "Double", "Float", "Boolean",
            "Character", "Byte", "Short", "Number", "Math", "StrictMath", "StringBuilder", "StringBuffer",
            "CharSequence", "Comparable", "Iterable", "Readable", "Runnable", "Thread", "ThreadLocal",
            "InheritableThreadLocal", "ThreadGroup", "Runtime", "Process", "ProcessBuilder", "Enum",
            "Record", "Void", "Package", "Module", "ClassLoader", "Compiler", "SecurityManager",
            "Throwable", "Exception", "Error", "RuntimeException", "InterruptedException",
            "ClassNotFoundException", "IllegalArgumentException", "IllegalStateException",
            "NullPointerException", "NumberFormatException", "ArithmeticException",
            "UnsupportedOperationException", "IndexOutOfBoundsException", "ArrayIndexOutOfBoundsException",
            "StringIndexOutOfBoundsException", "SecurityException", "CloneNotSupportedException",
            "ReflectiveOperationException", "NoSuchMethodException", "NoSuchFieldException",
            "IllegalAccessException", "InstantiationException", "AssertionError", "OutOfMemoryError",
            "StackOverflowError", "InternalError", "UnknownError", "VirtualMachineError",
            "StackTraceElement", "AutoCloseable", "Appendable", "Override", "Deprecated",
            "SuppressWarnings", "FunctionalInterface", "SafeVarargs"));
    private static final String[] OPS = {
            ">>>=", "<<=", ">>=", ">>>", "...", "->", "::", "==", "!=", "<=", ">=",
            "&&", "||", "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>"};
    private enum Type { WORD, NUM, STR, CHR, OP, NEWLINE }
    private static class Token {
        final Type type;
        final String text;
        Token(Type type, String text) { this.type = type; this.text = text; }
    }

    private static List<Token> lex(String s) {
        List<Token> t = new ArrayList<>();
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                // ИЗМЕНЕНО: перенос строки превращаем в токен NEWLINE (пустые строки схлопываются)
                if (c == '\n' || c == '\r') {
                    if (!t.isEmpty() && t.get(t.size() - 1).type != Type.NEWLINE)
                        t.add(new Token(Type.NEWLINE, "\n"));
                }
                i++;
                continue;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                while (i < n && s.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(s.charAt(i) == '*' && s.charAt(i + 1) == '/')) i++;
                i = Math.min(n, i + 2);
                continue;
            }
            if (c == '"') {
                int j;
                if (s.startsWith("\"\"\"", i)) {
                    j = i + 3;
                    while (j < n && !s.startsWith("\"\"\"", j)) j++;
                    j = Math.min(n, j + 3);
                } else {
                    j = i + 1;
                    while (j < n) {
                        char d = s.charAt(j);
                        if (d == '\\') { j += 2; continue; }
                        if (d == '"') { j++; break; }
                        j++;
                    }
                }
                t.add(new Token(Type.STR, s.substring(i, Math.min(j, n))));
                i = Math.min(j, n);
                continue;
            }
            if (c == '\'') {
                int j = i + 1;
                while (j < n) {
                    char d = s.charAt(j);
                    if (d == '\\') { j += 2; continue; }
                    if (d == '\'') { j++; break; }
                    j++;
                }
                t.add(new Token(Type.CHR, s.substring(i, Math.min(j, n))));
                i = Math.min(j, n);
                continue;
            }
            if (Character.isJavaIdentifierStart(c)) {
                int j = i + 1;
                while (j < n && Character.isJavaIdentifierPart(s.charAt(j))) j++;
                t.add(new Token(Type.WORD, s.substring(i, j)));
                i = j;
                continue;
            }
            if (Character.isDigit(c)) {
                int j = i + 1;
                while (j < n) {
                    char d = s.charAt(j);
                    if (Character.isLetterOrDigit(d) || d == '_') j++;
                    else if (d == '.' && j + 1 < n && Character.isDigit(s.charAt(j + 1))) j++;
                    else if ((d == '+' || d == '-') && j > i && "eEpP".indexOf(s.charAt(j - 1)) >= 0) j++;
                    else break;
                }
                t.add(new Token(Type.NUM, s.substring(i, j)));
                i = j;
                continue;
            }
            String op = null;
            for (String o : OPS) if (s.startsWith(o, i)) { op = o; break; }
            if (op == null) op = String.valueOf(c);
            t.add(new Token(Type.OP, op));
            i += op.length();
        }
        return t;
    }

    private static Set<String> collectImports(List<Token> t) {
        Set<String> imp = new HashSet<>();
        boolean inStmt = false, isImport = false;
        List<String> words = new ArrayList<>();
        for (Token tok : t) {
            if (!inStmt && tok.type == Type.WORD && (tok.text.equals("import") || tok.text.equals("package"))) {
                inStmt = true; isImport = tok.text.equals("import"); words.clear();
                continue;
            }
            if (inStmt) {
                if (tok.text.equals(";")) {
                    if (isImport && !words.isEmpty()) imp.add(words.get(words.size() - 1));
                    inStmt = false;
                } else if (tok.type == Type.WORD) {
                    words.add(tok.text);
                }
            }
        }
        return imp;
    }

    private static boolean[] markRenameable(List<Token> t, Set<String> imp) {
        boolean[] m = new boolean[t.size()];
        boolean inStmt = false;
        for (int k = 0; k < t.size(); k++) {
            Token tok = t.get(k);
            if (!inStmt && tok.type == Type.WORD && (tok.text.equals("import") || tok.text.equals("package"))) {
                inStmt = true; continue;
            }
            if (inStmt) { if (tok.text.equals(";")) inStmt = false; continue; }
            if (tok.type != Type.WORD) continue;
            if (KEYWORDS.contains(tok.text) || JAVA_LANG.contains(tok.text) || imp.contains(tok.text)) continue;
            String prev = k > 0 ? t.get(k - 1).text : "";
            String next = k + 1 < t.size() ? t.get(k + 1).text : "";
            if (prev.equals(".") || prev.equals("@") || next.equals(".")) continue;
            m[k] = true;
        }
        return m;
    }

    private static List<String> generateNames(int count, Set<String> forbidden) {
        int len = count <= 52 ? 1 : 2;
        while (true) {
            String alpha = len == 1 ? "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
                    : "abcdefghijklmnopqrstuvwxyz";
            List<String> pool = new ArrayList<>();
            buildNames("", len, alpha, forbidden, pool, count);
            if (pool.size() >= count) return pool;
            len++;
        }
    }

    private static void buildNames(String pref, int len, String alpha,
                                   Set<String> forbidden, List<String> pool, int count) {
        if (pool.size() >= count) return;
        if (pref.length() == len) {
            if (!forbidden.contains(pref)) pool.add(pref);
            return;
        }
        for (int i = 0; i < alpha.length(); i++)
            buildNames(pref + alpha.charAt(i), len, alpha, forbidden, pool, count);
    }

    private static String findFileClass(List<Token> t) {
        String first = null, pub = null;
        for (int k = 0; k + 1 < t.size(); k++) {
            Token tok = t.get(k);
            if (tok.type != Type.WORD) continue;
            if (!(tok.text.equals("class") || tok.text.equals("interface") || tok.text.equals("enum"))) continue;
            if (k > 0 && t.get(k - 1).text.equals(".")) continue;
            if (t.get(k + 1).type != Type.WORD) continue;
            String name = t.get(k + 1).text;
            if (first == null) first = name;
            for (int j = k - 1; j >= 0 && k - j < 8; j--) {
                String x = t.get(j).text;
                if (x.equals(";") || x.equals("{") || x.equals("}")) break;
                if (x.equals("public")) { pub = name; break; }
            }
        }
        return pub != null ? pub : first;
    }

    private static boolean wordChar(char c) { return Character.isLetterOrDigit(c) || c == '_' || c == '$'; }

    private static boolean opDanger(String a, String b) {
        String comb = a + b;
        if (comb.equals("//") || comb.equals("/*")) return true;
        for (String o : OPS) if (o.startsWith(comb)) return true;
        return false;
    }

    // ИЗМЕНЕНО: рендер сохраняет переносы строк и восстанавливает отступы по { }
    private static String render(List<Token> t, Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        String prev = "";
        Type prevType = null;
        boolean inStmt = false;
        int level = 0; // уровень вложенности блоков

        for (int k = 0; k < t.size(); k++) {
            Token tok = t.get(k);

            // Перенос строки: ставим \n + отступ, дальше логика пробелов не нужна
            if (tok.type == Type.NEWLINE) {
                if (sb.length() == 0) continue; // не начинать файл с пустой строки
                sb.append('\n');
                for (int sp = 0; sp < level * 4; sp++) sb.append(' ');
                prev = "";
                prevType = null;
                continue;
            }

            if (!inStmt && tok.type == Type.WORD && (tok.text.equals("import") || tok.text.equals("package")))
                inStmt = true;

            boolean rename = !inStmt && tok.type == Type.WORD && map.containsKey(tok.text)
                    && !prev.equals(".") && !prev.equals("@");
            String s = rename ? map.get(tok.text) : tok.text;


            if (tok.type == Type.OP && tok.text.equals("}")) level = Math.max(0, level - 1);

            if (sb.length() > 0) {
                char a = sb.charAt(sb.length() - 1), b = s.charAt(0);
                boolean space = (wordChar(a) && wordChar(b))
                        || (prevType == Type.OP && tok.type == Type.OP && opDanger(prev, s))
                        || (a == '}' && wordChar(b)); // чтобы "} else" не склеилось в "}else"
                if (space) sb.append(' ');
            }
            sb.append(s);

            // Открывающая скобка: отступ увеличиваем ПОСЛЕ вывода
            if (tok.type == Type.OP && tok.text.equals("{")) level++;

            if (inStmt && tok.text.equals(";")) inStmt = false;
            prev = s;
            prevType = tok.type;
        }
        return sb.toString();
    }

    private static void process(Path file) throws IOException {
        String src = Files.readString(file, StandardCharsets.UTF_8);
        if (!src.isEmpty() && src.charAt(0) == '\uFEFF') src = src.substring(1);

        List<Token> tokens = lex(src);
        Set<String> imp = collectImports(tokens);
        boolean[] m = markRenameable(tokens, imp);

        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (int k = 0; k < tokens.size(); k++) if (m[k]) ids.add(tokens.get(k).text);

        List<String> toRename = new ArrayList<>();
        for (String id : ids) if (!id.equals("main"))
            toRename.add(id);

        Set<String> forbidden = new HashSet<>(KEYWORDS);
        forbidden.addAll(JAVA_LANG);
        forbidden.addAll(imp);
        forbidden.add("main");
        for (int k = 0; k < tokens.size(); k++)
            if (tokens.get(k).type == Type.WORD && !m[k]) forbidden.add(tokens.get(k).text);

        List<String> pool = generateNames(toRename.size(), forbidden);
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < toRename.size(); i++) map.put(toRename.get(i), pool.get(i));

        String result = render(tokens, map);
        String className = findFileClass(tokens);
        String newClass = className == null
                ? file.getFileName().toString().replace(".java", "")
                : map.getOrDefault(className, className);

        Path outDir = file.toAbsolutePath().getParent();
        Path outFile = outDir.resolve(newClass + ".java");
        if (outFile.equals(file.toAbsolutePath()))
            outFile = outDir.resolve(newClass + "_obf.java");
        Files.writeString(outFile, result, StandardCharsets.UTF_8);

        System.out.println("Файл: " + file.getFileName());
        System.out.println("Найдено идентификаторов: " + ids.size()
                + ", переименовано: " + toRename.size() + " (main сохранён)");
        String mode = toRename.isEmpty() ? "нечего переименовывать"
                : pool.get(0).length() == 1 ? "односимвольные (<= 52)" : "двухсимвольные (> 52)";
        System.out.println("Новые имена: " + mode);
        if (className != null)
            System.out.println("Класс/файл: " + className + " -> " + newClass + " (" + newClass + ".java)");
        System.out.println("Таблица переименований:");
        for (Map.Entry<String, String> e : map.entrySet())
            System.out.printf("  %-20s -> %s%n", e.getKey(), e.getValue());
        int percent = src.isEmpty() ? 0 : (int) (100 - result.length() * 100L / src.length());
        System.out.printf("Размер: %d -> %d символов (-%d%%), строк: %d -> %d%n",
                src.length(), result.length(), percent, src.lines().count(), result.lines().count());
        System.out.println("Результат: " + outFile);
    }

    public static void main(String[] args) throws IOException {
        Scanner sc = new Scanner(System.in);
        String input;
        if (args.length > 0) input = args[0];
        else {
            System.out.print("Введите путь к директории с .java файлами: ");
            input = sc.nextLine();
        }
        Path dir = Paths.get(input.trim().replace("\"", ""));
        if (!Files.isDirectory(dir)) {
            System.out.println("Это не директория: " + dir);
            return;
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.java")) {
            for (Path p : ds) if (Files.isRegularFile(p)) files.add(p);
        }
        files.sort(null);
        if (files.isEmpty()) {
            System.out.println("В директории нет .java файлов.");
            return;
        }
        for (Path f : files) process(f);
        System.out.println("Готово. Результат лежит рядом с исходником (старый файл можно удалить вручную).");
    }
}
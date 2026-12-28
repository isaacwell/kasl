package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 릴리스한 목록과 지금 목록을 비교해 사이트가 깨지는 변경만 추린다. 더해진 것과 느슨해진 것({@code final}을 뗀 것, 추상 메서드에 기본 구현을 준 것, {@code @Deprecated}를 붙인
 * 것)은 추리지 않는다.
 */
final class Breaks {

    /** 새로 붙으면 사이트가 깨지는 속성. 없어지는 것은 깨지지 않는다. */
    private static final Set<String> RESTRICTIONS = Set.of("abstract", "final", "sealed", "protected");

    private static final String DEPRECATED = "@Deprecated";

    /**
     * 깨지는 변경 하나.
     *
     * @param what
     *            무엇이 달라졌는지
     * @param line
     *            목록의 줄(없어진 것은 릴리스한 줄, 더해진 것은 지금 줄)
     * @param name
     *            업그레이드 안내에 나와야 하는 이름(사람이 읽는 모양)
     * @param noted
     *            안내의 한 덩어리(머리글이나 항목 하나)가 그 이름을 적었는가
     * @param needsDeprecation
     *            1.0.0부터 직전 릴리스에서 {@code @Deprecated}였어야 하는 변경인데 아니었는가
     */
    record Break(String what, String line, String name, Predicate<String> noted, boolean needsDeprecation) {
    }

    /** Java 멤버 하나: 이름, 인자까지의 이름, 약속하는 속성. */
    private record Member(String line, String name, List<String> words) {
    }

    /** Java 타입 하나와 그 멤버(인자까지의 이름 → 멤버). */
    private record JavaType(String line, String name, List<String> words, Map<String, Member> members) {

        boolean isAbstract() {
            return words.contains("interface") || words.contains("annotation") || words.contains("abstract");
        }

        /** 사이트가 구현하거나 상속해 추상 메서드를 채울 수 있는가. */
        boolean implementable() {
            return isAbstract() && !words.contains("sealed");
        }

        String simpleName() {
            int start = 0;
            while (Character.isLowerCase(name.charAt(start)) && name.indexOf('.', start) >= 0) {
                start = name.indexOf('.', start) + 1;
            }
            return name.substring(start);
        }
    }

    private final List<Break> found = new ArrayList<>();

    private Breaks() {
    }

    /** 깨지는 변경(목록의 차례대로). */
    static List<Break> find(Lists before, Lists after) {
        Breaks breaks = new Breaks();
        breaks.java(parseJava(before.java()), parseJava(after.java()));
        breaks.frontend(before.frontend(), after.frontend());
        breaks.settings(before.settings(), after.settings());
        return List.copyOf(breaks.found);
    }

    // ── Java ──

    private void java(Map<String, JavaType> before, Map<String, JavaType> after) {
        for (JavaType old : before.values()) {
            JavaType now = after.get(old.name());
            boolean deprecated = deprecated(before, old.name());
            if (now == null) {
                String outer = outer(before, old.name());
                // 감싼 타입이 함께 없어졌으면 그 타입 하나로 알린다
                if (outer == null || after.containsKey(outer)) {
                    javaBreak("없어진 타입", old.line(), old, null, !deprecated);
                }
                continue;
            }
            if (narrowed(old.words(), now.words()) || (now.implementable() && gainsSupertype(old, now))) {
                javaBreak("선언이 바뀐 타입", old.line(), old, null, !deprecated);
            }
            for (Map.Entry<String, Member> entry : old.members()
                    .entrySet()) {
                Member member = entry.getValue();
                Member kept = lookup(after, now, entry.getKey(), new HashSet<>());
                boolean marked = deprecated || member.words()
                        .contains(DEPRECATED);
                if (kept == null) {
                    javaBreak("없어진 멤버", member.line(), old, member, !marked);
                } else if (narrowed(member.words(), kept.words())) {
                    javaBreak("선언이 바뀐 멤버", member.line(), old, member, !marked);
                }
            }
            if (old.implementable() && now.implementable()) {
                for (Map.Entry<String, Member> entry : now.members()
                        .entrySet()) {
                    Member member = entry.getValue();
                    if (member.words()
                            .contains("abstract") && lookup(before, old, entry.getKey(), new HashSet<>()) == null) {
                        javaBreak("구현하는 쪽이 채워야 하는 멤버가 더해짐", member.line(), now, member, false);
                    }
                }
            }
        }
    }

    private void javaBreak(String what, String line, JavaType type, @Nullable Member member,
            boolean needsDeprecation) {
        String typeName = type.simpleName();
        Pattern bareType = Pattern.compile("(?<![\\w$])" + Pattern.quote(typeName) + "(?![\\w$])(?![.#][\\w$<])");
        // 생성자는 타입 이름으로 찾는다
        if (member == null || member.name()
                .equals("<init>")) {
            found.add(new Break(what, line, typeName, bareType.asPredicate(), needsDeprecation));
            return;
        }
        Pattern memberName = Pattern.compile("(?<![\\w$])" + Pattern.quote(typeName) + "[.#]" + Pattern.quote(member
                .name()) + "(?![\\w$])");
        found.add(new Break(what, line, typeName + "." + member.name(),
                bareType.asPredicate()
                        .or(memberName.asPredicate()),
                needsDeprecation));
    }

    /** 약속한 속성이 없어졌거나 제한이 새로 붙었는가. */
    private static boolean narrowed(List<String> before, List<String> after) {
        for (String word : before) {
            if (!RESTRICTIONS.contains(word) && !word.equals(DEPRECATED) && !word.equals("default") && !after.contains(
                    word)) {
                return true;
            }
        }
        for (String word : after) {
            // 인스턴스 메서드가 static이 되면 재정의와 이미 컴파일한 호출이 깨진다
            if ((RESTRICTIONS.contains(word) || word.equals("static")) && !before.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /** 상위 타입이 더해졌는가. 구현하는 쪽은 그 타입의 추상 메서드도 채워야 한다. */
    private static boolean gainsSupertype(JavaType before, JavaType after) {
        return after.words()
                .stream()
                .anyMatch(word -> word.startsWith("extends:") && !before.words()
                        .contains(word));
    }

    /** 타입이나 목록에 있는 상위 타입의 멤버. 위로 옮긴 멤버는 없어진 것이 아니다. */
    private static @Nullable Member lookup(Map<String, JavaType> types, JavaType type, String key,
            Set<String> visited) {
        Member own = type.members()
                .get(key);
        if (own != null || !visited.add(type.name()) || key.startsWith("<init>")) {
            return own;
        }
        for (String word : type.words()) {
            if (!word.startsWith("extends:")) {
                continue;
            }
            String name = word.substring("extends:".length());
            int generic = name.indexOf('<');
            JavaType parent = types.get(generic < 0 ? name : name.substring(0, generic));
            Member inherited = parent == null ? null : lookup(types, parent, key, visited);
            if (inherited != null) {
                return inherited;
            }
        }
        return null;
    }

    private static @Nullable String outer(Map<String, JavaType> types, String name) {
        int dot = name.lastIndexOf('.');
        String outer = dot < 0 ? "" : name.substring(0, dot);
        return types.containsKey(outer) ? outer : null;
    }

    /** 타입이나 감싼 타입에 {@code @Deprecated}가 있는가. */
    private static boolean deprecated(Map<String, JavaType> types, String name) {
        @Nullable
        String current = name;
        while (current != null) {
            JavaType type = types.get(current);
            if (type != null && type.words()
                    .contains(DEPRECATED)) {
                return true;
            }
            current = outer(types, current);
        }
        return false;
    }

    private static Map<String, JavaType> parseJava(Collection<String> lines) {
        Map<String, JavaType> types = new TreeMap<>();
        List<String> members = new ArrayList<>();
        for (String line : lines) {
            List<String> words = split(line);
            if (words.size() < 2) {
                throw new IllegalStateException("사이트용 API 목록(java)의 줄을 읽지 못했습니다: " + line);
            }
            if (words.get(1)
                    .contains("#")) {
                members.add(line);
            } else {
                // 모듈도 약속이다: 다른 모듈로 옮기면 사이트의 의존성이 바뀐다
                List<String> promises = new ArrayList<>(words.subList(2, words.size()));
                promises.add("module:" + words.getFirst());
                types.put(words.get(1), new JavaType(line, words.get(1), promises, new LinkedHashMap<>()));
            }
        }
        for (String line : members) {
            List<String> words = split(line);
            String reference = words.get(1);
            int hash = reference.indexOf('#');
            JavaType type = types.get(reference.substring(0, hash));
            if (type == null) {
                throw new IllegalStateException("사이트용 API 목록(java)에 타입의 줄이 없는 멤버가 있습니다: " + line);
            }
            String member = reference.substring(hash + 1);
            int close = member.lastIndexOf(')');
            int colon = member.indexOf(':', Math.max(close, 0));
            String key = colon < 0 ? member : member.substring(0, colon);
            int open = key.indexOf('(');
            List<String> promises = new ArrayList<>(words.subList(2, words.size()));
            if (colon >= 0) {
                promises.add(member.substring(colon));
            }
            type.members()
                    .put(promises.contains("component") ? key + " component" : key,
                            new Member(line, open < 0 ? key : key.substring(0, open), promises));
        }
        return types;
    }

    /** 빈칸으로 나눈다. 제네릭({@code < >}) 안의 빈칸에서는 나누지 않는다. */
    static List<String> split(String line) {
        List<String> words = new ArrayList<>();
        // <init>의 꺾쇠도 짝이 맞아 따로 다루지 않아도 된다
        int depth = 0;
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '<') {
                depth++;
            } else if (c == '>') {
                depth--;
            } else if (c == ' ' && depth == 0) {
                words.add(line.substring(start, i));
                start = i + 1;
            }
        }
        words.add(line.substring(start));
        return words;
    }

    // ── 프론트 ──

    /**
     * 줄의 모양은 넷이다: {@code <패키지> <진입점> entry}, {@code <패키지> <진입점> file}, {@code <패키지> <진입점> value|type <이름>},
     * {@code <패키지> bin|swizzle <이름> …}. 파일·진입점·명령은 {@code @Deprecated}를 붙일 자리가 없어 안내만 본다.
     */
    private void frontend(List<String> before, List<String> after) {
        Set<String> now = new HashSet<>();
        for (String line : after) {
            now.add(withoutDeprecated(line));
        }
        for (String line : before) {
            String plain = withoutDeprecated(line);
            if (now.contains(plain)) {
                continue;
            }
            String[] words = plain.split(" ", -1);
            if (words.length < 3) {
                throw new IllegalStateException("사이트용 API 목록(frontend)의 줄을 읽지 못했습니다: " + line);
            }
            if (words[1].equals("bin") || words[1].equals("swizzle")) {
                Predicate<String> kind = words[1].equals("bin") ? text -> true : word("swizzle");
                found.add(new Break("없어진 " + (words[1].equals("bin") ? "명령" : "swizzle 항목"), line,
                        (words[1].equals("bin") ? "" : "swizzle ") + words[2], kind.and(word(words[2])), false));
                continue;
            }
            String entry = words[0] + words[1].substring(1);
            Predicate<String> entryNoted = Pattern.compile("(?<![\\w./@-])(?:" + Pattern.quote(entry) + "|" + Pattern
                    .quote(words[1]) + ")(?![\\w/-])(?!\\.\\w)")
                    .asPredicate();
            if (words.length == 3) {
                found.add(new Break(words[2].equals("file") ? "없어진 파일" : "없어진 진입점", line, entry, entryNoted, false));
            } else if (now.contains(words[0] + " " + words[1] + " entry")) {
                // 진입점이 통째로 없어졌으면 진입점 하나로 알린다
                found.add(new Break("없어진 export", line, entry + "의 " + words[3], entryNoted.and(word(words[3])),
                        plain.equals(line)));
            }
        }
    }

    private static Predicate<String> word(String name) {
        return Pattern.compile("(?<![\\w$-])" + Pattern.quote(name) + "(?![\\w$-])")
                .asPredicate();
    }

    private static String withoutDeprecated(String line) {
        return line.endsWith(" " + DEPRECATED) ? line.substring(0, line.length() - DEPRECATED.length() - 1) : line;
    }

    // ── 설정 ──

    /** 모듈은 보지 않는다: 설정을 쓰는 사람은 이름과 값만 적는다. */
    private void settings(List<String> before, List<String> after) {
        Map<String, String> now = new HashMap<>();
        for (String line : after) {
            now.put(settingName(line), settingType(line));
        }
        for (String line : before) {
            String name = settingName(line);
            String type = now.get(name);
            if (settingType(line).equals(type)) {
                continue;
            }
            found.add(new Break(type == null ? "없어진 설정" : "타입이 바뀐 설정(지금 " + type + ")", line, name,
                    Pattern.compile("(?<![\\w.-])" + Pattern.quote(name) + "(?![\\w-])(?!\\.\\w)")
                            .asPredicate(),
                    withoutDeprecated(line).equals(line)));
        }
    }

    private static String settingName(String line) {
        return split(line).get(1);
    }

    private static String settingType(String line) {
        return split(line).get(2);
    }
}

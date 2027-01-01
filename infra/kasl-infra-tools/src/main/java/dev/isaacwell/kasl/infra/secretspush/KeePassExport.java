package dev.isaacwell.kasl.infra.secretspush;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * {@code keepassxc-cli export --format csv}의 출력에서 한 그룹의 값만 고른다. 보관소를 한 번만 열기 위해 보관소 전체를 받으므로 다음을 지킨다.
 *
 * <ul>
 * <li>바이트에서 바로 읽는다. 값(Password 칸)은 {@code String}으로 바꾸지 않고 {@code byte[]} 사본으로만 꺼내며, 쓰고 나면 0으로 덮는다. 그 밖의 칸(사용자 이름, 메모,
 * TOTP …)은 꺼내지 않는다. 그룹과 제목만 글자로 읽는다(비밀이 아니다).
 * <li>그룹은 전체 경로가 정확히 같을 때만 고른다(접두어로 비교하지 않는다: {@code demo/prod}와 {@code demo/prod2}). CSV의 Group 칸 앞에는 보관소마다 다른 root 그룹
 * 이름이 붙으므로 첫 세그먼트를 뗀다. 휴지통의 항목은 휴지통 그룹에 있으므로 고르지 않는다.
 * <li>같은 그룹에 같은 제목이 둘이면 어느 것을 넣을지 모르므로 하나도 넣지 않는다.
 * <li>항목 참조({@code {REF:…}}, 값의 어디에 있든)는 CSV에서 풀리지 않으므로 고르지 않고 따로 알린다(부르는 쪽이 {@code show}로 하나씩 넣는다. {@code show}는 참조를
 * 푼다).
 * <li>오류 알림에는 이름만 넣는다.
 * </ul>
 */
final class KeePassExport {

    private KeePassExport() {
    }

    /**
     * 고른 결과. 다 쓰면 {@link #close()}로 값을 0으로 덮는다.
     *
     * @param values
     *            이름 → 값(요청한 차례)
     * @param references
     *            값이 항목 참조라 CSV에서 꺼내지 못한 이름
     * @param missing
     *            그룹에 없는 이름
     * @param empty
     *            값이 빈 이름
     * @param duplicates
     *            그룹에 같은 제목이 둘 이상인 이름
     * @param others
     *            그룹 밖의 항목 수(이 명령의 메모리를 함께 지난 항목)
     * @param outsideSite
     *            그 가운데 사이트의 그룹({@code <사이트>/…}) 밖의 항목 수
     */
    record Selection(Map<String, byte[]> values, List<String> references, List<String> missing, List<String> empty,
            List<String> duplicates, int others, int outsideSite) implements AutoCloseable {

        /** 값을 0으로 덮는다. 여러 번 불러도 된다. */
        void wipe() {
            values.values()
                    .forEach(value -> Arrays.fill(value, (byte) 0));
        }

        /** {@link #wipe()}. */
        @Override
        public void close() {
            wipe();
        }
    }

    /** 칸 이름(머리 줄). */
    static final String GROUP = "Group";
    static final String TITLE = "Title";
    static final String PASSWORD = "Password";

    private static final byte QUOTE = '"';
    private static final byte COMMA = ',';
    private static final byte LF = '\n';
    private static final byte CR = '\r';
    private static final byte[] REFERENCE = "{REF:".getBytes(StandardCharsets.US_ASCII);

    /**
     * 그룹의 값을 고른다.
     *
     * @param csv
     *            {@code export --format csv}의 출력(UTF-8)
     * @param site
     *            사이트 코드(그룹 밖 항목 가운데 다른 사이트의 것을 세는 데만 쓴다)
     * @param group
     *            고를 그룹(root 그룹 아래의 경로, 예: {@code demo/prod}). 앞뒤의 {@code /}는 뗀다
     * @param names
     *            고를 항목 제목(서버의 이름)
     * @throws DevToolException
     *             CSV의 모양이 예상과 다르면 {@code 오류: …}(1). 값은 알림에 넣지 않는다
     */
    static Selection select(SecretBytes csv, String site, String group, List<String> names) {
        String target = strip(group);
        Set<String> wanted = new LinkedHashSet<>(names);
        Map<String, byte[]> found = new LinkedHashMap<>();
        Set<String> references = new LinkedHashSet<>();
        Set<String> empty = new LinkedHashSet<>();
        Set<String> duplicates = new LinkedHashSet<>();
        Set<String> seen = new LinkedHashSet<>();
        int others = 0;
        int outsideSite = 0;

        int groupColumn = -1;
        int titleColumn = -1;
        int passwordColumn = -1;
        boolean header = true;
        List<String> headerNames = new ArrayList<>();
        String rowGroup = "";
        String rowTitle = "";
        byte[] rowPassword = null;

        int length = csv.length();
        int pos = 0;
        // UTF-8 BOM(Windows의 도구가 붙이는 일이 있다)
        if (length >= 3 && csv.at(0) == (byte) 0xEF && csv.at(1) == (byte) 0xBB && csv.at(2) == (byte) 0xBF) {
            pos = 3;
        }
        int column = 0;
        try (SecretBytes field = new SecretBytes(256)) {
            while (pos < length) {
                // 빈 줄은 건너뛴다(항목이 아니다)
                if (column == 0 && (csv.at(pos) == CR || csv.at(pos) == LF)) {
                    pos++;
                    continue;
                }
                // 칸 하나
                field.reset();
                if (csv.at(pos) == QUOTE) {
                    pos++;
                    boolean closed = false;
                    while (pos < length) {
                        byte b = csv.at(pos);
                        if (b == QUOTE) {
                            if (pos + 1 < length && csv.at(pos + 1) == QUOTE) {
                                field.append(QUOTE);
                                pos += 2;
                                continue;
                            }
                            pos++;
                            closed = true;
                            break;
                        }
                        field.append(b);
                        pos++;
                    }
                    if (!closed) {
                        throw malformed("따옴표가 닫히지 않았습니다");
                    }
                } else {
                    while (pos < length) {
                        byte b = csv.at(pos);
                        if (b == COMMA || b == LF || b == CR) {
                            break;
                        }
                        field.append(b);
                        pos++;
                    }
                }
                // 칸의 뜻
                if (header) {
                    headerNames.add(text(field));
                } else if (column == groupColumn) {
                    rowGroup = text(field);
                } else if (column == titleColumn) {
                    rowTitle = text(field);
                } else if (column == passwordColumn) {
                    rowPassword = field.copy();
                }
                // 칸 뒤
                boolean rowEnd;
                if (pos >= length) {
                    rowEnd = true;
                } else if (csv.at(pos) == COMMA) {
                    pos++;
                    column++;
                    rowEnd = false;
                } else if (csv.at(pos) == CR || csv.at(pos) == LF) {
                    if (csv.at(pos) == CR) {
                        pos++;
                    }
                    if (pos < length && csv.at(pos) == LF) {
                        pos++;
                    }
                    rowEnd = true;
                } else {
                    throw malformed("따옴표 뒤에 글자가 있습니다");
                }
                if (!rowEnd) {
                    continue;
                }
                // 줄 끝
                if (header) {
                    groupColumn = headerNames.indexOf(GROUP);
                    titleColumn = headerNames.indexOf(TITLE);
                    passwordColumn = headerNames.indexOf(PASSWORD);
                    if (groupColumn < 0 || titleColumn < 0 || passwordColumn < 0) {
                        throw malformed("머리 줄에 Group·Title·Password 열이 없습니다");
                    }
                    header = false;
                } else {
                    if (column + 1 != headerNames.size()) {
                        throw malformed("열 수가 머리 줄과 다른 줄이 있습니다");
                    }
                    byte[] password = rowPassword == null ? new byte[0] : rowPassword;
                    String path = withoutRoot(rowGroup);
                    if (!path.equals(target)) {
                        others++;
                        if (!path.equals(site) && !path.startsWith(site + "/")) {
                            outsideSite++;
                        }
                        Arrays.fill(password, (byte) 0);
                    } else if (!wanted.contains(rowTitle)) {
                        Arrays.fill(password, (byte) 0);
                    } else if (!seen.add(rowTitle)) {
                        duplicates.add(rowTitle);
                        Arrays.fill(password, (byte) 0);
                    } else if (contains(password, REFERENCE)) {
                        references.add(rowTitle);
                        Arrays.fill(password, (byte) 0);
                    } else if (password.length == 0) {
                        empty.add(rowTitle);
                    } else {
                        found.put(rowTitle, password);
                    }
                }
                column = 0;
                rowGroup = "";
                rowTitle = "";
                rowPassword = null;
            }
        } catch (RuntimeException e) {
            found.values()
                    .forEach(value -> Arrays.fill(value, (byte) 0));
            if (rowPassword != null) {
                Arrays.fill(rowPassword, (byte) 0);
            }
            throw e;
        }
        if (header) {
            throw malformed("머리 줄이 없습니다");
        }
        // 같은 제목이 둘이면 먼저 고른 것도 넣지 않는다
        for (String name : duplicates) {
            byte[] value = found.remove(name);
            if (value != null) {
                Arrays.fill(value, (byte) 0);
            }
            references.remove(name);
            empty.remove(name);
        }
        Map<String, byte[]> ordered = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String name : wanted) {
            byte[] value = found.get(name);
            if (value != null) {
                ordered.put(name, value);
            } else if (!seen.contains(name)) {
                missing.add(name);
            }
        }
        return new Selection(ordered, List.copyOf(references), List.copyOf(missing), List.copyOf(empty),
                List.copyOf(duplicates), others, outsideSite);
    }

    /** 경로 앞뒤의 {@code /}를 뗀다. */
    static String strip(String group) {
        String path = group;
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    /** CSV의 Group 칸에서 root 그룹 이름(첫 세그먼트)을 뗀다. root 바로 아래의 항목은 빈 경로다. */
    static String withoutRoot(String group) {
        int slash = group.indexOf('/');
        return slash < 0 ? "" : group.substring(slash + 1);
    }

    /** 값 어디든 {@code part}가 있는가(참조는 값의 일부일 수도 있다: {@code abc{REF:P@I:…}}). */
    private static boolean contains(byte[] value, byte[] part) {
        for (int start = 0; start + part.length <= value.length; start++) {
            boolean same = true;
            for (int i = 0; i < part.length; i++) {
                if (value[start + i] != part[i]) {
                    same = false;
                    break;
                }
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    /** 비밀이 아닌 칸(머리 줄, 그룹, 제목)을 글자로. */
    private static String text(SecretBytes field) {
        return new String(field.array(), 0, field.length(), StandardCharsets.UTF_8);
    }

    private static DevToolException malformed(String why) {
        return DevToolException.fail("오류: keepassxc-cli가 출력한 CSV의 형식이 예상과 다릅니다(" + why + "). 서버에는 아무것도 저장하지 않았습니다");
    }
}

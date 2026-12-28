package dev.isaacwell.kasl.devtools.site.upgradecheck;

import java.util.ArrayList;
import java.util.List;

/**
 * 줄 단위 차이를 unified diff 모양({@code ---}, {@code +++}, {@code @@})으로 만든다. 꺼낸 부품의 두 버전을 비교하는 데 쓴다(파일이 작아 가장 긴 공통 부분열로
 * 충분하다). 라이브러리(java-diff-utils)는 사이트에 내보내는 이 모듈에 들이지 않는다.
 */
final class LineDiff {

    private static final int CONTEXT = 3;

    private LineDiff() {
    }

    /** 차이. 같으면 빈 문자열. */
    static String unified(String oldName, String oldText, String newName, String newText) {
        List<String> a = lines(oldText);
        List<String> b = lines(newText);
        List<Op> ops = ops(a, b);
        if (ops.stream()
                .allMatch(op -> op.kind == ' ')) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        out.append("--- ")
                .append(oldName)
                .append('\n')
                .append("+++ ")
                .append(newName)
                .append('\n');
        int i = 0;
        while (i < ops.size()) {
            if (ops.get(i).kind == ' ') {
                i++;
                continue;
            }
            int start = Math.max(0, i - CONTEXT);
            int end = i;
            int lastChange = i;
            while (end < ops.size() && (ops.get(end).kind != ' ' || end - lastChange <= 2 * CONTEXT)) {
                if (ops.get(end).kind != ' ') {
                    lastChange = end;
                }
                end++;
            }
            end = Math.min(ops.size(), lastChange + CONTEXT + 1);
            int oldStart = ops.get(start).oldLine;
            int newStart = ops.get(start).newLine;
            int oldCount = 0;
            int newCount = 0;
            for (int k = start; k < end; k++) {
                char kind = ops.get(k).kind;
                if (kind != '+') {
                    oldCount++;
                }
                if (kind != '-') {
                    newCount++;
                }
            }
            out.append("@@ -")
                    .append(oldStart + 1)
                    .append(',')
                    .append(oldCount)
                    .append(" +")
                    .append(newStart + 1)
                    .append(',')
                    .append(newCount)
                    .append(" @@\n");
            for (int k = start; k < end; k++) {
                out.append(ops.get(k).kind)
                        .append(ops.get(k).text)
                        .append('\n');
            }
            i = end;
        }
        return out.toString();
    }

    private static List<String> lines(String text) {
        String normalized = text.replace("\r\n", "\n");
        if (normalized.endsWith("\n")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.isEmpty() ? List.of() : List.of(normalized.split("\n", -1));
    }

    private static List<Op> ops(List<String> a, List<String> b) {
        int[][] lcs = new int[a.size() + 1][b.size() + 1];
        for (int i = a.size() - 1; i >= 0; i--) {
            for (int j = b.size() - 1; j >= 0; j--) {
                lcs[i][j] = a.get(i)
                        .equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<Op> ops = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < a.size() || j < b.size()) {
            if (i < a.size() && j < b.size() && a.get(i)
                    .equals(b.get(j))) {
                ops.add(new Op(' ', a.get(i), i, j));
                i++;
                j++;
            } else if (i < a.size() && (j == b.size() || lcs[i + 1][j] >= lcs[i][j + 1])) {
                ops.add(new Op('-', a.get(i), i, j));
                i++;
            } else {
                ops.add(new Op('+', b.get(j), i, j));
                j++;
            }
        }
        return ops;
    }

    private record Op(char kind, String text, int oldLine, int newLine) {
    }
}

package dev.isaacwell.kasl.repotools.checkpins;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 이미지 취약점 검사에서 받아들인 취약점의 목록({@value #FILE}). 한 줄에 {@code <이름> <대상> <만료일> <근거>}를 적는다.
 *
 * <ul>
 * <li>대상: 취약점 번호({@code CVE-…}) 하나이거나 {@code <경로>|<패키지>|<들어 있는 버전>}(그 파일의 그 패키지 그 버전에서 나온 취약점 모두).
 * <li>만료일: 오늘부터 {@value #MAX_DAYS}일 안이어야 한다. 만료일이 지난 줄이 있으면 점검이 다시 실패한다.
 * </ul>
 */
public final class AcceptedList {

    /** 받아들인 것의 목록(저장소 루트에 대한 경로). */
    public static final String FILE = "scripts/pins-accepted.txt";

    /** 만료일로 적을 수 있는 가장 먼 날(오늘부터 며칠 뒤). 경로 단위로 받아들이면 그 파일의 새 취약점도 함께 받아들이므로 길게 두지 않는다. */
    public static final int MAX_DAYS = 90;

    private static final Pattern CVE = Pattern.compile("CVE-\\d{4}-\\d{4,}");

    /**
     * 받아들인 것 하나.
     *
     * @param name
     *            대상 목록의 이름
     * @param id
     *            취약점 번호(CVE) 또는 {@code <경로>|<패키지>|<버전>}
     * @param until
     *            만료일(그날까지 받아들인다)
     * @param reason
     *            근거
     */
    public record Entry(String name, String id, LocalDate until, String reason) {

        /** 그날 아직 받아들이는가. */
        public boolean active(LocalDate today) {
            return !today.isAfter(until);
        }

        /** 그 취약점을 받아들이는가. 대상이 경로 형식이면 경로·패키지·버전이 모두 같아야 한다. */
        public boolean matches(ImageScan.Finding finding) {
            String[] parts = id.split("\\|", -1);
            if (parts.length == 3) {
                return parts[0].equals(finding.target()) && parts[1].equals(finding.pkg()) && parts[2].equals(finding
                        .installed());
            }
            return id.equals(finding.id());
        }
    }

    private AcceptedList() {
    }

    /** 목록을 읽는다. 파일이 없으면 빈 목록. 형식이 틀리거나 만료일이 너무 멀면 {@link IllegalArgumentException}. */
    public static List<Entry> read(Path file, LocalDate today) {
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8), today);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Entry> parse(String text, LocalDate today) {
        List<Entry> entries = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String where = FILE + " " + (index + 1) + "번째 줄: ";
            String[] fields = line.split("\\s+", 4);
            if (fields.length < 4 || fields[3].isBlank()) {
                throw new IllegalArgumentException(where + "이름, 대상, 만료일, 근거가 있어야 합니다: " + line);
            }
            if (!validTarget(fields[1])) {
                throw new IllegalArgumentException(where + "대상은 CVE-<연도>-<번호>이거나 <경로>|<패키지>|<버전>입니다: "
                        + fields[1]);
            }
            LocalDate until;
            try {
                until = LocalDate.parse(fields[2]);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(where + "만료일은 YYYY-MM-DD입니다: " + fields[2], e);
            }
            if (until.isAfter(today.plusDays(MAX_DAYS))) {
                throw new IllegalArgumentException(where + "만료일은 오늘부터 " + MAX_DAYS + "일 안(" + today.plusDays(MAX_DAYS)
                        + "까지)으로 적습니다: " + fields[2]);
            }
            entries.add(new Entry(fields[0], fields[1], until, fields[3].strip()));
        }
        return List.copyOf(entries);
    }

    private static boolean validTarget(String target) {
        if (!target.contains("|")) {
            return CVE.matcher(target)
                    .matches();
        }
        String[] parts = target.split("\\|", -1);
        if (parts.length != 3) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty()) {
                return false;
            }
        }
        return true;
    }
}

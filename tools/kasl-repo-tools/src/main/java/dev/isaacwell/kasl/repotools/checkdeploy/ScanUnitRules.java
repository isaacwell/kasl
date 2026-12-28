package dev.isaacwell.kasl.repotools.checkdeploy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * ⑨ 악성프로그램 검사의 권한. 앱 컨테이너도 clamd의 소켓에 쓸 수 있으므로 clamd에게는 모든 파일을 읽는 권한을 주지 않는다. 전체 검사는 검사 작업(root)이 파일을 열어 clamd에
 * 넘긴다({@code clamdscan --fdpass}).
 *
 * <p>
 * 파일을 여는 쪽이 검사 작업이므로 그 유닛이 보는 파일 시스템이 곧 검사 범위다. {@code PrivateTmp=yes}면 서버의 {@code /tmp}·{@code /var/tmp} 대신 빈 폴더를 보게
 * 되어 그 두 곳의 검사가 조용히 빠진다.
 */
final class ScanUnitRules {

    static final String CLAMD_DROP_IN = "infra/server/host/systemd/clamav-daemon.service.d-kasl.conf";
    static final String SCAN_SCRIPT = "infra/server/host/kasl-malware-scan";
    static final String CLAMD_CONF = "infra/server/host/etc/clamd.conf";
    /** 서버의 파일을 열어 clamd에 넘기는 유닛. 이 유닛만 {@code PrivateTmp=yes}를 쓰지 않는다. */
    static final List<String> SCAN_UNITS = List.of("kasl-malware-scan@.service", "kasl-malware-scan-images@.service");

    private ScanUnitRules() {
    }

    /** 어긋난 것을 한 줄에 하나씩. 없으면 빈 목록. */
    static List<String> problems(Path root) {
        List<String> problems = new ArrayList<>();
        Path clamd = root.resolve(CLAMD_DROP_IN);
        // 빈 값이어야 한다: 줄이 없으면 systemd의 기본값(모든 capability)이 된다
        requireLines(problems, "clamav-daemon.service", clamd, "User=clamav", "AmbientCapabilities=",
                "CapabilityBoundingSet=", "NoNewPrivileges=yes", "ProtectSystem=strict");
        // 소켓으로 받은 종료 명령은 정상 종료라 on-failure로는 다시 뜨지 않는다
        requireLines(problems, "clamav-daemon.service", clamd, "Restart=always");
        // 업로드 검사와 압축 풀기는 /tmp에 임시 파일을 쓴다. ProtectSystem=strict만으로는 /tmp도 읽기 전용이다
        requireLines(problems, "clamav-daemon.service", clamd, "PrivateTmp=yes");
        if (Checker.grep(clamd, "^[^#]*CAP_")) {
            problems.add("clamav-daemon.service: clamd에 capability를 줍니다");
        }
        for (String name : SCAN_UNITS) {
            Path unit = root.resolve("infra/server/host/systemd/" + name);
            // 소켓은 0660 clamav:clamav다. CAP_DAC_OVERRIDE가 없는 root는 그 그룹이어야 연결할 수 있다
            requireLines(problems, name, unit, "SupplementaryGroups=clamav", "PrivateTmp=no");
            if (!Checker.grep(unit, "^RuntimeDirectory=kasl-malware-scan")) {
                problems.add(name + ": 중간 파일을 둘 RuntimeDirectory가 없습니다");
            }
            if (!Checker.grep(unit, "^CapabilityBoundingSet=.*CAP_DAC_READ_SEARCH")) {
                problems.add(name + ": 서버의 파일을 열 CAP_DAC_READ_SEARCH가 없습니다");
            }
        }
        if (!Checker.grep(root.resolve(SCAN_SCRIPT), "^clamdscan --fdpass .*--file-list=")) {
            problems.add("kasl-malware-scan: clamdscan에 --fdpass를 주지 않습니다(clamd는 경로만으로는 파일을 읽지 못합니다)");
        }
        // 기본값은 15단계다. 이미지 저장소의 node_modules나 사용자 홈은 쉽게 넘고, 넘은 폴더는 종료 코드 0으로 조용히 빠진다
        requireLines(problems, "clamd.conf", root.resolve(CLAMD_CONF), "MaxDirectoryRecursion 0");
        return problems;
    }

    private static void requireLines(List<String> problems, String name, Path file, String... lines) {
        for (String line : lines) {
            if (!Checker.hasLine(file, line)) {
                problems.add(name + ": " + line + " 가 없습니다");
            }
        }
    }
}

package dev.isaacwell.kasl.infra.secretspush;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.SemVer;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * {@code keepassxc-cli}를 부르는 명령과 보관소를 여는 선택. 찾는 차례: {@code operator.conf}의 {@code KEEPASSXC_CLI} → {@code PATH}의
 * {@code keepassxc-cli} → macOS 공식 설치 파일의 자리({@value #MAC_APP}).
 *
 * @param command
 *            {@code keepassxc-cli}를 부르는 낱말들
 * @param database
 *            보관소 파일
 * @param yubikey
 *            {@code --yubikey}의 값. 없으면 null
 * @param keyFile
 *            {@code --key-file}의 값. 없으면 null
 */
record KeePassCli(List<String> command, Path database, @Nullable String yubikey, @Nullable Path keyFile) {

    /** macOS에서 KeePassXC 공식 설치 파일(dmg)이 두는 자리. 이 자리의 CLI는 PATH에 없다. */
    static final String MAC_APP = "/Applications/KeePassXC.app/Contents/MacOS/keepassxc-cli";

    /** 확인한 가장 낮은 버전. */
    static final String MIN_VERSION = "2.7.4";

    KeePassCli {
        command = List.copyOf(command);
    }

    /**
     * {@code keepassxc-cli}를 부르는 명령을 찾는다.
     *
     * @param configured
     *            {@code KEEPASSXC_CLI}의 낱말들(없으면 빈 목록)
     * @param onPath
     *            {@code PATH}에서 이름으로 찾기
     * @param macApp
     *            macOS 자리의 파일이 실행할 수 있는가
     * @throws DevToolException
     *             찾지 못하면 설치·설정 안내와 함께 {@code 오류: …}(1)
     */
    static List<String> find(List<String> configured, Os os, Function<String, Optional<Path>> onPath,
            Predicate<String> macApp) {
        if (!configured.isEmpty()) {
            return configured;
        }
        if (onPath.apply("keepassxc-cli")
                .isPresent()) {
            return List.of("keepassxc-cli");
        }
        if (os == Os.MAC && macApp.test(MAC_APP)) {
            return List.of(MAC_APP);
        }
        throw DevToolException.fail("오류: keepassxc-cli를 찾지 못했습니다. KeePassXC를 설치하거나, 설치한 자리를 "
                + OperatorConf.DISPLAY_PATH + "의 KEEPASSXC_CLI에 입력하세요(예: KEEPASSXC_CLI=flatpak run"
                + " --command=keepassxc-cli org.keepassxc.KeePassXC)");
    }

    /** 실제 PC에서 찾는다. */
    static List<String> find(List<String> configured) {
        return find(configured, Os.current(), Tools::find,
                path -> Files.isExecutable(Path.of(path)));
    }

    /** 보관소를 여는 선택: {@code --yubikey <슬롯>}, {@code --key-file <파일>}. 셸을 거치지 않고 인자 목록으로만 넘긴다. */
    List<String> unlockOptions() {
        List<String> options = new ArrayList<>();
        if (keyFile != null) {
            options.add("--key-file");
            options.add(keyFile.toString());
        }
        if (yubikey != null) {
            options.add("--yubikey");
            options.add(yubikey);
        }
        return options;
    }

    /** 보관소에서 값 하나를 꺼내는 명령(Password 칸만 표준 출력으로 낸다). */
    List<String> show(String entry) {
        List<String> line = new ArrayList<>(command);
        line.add("show");
        line.add("--show-protected");
        line.add("--attributes");
        line.add("Password");
        line.addAll(unlockOptions());
        line.add(database.toString());
        line.add(entry);
        return List.copyOf(line);
    }

    /** 보관소 전체를 CSV로 표준 출력에 내는 명령(보관소를 한 번만 연다). 출력은 {@link KeePassExport}가 바이트로 읽는다. */
    List<String> export() {
        List<String> line = new ArrayList<>(command);
        line.add("export");
        line.add("--format");
        line.add("csv");
        line.addAll(unlockOptions());
        line.add(database.toString());
        return List.copyOf(line);
    }

    /** 버전을 묻는 명령. */
    List<String> version() {
        List<String> line = new ArrayList<>(command);
        line.add("--version");
        return List.copyOf(line);
    }

    /**
     * {@code --version}의 출력이 {@link #MIN_VERSION} 이상인지 본다. {@code export --format csv}의 칸과 따옴표 규칙, 보관소를 여는 선택을 이 버전에서
     * 확인했다.
     *
     * @throws DevToolException
     *             낮거나 읽지 못하면 {@code 오류: …}(1)
     */
    static void requireVersion(String output) {
        String first = output.strip()
                .lines()
                .findFirst()
                .orElse("")
                .strip();
        SemVer version = SemVer.tryParse(first);
        if (version == null || version.compareTo(SemVer.parse(MIN_VERSION)) < 0) {
            throw DevToolException.fail("오류: keepassxc-cli " + MIN_VERSION + " 이상이 필요합니다(지금 "
                    + (first.isEmpty() ? "버전을 알 수 없음" : first)
                    + "). 보관소를 한 번에 읽는 CSV 내보내기의 모양을 이 버전부터 확인했습니다. KeePassXC를 업데이트하세요");
        }
    }

    /** {@code keepassxc-cli}가 실패했을 때(보관소를 열지 못함, 항목 없음)의 안내. */
    static List<String> failureHint(int exitCode) {
        return List.of("오류: 비밀 값 보관소에서 값을 읽지 못했습니다(keepassxc-cli 종료 코드 " + exitCode + ").",
                "  YubiKey로 잠근 보관소면 슬롯을 지정하세요: --yubikey 2 또는 " + OperatorConf.DISPLAY_PATH
                        + "의 KEEPASS_YUBIKEY=2",
                "  키 파일을 건 보관소면: --key-file <파일> 또는 " + OperatorConf.DISPLAY_PATH + "의 KEEPASS_KEY_FILE=<파일>",
                "  YubiKey를 꽂았는지, 키가 깜박일 때 터치했는지 확인하세요.",
                "  보관소가 열렸는데 항목이 없다는 알림이면 그룹과 항목 이름을 확인하세요(keepassxc-cli가 위에 이유를 출력했습니다).");
    }
}

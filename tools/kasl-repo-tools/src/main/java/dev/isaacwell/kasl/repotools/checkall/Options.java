package dev.isaacwell.kasl.repotools.checkall;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.e2econtainer.EngineScope;

/**
 * {@code check all}의 옵션.
 *
 * @param only
 *            {@code --only}의 값(쉼표로 나눈 단계 이름이나 묶음 이름 {@code ui}·{@code ui-core}·{@code ui-demo}). 없으면 빈 글
 * @param skip
 *            {@code --skip}의 값
 * @param jobs
 *            {@code --jobs}의 값: 대기열에서 동시에 도는 작업 수의 상한. 없으면 null(예산만으로 정한다)
 * @param traceFirstRun
 *            {@code --trace-first-run}: 화면 E2E·실제 서버 E2E를 첫 실행부터 기록한다(실패한 테스트의 trace를 남기고 다시 돌리지 않는다). 주지 않으면 첫 실행은
 *            trace·스크린샷 없이, 실패한 테스트만 기록을 켜고 다시 돌린다
 * @param publicTree
 *            {@code --public-tree}: 지금 커밋에서 공개 트리를 꺼내({@code build public-tree}와 같은 확인) 그 안에서 같은 옵션에 {@code --strict}를
 *            더해 돌린다
 * @param strict
 *            {@code --strict}: {@code --fail-on-skipped}에 더해 {@code --only}·{@code --skip}으로 뺀 단계도 건너뛴 검사로 세어 실패한다(모든
 *            단계가 돌고 건너뛴 검사가 하나도 없어야 통과)
 * @param failOnSkipped
 *            {@code --fail-on-skipped}: 선택한 단계 안에 건너뛴 검사가 있으면 실패한다. {@code --only}·{@code --skip}으로 뺀 단계는 세지 않는다(CI처럼
 *            단계를 나눠 돌릴 때)
 * @param allEngines
 *            {@code --all-engines}: 화면 E2E와 실제 서버 E2E를 세 엔진으로 돌린다. 주지 않으면 Chromium 하나다({@code --strict}면 주지 않아도 세 엔진.
 *            {@link #everyEngine})
 * @param passthrough
 *            {@code --clean-clone}·{@code --public-tree}가 복제본·공개 트리의 {@code check all}에 넘기는 옵션
 */
record Options(String only, String skip, boolean failFast, boolean strict, boolean failOnSkipped,
        boolean requireGitleaks,
        boolean cleanClone, boolean publicTree, boolean selftestFake, @Nullable Integer jobs, boolean traceFirstRun,
        boolean allEngines,
        boolean list,
        boolean help,
        List<String> passthrough) {

    private static final Pattern POSITIVE = Pattern.compile("[1-9][0-9]*");

    /** 옵션이 틀렸다. 알림을 표준 오류에 찍고 2로 끝난다. */
    static final class UsageException extends Exception {

        private static final long serialVersionUID = 1L;

        private final boolean withUsage;

        UsageException(String message, boolean withUsage) {
            super(message);
            this.withUsage = withUsage;
        }

        /** 알림 뒤에 사용법을 찍는가. */
        boolean withUsage() {
            return withUsage;
        }
    }

    static String usage() {
        return "사용법: ./kasl-repo check all [--strict | --fail-on-skipped] [--clean-clone | --public-tree] [--only a,b] [--skip a,b] [--fail-fast] [--jobs N] "
                + "[--all-engines] [--trace-first-run] [--require-gitleaks] [--list]\n"
                + "  단계   " + String.join(", ", Stages.ALL)
                + "\n  묶음   ui(ui-core-*, ui-demo-*), ui-core, ui-demo(기본은 그 가운데 Chromium만)"
                + "\n\n  화면 E2E(ui-*)와 실제 서버 E2E(e2e)의 기본은 Chromium 하나입니다. Firefox·WebKit 단계는 --all-engines나 --strict일 때, 또는 --only에 단계 이름(예: ui-core-webkit)을 적었을 때 돕니다."
                + "\n  화면 E2E와 실제 서버 E2E는 trace·스크린샷 없이 돌리고, 실패한 테스트만 기록을 켜고 다시 돌립니다"
                + "(다시 돌려 통과해도 실패이고 요약에 불안정 의심으로 적습니다)."
                + "\n\n  --all-engines       화면 E2E와 실제 서버 E2E를 세 엔진으로 돌립니다"
                + "\n  --fail-on-skipped   선택한 단계 안에 건너뛴 검사가 있으면 실패합니다(--only·--skip으로 뺀 단계는 세지 않습니다)"
                + "\n  --strict            --fail-on-skipped에 더해 뺀 단계도 건너뜀으로 셉니다(모든 단계가 돌고 건너뛴 검사가 없어야 통과). 화면 E2E와 실제 서버 E2E는 세 엔진입니다"
                + "\n  --trace-first-run   첫 실행부터 기록합니다(실패한 테스트의 trace를 남기고 다시 돌리지 않습니다. 불안정한 실패의 자료가 필요할 때)";
    }

    /** 앞에서부터 읽는다. {@code --list}, {@code --help}를 만나면 뒤의 인자를 보지 않고 멈춘다. */
    static Options parse(List<String> args) throws UsageException {
        String only = "";
        String skip = "";
        boolean failFast = false;
        boolean strict = false;
        boolean failOnSkipped = false;
        boolean requireGitleaks = false;
        boolean cleanClone = false;
        boolean publicTree = false;
        boolean selftestFake = false;
        Integer jobs = null;
        boolean traceFirstRun = false;
        boolean allEngines = false;
        List<String> passthrough = new ArrayList<>();
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            String value = index + 1 < args.size() ? args.get(index + 1) : "";
            switch (arg) {
                case "--only" -> {
                    only = value;
                    passthrough.add(arg);
                    passthrough.add(value);
                    index++;
                }
                case "--skip" -> {
                    skip = value;
                    passthrough.add(arg);
                    passthrough.add(value);
                    index++;
                }
                case "--jobs" -> {
                    if (!POSITIVE.matcher(value)
                            .matches()) {
                        throw new UsageException("--jobs에는 1 이상의 정수를 주세요: " + value, false);
                    }
                    try {
                        jobs = Integer.valueOf(value);
                    } catch (NumberFormatException e) {
                        throw new UsageException("--jobs에는 1 이상의 정수를 주세요: " + value, false);
                    }
                    passthrough.add(arg);
                    passthrough.add(value);
                    index++;
                }
                case "--fail-fast" -> {
                    failFast = true;
                    passthrough.add(arg);
                }
                case "--strict" -> {
                    strict = true;
                    passthrough.add(arg);
                }
                case "--fail-on-skipped" -> {
                    failOnSkipped = true;
                    passthrough.add(arg);
                }
                case "--require-gitleaks" -> {
                    requireGitleaks = true;
                    passthrough.add(arg);
                }
                case "--trace-first-run" -> {
                    traceFirstRun = true;
                    passthrough.add(arg);
                }
                case EngineScope.OPTION -> {
                    allEngines = true;
                    passthrough.add(arg);
                }
                case "--clean-clone" -> cleanClone = true;
                case "--public-tree" -> publicTree = true;
                case "--selftest-fake" -> selftestFake = true;
                case "--list" -> {
                    return new Options(only, skip, failFast, strict, failOnSkipped, requireGitleaks, cleanClone,
                            publicTree,
                            selftestFake, jobs,
                            traceFirstRun, allEngines, true, false, List.copyOf(passthrough));
                }
                case "-h", "--help" -> {
                    return new Options(only, skip, failFast, strict, failOnSkipped, requireGitleaks, cleanClone,
                            publicTree,
                            selftestFake, jobs,
                            traceFirstRun, allEngines, false, true, List.copyOf(passthrough));
                }
                default -> throw new UsageException("", true);
            }
        }
        Options options = new Options(only, skip, failFast, strict, failOnSkipped, requireGitleaks, cleanClone,
                publicTree,
                selftestFake, jobs,
                traceFirstRun, allEngines, false, false, List.copyOf(passthrough));
        if (cleanClone && publicTree) {
            throw new UsageException("--clean-clone과 --public-tree는 함께 쓰지 않습니다", true);
        }
        for (String name : named(only + "," + skip)) {
            if (!Stages.known(name)) {
                throw new UsageException("모르는 단계: " + name, true);
            }
        }
        return options;
    }

    /** 쉼표로 나눈 목록에 적힌 이름들(묶음 이름은 풀지 않는다). */
    private static List<String> named(String list) {
        List<String> names = new ArrayList<>();
        for (String name : list.split(",", -1)) {
            if (!name.isBlank()) {
                names.add(name.strip());
            }
        }
        return names;
    }

    /** 쉼표로 나눈 이름 목록에 그 단계가 있는가. 묶음 이름은 그 단계들로 푼다({@link Stages#expand}). 고르기와 요약이 이 한 함수를 쓴다. */
    static boolean listed(String list, String step) {
        return Stages.expand(list)
                .contains(step);
    }

    /** 화면 E2E와 실제 서버 E2E를 세 엔진으로 돌리는가: {@code --all-engines}나 {@code --strict}(릴리스 전). */
    boolean everyEngine() {
        return allEngines || strict;
    }

    /** 돌릴 단계인가: {@code --only}·{@code --skip}으로 뺀 단계도, 기본 실행에서 빼는 엔진의 단계도 아니다. */
    boolean selected(String step) {
        return (only.isEmpty() || listed(only, step)) && !listed(skip, step) && !otherEngine(step);
    }

    /**
     * 기본 실행에서 빼는 엔진(Firefox·WebKit)의 화면 E2E 단계인가. 세 엔진을 돌리는 실행과 {@code --only}에 그 단계의 이름을 그대로 적은 실행에서는 빼지 않는다. 묶음 이름은
     * {@code test ui core}처럼 기본이 Chromium이다.
     */
    boolean otherEngine(String step) {
        Stages.UiTask ui = Stages.ui(step);
        return ui != null && !ui.engine()
                .equals(EngineScope.DEFAULT) && !everyEngine() && !named(only).contains(step);
    }

    /** 실제 서버 E2E 단계가 돌릴 엔진. */
    List<String> realEngines() {
        return EngineScope.engines(everyEngine());
    }
}

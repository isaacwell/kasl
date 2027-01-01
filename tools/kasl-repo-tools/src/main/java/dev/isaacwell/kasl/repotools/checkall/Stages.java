package dev.isaacwell.kasl.repotools.checkall;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.repotools.e2econtainer.EngineScope;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;
import dev.isaacwell.kasl.repotools.taskqueue.Costs;
import dev.isaacwell.kasl.repotools.taskqueue.Scheduler;
import dev.isaacwell.kasl.repotools.taskqueue.TaskSpec;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 단계의 이름과 순서, 대기열 작업의 비용과 예상 시간, 예산 재기. 순수한 계산만 둔다.
 */
final class Stages {

    /** 앞 단계. 요약의 순서다(도는 차례는 {@link #FRONT_GROUPS}). */
    static final List<String> FRONT = List.of("leaks", "manual-operator", "backend", "frontend");

    /**
     * 앞 단계가 도는 차례. 바깥 목록은 차례로 돌고, 한 묶음 안의 단계는 함께 돈다.
     * <ul>
     * <li>leaks와 backend: 함께 돈다. leaks는 git이 무시하지 않는 파일과 자기 작업 폴더({@code build/check-leaks})만, backend는 무시되는 빌드 폴더만 쓴다.
     * 저장소를 걷는 테스트는 {@code build/}에 들어가지 않는다.
     * <li>manual-operator: backend 앞에 혼자 돈다. 둘 다 프론트 의존성이 없으면(깨끗한 복제본) {@code npm ci}를 하므로 같은 폴더에 동시에 설치하지 않게 한다.
     * <li>backend와 frontend: 겹치지 않는다.
     * </ul>
     */
    static final List<List<String>> FRONT_GROUPS = List.of(List.of("manual-operator"), List.of("backend", "leaks"),
            List.of("frontend"));

    /** 대기열 작업(뒤 단계). 준비 뒤에 한 대기열에서 예산에 맞춰 함께 돈다. 이 순서는 요약의 순서다(도는 순서는 {@link #ESTIMATE}가 정한다). */
    static final List<String> QUEUE = List.of("ui-core-chromium", "ui-core-firefox", "ui-core-webkit",
            "ui-demo-chromium",
            "ui-demo-firefox", "ui-demo-webkit", "e2e", "new-site", "upgrade", "deploy", "code", "schema-sql",
            "public-api", "dependency-locks");

    /** 모든 단계. 요약의 순서다. */
    static final List<String> ALL = Stream.concat(FRONT.stream(), QUEUE.stream())
            .toList();

    /** {@code --only}·{@code --skip}이 받는 묶음 이름과 그 단계들. */
    static final Map<String, List<String>> GROUPS = Map.of("ui",
            List.of("ui-core-chromium", "ui-core-firefox", "ui-core-webkit", "ui-demo-chromium", "ui-demo-firefox",
                    "ui-demo-webkit"),
            "ui-core", List.of("ui-core-chromium", "ui-core-firefox", "ui-core-webkit"), "ui-demo",
            List.of("ui-demo-chromium", "ui-demo-firefox", "ui-demo-webkit"));

    /** 준비의 이름. 기록은 {@code prepare.log}. */
    static final String PREPARE = "prepare";

    /**
     * 대기열 작업의 예상 시간(초). 대기열의 순서만 정한다(긴 것이 앞). CPU 12개·메모리 31GB인 리눅스 PC에서 전체 검사를 돌려, 각 작업이 대기열 안에서 다른 작업과 함께 돈 시간을 잰
     * 값이다(2026-12-26). 테스트가 늘면 달라지므로, 요약의 실제 시간과 순서가 달라질 만큼 벌어지면 다시 적는다.
     * <ul>
     * <li>e2e: 세 엔진으로 돌 때의 값이다. Chromium 하나면 {@link #E2E_SINGLE_ENGINE_SECONDS}를 쓴다.
     * <li>dependency-locks: 빈 캐시로 다시 돌 때의 값이다. 입력이 마지막 통과 때와 같으면 1초에 끝나지만, 다시 돌 때 늦게 시작하면 대기열이 그만큼 늦게 끝난다.
     * <li>schema-sql: 바뀐 것이 없을 때의 값이다.
     * <li>public-api: 커밋된 목록 파일만 읽어 비교하므로 1초다.
     * </ul>
     * taskqueue의 SchedulerTest가 같은 값을 쓴다: 바꾸면 함께 고친다.
     */
    static final Map<String, Integer> ESTIMATE = Map.ofEntries(Map.entry("ui-core-chromium", 774),
            Map.entry("ui-core-firefox", 1074), Map.entry("ui-core-webkit", 1326), Map.entry("ui-demo-chromium", 328),
            Map.entry("ui-demo-firefox", 447), Map.entry("ui-demo-webkit", 406), Map.entry("e2e", 1481),
            Map.entry("new-site", 765), Map.entry("upgrade", 146), Map.entry("deploy", 257), Map.entry("code", 31),
            Map.entry("schema-sql", 1), Map.entry("public-api", 1), Map.entry("dependency-locks", 444));

    /**
     * Chromium 하나로 도는 e2e의 예상 시간(초). 같은 PC에서 {@code test e2e demo --project=chromium}을 돌린 시간 1,416초(2027-01-01, 통과한 테스트
     * 190개, 앞의 프론트 빌드와 jar 만들기 포함)를 올림했다. 전체 검사의 대기열 안에서 다시 재면 그 값으로 고친다.
     */
    static final int E2E_SINGLE_ENGINE_SECONDS = 1420;

    private static final double GIB = 1024.0 * 1024 * 1024;

    private Stages() {
    }

    /** 이름 목록(쉼표로 나눔)을 단계 이름으로 푼다: 묶음 이름({@link #GROUPS})은 그 단계들로. 모르는 이름은 그대로 둔다. */
    static List<String> expand(String list) {
        List<String> names = new ArrayList<>();
        for (String name : list.split(",", -1)) {
            String trimmed = name.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            names.addAll(GROUPS.getOrDefault(trimmed, List.of(trimmed)));
        }
        return names;
    }

    /** {@code --only}·{@code --skip}에 쓸 수 있는 이름인가(단계 이름이나 묶음 이름). */
    static boolean known(String name) {
        return ALL.contains(name) || GROUPS.containsKey(name);
    }

    /**
     * 대기열 작업의 비용과 예상 시간({@link Costs}). 화면 E2E는 엔진 하나짜리 작업이라 일꾼 비용을 쓴다.
     *
     * @param everyEngine
     *            실제 서버 E2E를 세 엔진으로 돌리는가({@link Options#everyEngine})
     */
    static TaskSpec spec(String task, boolean everyEngine) {
        long seconds = ESTIMATE.getOrDefault(task, 0);
        return switch (task) {
            case "ui-core-chromium", "ui-core-firefox", "ui-demo-chromium", "ui-demo-firefox" ->
                TaskSpec.browser(task, seconds, Costs.CHROMIUM_FIREFOX_WORKER);
            case "ui-core-webkit", "ui-demo-webkit" -> TaskSpec.browser(task, seconds, Costs.WEBKIT_WORKER);
            case "e2e" -> everyEngine
                    ? TaskSpec.fixed(task, seconds, Costs.E2E)
                    : TaskSpec.fixed(task, E2E_SINGLE_ENGINE_SECONDS, Costs.E2E_SINGLE_ENGINE);
            case "new-site" -> TaskSpec.fixed(task, seconds, Costs.NEW_SITE);
            case "upgrade" -> TaskSpec.fixed(task, seconds, Costs.UPGRADE);
            case "deploy" -> TaskSpec.fixed(task, seconds, Costs.DEPLOY);
            case "code" -> TaskSpec.fixed(task, seconds, Costs.CODE);
            case "schema-sql" -> TaskSpec.fixed(task, seconds, Costs.SCHEMA_SQL);
            case "public-api" -> TaskSpec.fixed(task, seconds, Costs.PUBLIC_API);
            case "dependency-locks" -> TaskSpec.fixed(task, seconds, Costs.DEPENDENCY_LOCKS);
            default -> throw new IllegalArgumentException("대기열 작업이 아닙니다: " + task);
        };
    }

    /** 대기열 작업들의 비용과 예상 시간. */
    static List<TaskSpec> specs(Collection<String> tasks, boolean everyEngine) {
        return tasks.stream()
                .map(task -> spec(task, everyEngine))
                .toList();
    }

    /** 화면 E2E 작업 하나: 묶음({@code core}, {@code demo})과 엔진. */
    record UiTask(String suite, String engine) {
    }

    /** 화면 E2E 작업이면 그 묶음과 엔진({@code ui-core-webkit} → core, webkit). 아니면 null. */
    static @Nullable UiTask ui(String task) {
        String[] parts = task.split("-", 3);
        return parts.length == 3 && parts[0].equals("ui") ? new UiTask(parts[1], parts[2]) : null;
    }

    /**
     * 돌지 않은 검사의 고정값(scripts/check-expected.txt)에서 이 단계의 이름. 실제 서버 E2E는 돌리는 엔진에 따라 Playwright의 실행 횟수가 달라 이름을 나눈다: 한 이름에
     * 두 줄을 두면 세 엔진을 돌려야 하는 실행이 하나만 돌고도 통과한다.
     */
    static String expectedName(String step, boolean everyEngine) {
        return step.equals("e2e") && !everyEngine ? "e2e-" + EngineScope.DEFAULT : step;
    }

    /**
     * 준비가 만들 것. {@code styleguide}는 코어 화면 E2E가 보는 개발 모드 번들이다({@code npm run e2e:bundle}). 단계는
     * {@code KASL_E2E_SKIP_BUILD=1}로 이것을 다시 만들지 않고, 지금 소스로 만든 번들인지만 확인한다.
     */
    record PrepareParts(boolean core, boolean demo, boolean devJar, boolean releaseJar, boolean sellingJar,
            boolean styleguide) {

        /** {@code == 준비 시작: …}에 찍는 설명. */
        String describe() {
            List<String> parts = new ArrayList<>();
            if (core) {
                parts.add("코어 프론트 빌드");
            }
            if (demo) {
                parts.add("데모 프론트 빌드");
            }
            if (styleguide) {
                parts.add("스타일 가이드 E2E 번들");
            }
            if (devJar) {
                parts.add("데모의 개발용 실행 jar");
            }
            if (releaseJar) {
                parts.add("데모의 배포용 실행 jar");
            }
            if (sellingJar) {
                parts.add("판매하는 데모의 실행 jar");
            }
            return parts.isEmpty() ? "frontend가 만든 코어 dist를 씁니다" : String.join(", ", parts);
        }
    }

    /** 이 단계가 브라우저(컨테이너)를 띄우는가. 전체 검사가 시작 전에 Playwright 버전과 이미지를 볼지 정한다. */
    static boolean usesBrowsers(String step) {
        return step.startsWith("ui-") || step.equals("new-site") || step.equals("e2e");
    }

    /** 이 대기열 작업이 준비의 산출물을 읽는가. */
    static boolean needsPrepare(String step) {
        return step.startsWith("ui-") || switch (step) {
            case "new-site", "e2e", "upgrade" -> true;
            default -> false;
        };
    }

    /**
     * 고른 대기열 작업이 읽는 것만 만든다. frontend가 이번 실행에서 통과했으면 코어 dist는 이미 새것이다({@code ./kasl-repo build frontend}가 빌드한다).
     */
    static PrepareParts prepareParts(List<String> selectedTasks, boolean frontendPassed) {
        boolean core = false;
        boolean demo = false;
        boolean devJar = false;
        boolean releaseJar = false;
        boolean sellingJar = false;
        boolean styleguide = false;
        for (String step : selectedTasks) {
            if (step.startsWith("ui-core-")) {
                core = true;
                styleguide = true;
            } else if (step.startsWith("ui-demo-")) {
                core = true;
                demo = true;
            } else {
                switch (step) {
                    case "new-site" -> core = true;
                    case "e2e", "upgrade" -> {
                        core = true;
                        demo = true;
                        // 실제 서버 E2E는 개발용 실행 jar를, 업그레이드 검사는 배포하는 실행 jar를 읽는다
                        devJar |= step.equals("e2e");
                        releaseJar |= step.equals("upgrade");
                        // 판매하는 사이트는 실제 서버 E2E의 넷째 구성만 실행한다
                        sellingJar |= step.equals("e2e");
                    }
                    default -> {
                        // 준비가 필요 없다
                    }
                }
            }
        }
        return new PrepareParts(core && !frontendPassed, demo, devJar, releaseJar, sellingJar, styleguide);
    }

    /** 잰 예산과 그것을 알리는 줄. */
    record Measured(Budget budget, List<String> lines) {
    }

    /**
     * podman machine의 종류. 머신 크기를 키우는 방법이 다르다. WSL2 위의 머신은 {@code podman machine set}이 CPU·메모리를 바꾸지 못하고(Podman 6.2:
     * "changing CPUs/memory not supported for WSL machines") {@code %USERPROFILE%\.wslconfig}의 한도를 따른다.
     */
    enum MachineKind {
        /** WSL2 위의 머신. */
        WSL,
        /**
         * Windows의 Hyper-V 위의 머신. {@code podman machine set}으로 바꾸지만 머신 관리에 관리자 권한(또는 Hyper-V Administrators 그룹)이 필요하다.
         * 보통 창에서는 "Hyper-V machines require Hyper-V admin rights" 경고로 막히고, {@code podman info}·{@code podman run}은 된다.
         */
        HYPERV,
        /** 그 밖(libkrun·applehv·qemu): {@code podman machine set}으로 바꾼다. */
        OTHER,
        /** 읽지 못했다. */
        UNKNOWN
    }

    /**
     * {@code podman machine list --format json}에서 기본 연결의 머신 종류({@code VMType}). {@code Default}가 참인 머신을 고르고, 그런 머신이 없으면
     * 머신이 하나뿐일 때만 그것을 쓴다(루트 권한 연결이 기본이면 {@code Default}가 거짓으로 나오는 버전이 있다). 읽지 못하거나 고를 수 없으면
     * {@link MachineKind#UNKNOWN}.
     */
    static MachineKind machineKind(String machineListJson) {
        JsonNode list;
        try {
            list = new ObjectMapper().readTree(machineListJson);
        } catch (JacksonException e) {
            return MachineKind.UNKNOWN;
        }
        if (!list.isArray() || list.isEmpty()) {
            return MachineKind.UNKNOWN;
        }
        @Nullable
        JsonNode chosen = null;
        for (JsonNode machine : list) {
            if (machine.path("Default")
                    .asBoolean(false)) {
                chosen = machine;
                break;
            }
        }
        if (chosen == null && list.size() == 1) {
            chosen = list.get(0);
        }
        if (chosen == null) {
            return MachineKind.UNKNOWN;
        }
        String type = chosen.path("VMType")
                .asString("")
                .trim()
                .toLowerCase(Locale.ROOT);
        if (type.isEmpty()) {
            return MachineKind.UNKNOWN;
        }
        return switch (type) {
            case "wsl" -> MachineKind.WSL;
            case "hyperv" -> MachineKind.HYPERV;
            default -> MachineKind.OTHER;
        };
    }

    /**
     * 대기열의 예산을 잰다({@link Budget#of}). 컨테이너가 이 PC에서 돌면(리눅스) 이 PC만 본다. 아니면(macOS·Windows) 브라우저와 DB가 podman machine 안에서
     * 돌므로 머신도 본다. 메모리는 이 PC와 머신을 합쳐 세고, 머신은 그 가운데 컨테이너 몫의 상한이다. 머신을 읽지 못하면 이 PC 기준만 쓰고 그렇다고 적는다.
     *
     * <p>
     * 예산이 이 PC의 메모리 때문에 정해졌으면 그렇다고 알린다. 머신이 이 PC보다 작아 예산이 줄었으면 그 사실과 머신을 키우는 방법을 알린다.
     * <ul>
     * <li>권하는 크기: CPU는 이 PC와 같게, 메모리는 이 PC 기준 예산으로 처음에 함께 시작하는 작업들의 컨테이너 몫 + 남길 몫이다.
     * <li>방법은 머신 종류({@code kind})에 따른다: WSL이면 {@code .wslconfig}(GB 정수), 그 밖이면 {@code podman machine set}(Hyper-V면 관리자
     * PowerShell에서), 모르면 둘 다.
     * </ul>
     */
    static Measured measure(int cpus, HostResources.Memory memory, boolean containersOnHost,
            Optional<HostResources.Vm> vm, MachineKind kind) {
        Budget budget = Budget.of(cpus, memory, containersOnHost, vm);
        String host = String.format(Locale.ROOT, "CPU %d, 쓸 수 있는 메모리 %.1fGB(%s)", cpus,
                memory.availableBytes() / GIB, memory.source());
        if (containersOnHost) {
            return new Measured(budget, List.of(resourcesLine(host)));
        }
        if (vm.isEmpty()) {
            return new Measured(budget,
                    List.of(resourcesLine(host + ", podman machine의 크기를 읽지 못해(podman info) 이 PC 기준만")));
        }
        HostResources.Vm machine = vm.get();
        String machineText = String.format(Locale.ROOT, "podman machine CPU %d·메모리 %.1fGB", machine.cpus(),
                machine.memoryBytes() / GIB);
        List<String> lines = new ArrayList<>();
        lines.add(resourcesLine(host + ", " + machineText));
        int cpusNeeded = Math.max(machine.cpus(), cpus);
        long memoryGb = Math.max(vmGb(machine), firstBatchContainerGb(Budget.of(cpus, memory, true, Optional.empty())));
        if (cpusNeeded > machine.cpus() || memoryGb > vmGb(machine)) {
            lines.add(String.format(Locale.ROOT,
                    "   예산이 작아 동시 작업이 줄었습니다: podman machine이 이 PC보다 작습니다(줄지 않으려면 머신 CPU %d개·메모리 %dGB).", cpusNeeded,
                    memoryGb));
            String set = String.format(Locale.ROOT,
                    "podman machine stop / podman machine set --cpus %d --memory %d / podman machine start", cpusNeeded,
                    memoryGb * 1024);
            String wsl = String.format(Locale.ROOT,
                    "%%USERPROFILE%%\\.wslconfig의 [wsl2]에 memory=%dGB, processors=%d 두 줄을 적고 wsl --shutdown 뒤 podman machine start",
                    memoryGb, cpusNeeded);
            lines.add(switch (kind) {
                case WSL -> "   늘리려면 " + wsl
                        + "를 실행하세요(WSL 머신은 podman machine set으로 크기를 바꾸지 못합니다. .wslconfig는 WSL의 다른 배포판에도 걸립니다).";
                case HYPERV -> "   늘리려면 관리자 PowerShell에서(Hyper-V 머신은 관리자 권한이 있어야 크기를 바꿀 수 있습니다) 차례로 실행하세요: " + set;
                case OTHER -> "   늘리려면 차례로 실행하세요: " + set;
                case UNKNOWN -> "   늘리려면 머신 종류를 읽지 못해 두 방법을 모두 적습니다(docs/dev-setup/windows.md 4절). WSL 머신이 아니면: " + set
                        + ". WSL 머신이면: " + wsl;
            });
        }
        if (budget.hostMemoryBinds()) {
            lines.add(String.format(Locale.ROOT,
                    "   메모리 예산은 이 PC의 쓸 수 있는 메모리로 정했습니다(%.1fGB − 남길 몫 %.0fGB): 머신이 쓰는 메모리도 이 PC에서 나가므로 머신을 키워도 늘지 않습니다. 늘리려면 이 PC에서 다른 프로그램을 닫으세요.",
                    memory.availableBytes() / GIB, Costs.RESERVED_GB));
        }
        return new Measured(budget, List.copyOf(lines));
    }

    /** 이 예산으로 (세 엔진을 돌리는) 대기열이 처음에 함께 시작하는 작업들의 컨테이너 메모리 + 남길 몫(GB, 올림). */
    private static long firstBatchContainerGb(Budget budget) {
        Scheduler scheduler = new Scheduler(Scheduler.plan(budget, specs(QUEUE, true), null));
        double gb = 0;
        for (Scheduler.Planned task : scheduler.next()) {
            gb += task.cost()
                    .containerGb();
        }
        return (long) Math.ceil(gb + Costs.RESERVED_GB);
    }

    private static long vmGb(HostResources.Vm vm) {
        return Math.round(vm.memoryBytes() / GIB);
    }

    private static String resourcesLine(String text) {
        return "== 자원 (" + text + ")";
    }
}

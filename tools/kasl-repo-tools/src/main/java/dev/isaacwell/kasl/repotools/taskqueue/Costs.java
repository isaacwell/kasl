package dev.isaacwell.kasl.repotools.taskqueue;

/**
 * 작업의 비용표와 일꾼 수의 계산. 비용표는 이 한 곳에만 둔다: {@code check all}의 대기열과 {@code ./kasl-repo test ui}가 같은 값과 같은 함수를 쓴다.
 *
 * <p>
 * {@code e2econtainer.Workers}(엔진 하나로 혼자 도는 {@code test ui})는 엔진에 맞는 비용을 고르고 {@link #standaloneWorkers}를 부를 뿐 값을 따로 두지
 * 않는다.
 *
 * <h2>두 비용</h2>
 * <ul>
 * <li><b>단독 비용</b>(일꾼 하나에 Chromium·Firefox CPU 1.7, WebKit 2.0): 작업이 혼자 돌 때 일꾼 수를 정하는 데만
 * 쓴다({@link #standaloneWorkers}). CPU 12개인 PC에서 다른 작업 없이 단계 하나만 돌려 잰 값이다. 일꾼 하나의 코어 수가 일꾼 2·3·4개에서 Chromium
 * 1.61·1.54·1.45, Firefox 1.71·1.64·1.57, WebKit(CPU 렌더링) 2.16·1.98·1.79였다. Chromium·Firefox는 가장 큰 쪽(1.7), WebKit은 일꾼
 * 3개의 값(2.0)을 쓴다.
 * <li><b>동시 비용</b>: 대기열에서 작업을 시작할지 판단하고 대기열의 일꾼 수를 정하는 데만 쓴다({@link #concurrentWorkers}). 작업 하나의 브라우저 컨테이너 평균 코어에 이 PC
 * 쪽(Playwright 테스트 러너, 화면 서버) 몫을 더한 값이다. 이 PC 쪽 몫은 작업 하나에 약 0.35(코어)~0.5(데모)코어다: 같은 PC의 {@code check all}에서 화면 E2E만 셋이
 * 함께 돌 때의 "이 PC 전체 − 컨테이너 합"(1.2~1.8코어, OS 몫 포함)을 셋으로 나눴다.
 * <ul>
 * <li>Chromium·Firefox 1.2: 일꾼 3개일 때 컨테이너가 코어에서 Chromium 3.0·Firefox 3.5코어, 데모에서 3.1·3.1코어를 썼다. 이 PC 몫을 더하면 일꾼 하나에
 * 1.12·1.28, 1.20·1.20이고 시간으로 가중한 평균이 1.21이다. Firefox만 1.3으로 두면 일꾼이 2개로 줄어(floor(11 ÷ 3 ÷ 1.3)) 가장 오래 걸리는 작업 가운데 하나가 더
 * 길어지므로 둘을 한 값으로 둔다.
 * <li>WebKit 1.7: 일꾼 2개일 때 컨테이너가 코어에서 3.0, 데모에서 2.4코어를 썼다. 이 PC 몫을 더하면 일꾼 하나에 1.68·1.45이고, 더 오래 걸리는 코어의 값에 맞춘다. 일꾼 수는
 * 2다(floor(11 ÷ 3 ÷ 1.7)). 1.8로 올리면 일꾼 수는 같은데 실제 서버 E2E(CPU 3)가 끝난 뒤 다른 작업이 들어가지 못해 CPU가 남는다.
 * </ul>
 * </ul>
 * 동시 비용은 많이 겹칠수록 낮게 재진다(경합의 결과이기도 하다). 그래서 측정값만 보고 내리지 않는다. 이 PC CPU 평균이 85%를 넘거나, 가장 긴 테스트의 시간이 늘거나, 3회 연속 통과하지 못하면
 * 비용을 올린다.
 */
public final class Costs {

    /** Chromium·Firefox 일꾼 하나. */
    public static final WorkerCost CHROMIUM_FIREFOX_WORKER = new WorkerCost(new Cost(1.2, 0.5, 0.75),
            new Cost(1.7, 0.5, 0.75));

    /** WebKit 일꾼 하나. */
    public static final WorkerCost WEBKIT_WORKER = new WorkerCost(new Cost(1.7, 0.5, 1.5), new Cost(2.0, 0.5, 1.5));

    /**
     * 실제 서버 E2E. 엔진마다 스택(앱 JVM·PostgreSQL·imgproxy·브라우저 컨테이너)을 하나씩, 세 스택을 함께 띄운다. CPU 12개인 PC에서 잰 평균은 이 PC 쪽(앱 JVM 셋,
     * 테스트 러너) 0.70코어·컨테이너 1.65코어(합 2.36), 메모리 최고는 이 PC 쪽 3.3GB·컨테이너 합 4.4GB(파일 캐시 포함)다. CPU는 잰 값에 여유를 두어 3으로, 컨테이너 메모리는
     * 파일 캐시를 빼고 2.5GB로 센다.
     */
    public static final Cost E2E = new Cost(3, 3.5, 2.5);

    /**
     * 실제 서버 E2E를 엔진 하나로(스택 하나). 따로 잰 값이 없어 {@link #E2E}의 측정값을 셋으로 나눈 것(이 PC 쪽 0.23코어·1.1GB, 컨테이너 0.55코어·파일 캐시를 뺀 약
     * 0.8GB)에 여유를 두어 정한 추정이다.
     */
    public static final Cost E2E_SINGLE_ENGINE = new Cost(1.5, 1.5, 1);

    /**
     * 새 사이트 검사(Gradle, 테스트 JVM, Testcontainers, 이미지 빌드). 사이트의 Gradle은 일회용 데몬(힙 상한 3GB)이 하나씩 차례로 돌고 컴파일도 데몬 안에서 한다. 모듈이
     * 하나라 힙을 저장소 전체 빌드의 최고(약 1.4GB)보다 적게 쓴다.
     */
    public static final Cost NEW_SITE = new Cost(2.5, 2.5, 1.5);

    /**
     * 업그레이드 검사(기준선 복원, migrate, 앱 시작). {@code check all}에서는 준비 단계가 만든 jar를 쓰므로({@code KASL_UPGRADE_SKIP_BUILD}) Gradle의
     * 몫은 없다.
     */
    public static final Cost UPGRADE = new Cost(1.5, 1.5, 1.5);

    /** 배포 파일 검사. */
    public static final Cost DEPLOY = new Cost(1, 0.25, 0.75);

    /**
     * 정적 분석({@code check code}): semgrep 컨테이너 하나가 동시 작업 둘({@code -j 2})로 저장소 전체를 검사하고, 이어서 hadolint·actionlint·zizmor가
     * 짧게 돈다.
     */
    public static final Cost CODE = new Cost(2, 0.5, 1.5);

    /** 스키마 변경 SQL 검사. */
    public static final Cost SCHEMA_SQL = new Cost(0.5, 0.5, 0);

    /** 사이트용 API 목록의 비교(파일만 읽는다). */
    public static final Cost PUBLIC_API = new Cost(0.5, 0.5, 0);

    /**
     * 의존성 잠금 검사(작업 폴더의 복사본을 빈 Gradle 캐시로 빌드해 검증 파일 확인). Gradle 데몬 하나가 모든 모듈을 병렬로 컴파일하고(Kotlin도 데몬 안에서) 테스트 JVM·컨테이너는
     * 없다. 데몬은 힙 상한 3GB에 빌드 중 RSS 최고가 약 2.7GB라 메모리는 3GB다. 잰 평균은 약 1.3코어지만, 1.5로 두면 이 작업이 도는 동안 이 PC CPU 평균이 기준(85%)을
     * 넘어(86.8%) 2로 둔다.
     */
    public static final Cost DEPENDENCY_LOCKS = new Cost(2, 3, 0);

    /**
     * 일꾼 수의 하한과 상한. 하한 2는 Playwright 설정 파일의 {@code workers: 2}보다 느려지지 않게, 상한 4는 브라우저 컨테이너의 run-server 주 스레드가 한 코어를 다 쓰지
     * 않게 둔 값이다.
     */
    public static final int MIN_WORKERS = 2;
    public static final int MAX_WORKERS = 4;

    /** 대기열의 일꾼 수를 정할 때 CPU 예산을 나누는 수: 브라우저 작업 셋쯤이 함께 돈다고 보고 정한다. */
    public static final int CONCURRENT_SHARE = 3;

    /** 이 PC의 OS와 Podman 몫으로 남기는 CPU와 메모리(GB). */
    public static final int RESERVED_CPUS = 1;
    public static final double RESERVED_GB = 2;

    private Costs() {
    }

    /**
     * 대기열에서 도는 브라우저 작업의 일꾼 수: {@code clamp(min(floor(CPU 예산 ÷ 3 ÷ 동시 비용), 메모리가 허락하는 수), 2, 4)}. 대기열을 시작하기 전에 전체 예산으로 한
     * 번 정하고 실행 중에는 바꾸지 않는다(실행마다 같은 일꾼 수). 메모리가 허락하는 수는 그 작업 하나가 메모리 예산 전체(컨테이너 몫은 그 상한)에 들어가는 수다. 메모리가 작은 PC에서 작업 하나만으로
     * 예산을 넘지 않게 한다. 메모리가 넉넉하면(예산이 27GB면 Chromium·Firefox 21, WebKit 13) CPU로 정한 수 그대로다.
     */
    public static int concurrentWorkers(Budget budget, WorkerCost worker) {
        Cost each = worker.concurrent();
        double count = Math.floor(budget.cpu() / CONCURRENT_SHARE / each.cpu());
        return clamp(Math.min(count, memoryWorkers(budget, each)));
    }

    /**
     * 혼자 도는 브라우저 작업의 일꾼 수: {@code clamp(min(floor(CPU 예산 ÷ 단독 비용), 메모리가 허락하는 수), 2, 4)}. 메모리는 두 몫의 합이 메모리 예산에, 컨테이너 몫이
     * 그 상한(macOS·Windows는 머신)에 들어가는 수다.
     */
    public static int standaloneWorkers(Budget budget, WorkerCost worker) {
        Cost each = worker.standalone();
        double count = Math.floor(budget.cpu() / each.cpu());
        return clamp(Math.min(count, memoryWorkers(budget, each)));
    }

    /** 일꾼 하나에 {@code each}를 쓸 때 메모리 예산에 들어가는 일꾼 수. */
    private static double memoryWorkers(Budget budget, Cost each) {
        return Math.min(perWorker(budget.memoryGb(), each.totalGb()),
                perWorker(budget.containerGb(), each.containerGb()));
    }

    private static double perWorker(double available, double each) {
        return each <= 0 ? Double.MAX_VALUE : Math.floor(available / each);
    }

    private static int clamp(double count) {
        return (int) Math.max(MIN_WORKERS, Math.min(MAX_WORKERS, count));
    }
}

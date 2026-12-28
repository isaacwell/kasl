package dev.isaacwell.kasl.repotools.e2ereal;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.repotools.CheckoutId;

/**
 * 실제 서버 E2E의 스택 하나: 자기 DB·imgproxy·앱·첫 관리자를 가진 데모 사이트 한 벌과 그 위에서 도는 엔진.
 *
 * <p>
 * {@code ./kasl-repo test e2e demo}는 {@link #ALL}의 스택(엔진을 고르면 그와 겹치는 것만)을 띄워 테스트를 스택마다 동시에 돌린다. 한 스택 안에서는 엔진을 하나씩 차례로
 * 돌린다: 한 서버에 엔진을 동시에 붙이면 첫 관리자 패스키의 서명 횟수, 횟수 제한 기록, 사이트 전체 설정이 부딪친다. 시작할 때 띄울 스택마다 이전 실행이 남긴 것을 지운다.
 *
 * <p>
 * 첫 스택의 이름에는 스택 이름을 붙이지 않는다(상태 폴더 {@code build/e2e-real/}, 컨테이너 {@code demoe2e-<작업 트리 id>-dev-*}, 잠금 {@code e2e-real}).
 * 다른 스택은 상태 폴더 {@code build/e2e-real/<스택>/}, 컨테이너 {@code demoe2e-<작업 트리 id>-<스택>-dev-*}, 잠금 {@code e2e-real-<스택>},
 * Playwright 결과 폴더 {@code test-results/real-<스택>}이라 첫 스택과 겹치지 않는다.
 *
 * @param name
 *            이름(상태 폴더·컨테이너 이름·잠금에 붙는다. 영문 소문자와 숫자, 붙임표)
 * @param label
 *            출력에 쓰는 엔진 이름
 * @param projects
 *            이 스택에서 차례로 돌릴 Playwright 프로젝트
 */
public record Stack(String name, String label, List<String> projects) {

    /**
     * 스택 목록. 엔진마다 하나씩 둔다: 두 엔진을 한 스택에서 차례로 돌리면 그 스택이 다른 스택보다 두 배쯤 오래 걸려 단계 전체가 길어진다.
     */
    public static final List<Stack> ALL = List.of(new Stack("chromium", "Chromium", List.of("chromium")),
            new Stack("firefox", "Firefox", List.of("firefox")), new Stack("webkit", "WebKit", List.of("webkit")));

    public Stack {
        if (!name.matches("[a-z0-9][a-z0-9-]{0,19}")) {
            throw new IllegalArgumentException("스택 이름의 모양이 틀렸습니다: " + name);
        }
        projects = List.copyOf(projects);
    }

    /** 첫 스택({@link #ALL}의 맨 앞). */
    public static Stack primary() {
        return ALL.getFirst();
    }

    /** 첫 스택인가. 엔진을 줄인 스택({@link #withProjects})도 이름으로 알아본다. */
    public boolean isPrimary() {
        return name.equals(primary().name());
    }

    /** 엔진만 바꾼 같은 스택({@code test e2e demo --project=X}). 상태 폴더·컨테이너 이름·잠금은 그대로다. */
    public Stack withProjects(List<String> chosen) {
        return new Stack(name, label, chosen);
    }

    /** 상태 폴더. */
    public Path stateDir(Path root) {
        Path base = root.resolve("build/e2e-real");
        return isPrimary() ? base : base.resolve(name);
    }

    /** 개발용 컨테이너 이름의 접두어 뒤에 붙일 조각(개발용 컨테이너의 {@code KASL_DEV_NAME_SUFFIX}). 첫 스택은 빈 문자열이다. */
    public String nameSuffix() {
        return isPrimary() ? "" : name;
    }

    /** 개발용 컨테이너·볼륨 이름의 접두어. */
    public String names(Path root) {
        String base = CheckoutId.names(E2eReal.SITE, root);
        return isPrimary() ? base : base + "-" + name;
    }

    /** 띄우거나 내리는 하위 명령이 잡는 잠금의 이름. */
    public String lockName() {
        return isPrimary() ? "e2e-real" : "e2e-real-" + name;
    }

    /** 이 스택의 엔진을 돌리는 Playwright 인자. 첫 관리자 등록({@code setup})은 딸려 돈다. 첫 스택이 아니면 결과 폴더를 따로 둔다. */
    public List<String> playwrightArgs() {
        List<String> args = new ArrayList<>();
        for (String project : projects) {
            args.add("--project=" + project);
        }
        args.addAll(outputArgs());
        return args;
    }

    /**
     * Playwright 결과 폴더 인자. 첫 스택은 설정의 기본값({@code test-results/real})을 쓴다. Playwright는 시작할 때 결과 폴더를 비우므로 동시에 도는 스택끼리 나눈다.
     */
    public List<String> outputArgs() {
        return isPrimary() ? List.of() : List.of("--output=test-results/real-" + name);
    }
}

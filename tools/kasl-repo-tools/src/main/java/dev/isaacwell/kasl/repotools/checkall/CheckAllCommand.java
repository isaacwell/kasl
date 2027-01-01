package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Signals;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.SystemInfo;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.publictree.PublicTree;
import dev.isaacwell.kasl.repotools.checkdeploy.CheckDeployCommand;
import dev.isaacwell.kasl.repotools.checkpublicapi.PublicApiFiles;
import dev.isaacwell.kasl.repotools.checktemplate.CheckTemplateCommand;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;
import dev.isaacwell.kasl.repotools.CheckoutId;

/**
 * {@code check all}: KASL 저장소의 전체 검사를 명령 하나로 돌린다.
 *
 * <pre>
 *   ./kasl-repo check all [--strict | --fail-on-skipped] [--only a,b] [--skip a,b] [--fail-fast] [--jobs N] [--all-engines] [--trace-first-run] [--require-gitleaks] [--list]
 *   ./kasl-repo check all --clean-clone [그 밖의 옵션]     깨끗한 복제본(build/clean-clone)에서 같은 검사를 돌린다
 *   ./kasl-repo check all --public-tree [그 밖의 옵션]     공개 트리(build/public-check/tree)를 꺼내 그 안에서 --strict로 돌린다
 * </pre>
 *
 * {@code ./kasl-repo check}는 {@code ./kasl-repo check all}과 같다(Windows 명령 프롬프트는 {@code kasl-repo check all}).
 *
 * <h2>단계</h2>
 * <dl>
 * <dt>leaks
 * <dd>{@code ./kasl-repo check leaks}: 공개했을 때 새면 안 되는 내용. 먼저 gitleaks(설정 .gitleaks.toml)로 설정의 자기 검사(심어 둔 가짜 토큰)를 하고
 * <b>지금 트리</b>(추적하는 파일과 무시하지 않는 새 파일)의 비밀 값을 본다. 이력은 보지 않는다. gitleaks는 고정 이미지로 돌린다. 받지 못하면 건너뛴 것으로 적고,
 * --require-gitleaks나 --strict면 실패한다. 이어서 규칙 검사로 추적하는 파일에 비밀 값·실제 개인정보 형식, 내부 주소·홈 경로, 금지 단어가 없는지 본다
 * <dt>manual-operator
 * <dd>{@code ./kasl-repo check manual operator}: 운영자 설명서 원고(docs/manual/operator)의 조건·변수, 이미지를 쓰지 않는지(브라우저 없이)
 * <dt>backend
 * <dd>{@code ./kasl-repo build backend --rerun-tests}: 포맷(spotless), 컴파일(Error Prone, NullAway), 단위·통합 테스트(앞선 결과를 쓰지 않고
 * 처음부터), ArchUnit, Gradle 플러그인 테스트, 그리고 검사 도구의 자기 검사(kasl-repo-tools·kasl-devtools의 JUnit 테스트). CPU와 메모리를 거의 다 쓰므로 대기열과
 * 겹치지 않는 앞 단계다.
 * <p>
 * 모듈의 테스트는 동시에 돌고(gradle.properties의 org.gradle.parallel) kasl-core·kasl-member는 여러 JVM으로 나뉜다. 동시에 도는 테스트 JVM의 총수는
 * Gradle 플러그인의 TestJvms가 CPU와 메모리로 정한다: min(CPU 수, (쓸 수 있는 메모리 − 2GB) / 1.5GB). macOS·Windows는 podman machine의 CPU·메모리도
 * 상한이다. 환경 변수 KASL_TEST_JVMS로 바꾼다
 * <dt>frontend
 * <dd>{@code ./kasl-repo build frontend --check-generated}: 코어 패키지 빌드 뒤에 린트(ESLint, Prettier, stylelint), 단위 테스트, 데모
 * 사이트 검사를 함께({@code
 * frontend/scripts/check.js})
 * <dt>ui-core-chromium, ui-core-firefox, ui-core-webkit
 * <dd>{@code ./kasl-repo test ui core --project=<엔진> --workers=N}: 코어 화면의 가짜 API E2E(axe 포함)를 엔진 하나로
 * <dt>ui-demo-chromium, ui-demo-firefox, ui-demo-webkit
 * <dd>{@code ./kasl-repo test ui demo --project=<엔진> --project=public-<엔진> --workers=N}: 데모 사이트의 가짜 API E2E를 엔진 하나로
 * </dl>
 * 화면 E2E의 브라우저(세 엔진)는 OS와 관계없이 모두 Playwright 컨테이너 안에서 돈다({@code BrowserContainer}). 작업마다 자기 컨테이너를 띄운다. Playwright 테스트
 * 러너와 개발 서버·앱은 이 PC에서 돈다.
 * <dl>
 * <dt>e2e
 * <dd>{@code ./kasl-repo test e2e demo --project=chromium}: 데모 사이트를 PostgreSQL·imgproxy와 실제로 띄운 E2E. 세 엔진을 돌리는 실행이면
 * {@code --all-engines}로 엔진마다 스택을 하나씩 띄워 동시에
 * <dt>new-site
 * <dd>{@code ./kasl-repo test new-site --image --with-demo}: 새 사이트 생성기(jar)로 생성 → 빌드 → 빈 사이트 기동 → 앱 이미지 → 견본 기능과 게시판
 * 모듈을 더해 다시 빌드·기동
 * <dt>upgrade
 * <dd>{@code ./kasl-repo test upgrade}: 릴리스된 기준선에 migrate를 돌리고 앱 기동과 견본 데이터 조회. 기준선이 없으면 지금 스키마로 절차만 확인하고 "업그레이드는 검사하지
 * 않음"을 건너뛴 것으로 적는다
 * <dt>deploy
 * <dd>{@code ./kasl-repo check deploy}: 배포 파일과 서버 스크립트의 정적 검사
 * <dt>code
 * <dd>{@code ./kasl-repo check code}: 정적 분석(semgrep과 규칙의 견본, hadolint, 사이트 템플릿 워크플로의 actionlint·zizmor). 받지 못한 도구는 건너뛴
 * 것으로 적는다({@code --strict}면 실패)
 * <dt>schema-sql
 * <dd>{@code ./kasl-repo check schema-sql}: 스키마 변경 SQL (squawk는 고정한 버전을 uv로 받아 돌린다. 받지 못하면 이름·번호만 보고 건너뛴 것으로 적는다)
 * <dt>public-api
 * <dd>{@code ./kasl-repo check public-api}: 커밋된 사이트용 API 목록(scripts/public-api/)을 직전 릴리스와 비교해, 깨지는 변경이 이 버전의 업그레이드 안내에
 * 적혔는지
 * <dt>dependency-locks
 * <dd>{@code ./kasl-repo check dependency-locks}: 작업 폴더의 복사본을 빈 Gradle 캐시로 빌드해 의존성 검증 파일에 빠진 항목(부모 POM, BOM 등)이 없는지와
 * package-lock.json이 package.json과 맞는지. 검증 파일·잠금 파일·빌드 스크립트가 마지막 통과 때와 같으면 다시 돌지 않는다
 * </dl>
 * 검사 명령은 저장소 루트의 실행 스크립트({@code ./kasl-repo <경로>}, Windows는 {@code kasl-repo.cmd})로 부른다({@link RealStages}).
 * {@code --only}·{@code --skip}은 단계 이름과 함께 묶음 이름 {@code ui}(화면 E2E 여섯), {@code ui-core}, {@code ui-demo}를 받는다.
 *
 * <h2>엔진</h2> 화면 E2E(ui-*)와 실제 서버 E2E(e2e)의 기본은 Chromium 하나다({@code EngineScope}). Firefox·WebKit의 화면 E2E 단계와 e2e의 나머지
 * 두 엔진은 {@code --strict}(릴리스 전)나 {@code --all-engines}일 때 돈다. {@code --only}에 단계 이름(ui-core-webkit)을 그대로 적으면 그 단계는 언제나
 * 돈다. 묶음 이름은 엔진을 고른 것이 아니므로 기본이면 Chromium만이다. 기본 실행에서 뺀 단계는 요약에 "돌리지 않음(기본은 Chromium)"으로 적고 건너뛴 검사로 세지 않으며, 돌린 엔진과 돌리지
 * 않은 엔진을 한 줄로 알린다. CI는 {@code --all-engines}로 늘 세 엔진을 돌린다.
 *
 * <h2>도는 순서</h2>
 * <ol>
 * <li>브라우저 점검: 브라우저를 띄우는 단계(ui-*, new-site, e2e)를 골랐으면 아무것도 돌리기 전에 설치된 Playwright의 버전이 브라우저 컨테이너 이미지와 같은지 본다. 이미지가 없으면
 * 받는다. 맞지 않거나 받지 못하면 까닭을 찍고 1로 끝난다. 프론트 의존성이 아직 없으면(깨끗한 복제본) 버전은 그 단계가 npm ci 뒤에 본다.
 * <li>앞 단계: manual-operator → backend와 leaks(함께) → frontend 차례로 돈다({@link Stages#FRONT_GROUPS}). 대기열 작업이 그 결과물(backend가
 * 쓴 명세, 코어 프론트 패키지의 dist)을 쓴다. --jobs 1이면 앞 단계도 하나씩 돈다.
 * <ul>
 * <li>leaks는 git이 무시하지 않는 파일과 자기 작업 폴더만, backend는 무시되는 빌드 폴더만 쓰므로 서로의 것을 읽지 않는다. --fail-fast로 한쪽이 실패해도 함께 돌던 다른 쪽은 끝까지
 * 기다린다.
 * <li>backend와 frontend는 겹치지 않는다: 컴파일과 테스트가 CPU를 거의 다 써 얻는 것이 적다.
 * <li>frontend({@code npm run check})는 안에서 코어 빌드 뒤에 린트·API 타입 비교·단위 테스트·데모 검사를 함께 돌린다. --jobs 1이면 그 부분도 하나씩 돌게
 * KASL_CHECK_JOBS=1을 준다({@link RealStages#frontendEnv}).
 * </ul>
 * <li>준비: 대기열 작업이 함께 읽는 산출물을 한 번만 만든다. 기록은 build/check-all/prepare.log. 준비가 실패하면 그것이 필요한 작업은 돌지 않고 실패로 적힌다.
 * <ul>
 * <li>코어 프론트 패키지의 dist(frontend가 이번 실행에서 통과했으면 건너뛴다)
 * <li>데모 사이트 프론트의 dist와 그것을 넣은 데모의 실행 jar. e2e는 개발용(:demo-site:bootDevJar)과 판매하는 사이트의 것을, upgrade는
 * 배포용(:demo-site:bootJar)을 읽는다
 * <li>코어 화면 E2E(ui-core-*)가 보는 스타일 가이드의 개발 모드 번들(npm run e2e:bundle. 작업은 지금 소스로 만든 번들인지만 확인한다)
 * </ul>
 * 대기열 작업은 이것들을 <b>다시 만들지 않는다</b>(KASL_E2E_SKIP_BUILD 등을 작업에만 준다). 코어 dist는 빌드할 때 통째로 지웠다가 다시 쓰므로, 한 작업이 다시 빌드하는 동안 다른
 * 작업의 개발 서버·컨테이너·npm pack이 빈 dist를 읽게 된다.
 * <li>대기열: 나머지 작업(세 엔진이면 열넷, 기본이면 열)은 한 대기열에서 예산에 맞춰 함께 돈다.
 * <ul>
 * <li>예산({@code taskqueue.Budget}): CPU는 쓸 수 있는 CPU − 1, 메모리는 쓸 수 있는 메모리 − 2GB다. macOS·Windows는 브라우저와 DB가 podman
 * machine 안에서 돌므로 CPU는 min(이 PC, 머신) − 1이다. 메모리는 머신이 쓰는 것도 이 PC에서 나가므로 이 PC 몫과 컨테이너 몫을 합쳐 세고, 컨테이너 몫은 머신 전체 − 2GB를 넘지
 * 않게 한다.
 * <li>예산은 대기열을 시작할 때 잰다. 전체 검사를 시작할 때 재면 실행 스크립트가 막 띄운 Gradle 데몬과 앞 단계의 테스트 JVM이 쓰는 메모리가 빠진다. 머신이 이 PC보다 작아 예산이 줄었으면 그
 * 사실과 머신을 키우는 방법을 찍는다({@link Stages#measure}).
 * <li>비용표와 일꾼 수({@code taskqueue.Costs}): 작업마다 CPU·이 PC 메모리·컨테이너 메모리를 잡는다. 화면 E2E의 일꾼 수는 대기열을 시작하기 전에 전체 예산으로 한 번 정한다:
 * clamp(floor(CPU 예산 ÷ 3 ÷ 일꾼 하나의 동시 비용), 2, 4). CPU가 12개면 Chromium·Firefox 3, WebKit 2다. 실행마다 같은 일꾼 수라야 결과를 비교할 수 있으므로
 * 도는 중에는 바꾸지 않는다. 정한 값은 --workers=N으로 넘긴다. 작업마다 일꾼 수, 비용, 예상 시간을 담은 계획 표를 먼저 찍는다.
 * <li>순서: 예상 시간({@link Stages#ESTIMATE})이 긴 순서로 고정한다. 작업이 시작하거나 끝날 때마다 줄을 앞에서부터 보며 비용 전체가 남은 예산에 들어가는 작업을 모두
 * 시작한다(first-fit). 도는 작업이 없는데 아무것도 들어가지 않으면 맨 앞 작업을 혼자 시작한다.
 * <li>--jobs N은 동시에 도는 작업 수의 상한이다. 주지 않으면 예산만으로 정한다. --jobs 1이면 고정 순서대로 하나씩 돌고(앞 단계도 하나씩), 일꾼 수는 혼자 돌 때의 비용으로 정한다.
 * </ul>
 * 작업끼리 부딪히지 않는 까닭은 다음과 같다.
 * <ul>
 * <li>포트: 고른 프로세스가 끝날 때까지 PC 전체에 예약한다(Ports, HostLocks). 화면 서버 5331~, DB 15432~, imgproxy 18080~, test upgrade의 앱
 * 18600~(사이트의 ./kasl test e2e도 같다)다. 앱이 나중에 여는 imaging 원본 포트 18181~은 표시해 둔다(SourcePorts).
 * <li>컨테이너 이름: 작업마다 다르다(demoe2e-&lt;작업 트리 id&gt;-, demoupg-&lt;작업 트리 id&gt;-, tplchk&lt;실행 id&gt;,
 * kasl-dev-browsers-&lt;pid&gt;-).
 * <li>폴더: Vite 의존성 캐시(KASL_VITE_CACHE_DIR)와 Playwright 결과 폴더(build/e2e-container/&lt;묶음&gt;-&lt;엔진&gt;/)는 묶음·엔진마다 따로다.
 * 데모 dist는 준비가 만들고 작업은 읽기만 한다. dependency-locks는 자기 복사본(build/check-verification-metadata/tree)과 자기 빈 Gradle 캐시를,
 * upgrade는 준비에서 만든 jar와 자기 상태 폴더(build/check-upgrade)를 쓴다.
 * <li>루트 Gradle: 부르는 작업은 new-site(새 사이트 생성기 jar와 publish)뿐이다.
 * </ul>
 * </ol>
 * <ul>
 * <li>진행 표시: 작업이 시작하고 끝날 때마다 한 줄씩 찍는다(== &lt;작업&gt; 시작 (일꾼 N, 함께 도는 작업: …), == &lt;작업&gt; 통과 (N초)). 실패하면 기록의 마지막 15줄을
 * 함께 찍는다. 요약은 단계 순서 그대로 단계마다 시작 시각(+초), 일꾼 수, 시간, 결과를 찍고 끝에 실제 소요된 전체 시간을 더한다.
 * <li>자원 기록({@link ResourceLog}): 도는 동안 30초마다 이 PC의 CPU 사용률·쓸 수 있는 메모리와 컨테이너별 CPU(코어 수)·메모리(podman stats,
 * macOS·Windows는 머신 안의 값)를 build/check-all/resources.log에 한 줄씩 남긴다. 요약의 "전체" 줄 뒤에 단계별 이 PC CPU의 평균·최고와 그 단계가 띄운 브라우저
 * 컨테이너의 평균 코어 수를 적는다. 판정에는 쓰지 않는다. 컨테이너 값을 읽지 못하면 그 줄에 까닭을 적고 계속한다.
 * <li>중단: 단계의 명령은 저마다 새 세션에서 돈다(리눅스의 setsid: 터미널의 Ctrl+C는 전체 검사 프로세스에만 온다). 중단 신호(Ctrl+C, TERM, HUP)를 받으면 더 시작하지 않고, 돌고
 * 있는 모든 작업의 명령과 그 하위 프로세스에 TERM을 보낸 뒤 하위 명령의 정리(컨테이너·네트워크 지우기 등)가 끝날 때까지 기다린다. 180초가 지나거나 신호를 한 번 더 받으면
 * KILL한다({@code taskqueue.QueueRunner}). 요약을 찍고 128+신호 번호로 끝나며, 이 검사의 컨테이너(이 작업 트리의 demoe2e-·demoupg-, tplchk,
 * kasl-dev-)가 남았으면 알린다. setsid가 없는 OS(macOS, Windows)에서는 터미널의 Ctrl+C가 작업에도 바로 닿으므로 INT에는 TERM을 더 보내지 않고 기다리기만 한다.
 * </ul>
 *
 * 단계마다 기록을 build/check-all/&lt;단계&gt;.log에 남기고 끝에 요약을 낸다. 하나라도 실패하면 종료 코드 1. 통과한 단계는 {@code check expected}가 그 기록에서 "돌지
 * 않은 검사"를 고정값(scripts/check-expected.txt)과 비교한다.
 * <ul>
 * <li>Playwright가 돌리지 않은 테스트의 수: 다르면 실패
 * <li>Gradle 로그 누출 검사의 "표시 값이 없어 검사하지 않았습니다": 표시 값이 있어야 하는 작업이면 실패, 아니면 건너뛴 검사로 적는다
 * </ul>
 *
 * <h2>옵션</h2>
 * <ul>
 * <li>건너뛴 검사: 하위 명령은 돌리지 못한 검사(도구·이미지 없음, 릴리스된 기준선 없음 등)를 "SKIPPED: &lt;검사&gt;: &lt;이유&gt;" 한 줄로 낸다. 단계의 기록에서 그 줄을 모아
 * 요약에 "통과(건너뜀 N건)"과 목록을 찍고, 마지막 줄에도 적는다. "전체 검사 통과"는 건너뛴 검사가 하나도 없을 때만 그 글자 그대로 나온다.
 * <li>--fail-on-skipped: 선택한 단계 안에 건너뛴 검사가 하나라도 있으면 실패한다. --only·--skip으로 뺀 단계는 세지 않는다(CI가 단계마다 작업을 나눠 돌릴 때).
 * <li>--strict: --fail-on-skipped에 더해 --skip·--only로 뺀 단계도 건너뜀으로 센다(모든 단계가 돌고 건너뛴 검사가 없어야 통과). 화면 E2E와 실제 서버 E2E는 세
 * 엔진으로 돈다. 릴리스와 공개 전에 이것으로 돌린다. 첫 릴리스({@code release freeze}) 전에는 늘 건너뛰는 검사 넷(템플릿 지문, 업그레이드 기준선, 릴리스된 스키마 변경 파일 목록,
 * 사이트용 API 목록의 비교) 때문에 통과하지 않는다.
 * <li>--all-engines: 화면 E2E와 실제 서버 E2E를 세 엔진으로 돌린다(위 "엔진").
 * <li>--only, --skip: 쉼표로 나눈 단계 이름이나 묶음 이름(ui, ui-core, ui-demo). 실행한 단계가 하나도 없으면 통과가 아니라 오류(종료 코드 2)다.
 * <li>--fail-fast: 한 단계가 실패하면 다음 작업을 시작하지 않는다(기본은 끝까지 돌리고 요약한다). 이미 돌고 있는 작업은 끊지 않고 끝까지 기다린다: 서로 기대지 않는 검사라 결과가 그대로 쓸모
 * 있고, 끊으면 정리 도중의 컨테이너가 남을 수 있다. 시작하지 않은 단계는 요약에 "돌리지 않음(--fail-fast)"으로 적힌다.
 * <li>--clean-clone: 지금 커밋(HEAD)을 build/clean-clone에 git clone해 그 안에서 같은 옵션으로 돌린다. 큰 변경을 push하기 전에 "내 PC에서만 되는" 상태가 아닌지
 * 볼 때 쓴다. 복제본의 실행 스크립트가 도구를 새로 설치하고, 저장소에 없는 것(프론트의 node_modules)은 npm ci로 새로 받는다. 커밋하지 않은 변경은 들어가지 않는다(있으면 알린다). 끝나면
 * 복제본을 지운다(실패하면 남긴다).
 * <li>--public-tree: 지금 커밋에서 공개 트리를 build/public-check/tree에 꺼내 {@code git init}·{@code git add -A}만 한 저장소로 만들고, 그 안에서
 * 같은 옵션에 --strict를 더해 돌린다. 꺼낼 때 {@code build public-tree}와 같은 확인(커밋하지 않은 변경, 규칙 검사, 자리 표시, NOTICE, 제외 경로)을 하고, 하나라도 걸리면
 * 돌리지 않는다. 공개 트리에서 check leaks의 금지 단어 규칙은 해당 없음이다. 끝나면 지운다(실패하면 남긴다). --clean-clone과 함께 쓰지 않는다.
 * <li>자기 검사용 가짜 단계({@link FakeDirStages}): --selftest-fake와 환경 변수 KASL_CHECK_ALL_FAKE_DIR=&lt;폴더&gt;를 <b>함께</b> 주면 단계마다
 * 실제 명령 대신 &lt;폴더&gt;/&lt;단계&gt;를 실행한다. 대기열·중단 신호를 직접 돌려 볼 때 쓴다(요약의 계산은 JUnit 테스트 CheckAllRunTest가 본다). 환경 변수만 남아
 * 있으면(옵션 없이) 아무것도 돌리지 않고 거부한다(2): 남은 변수 하나로 실제 검사가 가짜로 바뀌어 --strict까지 통과하는 일이 없게 한다. 가짜 단계의 요약과 마지막 줄은 "전체 검사"가 아니라 "가짜
 * 단계 검사"라고 적힌다.
 * <li>물려받은 환경 변수: 이름이 KASL_로 시작하는 환경 변수는 {@link #KEPT_ENV}만 남기고 단계에 넘기지 않는다(지운 이름을 알린다). 다른 폴더를 검사하게 하는
 * 변수(KASL_MIGRATIONS_ROOT, KASL_PUBLIC_ROOT), 일을 덜 하게 하는 변수(KASL_*_SKIP_BUILD), 앱의 설정으로 읽히는 변수(KASL_ADMIN_PATH 등)가 남아
 * 있으면 검사가 조용히 다른 것을 본다. 준비가 만든 산출물을 다시 만들지 않게 하는 KASL_*_SKIP_BUILD는 그 단계의 명령에만 직접 준다.
 * </ul>
 */
public final class CheckAllCommand implements Command {

    /** 자기 검사용 가짜 단계 폴더. */
    static final String FAKE_ENV = "KASL_CHECK_ALL_FAKE_DIR";

    /**
     * 단계에 남기는 KASL_ 환경 변수: 포트, 컨테이너 도구, 테스트 JVM의 수와 npm run check의 동시 부분 수(이 PC의 자원에 맞춘 값), 실행 스크립트가 주는 값(하위 실행 스크립트가
     * 설치를 건너뛴다).
     */
    static final Set<String> KEPT_ENV = Set.of("KASL_E2E_PORT", "KASL_DEMO_E2E_PORT", "KASL_DEMO_PUBLIC_E2E_PORT",
            "KASL_DEMO_PORT", "KASL_CONTAINER", "KASL_TEST_JVMS", "KASL_CHECK_JOBS", Workspace.ROOT_ENV,
            "KASL_DEV_LAUNCHED");

    /**
     * 이 검사가 만드는 컨테이너의 이름 접두어. 중단된 뒤 남았으면 알린다. test e2e demo·test upgrade의 것은 이 작업 트리의 것만 본다({@link CheckoutId}: 다른 작업
     * 트리에서 함께 띄운 것은 남은 것이 아니다).
     */
    static List<String> containerPrefixes(Path root) {
        return List.of(CheckoutId.names("demoe2e", root) + "-", CheckoutId.names("demoupg", root) + "-", "tplchk",
                "kasl-dev-");
    }

    /**
     * 남은 볼륨을 고르는 접두어: 실행마다 만들고 지우는 것만 본다. {@code kasl-dev-}로 넓게 고르면 일부러 남겨 두는 볼륨(개발용 데모의 DB, Trivy 캐시)까지 남은 것으로 잡는다.
     */
    static List<String> volumePrefixes(Path root) {
        List<String> prefixes = new ArrayList<>(containerPrefixes(root));
        prefixes.remove("kasl-dev-");
        prefixes.add(LinuxBox.CONTAINER_PREFIX);
        return prefixes;
    }

    private static final Duration CLEANUP_LIMIT = Duration.ofMinutes(3);

    @Override
    public String name() {
        return "check all";
    }

    @Override
    public String summary() {
        return "전체 검사(포맷, 빌드, 테스트, E2E, 배포·템플릿 검사)를 실행합니다";
    }

    @Override
    public String usage() {
        return Options.usage();
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        Options options;
        try {
            options = Options.parse(args);
        } catch (Options.UsageException e) {
            String message = e.getMessage();
            if (message != null && !message.isEmpty()) {
                context.err()
                        .println(message);
            }
            if (e.withUsage()) {
                context.err()
                        .println(Options.usage());
            }
            return Exit.USAGE;
        }
        if (options.list()) {
            for (String step : Stages.ALL) {
                context.out()
                        .println(step);
            }
            return Exit.OK;
        }
        if (options.help()) {
            context.out()
                    .println(Options.usage());
            return Exit.OK;
        }

        // 가짜 단계는 옵션과 환경 변수가 함께 있을 때만 쓴다. 한쪽만 있으면 거부한다
        Path fakeDir = null;
        String fakeValue = context.env(FAKE_ENV);
        if (options.selftestFake()) {
            if (fakeValue == null || !Files.isDirectory(context.cwd()
                    .resolve(fakeValue))) {
                context.err()
                        .println("--selftest-fake는 " + FAKE_ENV + "=<가짜 단계 폴더>와 함께 씁니다");
                return Exit.USAGE;
            }
            if (options.cleanClone() || options.publicTree()) {
                context.err()
                        .println("--selftest-fake와 --clean-clone·--public-tree는 함께 쓰지 않습니다");
                return Exit.USAGE;
            }
            fakeDir = context.cwd()
                    .resolve(fakeValue)
                    .toAbsolutePath()
                    .normalize();
        } else if (fakeValue != null) {
            context.err()
                    .println(GuideText.fold(
                            "오류: 자기 검사용 환경 변수 " + FAKE_ENV + "가 남아 있습니다. 실제 검사를 실행하려면 이 변수를 지우세요(unset " + FAKE_ENV
                                    + ")"));
            return Exit.USAGE;
        }

        // 물려받은 KASL_* 환경 변수는 KEPT_ENV만 남기고 단계에 넘기지 않는다
        Set<String> cleared = clearedEnv(context.env());
        if (!cleared.isEmpty() && !(fakeDir != null && cleared.equals(Set.of(FAKE_ENV)))) {
            context.out()
                    .printf("알림: 물려받은 환경 변수 %d개를 지우고 실행합니다: %s%n", cleared.size(), String.join(" ", cleared));
        }

        Path root = context.root();
        if (options.cleanClone()) {
            return cleanClone(context, root, options, cleared);
        }
        if (options.publicTree()) {
            return publicTree(context, root, options, cleared);
        }

        // 브라우저를 띄우는 단계를 골랐으면 아무것도 돌리기 전에 브라우저와 그 라이브러리를 본다: 앞 단계를 다 돈 뒤에 알기 어려운 실행 오류로 멈추지 않게
        if (fakeDir == null && !browsersReady(context, root, options)) {
            return Exit.FAIL;
        }

        // 대기열의 예산은 대기열을 시작할 때 잰다(앞 단계의 테스트 JVM, 실행 스크립트의 Gradle 데몬이 쓰던 메모리가 풀린 뒤)
        Supplier<Stages.Measured> budget = CheckAllCommand::measure;
        Path logs = fakeDir == null ? root.resolve("build/check-all") : fakeDir.resolve("logs");
        // 단계 안에서 돌지 않은 검사의 고정값. 가짜 단계는 가짜 폴더에 둔 것만 쓴다(없으면 비교하지 않는다)
        Path expectedFile = root.resolve("scripts/check-expected.txt");
        if (fakeDir != null) {
            Path fakeExpected = fakeDir.resolve("check-expected.txt");
            expectedFile = Files.isRegularFile(fakeExpected) ? fakeExpected : null;
        }
        Files.createDirectories(logs);
        boolean fake = fakeDir != null;
        CheckAllRun.Settings settings = new CheckAllRun.Settings(options, budget, root, logs, expectedFile, fake,
                context.env(), cleared, () -> commit(root), () -> leftoverContainers(root),
                () -> uncommittedGenerated(root), CLEANUP_LIMIT,
                Proc.canStartNewSession(), ResourceProbe.system(context.env("KASL_CONTAINER", "podman")));
        StageTable table = fakeDir == null ? new RealStages(root) : new FakeDirStages(fakeDir);
        CheckAllRun run = new CheckAllRun(settings, table, context.out(), context.cleanups());
        Cleanups.Registration interception = run.interceptSignals();
        try {
            return run.run();
        } finally {
            interception.close();
        }
    }

    /**
     * 선택한 단계 가운데 브라우저를 띄우는 것이 있으면 아무것도 돌리기 전에 브라우저 컨테이너를 쓸 수 있는지 본다: 설치된 Playwright의 버전이 이미지와 같은가, 이미지가 있는가. 이미지가 없으면
     * 여기서 한 번 받는다(작업마다 따로 받지 않게). 프론트 의존성이 아직 없으면(깨끗한 복제본) 버전은 그 단계가 {@code npm ci} 뒤에 본다.
     */
    private static boolean browsersReady(Context context, Path root, Options options) {
        List<String> steps = Stages.ALL.stream()
                .filter(options::selected)
                .filter(Stages::usesBrowsers)
                .toList();
        if (steps.isEmpty()) {
            return true;
        }
        PrintStream out = context.out();
        Path frontend = root.resolve("frontend");
        String problem = BrowserContainer.installedVersion(frontend) == null
                ? null
                : BrowserContainer.versionProblem(frontend, "frontend");
        if (problem == null) {
            try {
                BrowserContainer.ensureImage(context);
            } catch (DevToolException e) {
                problem = e.getMessage();
            }
        }
        if (problem == null) {
            return true;
        }
        out.println("== 브라우저 점검: 실패 (브라우저를 실행하는 단계: " + String.join(", ", steps) + ")");
        out.println(problem);
        out.println(GuideText.fold("전체 검사를 시작하지 않았습니다. 고친 뒤 다시 실행하세요(점검만: ./kasl-repo doctor --browsers)"));
        out.flush();
        return false;
    }

    /** 대기열의 예산을 잰다({@link Stages#measure}). 실행 중인 Gradle 데몬과 worker의 수·메모리도 적는다(판정에는 쓰지 않는다). */
    private static Stages.Measured measure() {
        boolean onHost = HostResources.containersOnHost();
        Stages.Measured measured = Stages.measure(SystemInfo.cpus(), SystemInfo.availableMemory(), onHost,
                onHost ? Optional.empty() : SystemInfo.containerVm(),
                onHost ? Stages.MachineKind.OTHER : machineKind());
        List<String> lines = new ArrayList<>(measured.lines());
        // 기록용 줄이라 읽다가 실패해도 대기열은 멈추지 않는다
        try {
            lines.add(GradleProcesses.line());
        } catch (RuntimeException e) {
            lines.add("   실행 중인 Gradle 데몬: 읽지 못했습니다(" + e.getClass()
                    .getSimpleName() + ". 판정에는 쓰지 않습니다)");
        }
        return new Stages.Measured(measured.budget(), List.copyOf(lines));
    }

    /**
     * 기본 연결의 podman machine 종류. WSL은 Windows에만 있으므로 macOS는 읽지 않고 {@link Stages.MachineKind#OTHER}다. Windows는
     * {@code podman machine list --format json}을 읽고({@link Stages#machineKind}), 실패하면 모른다.
     */
    private static Stages.MachineKind machineKind() {
        if (!Os.isWindows()) {
            return Stages.MachineKind.OTHER;
        }
        if (!Tools.has("podman")) {
            return Stages.MachineKind.UNKNOWN;
        }
        try {
            ProcResult result = Proc.of("podman", "machine", "list", "--format", "json")
                    .capture()
                    .stderr(Sink.discard())
                    .timeout(Duration.ofSeconds(10))
                    .run();
            return result.ok() && !result.timedOut() ? Stages.machineKind(result.stdout()) : Stages.MachineKind.UNKNOWN;
        } catch (DevToolException e) {
            return Stages.MachineKind.UNKNOWN;
        }
    }

    /** 지울 환경 변수(이름 순). */
    static Set<String> clearedEnv(Map<String, String> env) {
        Set<String> cleared = new TreeSet<>();
        for (String name : env.keySet()) {
            if (name.startsWith("KASL_") && !KEPT_ENV.contains(name)) {
                cleared.add(name);
            }
        }
        return cleared;
    }

    private static String commit(Path root) {
        ProcResult result = Proc.of("git", "-C", root.toString(), "rev-parse", "--short", "HEAD")
                .capture()
                .stderr(Sink.discard())
                .run();
        String line = result.firstLine();
        return result.ok() && line != null && !line.isEmpty() ? line : "커밋 없음";
    }

    /** 커밋하는 생성 파일이 있는 곳(요약의 "커밋되지 않은 생성 파일" 알림). */
    static final List<String> GENERATED_PATHS = List.of("frontend/packages/kasl/src",
            "examples/demo-site/frontend/src/generated",
            "tools/kasl-new-site/src/main/site-template/frontend/src/generated", PublicApiFiles.DIR);

    /**
     * 커밋되지 않은 생성 파일({@code git status --porcelain}의 경로 가운데 {@code /generated/}와 사이트용 API 목록 아래). git이 없거나 실패하면 빈 목록.
     * 커밋이 하나도 없는 저장소({@code git init} 뒤 {@code git add -A}만 한 것)는 모든 파일이 "커밋되지 않은" 것이므로 색인(add한 내용)과 비교한다.
     */
    static List<String> uncommittedGenerated(Path root) {
        if (!Tools.has("git")) {
            return List.of();
        }
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString(), "status", "--porcelain",
                "--untracked-files=all", "--"));
        command.addAll(GENERATED_PATHS);
        ProcResult result = Proc.of(command)
                .capture()
                .stderr(Sink.discard())
                .run();
        if (!result.ok()) {
            return List.of();
        }
        boolean hasCommit = Proc.of("git", "-C", root.toString(), "rev-parse", "--verify", "--quiet", "HEAD")
                .capture()
                .stderr(Sink.discard())
                .run()
                .ok();
        return generatedLines(result.out(), hasCommit);
    }

    /**
     * {@code git status --porcelain}의 줄에서 생성 폴더 아래 경로만 고른다. 커밋이 없으면({@code hasCommit} 거짓) 색인과 다른 것만 고른다. 두 번째 글자가 빈칸이
     * 아닌 줄이다: add한 뒤 바뀐 파일, add하지 않은 새 파일.
     */
    static List<String> generatedLines(String porcelain, boolean hasCommit) {
        return porcelain.lines()
                .filter(line -> line.length() > 3)
                .filter(line -> hasCommit || line.charAt(1) != ' ')
                .map(line -> line.substring(3))
                .filter(path -> path.contains("/generated/") || path.startsWith(PublicApiFiles.DIR + "/"))
                .toList();
    }

    private static List<String> leftoverContainers(Path root) {
        if (!Tools.has("podman")) {
            return List.of();
        }
        return leftovers(podmanNames("ps", "-a", "--format", "{{.Names}}"),
                podmanNames("volume", "ls", "--format", "{{.Name}}"), containerPrefixes(root), volumePrefixes(root));
    }

    private static List<String> podmanNames(String... args) {
        List<String> command = new ArrayList<>(List.of("podman"));
        command.addAll(List.of(args));
        return Proc.of(command)
                .capture()
                .stderr(Sink.discard())
                .run()
                .lines();
    }

    /** 접두어로 고른 남은 컨테이너와 볼륨({@code 컨테이너 <이름>}, {@code 볼륨 <이름>}). check deploy는 컨테이너와 같은 이름의 볼륨을 남긴다. */
    static List<String> leftovers(List<String> containers, List<String> volumes, List<String> prefixes,
            List<String> volumePrefixes) {
        List<String> found = new ArrayList<>();
        for (String name : containers) {
            if (prefixes.stream()
                    .anyMatch(name::startsWith)) {
                found.add("컨테이너 " + name);
            }
        }
        for (String name : volumes) {
            if (volumePrefixes.stream()
                    .anyMatch(name::startsWith)) {
                found.add("볼륨 " + name);
            }
        }
        return found;
    }

    /** 남은 것을 지우는 법. 남긴 명령마다 다르다: check deploy·test new-site·test upgrade는 다음 실행이 끝난 실행의 것을 지운다. */
    static String leftoverAdvice(List<String> leftover) {
        List<String> advice = new ArrayList<>();
        boolean linuxBox = false;
        boolean template = false;
        boolean upgrade = false;
        boolean other = false;
        for (String item : leftover) {
            String name = item.substring(item.indexOf(' ') + 1);
            if (CheckDeployCommand.RESOURCE_PREFIXES.stream()
                    .anyMatch(name::startsWith)) {
                linuxBox = true;
            } else if (name.startsWith(CheckTemplateCommand.CODE_PREFIX)) {
                template = true;
            } else if (name.startsWith("demoupg")) {
                upgrade = true;
            } else {
                other = true;
            }
        }
        if (other) {
            advice.add("개발용 데모의 것은 ./kasl-repo demo reset으로 지우세요");
        }
        if (linuxBox) {
            advice.add("check deploy의 것(" + String.join(", ", CheckDeployCommand.RESOURCE_PREFIXES)
                    + ")은 다음 ./kasl-repo check deploy가 지웁니다");
        }
        if (template) {
            advice.add(CheckTemplateCommand.CODE_PREFIX + "의 것은 다음 ./kasl-repo test new-site가 지웁니다");
        }
        if (upgrade) {
            advice.add("test upgrade의 것은 다음 ./kasl-repo test upgrade가 치웁니다");
        }
        return String.join(". ", advice);
    }

    /**
     * 지금 커밋을 build/clean-clone에 복제해 그 안의 실행 스크립트로 같은 옵션의 check all을 돌린다. 복제본의 실행 스크립트가 도구를 새로 설치하도록
     * {@code KASL_DEV_LAUNCHED}·{@code KASL_DEV_ROOT}도 넘기지 않는다.
     */
    private static int cleanClone(Context context, Path root, Options options, Set<String> cleared) {
        Path clone = root.resolve("build/clean-clone");
        String commit = Proc.of("git", "-C", root.toString(), "rev-parse", "HEAD")
                .capture()
                .check()
                .out()
                .strip();
        String status = Proc.of("git", "-C", root.toString(), "status", "--porcelain")
                .capture()
                .run()
                .out();
        String shortCommit = commit.substring(0, Math.min(7, commit.length()));
        if (!status.isBlank()) {
            context.out()
                    .printf("알림: 커밋하지 않은 변경이 있습니다. 복제본에는 %s 까지만 들어갑니다%n", shortCommit);
        }
        FileOps.deleteRecursively(clone);
        // 하드 링크 없이 복사한다: 복제본에서 무슨 일이 있어도 이 저장소의 객체를 건드리지 않는다
        if (!Proc.of("git", "clone", "--quiet", "--no-hardlinks", root.toString(), clone.toString())
                .run()
                .ok()) {
            context.err()
                    .println("복제하지 못했습니다");
            return Exit.FAIL;
        }
        if (!Proc.of("git", "-C", clone.toString(), "checkout", "--quiet", "--detach", commit)
                .run()
                .ok()) {
            context.err()
                    .println("커밋을 꺼내지 못했습니다: " + commit);
            return Exit.FAIL;
        }
        context.out()
                .printf("깨끗한 복제본: %s (%s)%n", clone, shortCommit);
        return runInside(context, clone, options.passthrough(), cleared, "복제본");
    }

    /**
     * 지금 커밋에서 공개 트리를 build/public-check/tree에 꺼내({@link PublicTree}: {@code build public-tree}와 같은 확인)
     * {@code git init}과 {@code git add -A}만 한 저장소로 만들고(커밋은 만들지 않는다), 그 안의 실행 스크립트로 같은 옵션에 {@code --strict}를 더한 check
     * all을 돌린다. 공개 저장소를 처음 받은 사람과 같은 조건에서 본다: 내부 문서가 없는 트리에서 빌드와 모든 검사가 건너뛴 것 없이 통과해야 한다.
     */
    private static int publicTree(Context context, Path root, Options options, Set<String> cleared) throws IOException {
        Path work = root.resolve("build/public-check");
        Path tree = work.resolve("tree");
        FileOps.deleteRecursively(work);
        Files.createDirectories(work);
        if (new PublicTree(root, context.out()).export(tree, null) != Exit.OK) {
            FileOps.deleteRecursively(work);
            return Exit.FAIL;
        }
        for (List<String> git : List.of(List.of("init", "--quiet"), List.of("add", "-A"))) {
            List<String> command = new ArrayList<>(List.of("git", "-C", tree.toString()));
            command.addAll(git);
            if (!Proc.of(command)
                    .run()
                    .ok()) {
                context.err()
                        .println("공개 트리를 git 저장소로 만들지 못했습니다: git " + String.join(" ", git));
                return Exit.FAIL;
            }
        }
        context.out()
                .printf("공개 트리: %s%n", tree);
        List<String> passthrough = new ArrayList<>(options.passthrough());
        if (!passthrough.contains("--strict")) {
            passthrough.add("--strict");
        }
        int code = runInside(context, tree, passthrough, cleared, "공개 트리");
        if (code == 0) {
            FileOps.deleteRecursively(work);
        }
        return code;
    }

    /**
     * 다른 폴더(복제본, 공개 트리)의 실행 스크립트로 check all을 돌린다. 그 실행 스크립트가 도구를 새로 설치하도록
     * {@code KASL_DEV_LAUNCHED}·{@code KASL_DEV_ROOT}도 넘기지 않는다. 통과하면 그 폴더를 지운다(실패하면 남긴다).
     *
     * @param label
     *            알림에 쓰는 폴더의 이름
     */
    private static int runInside(Context context, Path dir, List<String> passthrough, Set<String> cleared,
            String label) {
        List<String> command = RealStages.kaslDev(dir, "check", "all");
        if (!Files.isRegularFile(Path.of(command.getFirst()))) {
            context.err()
                    .println("그 커밋에는 실행 스크립트 kasl-repo가 없습니다. 이 도구를 커밋한 뒤에 쓰세요");
            FileOps.deleteRecursively(dir);
            return Exit.FAIL;
        }
        command.addAll(passthrough);
        Proc proc = Proc.of(command)
                .dir(dir)
                .newSession()
                .cleanups(context.cleanups());
        for (String name : cleared) {
            proc.envRemove(name);
        }
        proc.envRemove(Workspace.ROOT_ENV);
        proc.envRemove("KASL_DEV_LAUNCHED");
        context.out()
                .flush();
        RunningProc inner = proc.start();
        // 신호는 복제본의 전체 검사에 넘긴다(그쪽이 단계의 정리를 기다린다). 새 세션에서 돌지 않으면 터미널의 Ctrl+C를 이미 받았으므로 INT는 넘기지 않는다
        boolean detached = Proc.canStartNewSession();
        int code;
        Cleanups.Registration interception = Signals.intercept((name, number) -> {
            if (detached || !"INT".equals(name)) {
                inner.handle()
                        .destroy();
            }
        });
        try {
            code = inner.waitFor()
                    .exitCode();
        } finally {
            interception.close();
        }
        if (code == 0) {
            FileOps.deleteRecursively(dir);
            context.out()
                    .println(label + " 폴더를 지웠습니다");
        } else {
            context.out()
                    .printf("%s 폴더를 남겼습니다(기록: %s)%n", label, dir.resolve("build/check-all"));
        }
        return code;
    }
}

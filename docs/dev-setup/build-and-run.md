# 빌드와 띄워 보기 자세히

OS 문서([linux.md](linux.md), [macos.md](macos.md), [windows.md](windows.md))에서 실행하는 명령이 무엇을 하는지, 어떻게 실패하는지 모은 공통 문서입니다. 명령의 순서는 OS 문서를 따릅니다.

## 폴더 구조

폴더마다 무엇이 들어 있는지는 루트의 [README.md](../../README.md) "구성"에 있습니다. 개발용 명령의 코드(`tools/`)는 [tools/kasl-devtools/README.md](../../tools/kasl-devtools/README.md), 권장 인프라(`infra/`)는 [infra/kasl-infra-tools/README.md](../../infra/kasl-infra-tools/README.md)에서 설명합니다. 빌드에서 알아 둘 것은 다음과 같습니다.

- `settings.gradle.kts`가 `backend/` 아래의 모듈 열 개, 데모 사이트의 백엔드(`:demo-site`, `examples/demo-site/backend`), `tools/` 아래의 모듈 셋, `infra/` 아래의 모듈 둘을 한 빌드로 묶고, `backend/gradle-plugin`을 포함 빌드로 사용합니다.
- 빌드 산출물과 스크립트의 상태 파일은 각 폴더의 `build/` 아래에 생기며 git에서 제외됩니다. 개발용 컨테이너의 접속 정보는 `build/dev-services/`, 실제 서버 E2E의 상태는 `build/e2e-real/`, 전체 검사의 기록은 `build/check-all/`에 생깁니다.
- 데모 사이트의 프론트(`examples/demo-site/frontend`)는 따로 `npm install`을 하지 않고 `frontend/node_modules`를 링크로 이어 사용합니다(`frontend/scripts/link-demo-site.js`). 링크는 git에 추가하지 않습니다.

## 백엔드: `./kasl-repo build backend`

루트에서 `./kasl-repo build backend`(`./gradlew build`와 같습니다. 뒤의 인자는 Gradle에 넘깁니다)를 실행합니다. 백엔드와 프론트를 함께 실행하려면 `./kasl-repo build`입니다. Gradle은 설치하지 않습니다. 루트의 `./gradlew`(Gradle wrapper)가 `gradle/wrapper/gradle-wrapper.properties`에 지정된 버전(9.9.4)을 받고, 같은 파일의 `distributionSha256Sum`으로 체크섬을 확인합니다. 처음에는 Gradle, 의존성, `docker.io/library/postgres:18` 이미지를 받으므로 오래 걸립니다.

| 순서 | 단계 | 하는 일 |
| --- | --- | --- |
| 1 | 받기와 검증 | 의존성을 잠금 파일(`gradle.lockfile`)의 버전으로 받고, `gradle/verification-metadata.xml`의 sha256과 비교합니다 |
| 2 | 포맷 검사 | Spotless가 Java(이클립스 포매터 프로필, 사용하지 않는 import, 줄 끝 공백, 끝 줄바꿈)와 `*.gradle.kts`(ktlint)의 포맷을 확인합니다 |
| 3 | 컴파일 | Error Prone과 NullAway를 함께 실행합니다. `-Xlint:all,-processing,-serial -Werror`라서 경고도 오류입니다 |
| 4 | 테스트 | 단위·통합 테스트, 계약 테스트, ArchUnit 경계 규칙, 로그 누출 검사 |
| 5 | 산출물 | API 명세(OpenAPI)를 모듈마다 만들고(`backend/kasl-core/build/openapi/kasl-core.json` 등), jar를 만듭니다 |

- 공통 규칙은 `backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.base.gradle.kts`에 있습니다.
- 이 저장소의 `./gradlew build`는 백엔드와 개발용 명령(`tools/`)만 확인합니다. 개발용 명령의 테스트에는 검사의 자기 검사(검사가 일부러 깨뜨린 입력에 실패하는지)도 포함되어 있습니다. 프론트 검사는 다음 절의 `npm run check`로 따로 실행합니다. 다만 커밋하는 생성 파일은 백엔드 빌드가 다시 만듭니다: 테스트가 만든 명세로 코어·선택 모듈의 API 타입(`frontend/packages/kasl/src/*/generated/schema.ts`, `generateCoreApiTypes`)과 데모의 API 타입(`generateDemoApiTypes`), 데모의 `application.yaml`로 `examples/demo-site/frontend/src/generated/build-settings.ts`(`generateBuildSettings`). 변경되면 `./kasl-repo build`(`build backend`)가 끝에 "생성 파일이 변경되었습니다. 커밋에 추가하세요"와 목록을 알립니다. 이 생성에 Node와 `frontend/node_modules`를 사용하므로, `node_modules`가 없으면 `--offline`이어도 `npm ci`에 네트워크가 필요합니다. 데모 사이트 백엔드(`:demo-site`)는 Gradle이 프론트를 빌드하지 않고, 이미 만든 `dist`가 있으면 jar에 넣기만 합니다.
- 테스트 실패 보고서는 각 모듈의 `build/reports/tests/test/index.html`에 생깁니다. 커버리지 보고서는 `./kasl-repo test unit backend -Pkasl.coverage=true`로 활성화할 때만 만듭니다.

### Testcontainers와 `DOCKER_HOST`

통합 테스트는 Testcontainers로 PostgreSQL 18 컨테이너를 실행합니다(`backend/kasl-test/src/main/java/dev/isaacwell/kasl/test/KaslPostgres.java`). Testcontainers는 `podman` 명령이 아니라 Docker 호환 API 소켓으로 컨테이너를 다루므로 Podman의 사용자 소켓이 활성화되어 있어야 합니다.

공통 Gradle 플러그인은 테스트 작업에 다음처럼 `DOCKER_HOST`를 설정합니다.

- `DOCKER_HOST`가 이미 있으면 그 값을 사용합니다.
- 없으면 `$XDG_RUNTIME_DIR/podman/podman.sock` 파일이 있는지 보고, 있으면 `unix://` 주소로 테스트 작업에만 설정합니다.

그래서 리눅스에서는 사용자 소켓만 활성화해 두면 따로 설정할 것이 없습니다. macOS에는 보통 `XDG_RUNTIME_DIR`이 없으므로 `DOCKER_HOST`를 직접 지정합니다([macos.md](macos.md)). Windows는 따로 설정하지 않아도 됩니다: Testcontainers가 `DOCKER_HOST`가 없으면 기본 파이프(`npipe:////./pipe/docker_engine`)를 사용하고, podman machine이 시작할 때 그 파이프를 엽니다(2026-12-15 확인. 다른 프로그램이 그 파이프를 차지했을 때는 [windows.md](windows.md) 4-4).

저장소의 검증(루트 없는 Podman 6.1.3, Testcontainers 2.0.5)에서는 Testcontainers의 정리용 컨테이너(Ryuk)가 추가 설정 없이 동작했습니다. macOS(루트 없는 podman machine, Podman 6.2.1)에서도 `DOCKER_HOST`를 머신의 소켓으로 두고 `./gradlew build`의 통합 테스트가 통과했습니다(2026-12-12). Testcontainers 공식 문서는 루트 없는 환경에서 `TESTCONTAINERS_RYUK_DISABLED=true`를 안내하지만 KASL의 빌드는 이 값을 지정하지 않습니다. Ryuk 때문에 테스트가 시작하지 못할 때만 테스트해 봅니다(확인하지 않았습니다).

출처: [Testcontainers: Supported Docker environments](https://java.testcontainers.org/supported_docker_environment/)

### 백엔드 빌드가 실패하는 대표적인 경우

| 규칙 | 이렇게 실패합니다 | 이렇게 수정합니다 |
| --- | --- | --- |
| JDK | Java 25 toolchain을 찾지 못합니다 | JDK 25를 설치하고 `java -version`으로 확인합니다. 자동 다운로드는 비활성화되어 있습니다 |
| 컨테이너 | 통합 테스트가 컨테이너 환경을 찾지 못합니다 | Podman 사용자 소켓을 활성화합니다. macOS는 podman machine을 실행하고 `DOCKER_HOST`를 지정합니다. Windows는 podman machine을 실행하고, 기본 파이프를 열지 못했으면 `DOCKER_HOST`를 저장합니다([windows.md](windows.md) 4-4) |
| 포맷 | `spotlessCheck`가 다른 곳을 알립니다 | `./kasl-repo format backend` |
| 경고도 오류 | `-Werror`로 컴파일이 중단됩니다 | 경고를 없앱니다. 억누르지 않습니다 |
| null 검사 | NullAway가 컴파일 오류를 냅니다 | null일 수 있는 곳에만 `@Nullable`을 붙이거나 null이 들어오지 않게 합니다([ide.md](ide.md#null-규칙과-코드-규칙)) |
| 의존성 잠금 | 잠금 파일과 버전이 다르다고 중단됩니다 | 의존성을 일부러 바꿨다면 잠금 파일을 다시 생성합니다([daily-work.md](daily-work.md#의존성을-바꿀-때)) |
| 의존성 검증 | sha256이 다르거나 없다고 중단됩니다 | `build/reports/dependency-verification/`에서 어느 파일인지 확인합니다. 이미 기재된 버전의 체크섬이 달라졌다면 덮어쓰지 말고 원인을 먼저 확인합니다 |
| 로그 누출 검사 | 테스트가 다룬 비밀 값, 또는 이메일·주민등록번호·전화번호·토큰 모양의 값이 작업의 출력(실제 서버 E2E는 앱 기록)에 찍혔다고 알립니다 | 그 값이 로그에 남지 않게 코드를 수정합니다. 서버 명령처럼 출력이 곧 기능인 값만 `LogLeakMarkers.allowPrinted`로 제외합니다 |

테스트가 실패했을 때 삭제하거나 비활성화하지 않고, 다시 실행해서 통과시키지도 않습니다(재시도 0회).

## 프론트: `./kasl-repo build frontend`

`frontend/node_modules`가 없거나 `package-lock.json`과 다르면 `npm ci`부터 하고("frontend/node_modules가 없어 npm ci를 먼저 실행합니다"), `npm --prefix frontend run check`를 실행합니다. `npm ci`는 `package-lock.json` 그대로 설치합니다. 설치 스크립트는 실행하지 않습니다(`--ignore-scripts`, `frontend/.npmrc`도 같습니다).

**프론트 의존성 자동 설치.** 프론트를 사용하는 개발용 명령은 `frontend/node_modules`가 없거나 `package-lock.json`과 다르면 먼저 `npm ci`를 합니다: `build`, `build frontend`, `test unit`, `test unit frontend`, `format`, `format frontend`, `test ui`(`core`·`demo`), `test e2e demo`, `demo start`·`restart`·`dev`, `styleguide dev`, `build packages`·`new site`, `test new-site`, `build manual operator`·`check manual operator`, `check all`의 프론트를 사용하는 단계. 데모 사이트 프론트(`examples/demo-site/frontend`)는 따로 설치하지 않습니다: `frontend/node_modules`를 가리키는 링크를 사용하고, 링크는 `npm run check`·`test unit`·`format`·E2E가 만듭니다. 잠금 파일이 변경된 변경을 받으면 "frontend/node_modules가 package-lock.json과 달라 npm ci로 다시 설치합니다"라고 알리고 다시 설치합니다. 설치할 때 남긴 표시(`node_modules/.kasl-installed`)와 npm이 기록한 설치 목록(`node_modules/.package-lock.json`)으로 판단하므로, `npm install`이나 `npm ci`를 직접 했더라도 잠금 파일과 같으면 다시 설치하지 않습니다.

`npm run check`(`frontend/scripts/check.js`)는 `build`를 먼저 실행하고, 통과하면 나머지 부분을 이 PC의 메모리에 맞춰 함께 실행합니다.

| 차례 | 스크립트 | 하는 일 |
| --- | --- | --- |
| 1 | `build` | 코어 패키지 `@isaacwell/kasl`의 타입 검사, 빌드, 색 대비 검사. 뒤의 부분이 그 결과(dist)를 읽습니다 |
| 2 (함께) | `lint:eslint`, `lint:prettier`, `lint:css` | `eslint . --max-warnings 0`, `prettier --check .`, `stylelint "packages/**/*.css" --max-warnings 0` |
| 2 (함께) | `test:only` | 단위 테스트(Vitest) |
| 2 (함께) | `check:demo` | 데모 사이트 프론트의 링크를 연결하고, 타입 검사·린트·단위 테스트 |
| 2 (함께) | `list:exports` | 사이트용 API 목록의 프론트 export(`scripts/public-api/frontend.txt`)를 다시 만듭니다 |

함께 실행되는 부분의 출력은 부분마다 모았다가 그 부분이 끝날 때 `──── <스크립트> 통과|실패(종료 코드 N), N초 ────` 아래에 통째로 찍습니다. 끝의 `== npm run check 요약`에 부분마다 시간과 결과가 있고, 실패하면 마지막 줄에 실패한 부분의 이름이 표시됩니다(`npm run check 실패: lint:css, …`). 하나라도 실패하면 1로 끝납니다. 함께 실행되는 부분 수는 백엔드의 테스트 JVM처럼 PC에 맞춥니다: 빌드 뒤에 사용할 수 있는 메모리를 재고 1GB를 남긴 만큼 안에서, 부분마다 잡은 최고 메모리(ESLint 약 3.8GB, 단위 테스트 약 0.6GB + CPU당 0.4GB, 데모 검사 약 2.2GB, 나머지는 1GB 아래)를 합해 넘지 않을 때만 다음 부분을 시작합니다(CPU 수도 넘지 않습니다). 메모리가 적은 PC에서는 큰 부분이 혼자 돌거나 모두 하나씩 실행됩니다. 정한 값은 `== 함께 도는 부분: …` 줄에 이유와 함께 찍힙니다. 직접 정하려면 `KASL_CHECK_JOBS=<수>`(PowerShell `$env:KASL_CHECK_JOBS=<수>`)를 줍니다. 1이면 예전처럼 하나씩 차례로 돌고, 그 밖의 수면 메모리를 확인하지 않고 그 수까지 함께 실행됩니다(백엔드의 `KASL_TEST_JVMS`처럼 정한 수 그대로입니다. 그 수로 함께 실행되는 부분의 예상 메모리 합이 가장 클 때 예산을 넘으면 `== 경고: … 예상 최대 약 X MB > 예산 Y MB …` 줄이 먼저 찍힙니다). `check all`도 이 변수를 단계에 넘기고, `check all --jobs 1`이면 frontend 단계에 `KASL_CHECK_JOBS=1`을 주어 그 안의 부분도 하나씩 실행됩니다. 리눅스에서 컨테이너나 systemd 단위의 메모리 한도(cgroup) 안에서 돌면 그 한도 안의 남은 메모리로 잽니다. Ctrl+C로 중단하면 부분 아래의 프로세스(ESLint, Vitest 등)까지 끝냅니다. 부분 하나만 다시 확인할 때는 그 스크립트를 직접 실행합니다(`npm run lint:eslint` 등. `npm run lint`는 린트 셋을 차례로). `./kasl-repo build frontend`도 `npm run check`를 호출합니다.

`test:only`는 코어 패키지의 Vitest와 `frontend/scripts/`의 스크립트 테스트(`test:scripts`, Node 내장 `node --test`)를 함께 실행합니다.

ESLint, Prettier, stylelint, TypeScript 설정의 원본은 `@isaacwell/kasl-config` 패키지(`frontend/packages/kasl-config`)이고 코어와 사이트가 함께 사용합니다.

### API 타입은 백엔드 빌드가 다시 만듭니다

`npm run check`는 API 명세를 읽지 않으므로 `./kasl-repo build frontend`는 저장소를 막 받은 뒤 백엔드보다 먼저 실행해도 됩니다. 대신 API 타입을 다시 만들지 않고 커밋된 것을 그대로 사용합니다.

API를 바꿨다면 `./kasl-repo build backend`(또는 `./kasl-repo build`)가 코어·데모의 API 타입을 다시 만들고, 변경되면 끝에 알립니다. 알림에 표시된 파일을 함께 커밋합니다. 생성 파일은 직접 수정하지 않습니다. 커밋에서 누락하면 `./kasl-repo check all`(`backend` 단계의 `--check-generated`)이 실패합니다. 테스트를 건너뛰면(`-x test`, 또는 모듈 하나의 테스트만 제외해도) 그 명세를 사용하는 API 타입은 다시 만들지 않고 건너뛰었다고 알립니다(지난 명세로 덮어쓰지 않습니다). 자세한 것은 [docs/recipes/checks.md](../recipes/checks.md).

### 단위 테스트만 돌리기

| 하려는 것 | 명령 |
| --- | --- |
| 백엔드·프론트 테스트 전부 | `./kasl-repo test unit`(`./kasl-repo test`만으로는 하위 명령 목록을 표시하고 2로 끝납니다). 한쪽만 `./kasl-repo test unit backend [gradle 인자…]`, `./kasl-repo test unit frontend` |
| 프론트 단위 테스트 전부 | `./kasl-repo test unit frontend`(코어는 `frontend/`의 `npm test`: 코어 패키지 빌드 뒤 `test:only`, 이어서 데모의 `test:only`) |
| 빌드는 이미 했고 테스트만 | `frontend/`에서 `npm run test:only` |
| 한 파일만 | `frontend/packages/kasl`에서 `npx vitest run test/<파일>`. 먼저 `frontend/`에서 `npm run build`로 `dist`를 만들어 둡니다 |

- Vitest 설정(`vitest.config.ts`)은 `frontend/packages/kasl`에만 있습니다. `frontend/`에서 `npx vitest`를 바로 호출하면 설정 없이(테스트 범위와 환경이 다르게) 돌아 엉뚱하게 실패할 수 있으므로 그렇게 호출하지 않습니다.
- 몇 테스트(`test/site-plugin.test.ts`, `vite-licenses.test.ts`, `vite-checks.test.ts`, `entry-boundaries.test.ts`)는 빌드 결과(`dist/`)를 읽습니다. `dist`가 없거나 옛것이면 실패하거나 옛 코드를 확인합니다. 그래서 `npm test`는 빌드부터 합니다.

### 새 작업 트리(git worktree)에서 처음 테스트할 때

`git worktree add`로 만든 작업 트리에는 git이 추적하지 않는 것(`frontend/node_modules`, 빌드 결과, 백엔드가 만든 API 명세)이 없습니다. 그 트리에서 처음 테스트할 때는 다음 순서로 준비합니다.

1. 루트에서 `./kasl-repo build backend`: 백엔드 테스트가 API 명세를 그 트리에 만들고, 그 명세로 API 타입을 다시 만듭니다. `./gradlew build -x test`로는 명세가 생기지 않고 API 타입도 다시 만들지 않으므로 줄이지 않습니다.
2. 프론트 의존성: 작업 트리마다 `node_modules`가 따로입니다. 프론트를 사용하는 개발용 명령(`./kasl-repo build frontend` 등)이 처음 실행될 때 `npm ci`를 스스로 합니다(위 "프론트 의존성 자동 설치"). 데모 사이트의 링크(`examples/demo-site/frontend/node_modules`)도 그 트리의 것을 가리키게 `npm run check`(또는 `node scripts/link-demo-site.js`)가 새로 만듭니다.
3. 단위 테스트만 실행할 때는 `frontend/`에서 `npm run build`를 먼저 합니다(위 "단위 테스트만 돌리기"). `npm run check`와 `npm test`는 스스로 빌드합니다.
4. 개발용 컨테이너, `./kasl-repo test e2e demo`·`./kasl-repo demo start`, `./kasl-repo check all`의 컨테이너 이름과 상태 폴더는 작업 트리마다 따로라(아래 "데모 사이트 실행해 보기") 다른 트리와 함께 실행해도 됩니다. 브라우저 컨테이너 이미지와 Gradle·npm 캐시는 PC에 하나라 다시 받지 않습니다.

새 사이트 생성기로 만든 사이트에서는 `./kasl build` 하나가 백엔드 테스트 뒤에 프론트 검사까지 실행하지만, KASL 저장소의 Gradle은 백엔드만 확인합니다. 둘을 함께 실행하는 것은 `./kasl-repo build`입니다.

## 데모 사이트와 개발용 컨테이너: 명령 선택

`demo` 아래 명령(`demo start`·`stop`·`status`·`restart`·`reset`·`dev`)은 모두 이 PC의 개발용 실행이고 같은 개발용 컨테이너와 데이터(사이트 코드 `demo`, 컨테이너 `demo-<id>-dev-*`, 접속 정보 `build/dev-services/demo.env`, 상태 폴더 `build/run-dev/`)를 사용합니다. 운영 서버와는 관계없습니다. `./kasl-repo test e2e demo`는 이것과 따로입니다: 매번 자기 컨테이너(사이트 코드 `demoe2e`, `build/e2e-real/`)를 빈 DB로 실행하고 끝나면 삭제하므로 그 앞에 `demo start`를 실행할 필요가 없고, 실행해 둔 데모와 함께 돌아도 됩니다.

| 하려는 것 | 명령 |
| --- | --- |
| 수정하면서 보기(화면을 수정하면 바로 반영) | `./kasl-repo demo dev`. 개발용 컨테이너, 백엔드, Vite 개발 서버를 이 터미널에서 함께 실행하고 Ctrl+C로 끝냅니다(아래 "고치면서 보기") |
| 데모 화면을 열어 보기 | `./kasl-repo demo start`. 끝에 주소와 자주 사용하는 명령이 표시되고 `./kasl-repo demo status`로 다시 확인합니다(컨테이너, pid, DB 볼륨, 환경 변수 파일은 여기에만 표시됩니다). 첫 관리자 설정 링크는 `cat build/run-dev/setup-link`(Windows는 `type build\run-dev\setup-link`). 다 보면 `./kasl-repo demo stop`(데이터는 남습니다) |
| 실제 서버 E2E | `./kasl-repo test e2e demo`(실행하고 테스트하고 중지합니다) 또는 `./kasl-repo check all`(`e2e` 단계) |
| 백엔드는 IDE에서, 화면은 Vite로 | `./kasl-repo demo dev --no-app [--app-port N]`. 개발용 컨테이너, 스키마 변경, 설정 링크, Vite를 실행하고 IDE에 줄 환경 변수를 `build/run-dev/ide.env`에 기록합니다(아래 "IDE에서 백엔드를 실행할 때") |
| 명령줄에서 앱을 직접 실행해 개발 | `./kasl-repo demo start --no-app`, 이어서 접속 정보 파일(`build/dev-services/demo.env`)의 값으로 앱을 실행합니다(아래 "개발용 컨테이너 위에 데모 앱 띄우기") |
| 데이터를 삭제하고 처음부터 | `./kasl-repo demo stop` 뒤 `./kasl-repo demo reset`. 떠 있으면 `reset`은 거부합니다. 삭제한 것(DB 볼륨, 업로드한 파일, 기록과 상태 파일)을 나열합니다. 기기에 등록한 패스키는 남습니다 |

## 고치면서 보기: `./kasl-repo demo dev`

```
./kasl-repo demo dev                       # 개발용 컨테이너 → 준비(빌드) → 스키마 변경 → 백엔드 → Vite. Ctrl+C로 끝낸다
./kasl-repo demo dev --skip-build          # 이미 만든 jar와 코어 프론트로 바로 실행한다
./kasl-repo demo dev --setup-link          # 첫 관리자 설정 링크를 새로 받는다
./kasl-repo demo dev --app-port 8080 --web-port 5350   # 포트를 정한다(쓰이고 있으면 바꾸지 않고 실패한다)
```

포그라운드로 돌고 다음을 차례로 합니다.

1. 작업 트리마다 하나만 실행됩니다. 같은 작업 트리에서 다시 실행하면 "이 작업 트리에서 다른 개발용 실행 명령이 실행 중입니다 (dev pid N)"로 중단됩니다. 다른 작업 트리와는 겹치지 않습니다(컨테이너 이름과 상태 폴더가 작업 트리마다 다르고, 포트는 빈 것을 선택합니다).
2. 앞선 실행이 남긴 백엔드·Vite를 종료하고 알립니다. `build/run-dev/app.pid`·`vite.pid`에 기재된 번호가 살아 있고 시작 시각이 기재된 것과 같을 때만 종료합니다(Windows도 같습니다). 명령줄을 아는 리눅스·macOS에서는 명령줄에 이 작업 트리의 경로가 없으면 다른 프로그램으로 보고 종료하지 않으며, 리눅스는 시계가 옮겨져 시작 시각이 달라져도 명령줄에 그 경로가 있으면 종료합니다. 번호는 살아 있는데 시작 시각이 달라 자기 것임을 확인할 수 없으면 종료하지도 기록을 삭제하지도 않고 "기록과 시작 시각이 다른 프로세스가 같은 번호로 살아 있습니다"와 확인 명령(`ps -o pid,lstart,args -p N`, Windows는 `Get-CimInstance Win32_Process`)을 알리며 중단됩니다. 확인해 이 도구가 실행한 것이면 직접 중지하고, 아니면 그 기록 파일만 삭제한 뒤 다시 실행합니다. `demo start`의 `start-app.pid`도 같은 규칙입니다.
3. 포트: 백엔드는 8080, 화면(Vite)은 5350부터 빈 포트를 선택해 PC 전체에 예약합니다. `--app-port`·`--web-port`로 정한 포트가 사용되고 있으면 다른 포트로 변경하지 않고 "포트 N을(를) 다른 프로그램이 사용하고 있습니다"로 중단됩니다.
4. 준비(`--skip-build`면 건너뜁니다): `frontend/node_modules`가 없거나 잠금 파일과 다르면 `npm ci`, 데모 프론트의 링크(`node frontend/scripts/link-demo-site.js`), 코어 프론트 빌드(`npm --prefix frontend run build -w @isaacwell/kasl`, 데모의 Vite가 코어의 `dist`를 읽습니다), `./gradlew --quiet :demo-site:bootDevJar`.
5. 개발용 컨테이너: `./kasl-repo demo start --no-app`과 같습니다(사이트 코드 `demo`, `demo-<id>-dev-*`, 접속 정보 `build/dev-services/demo.env`). 이미 떠 있으면 그대로 사용합니다.
6. 스키마 변경(`--kasl.mode=migrate`, 기록 `build/run-dev/migrate.log`).
7. 백엔드: `java -jar <데모 jar> --server.address=127.0.0.1 --server.port=<B> --kasl.site.base-url=http://localhost:<V> --kasl.auth.additional-origin=http://localhost:<B>`. 환경 변수는 접속 정보 파일에 위 "개발용 컨테이너 위에 데모 앱 띄우기"의 넷(`KASL_SITE_CODE=demo`, `KASL_FILES_DIR=build/dev-uploads`, `KASL_ADMIN_PATH=/admin`, `KASL_ADMIN_BOOTSTRAPUSERNAME=dev-owner`)을 얹습니다. 기록은 `build/run-dev/app.log`이고 `/health`가 답할 때까지 기다립니다.
8. 첫 관리자 설정 링크: `build/run-dev/setup-link`가 없을 때, DB를 새로 만들었을 때(`demo reset` 뒤), `--setup-link`를 지정했을 때만(포트가 변경되어도 다시 받지 않습니다. 링크의 주소가 지금 주소와 다르면 `--setup-link`를 알립니다) `--kasl.ops=issue-reset-link`로 발급해 그 파일(권한 600)에 둡니다. 화면에는 찍지 않습니다.
9. Vite 개발 서버: `examples/demo-site/frontend`에서 `node …/vite/bin/vite.js --strictPort`(Windows에서 `npm.cmd`를 거치면 Ctrl+C마다 "일괄 작업을 끝내시겠습니까"를 묻기 때문에 node로 직접 실행합니다). 환경 변수 `KASL_DEMO_PORT=<V>`, `KASL_DEMO_BACKEND=http://127.0.0.1:<B>`. 데모의 `vite.config.ts`는 `KASL_DEMO_BACKEND`가 있으면 가짜 API·가짜 첫 HTML·샘플 이미지를 제외하고 `/api`·`/health`·`/uploads/`를 그 백엔드로 넘깁니다(없으면 지금처럼 가짜 API로 실행됩니다: 화면 E2E). 출력은 터미널에 그대로 표시됩니다.
10. 알림: 화면 `http://localhost:<V>/`, 관리자 화면 `http://localhost:<V>/admin`, 백엔드 주소와 기록, 설정 링크가 있는 곳(`cat build/run-dev/setup-link`, Windows는 `type build\run-dev\setup-link`), 패스키 안내.

- **패스키**: 사이트 주소(`kasl.site.base-url`)가 Vite 주소라 설정 링크와 패스키가 Vite 화면에서 통합니다. 백엔드 주소도 `kasl.auth.additional-origin`으로 함께 허용합니다. 둘 다 호스트가 `localhost`라 RP ID가 같습니다. 직접 등록할 때는 아래 "가상 인증기"를 권합니다.
- **끝내기**: Ctrl+C(또는 TERM·HUP)면 백엔드와 Vite를 하위 프로세스까지 종료하고 `build/run-dev/*.pid`를 삭제합니다. 두 번째 Ctrl+C면 바로 KILL합니다. 컨테이너와 DB는 남깁니다(중지하려면 `./kasl-repo demo stop`, 삭제하려면 그 뒤 `./kasl-repo demo reset`). 백엔드나 Vite가 스스로 끝나면 다른 것도 종료하고 1로 끝납니다(백엔드가 끝났으면 기록의 끝 40줄을 찍습니다).
- **반영되는 것**: 데모의 `examples/demo-site/frontend/src`는 수정하면 바로 반영됩니다(Vite HMR). 백엔드 코드와 코어 프론트(`frontend/packages/kasl`)는 Ctrl+C 뒤 다시 실행해야 합니다.
- **공개 화면의 서버 첫 HTML**: Vite가 내주는 공개 화면에는 서버의 첫 HTML(본문, 메타, 초기 데이터)이 없습니다. 그것까지 운영과 같게 확인하려면 `./kasl-repo demo start`를 사용합니다.
- `demo dev`와 `demo start`는 같은 컨테이너와 데이터를 사용하므로 함께 실행하지 않습니다. `demo start`로 앱이 떠 있으면 `demo dev`는 "앱(백엔드)이 start로 실행 중입니다"로 중단되고, `demo dev`가 실행되는 중에는 `demo start`·`stop`·`restart`·`reset`이 거부하고 그 터미널에서 Ctrl+C로 끝내라고 알립니다.
- 시작할 때와 끝날 때(실패해도) 무엇이 남는지 알립니다: Ctrl+C로 끝내면 앱과 Vite가 중지되고 개발용 컨테이너는 남습니다. 컨테이너까지 중지하려면 `demo stop`, 데이터를 삭제하려면 그 뒤 `demo reset`.

### IDE에서 백엔드를 실행할 때

```
./kasl-repo demo dev --no-app                    # 백엔드만 빼고 demo dev와 같이 실행한다. Ctrl+C로 끝낸다
./kasl-repo demo dev --no-app --app-port 8081    # IDE의 앱이 열 포트(기본 8080)
```

- 위 `demo dev`의 차례에서 백엔드(7)만 실행하지 않습니다. 준비(빌드), 개발용 컨테이너, 스키마 변경, 첫 관리자 설정 링크, Vite는 그대로 합니다(`--skip-build`, `--setup-link`, `--web-port`도 같습니다).
- IDE의 앱 포트는 `--app-port`(기본 8080)입니다. 그 포트를 여는 것은 IDE라 이 명령은 소켓을 열지 않습니다. 비어 있으면 PC 전체 예약(잠금 파일)만 해 두어 개발용 컨테이너가 같은 포트를 사용하지 않게 하고, 이미 열려 있으면 알리기만 합니다. Vite는 `http://127.0.0.1:<앱 포트>`로 API를 넘깁니다. 앱이 처음 응답하면 "백엔드가 응답합니다"를 한 번 알립니다.
- IDE에 줄 환경 변수는 시작할 때마다 `build/run-dev/ide.env`(권한 600, git 제외)에 기록합니다. 접속 정보 파일의 앱이 사용하는 값, 아래 "개발용 컨테이너 위에 데모 앱 띄우기"의 넷, 그리고 `demo dev`가 백엔드에 인자로 지정하는 값(`server.address=127.0.0.1`, `server.port`, `kasl.site.base-url`, `kasl.auth.additional-origin`)을 담은 `SPRING_APPLICATION_JSON` 한 줄입니다. 도구만 사용하는 값(`KASL_DEV_*`)은 포함하지 않습니다. 비밀번호가 포함되어 있어 내용은 화면에 찍지 않고 경로만 알립니다. `demo reset`이 삭제합니다.
- VS Code(Java 확장)는 `launch.json`에 `"envFile": "${workspaceFolder}/build/run-dev/ide.env"`를 둡니다. STS(이클립스)는 실행 구성의 Environment 탭에 옮겨 입력하고 `--web-port`로 화면 포트를 고정합니다. 비밀번호가 들어가므로 실행 구성을 저장소에 추가하지 않습니다(`.vscode/launch.json`, 공유 `.launch` 파일).
- 주 클래스는 `org.example.demo.DemoApplication`(모듈 `:demo-site`, `examples/demo-site/backend`)입니다. 프로그램 인자에 `--kasl.frontend.manifest=file:<작업 트리의 절대 경로>/examples/demo-site/frontend/dist/kasl-manifest.json`을 지정합니다. IDE의 클래스패스에 프론트 산출물이 없기 때문입니다(jar만 `kasl-frontend/`에 포함합니다). 주지 않아도 개발 환경에서는 뜨지만, 스크립트 없는 최소 HTML 템플릿을 내주므로 백엔드 주소로 연 화면이 움직이지 않습니다(서버 본문·메타·초기 데이터만 표시됩니다). 프론트를 다시 빌드하면 앱도 다시 실행합니다.
- 화면 포트가 지난번 `ide.env`와 달라지면 "화면 주소가 변경되었습니다"를 알립니다. 그때는 IDE의 앱을 다시 시작합니다. 스키마 변경 파일을 수정했으면 Ctrl+C 뒤 다시 실행해 migrate를 실행합니다.
- `demo start`로 앱이 떠 있으면 거부합니다. IDE의 앱은 종료하지 않습니다.

## 개발용 컨테이너: `./kasl-repo demo start --no-app`

```
./kasl-repo demo start --no-app           # PostgreSQL 18, imgproxy, 이메일 수신(mailpit)
./kasl-repo demo status                   # 실행 중인 컨테이너와 포트, 접속 정보 파일의 경로
./kasl-repo demo stop                     # 컨테이너를 중지한다(DB 볼륨은 남는다)
./kasl-repo demo reset                    # stop 뒤에. DB 볼륨과 상태 파일까지 지운다
```

- kasl-devtools의 사이트용 `start --no-app`과 같은 코드를 사이트 코드 `demo`로 호출합니다(Windows는 `.\kasl-repo.cmd demo start --no-app`). `podman`이 없으면 "도구가 없습니다"로 중단됩니다.
- 포트는 고정하지 않습니다. DB는 15432, imgproxy는 18080, 이메일 수신은 11025(SMTP)와 18025(화면)부터 빈 포트를 선택해 `build/dev-services/demo.env`에 기록합니다.
- 컨테이너 이름은 `demo-<id>-dev-db`, `demo-<id>-dev-imaging`, `demo-<id>-dev-mail`, 볼륨은 `demo-<id>-dev-db-data`입니다. `<id>`는 작업 트리 루트 경로의 해시 8글자라 작업 트리마다 다르고(다른 작업 트리와 함께 실행해도 겹치지 않습니다) 같은 작업 트리에서는 항상 같습니다. 이름은 `status`가 표시합니다. 이 명령은 자기가 만든 것만 삭제합니다. `podman system prune` 같은 전체 정리 명령은 사용하지 않습니다.
- 이미지는 `kasl-devtools`의 개발 이미지 목록(`kasl/dev-images.env`)의 것을 다이제스트로 고정해 사용합니다. DB·imaging은 권장 인프라의 운영 목록(`infra/server/deploy/images.env`)과 같은 값입니다(`DevImagesTest`).
- DB 비밀번호는 실행할 때 무작위로 만들어 상태 파일(권한 600, git 제외)에만 둡니다. 역할과 스키마는 `backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql`로 한 번만 만듭니다.
- 업로드 검사기(clamd)는 실행하지 않습니다. 개발 환경의 앱은 테스트용 검사기를 사용합니다.
- 이메일 수신(mailpit)은 앱이 SMTP로 보낸 이메일을 받아 화면으로 보여 주고 외부로 내보내지 않습니다. 받은 이메일은 `demo status`의 "이메일 보기" 주소에서 확인합니다. 컨테이너의 메모리에만 있어 `demo stop`으로 중지하면 사라집니다.

- 앱은 실행하지 않습니다. 데모 화면만 확인할 것이면 `--no-app` 없이 `./kasl-repo demo start`를 사용합니다(같은 컨테이너 위에 앱까지 실행합니다).

### 개발용 컨테이너 위에 데모 앱 띄우기

명령줄에서 직접 데모 앱을 실행할 때의 차례입니다(IDE에서 실행할 때는 위 `demo dev --no-app`이 값을 모아 `build/run-dev/ide.env`에 기록합니다). `./kasl-repo demo start`가 하는 일(아래 절)을 직접 하는 것과 같고, 데이터가 `demo stop` 뒤에도 남습니다.

접속 정보 파일 `build/dev-services/demo.env`(권한 600, git 제외)는 앱에 그대로 줄 수 있는 환경 변수입니다(`StateFile`). 비밀번호가 들어 있으므로 내용을 대화·이슈·로그에 붙여 넣지 않습니다.

| 이름 | 값 |
| --- | --- |
| `KASL_ENVIRONMENT` | `development` |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | DB 접속(DB `demo`, 스키마 `site`, 앱 역할 `app`) |
| `KASL_MIGRATE_PASSWORD` | 스키마 변경 역할(`migrator`)의 비밀번호. `--kasl.mode=migrate`가 사용합니다 |
| `KASL_IMAGING_BASEURL`, `KASL_IMAGING_SOURCEPORT`, `KASL_IMAGING_SOURCEBASEURL` | imgproxy의 주소, 앱이 imgproxy에 원본을 주려고 여는 포트와 그 주소 |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` | 앱이 이메일을 보낼 SMTP 주소(이메일 수신 mailpit). 개발 환경의 앱도 운영과 같이 SMTP로만 보내므로 없으면 시작하지 않습니다 |
| `KASL_DEV_MAIL_UI` | 받은 이메일을 확인하는 화면 주소(mailpit). 도구와 사람이 사용하는 값이고 앱은 사용하지 않습니다 |
| `KASL_DEV_DB_PORT`, `KASL_DEV_DB_SUPERUSER_PASSWORD` | 도구가 사용하는 값. 앱은 사용하지 않습니다 |

앱은 Spring Boot의 환경 변수 이름 규칙으로 받습니다(`SPRING_DATASOURCE_URL` → `spring.datasource.url`, `KASL_IMAGING_BASEURL` → `kasl.imaging.base-url`). 이 파일에 없어 따로 주어야 하는 값은 넷입니다(`./kasl-repo demo start`도 같은 값을 추가합니다).

| 이름 | 값 |
| --- | --- |
| `KASL_SITE_CODE` | `demo`(개발용 컨테이너의 사이트 코드) |
| `KASL_FILES_DIR` | 업로드 폴더(예: `<작업 트리>/build/dev-uploads`). `demo reset`이 삭제합니다 |
| `KASL_ADMIN_PATH` | 관리자 화면의 주소(예: `/kasl-admin`). 없으면 앱이 시작하지 않습니다 |
| `KASL_ADMIN_BOOTSTRAPUSERNAME` | 첫 관리자의 아이디(예: `dev-owner`). 영문 소문자·숫자·`.`·`_`·`-`의 3~32자(첫 글자는 영문 소문자나 숫자)이고 `admin` 같은 흔한 이름이면 앱이 시작하지 않습니다 |

명령줄에서는 이렇게 실행합니다(리눅스·macOS, 저장소 루트에서. `frontend/node_modules`가 없으면 `./kasl-repo build frontend`로 프론트 의존성을 먼저 설치해 둡니다).

```
./kasl-repo demo start --no-app
node frontend/scripts/link-demo-site.js                     # 데모 프론트가 frontend/node_modules를 쓰게
npm --prefix frontend run build -w @isaacwell/kasl           # 코어 프론트
npm --prefix examples/demo-site/frontend run build          # 데모 프론트(examples/demo-site/frontend/dist)
./gradlew :demo-site:bootDevJar                              # dist를 넣은 개발용 실행 jar
set -a; . build/dev-services/demo.env; set +a
export KASL_SITE_CODE=demo KASL_FILES_DIR="$PWD/build/dev-uploads" KASL_ADMIN_PATH=/kasl-admin KASL_ADMIN_BOOTSTRAPUSERNAME=dev-owner
JAR=examples/demo-site/backend/build/dev-libs/demo-site-$(sed -n 's/^version=//p' gradle.properties).jar
java -jar $JAR --kasl.mode=migrate                           # 스키마 만들기(앱은 시작할 때 스키마를 바꾸지 않는다)
ss -ltn                                                      # 8080이 비어 있는지
java -jar $JAR --server.port=8080 --server.address=127.0.0.1 --kasl.site.base-url=http://localhost:8080
```

- jar 이름의 버전은 저장소의 `version`(루트 `gradle.properties`)입니다. 데모의 `bootDevJar`는 프론트를 빌드하지 않고 이미 만든 `dist/`를 넣기만 하므로 프론트 빌드가 먼저입니다.
- 주소는 `http://localhost:<포트>`로 둡니다(패스키의 RP ID가 `localhost`이고, 개발 환경의 http 예외도 localhost뿐입니다). 포트를 변경하면 `--kasl.site.base-url`도 맞춥니다.
- 공개 화면은 `http://localhost:8080/`, 관리자 화면은 `http://localhost:8080/kasl-admin`(위 `KASL_ADMIN_PATH`)입니다.
- 스키마 변경 파일이 늘었으면 앱을 실행하기 전에 `--kasl.mode=migrate`를 다시 실행합니다.
- 만 14세 미만 가입의 테스트용 본인인증(`--demo.member.test-identity=true`)은 `./kasl-repo test e2e demo`만 지정합니다. 주지 않으면 시작 로그에 그 경고가 남고 만 14세 미만 가입을 받지 않습니다.

**첫 관리자 설정 링크**는 `./kasl-repo demo start`와 같은 서버 명령(`--kasl.ops=issue-reset-link`)으로 받습니다. 앱이 한 번 뜬 뒤(관리자가 없으면 앱이 `KASL_ADMIN_BOOTSTRAPUSERNAME` 계정을 설정 대기로 만듭니다), 같은 환경 변수로 실행합니다. 표준 출력에 기록 줄과 링크가 섞여 표시되므로 링크 줄만 파일로 옮깁니다(링크는 비밀번호와 같아 화면에 찍지 않습니다).

```
(umask 077; java -jar $JAR --kasl.ops=issue-reset-link --kasl.site.base-url=http://localhost:8080 \
  --username=dev-owner --reason="개발 PC 첫 관리자" | grep '^http://localhost:8080/' > build/dev-services/setup-link)
cat build/dev-services/setup-link
```

다 사용한 링크 파일은 삭제합니다(`demo reset`은 `build/run-dev/`만 삭제하고 이 파일은 삭제하지 않습니다). 패스키는 아래 "가상 인증기"를 권합니다.

**IDE에서 실행할 때**는 위 "IDE에서 백엔드를 실행할 때"의 `demo dev --no-app`이 값을 모아 줍니다. `demo start --no-app` 위에 IDE로 직접 실행하려면 주 클래스와 `--kasl.frontend.manifest` 인자는 그 절과 같고, 환경 변수는 이 명령이 작성하는 `build/run-dev/ide.env`에 모두 있습니다(접속 정보, 위 넷, 포트와 주소. 포트는 `--app-port`, 기본 8080). VS Code의 Java 확장은 `launch.json`의 `envFile`에 이 파일의 경로를 지정하고, STS는 실행 구성의 Environment 탭에 옮겨 입력합니다. `demo dev --no-app`과 같은 파일이라 실행 구성 하나로 둘 다 사용할 수 있습니다. 스키마 변경과 설정 링크는 같은 실행 구성의 인자만 `--kasl.mode=migrate`나 `--kasl.ops=issue-reset-link …`로 변경해 실행하거나 위의 jar로 실행합니다.

위 명령줄 차례는 리눅스에서 확인했습니다. VS Code·STS 화면에서 직접 실행해 본 것과 Windows(PowerShell)에서 환경 변수를 싣는 것은 확인하지 않았습니다.

## 데모 사이트 실행해 보기: `./kasl-repo demo start`

```
./kasl-repo demo start                      # 실행해 둔다(기본 구성)
./kasl-repo demo start --config ai-invite   # 둘째 구성(AI 켜짐, 초대 가입)으로 실행해 둔다
./kasl-repo demo start --selling            # 판매하는 사이트(상점, 주문·결제, 모의 결제)로 실행해 둔다. --config selling과 같다
./kasl-repo demo status                     # 앱 주소, 구성, 컨테이너
./kasl-repo demo restart [--config X]       # 다시 빌드하고 앱만 다시 실행한다(--skip-build면 빌드 없이, --config·--app-port가 없으면 지금 구성과 포트)
./kasl-repo demo stop                       # 앱과 컨테이너를 멈춘다(데이터는 남는다)
./kasl-repo demo reset                      # stop 뒤에. DB 볼륨·업로드한 파일·기록과 상태 파일을 지운다
```

`./kasl-repo demo start`는 다음을 차례로 합니다.

1. 준비(`--skip-build`면 건너뜁니다. 기록 `build/run-dev/start-build.log`): `frontend/node_modules`가 없거나 잠금 파일과 다르면 `npm ci`, 데모 프론트의 링크, 코어 프론트 빌드, 데모 프론트 빌드, `:demo-site:bootDevJar`. jar에 화면이 포함되어 있지 않으면 중단됩니다
2. 개발용 컨테이너(`demo start --no-app`과 같습니다)
3. `--kasl.mode=migrate`로 스키마 만들기(앱은 시작할 때 스키마를 변경하지 않습니다. 기록 `build/run-dev/start-migrate.log`)
4. 앱 실행(8080부터 빈 포트, `--app-port N`으로 정할 수 있습니다. 관리자 주소 `/admin`, 첫 관리자 `dev-owner`. 기록 `build/run-dev/start-app.log`). `/health`가 답할 때까지 기다립니다. jar는 `build/run-dev/app.jar`로 복사해 실행합니다(실행해 둔 동안 `build`·`test e2e demo`가 `build/libs`의 jar를 다시 만들어도 앱이 흔들리지 않습니다)
5. 첫 관리자의 설정 링크를 파일(`build/run-dev/setup-link`, `demo dev`와 같은 파일)로 발급합니다. 파일이 없을 때, DB를 새로 만들었을 때, `--setup-link`를 지정했을 때만 받습니다. 링크는 화면에 찍지 않고(비밀번호와 같습니다) 위치와 보는 명령만 알립니다

- `demo start`·`stop`·`restart`·`reset`은 실행되는 동안 `demo dev`와 같은 작업 트리 잠금을 잡습니다. 잡지 못하면(`demo dev`가 돌거나 다른 터미널에서 같은 명령이 실행되는 중) 1로 거부합니다. 앱은 pid가 살아 있어도 명령줄의 jar 복사본 경로와 시작 시각이 맞을 때만 자기 것으로 보고 종료합니다.
- 이미 떠 있으면 같은 구성일 때 주소만 알리고 0으로 끝납니다. 다른 구성이면 중단되고 `demo restart --config`를 알립니다. `demo dev`가 실행되는 중이면 거부합니다.
- 구성: **기본 구성**(`default`)은 데모의 기본값(AI 꺼짐, 누구나 가입)입니다. **둘째 구성**(`ai-invite`)은 같은 DB·같은 주소에서 설정으로만 활성화되는 것을 확인합니다: AI 모듈(개발용 가짜 AI 서비스. 외부로 아무것도 보내지 않습니다)과 회원의 초대 가입. 주소가 같아야 등록해 둔 패스키가 그대로 통합니다. **판매하는 구성**(`selling`, `--selling`)은 백엔드의 프로필 `selling`과 함께 데모 프론트도 `build:selling`으로 빌드해 상점과 주문·결제 화면을 추가합니다. 결제는 모의 결제라 키가 필요하지 않습니다. 화면이 달라 다른 구성으로 빌드한 jar를 `--skip-build`로 실행하면 거부합니다. 확인하는 순서는 [데모의 README](../../examples/demo-site/README.md#판매하는-사이트로-실행해-보기)에 있습니다.
- 만 14세 미만 가입의 테스트용 본인인증(`--demo.member.test-identity=true`)은 활성화하지 않습니다. 테스트에서만 활성화합니다(`E2eReal.TEST_IDENTITY_ARG`의 결정).
- 이메일은 외부로 전송되지 않습니다. 앱이 SMTP로 보낸 이메일을 개발용 컨테이너의 이메일 수신(mailpit)이 모두 받습니다. 실행할 때 "이메일 보기" 줄로 알리는 주소에서 확인합니다(`demo status`도 알립니다).
- 처음 실행한 데모에는 내용이 없습니다. 주 메뉴의 "인사말"은 관리자 화면에서 저장하면 열리고, 그 전에는 준비 중 안내가 표시됩니다. "공지사항", "보도자료", "자료실"은 글이 없는 목록으로 열립니다.

## 실제 서버 E2E: `./kasl-repo test e2e demo`

| 명령 | 하는 일 |
| --- | --- |
| `./kasl-repo test e2e demo [--project=X … \| --all-engines] [-- <playwright 인자>]` | 기본은 Chromium 하나이고 `--all-engines`면 세 엔진입니다. 엔진마다 한 벌씩 실행하고(Chromium 스택은 `build/e2e-real/`·`demoe2e-<id>-dev-*`, Firefox·WebKit 스택은 `build/e2e-real/<엔진>/`·`demoe2e-<id>-<엔진>-dev-*`) → 스택마다 기본 구성 → 점검 구성 → 둘째 구성 → 셋째 구성 → 넷째 구성을 차례로 테스트하고 → 중지합니다. 여러 스택의 테스트는 동시에 돌고, Firefox·WebKit 스택의 출력은 `build/e2e-real/<엔진>/run.log`에 받았다가 Chromium이 끝난 뒤 차례로 이어 찍습니다. 실패해도 모두 중지합니다. 브라우저는 모든 OS에서 컨테이너입니다. `--project=`(여러 번 줄 수 있습니다, `--` 앞에서만)로 선택하면 선택한 엔진과 겹치는 스택만 실행합니다(`--project=webkit`이면 WebKit 스택 하나). `--` 뒤의 Playwright 인자(파일, `--grep` 등)는 선택한 엔진 모두에 적용되고, 인자에 맞는 테스트가 없는 구성은 건너뜁니다(`--pass-with-no-tests`) |

- 구성: 기본 구성은 `e2e/real/*.spec.ts`, 둘째 구성은 `e2e/real/alt/*.spec.ts`(테스트 폴더 이름은 예전 그대로 `alt`), 셋째 구성은 `e2e/real/guarded/*.spec.ts`(가입 승인, 전달 헤더의 방문자 IP로 판정하는 IP 접근 제어, 부가통신사업자의 불법촬영물 심의 요청), 넷째 구성은 `e2e/real/selling/*.spec.ts`(물건과 디지털 콘텐츠를 판매하는 사이트, 프로필 `selling`), 점검 구성은 점검 표시 파일과 확인 링크를 만들어 `e2e/real/maintenance/*.spec.ts`를 실행합니다.
- 시작할 때 앞선 실행이 강제로 끝나 남긴 앱·컨테이너·데이터가 있으면 "앞선 실행이 남긴 … 앱과 데이터를 지웁니다"를 알리고 삭제한 뒤 빈 DB로 시작합니다. 주인 프로세스가 없는 브라우저 컨테이너도 삭제합니다.
- 반복 실행: `./kasl-repo test e2e demo -- --repeat-each=N`은 한 실행 안에서 반복하므로 DB 상태가 쌓입니다(예: 하루 AI 한도). 매번 빈 DB에서 반복하려면 `./kasl-repo test e2e demo`를 여러 번 실행합니다.
- 이미 빌드해 둔 것을 사용하려면 `KASL_E2E_SKIP_BUILD=1`을 지정합니다.
- 상태 파일은 `build/e2e-real/stack.env`, 앱 로그는 `build/e2e-real/app.log`, migrate 로그는 `build/e2e-real/migrate.log`입니다. 관리자 주소는 `/kasl-admin`, 첫 관리자는 `e2e-owner`입니다.
- 자기가 만든 컨테이너, 볼륨, `build/e2e-real/` 아래의 파일, 자기가 실행한 앱 프로세스만 정리합니다.
- 다른 작업 트리에서 함께 실행해도 됩니다: 컨테이너 이름의 `<id>`와 상태 폴더가 작업 트리마다 다릅니다. 같은 작업 트리에서 두 번 겹치면(다른 터미널, `./kasl-repo check all`) 늦게 시작한 쪽이 중단됩니다.

### 브라우저로 열기

| 화면 | 주소 | 비고 |
| --- | --- | --- |
| 공개 화면 | `status`에 표시된 `http://localhost:<포트>/` | 로그인 없이 표시됩니다 |
| 관리자 화면 | `http://localhost:<포트>/admin` | 패스키로만 로그인합니다. 첫 관리자 설정 링크는 `build/run-dev/setup-link`에 있습니다(`./kasl-repo demo start`가 끝날 때 위치를 알립니다. `cat build/run-dev/setup-link`, Windows는 `type build\run-dev\setup-link`) |

- 로그인을 건너뛰는 장치는 없습니다. 자동 테스트는 이 링크와 Playwright의 가상 인증기로 패스키를 등록합니다.
- 설정 링크를 열어 패스키를 등록하면 관리자 계정(`dev-owner`)으로 들어갈 수 있을 것입니다. Windows Hello, iCloud 키체인, 보안 키 같은 실제 기기로 등록·로그인해 본 적은 없습니다. 직접 확인할 때는 아래 "가상 인증기"를 권합니다.
- 직접 사용하던 데모(`demo start`)에서는 테스트를 실행하지 않습니다. 테스트는 `./kasl-repo test e2e demo`가 자기 빈 DB로 따로 실행합니다.

### 손으로 패스키를 쓸 때: 가상 인증기와 초기화 뒤의 예전 패스키

- **로컬 개발에서는 Chrome 개발자 도구의 WebAuthn 탭(가상 인증기)을 권합니다.** 개발자 도구의 ⋮ → 도구 더보기 → WebAuthn(또는 명령 메뉴에서 `webauthn`)을 열고 "Enable virtual authenticator environment"를 활성화한 뒤, 새 인증기를 만들 때 Protocol `ctap2`, "Supports resident keys"와 "Supports user verification"을 활성화합니다(관리자 패스키는 찾을 수 있는 패스키와 사용자 확인을 요구합니다). 그러면 패스키가 그 탭 안에만 생기고 iCloud 키체인·Google 비밀번호 관리자·Windows Hello에 남지 않습니다. 개발자 도구를 닫거나 브라우저를 다시 실행한 뒤에도 가상 인증기가 남는지는 확인하지 않았습니다. 없어졌으면 `demo start --setup-link`(앱이 떠 있으면 `demo restart --skip-build --setup-link`)로 새 설정 링크를 받아 다시 등록합니다. 안내: [Chrome DevTools "Emulate authenticators"](https://developer.chrome.com/docs/devtools/webauthn)
- **초기화하면 예전 패스키가 기기에 쌓입니다.** `./kasl-repo demo reset`과 다시 실행하기는 서버의 DB를 비우지만, 기기의 패스키 관리자(iCloud 키체인, Chrome의 Google 비밀번호 관리자, Windows Hello)에 등록한 패스키는 그대로 남습니다. 다시 등록하면 계정의 user handle이 새 무작위 값이라 같은 이름(`dev-owner`)의 패스키가 하나 더 생기고, 로그인 선택 창에 여러 개가 표시됩니다. 예전 것을 선택하면 서버가 모르는 패스키라 실패합니다. RP ID는 포트가 아니라 `localhost`라서 다른 포트·다른 작업 트리·다른 프로젝트에서 만든 `localhost` 패스키도 함께 표시됩니다.
- **그때 로그인 화면이 알립니다.** 서버가 모르는 패스키로 실패하면 로그인 화면이 "이 화면에 등록되지 않은 패스키입니다"와 **삭제하는 법 보기**(펼침)를 표시합니다. 같은 `localhost`라 회원용 패스키도 관리자 선택 창에 함께 표시됩니다(반대도 같습니다). 직접 삭제하려면 패스키가 저장된 곳에서 `localhost`를 찾아 삭제합니다: Apple 기기는 암호 앱에서 항목 → 편집 → 삭제, Chrome은 메뉴 → 비밀번호 및 자동 완성 → Google 비밀번호 관리자(`chrome://password-manager/passwords`), Windows는 설정 → 계정 → 패스키.
- **기기에 자동으로 정리하도록 알리지 않습니다.** WebAuthn Signal API는 같은 RP ID의 관리자·회원 패스키를 가르지 못해 멀쩡한 패스키를 삭제할 수 있어 사용하지 않습니다. 직접 삭제합니다.

### 백엔드 없이 화면만: 스타일 가이드

관리자 화면 부품은 가짜 API로 실행되는 스타일 가이드 화면(`frontend/packages/kasl/styleguide`)으로 볼 수 있습니다. 백엔드와 Podman은 필요 없습니다.

```
./kasl-repo styleguide dev              # 5330부터 빈 포트를 찾아 실행한다. Ctrl+C로 끝낸다
./kasl-repo styleguide dev --port 5331  # 포트를 정한다(쓰이고 있으면 실패한다)
```

끝에 주소(`http://127.0.0.1:<포트>/`)를 알립니다. 본문 에디터는 `/editor`에서 볼 수 있습니다. 작업 트리마다 하나만 실행됩니다.

## 화면 테스트

### 브라우저 컨테이너

화면 E2E의 브라우저(Chromium·Firefox·WebKit)는 OS와 관계없이 Playwright 공식 컨테이너 이미지 안에서 실행됩니다. 이 PC에 브라우저나 그 공용 라이브러리를 받지 않습니다. 이미지(약 3GB)는 처음 실행할 때 스스로 받고, 미리 받으려면 `./kasl-repo pull images browsers`를 사용합니다(검사 도구·개발용 서비스 이미지까지 모두는 `./kasl-repo pull images`).

- 나눔: 컨테이너는 `playwright run-server`만 실행합니다. Playwright 테스트 러너(테스트 코드), Vite 개발·미리보기 서버, 앱은 이 PC에서 실행됩니다. 테스트 러너는 `PW_TEST_CONNECT_WS_ENDPOINT`로 컨테이너의 브라우저에 붙으므로 Playwright 설정을 변경하지 않습니다.
- 네트워크: `PW_TEST_CONNECT_EXPOSE_NETWORK=<loopback>`이라 브라우저가 여는 `localhost`·`127.0.0.1` 연결은 Playwright가 테스트 러너로 넘겨 이 PC에서 엽니다. 주소가 그대로 localhost라 패스키(가상 인증기)가 통하고, macOS·Windows의 podman machine에서도 같습니다.
- 컨테이너는 이 PC의 `node_modules`를 사용하지 않고 `frontend/node_modules/playwright-core`(의존성 없는 JS) 하나만 읽기 전용으로 연결합니다. 그래서 macOS·Windows에서 설치한 네이티브 부품(rolldown 등)과 부딪치지 않습니다.
- 이미지는 kasl-devtools의 `kasl/dev-images.env`(`IMAGE_BROWSERS`)에 다이제스트로 고정했습니다. 설치된 `@playwright/test`와 버전이 다르면 시작하기 전에 중단됩니다. Playwright를 올릴 때 이미지의 태그와 다이제스트를 함께 변경합니다(`DevImagesTest`가 어긋남을 잡습니다).
- 이미지를 받지 못하면 건너뛰지 않고 실패합니다.
- WebKit은 CPU 렌더링을 사용합니다(컨테이너의 `WEBKIT_SKIA_ENABLE_CPU_RENDERING=1`). GPU가 없는 컨테이너에서 기본 경로(소프트웨어 OpenGL 위의 GPU 렌더링)는 CPU를 세 배쯤 사용합니다. 컨테이너가 뜬 뒤 이미지의 WebKit이 이 이름을 아는지 확인하고 모르면 중단됩니다.
- run-server는 Playwright 설정의 `launchOptions.env`를 항상 버리고, `firefoxUserPrefs`·`args`는 `--unsafe`일 때만 넘깁니다. 컨테이너는 `--unsafe`로 뜨므로 Firefox 설정은 닿습니다. 브라우저에 줄 환경 변수는 `BrowserContainer`의 `podman run --env`에 둡니다.
- Playwright를 올릴 때 확인할 것(WebKit CPU 렌더링): 새 이미지로 `frontend/packages/kasl`의 spec 4개(`access-rules account trash accessibility-mark`, `--project=webkit --workers=2`)를 혼자 실행해 브라우저 컨테이너의 CPU 시간(cgroup `cpu.stat`의 `usage_usec`)을 잽니다. 1.65.1에서 약 203초, 1.66.0에서 약 236초(유지보수자의 개발 VM, CPU 12, aarch64. 1.66.0은 다른 작업의 브라우저 컨테이너가 함께 실행될 때 잰 값)이고 CPU 렌더링을 비활성화한 값은 약 590초입니다. 크게 늘었으면 WebKit이 변수 이름이나 렌더링 경로를 변경한 것이니 `BrowserContainer`의 `WEBKIT_CPU_RENDERING_ENV`를 새 버전에 맞춥니다.
- 컨테이너 이름은 `kasl-dev-browsers-<pid>-<순번>`이고 명령이 끝나면 삭제합니다. 명령이 강제로 끝나(kill -9, 터미널 닫기, IDE 강제 중지) 남은 것은 다음에 브라우저 컨테이너를 실행할 때와 `./kasl-repo demo reset`(사이트는 `./kasl reset`)이 삭제합니다. 이름의 pid(이 PC의 프로세스)가 없거나 컨테이너보다 늦게 시작한 프로세스(pid 재사용)인 것만 삭제하고 한 줄씩 알립니다.
- 전에 받아 둔 Playwright 브라우저는 화면 E2E에 사용하지 않습니다. 삭제하려면(선택) `frontend/`에서 `npx playwright uninstall --all`. 운영자 설명서 PDF(`./kasl-repo build manual operator`)도 컨테이너의 브라우저(한글 글꼴을 추가한 파생 이미지)를 사용합니다.

출처: [Playwright: Docker(원격 연결)](https://playwright.dev/docs/docker), [Playwright: Browsers](https://playwright.dev/docs/browsers)

### 화면 E2E (가짜 API): `./kasl-repo test ui core|demo`

```
./kasl-repo test ui core                                         # 코어 화면, Chromium 하나(출력을 그대로 보여 준다)
./kasl-repo test ui core --all-engines                           # 코어 화면, 세 엔진을 엔진마다 따로 함께
./kasl-repo test ui core --project=webkit                        # 코어 화면의 WebKit 하나
./kasl-repo test ui demo                                         # 데모, Chromium 하나(관리자·공개 화면)
./kasl-repo test ui demo --project=webkit --project=public-webkit
./kasl-repo pull images browsers                                 # 브라우저 이미지를 미리 받는다
./kasl-repo test e2e demo --project=webkit                       # 실제 서버 E2E를 WebKit 스택 하나로
```

- 묶음(`core`, `demo`)은 꼭 선택합니다. `./kasl-repo test ui`만 치면 아무것도 실행되지 않고 하위 명령 목록을 찍습니다(종료 코드 2). 코어와 데모를 모두 확인하려면 둘을 따로 실행하거나 `./kasl-repo check all --only ui`를 사용합니다(기본은 Chromium, `--all-engines`면 세 엔진).
- 확인하는 것: 화면별 스모크, 키보드만으로 하는 흐름, axe 접근성 검사(밝은·어두운 테마), 화면 구조 스냅샷, 공개 화면의 화면 밀림과 누르는 크기.
- 프로젝트(`--project=`)를 주지 않으면 Chromium 하나로 바로 돌고 출력을 그대로 표시합니다. `--all-engines`를 지정하면 세 엔진을 엔진마다 자기 브라우저 컨테이너로 예산이 허락하는 만큼 함께 실행합니다. 화면에는 일꾼 표, 작업의 시작·끝 줄, 요약이 표시되고 출력은 `build/e2e-container/ui-<묶음>-<엔진>.log`에 남습니다(실패하면 마지막 15줄을 표시합니다). 엔진 하나의 프로젝트만 주면 바로 돌고 출력을 그대로 표시합니다. 그 밖의 인자는 그대로 Playwright에 넘깁니다(여러 엔진이면 엔진마다).
- 포트: 화면 서버 포트는 비어 있는 것을 스스로 선택합니다. 정하려면 코어 `KASL_E2E_PORT`, 데모 관리자 `KASL_DEMO_E2E_PORT`, 데모 공개 `KASL_DEMO_PUBLIC_E2E_PORT`.
- 명령이 브라우저를 실행하기 전에 코어·데모 프론트를 빌드합니다(`KASL_E2E_SKIP_BUILD=1`이면 건너뜁니다). 코어 화면은 스타일 가이드의 개발 모드 번들을 미리보기 서버로 내주며, 번들은 실행마다 새로 만듭니다. `KASL_E2E_SKIP_BUILD=1`이면 core는 준비된 번들(`npm run e2e:bundle -w @isaacwell/kasl`)을 사용하고, 그것이 없거나 지금 소스로 만든 것이 아니면 실패합니다. `./kasl-repo check all` 도중 같은 checkout의 소스를 고쳤다면 이 실패가 나니 다시 실행하거나 `npm run e2e:bundle -w @isaacwell/kasl`로 번들을 새로 만듭니다. `frontend/node_modules`가 없으면 먼저 설치합니다.
- 결과(trace)는 `build/e2e-container/<묶음>-<엔진>/`에 남습니다.
- 브라우저 일꾼 수: 엔진 하나면 CPU·메모리로 정해(2~4) 첫 줄 `== 브라우저 일꾼 N (…)`에 이유와 함께 알립니다. 여러 엔진이면 시작 전에 함께 실행되는 몫으로 정해 표로 찍고 엔진마다 `--workers=N`으로 넘깁니다. 전체 검사도 대기열을 시작하기 전에 전체 예산으로 정한 일꾼 수를 `--workers=N`으로 넘깁니다. 정하려면 `--workers=N`을 지정합니다.
- 한글 입력기 테스트와 시스템 클립보드 테스트 일부는 Chromium에서만 돌고 Firefox에서는 건너뜁니다.
- 실패한 테스트를 다시 실행해 통과시키지 않습니다(재시도 0회).
- `frontend/`의 `npm run e2e`는 이 PC에 받은 브라우저로 바로 실행되는 길이라 검사에는 사용하지 않습니다.
- 컨테이너 도구는 `KASL_CONTAINER`(기본 `podman`)로 변경할 수 있지만 podman 밖의 도구로는 확인하지 않았습니다.

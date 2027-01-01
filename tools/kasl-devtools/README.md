# kasl-devtools — 개발용 명령의 Java 도구

개발자 PC와 운영자 PC의 개발용 명령은 Java 도구라 리눅스·macOS·Windows에서 같게 실행됩니다. 운영 서버에서 실행되는 스크립트(`infra/server/host`, `container`, `server`, `tools`, `lib/common.sh`, `restore`)만 bash입니다.

모든 명령은 실행 스크립트 하나로 실행합니다. KASL 저장소에서는 `kasl-repo`, 사이트 프로젝트에서는 `kasl`입니다.

```
./kasl-repo <명령> [인자…]       # KASL 저장소: 리눅스·macOS, Git Bash, PowerShell(.\kasl-repo.cmd)
kasl-repo <명령> [인자…]         # KASL 저장소: Windows 명령 프롬프트(kasl-repo.cmd)
./kasl-repo help [명령]          # 명령 그룹별 목록과 명령의 사용법
./kasl-repo --list               # 한 줄에 경로 하나(스크립트와 검사용)
./kasl <명령> [인자…]            # 사이트 프로젝트(아래 "사이트 프로젝트와 운영자 PC")
```

명령은 동사로 시작하는 1~3 단어의 경로입니다(`build`, `test unit`, `check deploy`, `demo start`, `ops push secrets`, `sbom find` …). 실행 스크립트는 KASL 저장소 루트의 `kasl-repo`·`kasl-repo.cmd`, 사이트 프로젝트 루트의 `kasl`·`kasl.cmd`이고, 같은 일은 같은 경로로 실행합니다. 검사의 자기 검사(일부러 깨뜨린 입력에 실패하는지)는 각 명령의 JUnit 테스트(`./gradlew build`)가 하고, 저장소의 설정 파일을 테스트하는 것(`check leaks`의 gitleaks 설정이 심은 가짜 값을 잡는지, `check schema-sql`의 squawk 설정이 규칙을 활성화해 두었는지)은 검사 단계가 훑기 전에 스스로 확인합니다.

## 모듈 구성

| 모듈 | 폴더 | 내보내기 | 담는 것 |
| --- | --- | --- | --- |
| `:kasl-devtools` | `tools/kasl-devtools` | 다른 KASL 모듈처럼 내보냅니다(같은 버전) | 프레임워크: 공통 부품(`core`), 사이트 개발 명령(`site`), 릴리스·이미지·정적 분석(`release`) |
| `:kasl-infra-tools` | `infra/kasl-infra-tools` | 같은 버전으로 내보냅니다. 사이트는 `kaslInfra=recommended`일 때만 받습니다 | 권장 인프라: 운영자 PC 명령(`ops deploy`, `ops push secrets`, `ops install server-tools`, `ops add server`, 사이트의 `ops check site-conf`), 릴리스의 pgaudit DB 이미지. [README](../../infra/kasl-infra-tools/README.md) |
| `:kasl-new-site` | `tools/kasl-new-site` | 다른 KASL 모듈처럼 내보냅니다(같은 버전). 실행 의존성이 없는 실행 jar | 새 사이트 생성기: 생성 핵심(`SiteRequest` → 파일 목록), 질문과 검증(`SiteQuestions`), `.tmpl` 렌더러, 템플릿 원본(`src/main/site-template`, jar 안 `kasl/new-site/template.zip`), KASL이 관리하는 파일(`ManagedFiles`, KASL 문서의 사본 `ManagedDocs`: `docs/recipes`·`docs/site-guide` → `.claude/kasl/docs/`), 비밀 값 채우기(`SiteInit`). kasl-devtools가 기댑니다 |
| `:kasl-repo-tools` | `tools/kasl-repo-tools` | 내보내지 않습니다 | KASL 저장소의 검사(`check …`), 잠금 파일 갱신(`update dependency-locks`), 개발 환경 점검(`doctor`), `new site`(질문 뒤 쓰기 전에 `build packages`와 같은 준비), `build packages`(새 사이트가 사용할 `build/repo`·`build/npm`), `build public-tree`(공개 저장소에 올릴 트리를 지금 커밋에서 꺼내고 금지 단어·자리 표시·`NOTICE`를 확인, `repotools.publictree`. 그 트리의 전체 검사는 `check all --public-tree`), `styleguide dev`(스타일 가이드를 가짜 API로), `release freeze`, `release npm-plan`(릴리스 워크플로가 npm 배포 방식을 정할 때 호출합니다, `repotools.npmplan`), `test ui`, `test e2e demo`, `build manual operator`, KASL 저장소의 `build`·`test unit`·`format`·`demo start [--no-app]`·`demo stop`·`demo status`·`demo restart`·`demo reset`·`demo dev [--no-app]`(`repotools.demo`, 데모의 값(준비 단계, 구성 `default`·`ai-invite`)만 주고 하는 일은 kasl-devtools `site.rundev`의 `DevApp`·`RunDev`) |
| `:kasl-infra-server` | `infra/kasl-infra-server` | 서버 도구 번들(`tar.gz`)만 같은 버전으로 내보냅니다 | 코드 없음. `kasl-repo-tools`의 `build server-tools`로 번들을 만듭니다 |

KASL 저장소의 실행 스크립트 `kasl-repo`는 `:kasl-repo-tools:installDist`를 실행합니다. 이 설치본에 kasl-devtools와 kasl-infra-tools가 함께 포함되어 있어 KASL 저장소에서는 모든 명령을 사용할 수 있습니다(`--list`에 권장 인프라의 명령도 표시됩니다).

명령은 명령 제공자(`core.CommandProvider`)로 등록하고 진입점(`KaslDevtools`)이 `ServiceLoader`로 클래스패스의 제공자를 모두 찾습니다. 제공자의 차례는 `order()`(프레임워크 `FrameworkCommands` 0, 권장 인프라 `InfraCommands` 100)이고, 등록 키는 (경로, 작업 트리 종류)이고 겹치면 진입점이 시작하지 않습니다(`Dispatcher`). 디스패처는 지금 작업 트리의 종류(`Workspace`: KASL 저장소, 사이트 프로젝트)에 맞는 명령만 사용합니다. KASL 저장소의 명령(`RepoCommands`, 종류 KASL)은 그 뒤에 이어 붙입니다: 사이트의 `pull images`(종류 SITE)와 저장소의 같은 경로(종류 KASL)는 바꿔치기 없이 함께 등록됩니다. 프레임워크는 권장 인프라의 명령을 이름으로도 호출하지 않습니다: 경계는 `kasl-repo-tools`의 `InfraBoundaryTest`(빌드 파일·코드·jar에 `kasl-infra-tools`, `kasl-infra-server`, `dev.isaacwell.kasl.infra`, `/opt/kasl`이 없는지, 허용 목록과 이유), 이 모듈의 `ArchitectureTest`, 플러그인 TestKit(`kaslInfra` 넷)이 지킵니다.

패키지와 기대는 방향(ArchUnit `ArchitectureTest`가 지킵니다):

```
dev.isaacwell.kasl.devtools                KaslDevtools: ServiceLoader로 명령 제공자를 모으는 진입점, FrameworkCommands(site + release), 사이트의 check all(SiteCheckAll: site의 build와 release의 검사를 잇는다)
dev.isaacwell.kasl.devtools.core           공통 부품, CommandProvider. site·release에 기대지 않는다
dev.isaacwell.kasl.devtools.site.<명령>     사이트 프로젝트의 개발자 명령. core에만 기댄다 (예: site.services)
dev.isaacwell.kasl.devtools.release        release·build image·check image·check leaks·check code와 확장점 ReleaseExtension. core에만 기댄다
dev.isaacwell.kasl.infra.<명령>             (kasl-infra-tools) 권장 인프라의 운영자 PC 명령과 dbimage. devtools의 core·release에만 기댄다
dev.isaacwell.kasl.repotools               KaslDev: 클래스패스의 모든 명령 + RepoCommands. KASL 저장소의 진입점
dev.isaacwell.kasl.repotools.<명령>         KASL 저장소의 검사 (예: repotools.checkall)
```

어느 모듈에 둘지: 모든 사이트에서 실행되는 것은 kasl-devtools(`site`, `release`), 권장 인프라(서버 구성의 참고 구현, 배포 템플릿 `deploy/`, 서버 도구)에 기대는 것은 kasl-infra-tools, KASL 저장소에서만 뜻이 있는 것은 kasl-repo-tools입니다. kasl-devtools는 사이트의 배포 템플릿(`deploy/`)을 읽지 않습니다: 사이트 코드는 `application.yaml`의 `kasl.site.code`(`core.SiteCode`), 개발 이미지는 이 모듈의 리소스 `kasl/dev-images.env`(`core.DevImages`, `KASL_DEV_IMAGES_ENV`로 변경합니다), 사이트 프로젝트인지는 KASL 저장소가 아니면서 `settings.gradle.kts`와 `backend/src/main/resources/application.yaml`이 있는지로 압니다(`Workspace`. 관리 파일인 실행 스크립트 `kasl`로는 알아보지 않습니다: 그 파일이 없을 때 `upgrade`가 되살려야 합니다). KASL 저장소만의 기본값을 갖는 명령은 kasl-repo-tools에 두고 kasl-devtools의 코드를 호출합니다(예: KASL 저장소의 `demo start --no-app`은 `site.services`를 KASL 기본값으로 호출합니다).

모든 패키지에 `package-info.java`로 `@NullMarked`를 둡니다. 규칙(Spotless, Error Prone, NullAway, JUnit)은 다른 모듈과 같습니다(`dev.isaacwell.kasl.base`).

## 실행

| OS | 실행 | 필요한 것 |
| --- | --- | --- |
| 리눅스 | `./kasl-repo <명령>` | JDK 25, 루트 없는 Podman |
| macOS | `./kasl-repo <명령>` | JDK 25, Podman(podman machine) |
| Windows | `.\kasl-repo.cmd <명령>`(PowerShell), `kasl-repo <명령>`(명령 프롬프트) | JDK 25, Podman(podman machine. 머신은 WSL2 또는 Hyper-V 위에서 실행됩니다. 저장소는 Windows 쪽에 둡니다) |

- 실행 스크립트는 `gradlew --quiet :kasl-repo-tools:installDist`(최신이면 1초 안에 끝납니다) 뒤에 설치된 시작 스크립트(`tools/kasl-repo-tools/build/install/kasl-dev/bin/kasl-dev`, Windows는 `kasl-dev.bat`)를 호출합니다. 성공하면 Gradle은 아무것도 찍지 않습니다.
- 실행 스크립트는 `KASL_DEV_ROOT`(저장소 루트)와 `KASL_DEV_LAUNCHED`(같은 값)를 줍니다. 하위 명령이 다시 실행 스크립트를 호출하면(`check all` → `test e2e demo`) `KASL_DEV_LAUNCHED`를 확인하고 설치를 건너뜁니다: 실행 중인 jar를 덮어쓰지 않고 Gradle을 한 번만 호출합니다. `check all`처럼 `KASL_*` 환경 변수를 삭제하는 명령은 이 둘을 남깁니다. `test e2e demo`는 개발용 컨테이너를 실행 스크립트로 다시 호출하지 않고 같은 프로세스에서 사이트 코드 `demoe2e`, 상태 폴더 `build/e2e-real`로 호출합니다(`DevServicesCommand`). 그래서 `./kasl-repo demo start`·`demo dev`가 사용하는 컨테이너(`demo-<id>-dev-*`)와 따로이고, `test e2e demo` 앞에 `demo start`를 실행할 필요가 없습니다. 시작할 때 앞선 실행이 남긴 앱·컨테이너·데이터는 알리고 삭제합니다(`docs/dev-setup/build-and-run.md` "데모 사이트와 개발용 컨테이너: 명령 선택").
- 실행 스크립트는 Node의 컴파일 캐시와 Playwright의 변환 캐시를 `build/` 아래로 줍니다(`NODE_COMPILE_CACHE`, `PLAYWRIGHT_TRANSFORM_CACHE_DIR`, 이미 정했으면 그대로). 하위 프로세스가 물려받으므로 node·npm을 실행하는 곳마다 따로 주지 않습니다. `./gradlew`를 바로 실행할 때는 공통 Gradle 플러그인이 같은 값을 지정합니다.
- JVM 옵션은 짧게 돌고 끝나는 명령에 맞췄습니다(`-XX:+UseSerialGC -XX:TieredStopAtLevel=1`). 변경하려면 `JAVA_OPTS` 또는 `KASL_DEV_OPTS`를 지정합니다(시작 스크립트가 읽습니다).
- 첫 단어가 `check`이면 실행 스크립트가 새로 시작한 Gradle 데몬은 1분 쉬면 끝납니다(검사 단계는 Gradle을 데몬 없이 호출합니다).
- 실행 스크립트의 마지막 줄은 한 줄로 둡니다(`exec …`, `call … & call exit /b %%ERRORLEVEL%%`). 셸과 `cmd.exe`는 실행하면서 파일을 읽으므로, 실행 중에 파일이 변경되어도(사이트의 `upgrade`가 관리 파일인 실행 스크립트를 덮어씁니다) 남은 줄이 깨지지 않습니다. 종료 코드는 숫자로 넘깁니다: 인자 없는 `exit /b`는 `ERRORLEVEL`만 남기고, `cmd /c`로 불릴 때(PowerShell의 `.\kasl-repo.cmd`, Git Bash의 `./kasl-repo.cmd`) 프로세스의 종료 코드는 0이 됩니다(Windows에서 확인했습니다). 같은 줄의 `%ERRORLEVEL%`은 줄을 읽을 때 펼쳐지므로 `call`로 실행할 때 다시 펼칩니다. 이 모양은 `LauncherScriptsTest`(kasl-repo-tools)가 지킵니다.
- Windows의 `kasl-repo.cmd`와 사이트의 `kasl.cmd`는 ASCII로만 작성합니다. `cmd.exe`는 배치 파일을 콘솔 코드 페이지로 읽어서 한글 주석이 다음 줄을 깨뜨릴 수 있습니다. 출력의 한글은 Java가 콘솔 코드 페이지에 맞춰 찍습니다.
- IDE에서 실행하려면 `dev.isaacwell.kasl.repotools.KaslDev`를 실행하고 작업 폴더를 저장소 루트로 둡니다(또는 환경 변수 `KASL_DEV_ROOT`).

### 사이트 프로젝트와 운영자 PC

템플릿으로 만든 사이트에는 얇은 실행 스크립트만 루트에 있습니다.

```
./kasl <명령> [인자…]       # 리눅스·macOS (sh, 실행 비트)
kasl <명령> [인자…]         # Windows (kasl.cmd: ASCII, CRLF. PowerShell은 .\kasl.cmd)
```

- 두 실행 스크립트는 관리 파일(`ManagedFiles`, 첫 줄 표시 없음)입니다. KASL 버전을 업그레이드하면 `./kasl upgrade`가 덮어쓰고 실행 비트를 맞추며, `./kasl upgrade --check`(Gradle `checkKaslManagedFiles`)는 내용이 다르거나 POSIX 파일 시스템에서 실행 비트가 누락되었으면 실패합니다. 덮어쓰기는 같은 폴더의 임시 파일에 기록하고 원자적으로 교체합니다(`SiteSync`).
- **실행 스크립트와 플러그인 사이의 계약**: Gradle 작업 이름 `installKaslDev`, 설치 자리 `build/kasl-dev/`, 시작 스크립트 이름 `kasl-dev`(`bin/kasl-dev`, `bin/kasl-dev.bat`, 플러그인의 `kaslDevStartScripts`의 `applicationName`)는 변경하지 않습니다. 실행 스크립트가 관리 파일이라 버전을 업그레이드하는 순간에는 옛 실행 스크립트가 새 도구를 한 번 실행하기 때문입니다. 환경 변수 `KASL_DEV_ROOT`, `KASL_DEV_LAUNCHED`도 같습니다.

- 실행 스크립트는 `gradlew --quiet :backend:installKaslDev`를 실행한 뒤 `build/kasl-dev/bin/kasl-dev`(Windows는 `kasl-dev.bat`)를 실행합니다. `installKaslDev`는 사이트 플러그인(`dev.isaacwell.kasl`)의 작업으로, `dev.isaacwell.kasl:kasl-devtools:<kaslVersion>`과 그 실행 의존성을 `build/kasl-dev/lib/`에 두고 시작 스크립트(진입점 `KaslDevtools`)를 `bin/`에 만듭니다. 이 설정(`kaslDevtools`, `kaslServerTools`)은 사이트의 잠금 파일에 추가하지 않습니다(버전은 kaslVersion, 그 아래는 내보낸 POM이 고정합니다).
- **`kaslCi`**: 사이트의 `gradle.properties`에 `kaslCi=github|forgejo|none`을 꼭 지정합니다(생성기가 지정합니다). KASL이 관리하는 파일 가운데 CI 워크플로는 이 값이 선택한 곳의 파일만이고(`kasl-new-site`의 `SiteCi`), `upgrade`가 선택하지 않은 곳의 KASL CI 파일(첫 줄에 표시가 있는 것)을 삭제합니다. 없거나 모르는 값이면 `upgrade`·`upgrade --check`(빌드의 `checkKaslManagedFiles`)가 세 값을 안내하며 종료 코드 2로 중단됩니다(`core.SiteCiSetting`). `none`이면 `release build`가 빌드 전에 검사 통과를 묻습니다(`--checks-passed`).
- **`kaslInfra`**: 사이트의 `gradle.properties`에 `kaslInfra=recommended|none`을 꼭 지정합니다(생성기가 지정합니다. 없거나 모르는 값이면 빌드가 분명한 문구로 중단됩니다). `recommended`면 `installKaslDev`가 권장 인프라의 도구(`kasl-infra-tools:<kaslVersion>`)를 `lib/`에, 같은 버전의 서버 도구 번들(`kasl-infra-server:<kaslVersion>@tar.gz`)을 `share/kasl-infra-server.tar.gz`에 함께 둡니다. `none`이면 프레임워크 명령만 설치하고 `share/`가 없습니다. 시작 스크립트는 `-Dkasl.infra=<값>`을 지정하고, `none` 사이트에서 모르는 명령(예: `deploy`)을 치면 `모르는 명령` 다음 줄에 `kaslInfra=recommended`로 바꾸라는 안내를 찍습니다(`KaslDevtools.unknownCommandHint`).
- Gradle은 설치만 합니다. 도구가 실행하는 컨테이너와 앱(`start`)은 Gradle 밖에서 돌고 도구가 끝나도 남습니다(`RunningProc.detach()`).
- KASL 저장소 안의 데모 사이트(`examples/demo-site/backend/gradle.properties`의 `kaslInfra=recommended`)에서는 `kasl-devtools`·`kasl-infra-tools`를 같은 빌드의 프로젝트로 대체해 사용하고, 서버 도구 번들도 같은 빌드의 `:kasl-infra-server`가 만든 것을 받습니다(내보내기 설정 `serverToolsBundle`, 속성(attribute) `Category=kasl-infra-server-bundle`). 그래서 `:demo-site:installKaslDev`가 배포 저장소를 찾지 않습니다.
- 명령(사이트 프로젝트): 빌드와 테스트 `build [backend|frontend]`, `test unit [backend|frontend]`, `format [backend|frontend]`(`site.sitebuild`), 실제 서버 E2E `test e2e`(Chromium·Firefox, 매번 빈 DB로 시작합니다), 이 PC의 개발용 실행 `start [--no-app]`·`stop`·`status`·`restart`·`reset`(`site.devrun`이 등록하고 하는 일은 `site.rundev.DevApp`. 상태 폴더는 `dev`와 같은 `build/run-dev/`, 경계 판단은 순수 함수 `DevApp.decide*`: `dev`가 돌면 `start`·`stop`·`restart`를 거부, 무엇이든 실행 중이면 `reset`을 거부), 수정하면서 보기 `dev`(개발용 컨테이너, 백엔드, Vite 개발 서버를 함께 실행하고 Ctrl+C로 끝냅니다. `--no-app`이면 백엔드는 IDE가 실행하고 IDE에 줄 환경 변수를 `build/run-dev/ide.env`에 기록합니다. `start`로 앱이 떠 있으면 거부. 시작과 끝에 무엇이 남는지 알립니다, `site.rundev`), 고정한 개발용 이미지 미리 받기 `pull images [browsers|checks|services]`(`site.pullimages`. `checks`는 `check code`·`check leaks`의 semgrep·shellcheck·hadolint·actionlint·gitleaks 이미지이고, uv로 받는 zizmor·squawk는 제외됩니다. KASL 저장소의 같은 명령은 `checks`에 저장소 검사의 이미지를 담습니다), 사이트 관리 `site init`, `site customize <부품> --wrap|--copy`, `site conditions`, 새 기능 `new feature <기능> --type post|ordered|page`와 샘플 꺼내기 `extract samples`(`site.samples`. 샘플은 이 모듈의 jar에 든 `kasl/samples/samples.zip`이고 빌드의 `packSamples`가 `examples/demo-site`의 소스를 묶습니다. `extract samples`는 사이트 프로젝트 안의 `build/kasl-samples/`에만 꺼냅니다(홈·캐시 폴더에 두지 않습니다). `new feature`는 샘플 이름의 형태(`NewFeature.rename`)과 스키마 변경 번호를 변경해 작성하고, 이미 있는 이름이면 아무것도 생성하지 않습니다. 등록 파일은 수정하지 않고 추가할 줄을 알립니다), KASL 버전 올리기 `upgrade [--check|--diff]`(KASL이 관리하는 파일 맞추기 `site.sync` 뒤 업그레이드 안내 검사 `site.upgradecheck`), 릴리스 `release build|scan|verify|load`, `sbom find`, CI `build image`, `check image`, `check leaks`, `check code`, `check all`(release, `check all`은 사이트 CI가 하는 것 전부: build·leaks·code·image, CI 워크플로가 작업마다 `--only`로 호출합니다). 권장 인프라를 사용하면 `ops check site-conf`, `ops prepare server`, `ops add server`, `ops install server-tools`, `ops push secrets`, `ops deploy`가 추가됩니다(kasl-infra-tools). 사이트의 `build`는 `./gradlew build` 하나입니다(Gradle 빌드가 프론트 검사·빌드까지 하고, 그 앞에서 생성 파일 `site-api.ts`·`build-settings.ts`를 다시 만듭니다). `build`·`build backend`는 Gradle 앞뒤로 `frontend/src/generated/`의 내용을 비교해 변경되었으면 끝에 알리고(`core.GeneratedFiles`), `--check-generated`면 달랐을 때 1로 끝납니다(`check all`의 build 단계가 사용합니다). `build backend`는 `-x frontendCheck -x frontendBuild`로 프론트를 제외하고, `build frontend`는 `npm run check` 뒤에 `:backend:frontendBuild`를 실행합니다(API 명세가 필요 없고 API 타입은 다시 만들지 않습니다). 업그레이드 안내 파일(`src/main/resources/kasl/upgrade/<버전>.txt`)의 형식은 `core.upgrade.UpgradeNotes`, 릴리스 빌드가 호출할 거부 판단은 `core.upgrade.UpgradeGate.pendingRequired(루트)`입니다. KASL 저장소의 `./kasl-repo`에는 `ops` 명령이 없습니다(생성한 사이트에서 테스트합니다, `infra/kasl-infra-tools/README.md`).
- **릴리스·이미지·정적 분석**: `release build <태그> | scan | verify | load <이미지 파일>`, `build image | check image <이미지 파일>`, `check leaks`(gitleaks), `check code`(semgrep, shellcheck, hadolint, actionlint, zizmor, squawk), `check all [--only …]`(최상위 패키지의 `SiteCheckAll`: site의 `build`와 release의 검사를 함께 호출하므로 site·release 어느 쪽에도 두지 않습니다). 패키지 `release`는 core와 JDK에만 기대고(ArchUnit) 앱 Containerfile, squawk 설정, semgrep 규칙을 리소스로 갖습니다. 사이트 루트에 `Containerfile`·`.squawk.toml`이 있으면 그것을 사용하고 경고합니다(릴리스 기록에 `CONTAINERFILE=site`). 빌드 문맥은 실행 jar 하나만 든 임시 폴더(`build/kasl-image/`)입니다. 기록 파일에는 `JAR`·`JAR_SHA256`(이미지 곁에 남긴 실행 jar `<사이트>-<버전>.jar`, `verify`는 옮겼을 때만 확인합니다)과 `CONTAINERFILE=`이 들어갑니다. 사이트 코드는 `application.yaml`의 `kasl.site.code`입니다. **확장점**: 이미지를 추가하는 것은 `release.ReleaseExtension`(`ServiceLoader`, `META-INF/services/dev.isaacwell.kasl.devtools.release.ReleaseExtension`)입니다. build는 앱 이미지·jar 다음에 확장마다 `build`를 호출해 돌려받은 줄을 기록 끝에 추가하고, verify·scan·load도 앱 이미지 다음에 확장마다 호출합니다. 검사용 릴리스의 이유(`testBuildReason`)과 load 뒤의 다음 할 일(`nextSteps`)도 확장이 냅니다. 권장 인프라가 pgaudit DB 이미지를 이것으로 추가합니다(kasl-infra-tools의 `dbimage.PgauditDbImage`). 확장이 없으면 앱 이미지와 jar만 만듭니다. semgrep 규칙은 샘플(`src/test/resources/…/semgrep-samples`)으로 테스트합니다(semgrep이 있을 때).
- **SBOM**: `release build`는 실행 jar에서 백엔드 SBOM(`META-INF/sbom/application.cdx.json`, CycloneDX Gradle 플러그인·Spring Boot)과 프론트 SBOM(`BOOT-INF/classes/kasl-frontend/kasl-sbom.cdx.json`, Vite 플러그인)을 꺼내고 이미지 파일의 SBOM을 trivy 컨테이너(`trivy image --input … --format cyclonedx --scanners license`, 아래 "trivy")로 만들어 `<사이트>-<버전>.sbom-<종류>.cdx.json`으로 둡니다(`release.Sboms`). 기록에는 `SKIP_IMAGE_SBOM`, `SBOM_<종류>`, `SBOM_<종류>_SHA256`이 붙습니다. 확장도 같은 이름 규칙의 줄을 추가하면(`SBOM_DB_IMAGE`) verify·load·배포가 함께 다룹니다. podman이 없으면 중단되고, 검사용 `KASL_RELEASE_SKIP_IMAGE_SBOM=1`이면 건너뛰어 기록에 남습니다(load가 거부합니다). jar에서 꺼낸 두 SBOM이 없으면 중단됩니다. `release load`는 확인을 마친 기록과 SBOM을 이 PC의 보관소(`release.ReleaseStore`: `KASL_RELEASES_DIR`, 기본 `~/.kasl/releases/<사이트>/releases/<버전>/`, `loaded.log`)에 두고, 권장 인프라의 `ops deploy`가 그것을 서버로 보내고 `deployments.log`를 기록합니다. `sbom find <패키지> [버전] [--release <버전>]`(`release.SbomCommand`)은 배포 기록에서 운영 서버(`PRODUCTION=yes`)에 마지막으로 배포한 버전(없으면 마지막으로 불러온 버전)의 SBOM 전부에서 이름·purl에 그 글자가 포함된 것(대소문자 무시)과 버전(같거나 그 버전으로 시작)을 찾아 `종류<탭>이름<탭>버전<탭>라이선스`로 찍습니다(0 찾음, 1 없음). `sbom scan [--release <버전>]`은 같은 버전의 SBOM 전부를 `trivy sbom`으로 검사합니다(`VulnerabilityScan.sboms`). 이미지 SBOM의 결과는 이미지 파일을 바로 검사한 것과 같고, 기록에 있는 SBOM이 하나라도 없거나 비었거나 trivy가 알아보지 못하거나 배포판의 지원이 끝났으면 실패합니다. CycloneDX 읽기는 `core.CycloneDx`(release 패키지는 Jackson에 직접 기대지 않습니다).
- **trivy**: 설치하지 않습니다. PATH의 trivy도 사용하지 않습니다(고정이 깨집니다). `release.Trivy`가 리소스 `release/trivy.env`의 `IMAGE_TRIVY`(공식 `ghcr.io/aquasecurity/trivy`, 버전 태그와 다이제스트, 선택한 근거와 확인 날짜는 파일의 주석)를 `Containers.run`으로 루트 없는 Podman에서 실행합니다: `--arch`는 이 PC의 CPU(`Os.containerArch()`), 읽기 전용 루트, `--cap-drop=all`, 이미지 파일은 `--volume <파일>:/input/image.tar:ro,z`로만 넘기고 소켓·비밀 값·환경 변수는 넘기지 않습니다. 사용 정보 보내기와 새 버전 알림은 비활성화합니다. 이미지 SBOM은 `--network=none`, `--scanners license`, `--offline-scan`, jar 제외(`--skip-files **/*.jar`: jar 안은 백엔드 SBOM이 담고, jar를 알아보려면 Java DB를 받아야 합니다)로 만들고 표준 출력을 파일로 받습니다. 취약점 검사(`release scan`·`check image`)는 DB를 받으므로 네트워크가 있고, DB는 볼륨 `kasl-dev-trivy-cache`에 둡니다. 화면 패키지(프론트 번들의 npm 패키지)는 이미지 검사가 찾지 못하므로(목록이 jar 안에 있습니다) 두 명령이 `trivy sbom`으로 프론트 SBOM을 같은 기준으로 따로 검사합니다(`release.VulnerabilityScan`. `release scan`은 기록의 `SBOM_FRONTEND`, `check image`는 `build image`가 이미지 파일 옆에 둔 `<이미지 파일>.sbom-frontend.cdx.json`). 목록이 없거나 읽지 못하거나 npm 패키지가 없으면 실패합니다. 수정할 방법은 잠금 파일에서 그 패키지를 가져온 의존성을 찾아 알립니다(`core.NpmOrigins`). 버전을 변경할 때는 7일 지난 공식 버전의 목록 다이제스트를 기재하고 sigstore 서명을 확인합니다. macOS·Windows에서는 이미지 파일이 podman machine이 나눠 받은 폴더 안이어야 합니다(확인하지 못했습니다).
- 한 명령이 다른 명령의 기능을 사용할 때(`test e2e` → 개발용 컨테이너)는 실행 스크립트를 다시 호출하지 않고 같은 프로세스에서 호출합니다. 다른 진입점을 하위 프로세스로 실행해야 하면 `Proc.java(진입점, 인자)`로 같은 JDK·클래스패스를 사용합니다.

## 공통 부품 (`core`)

| 부품 | 하는 일 |
| --- | --- |
| `Command`, `Dispatcher` | 명령 하나 = 클래스 하나. 이름으로 나눠 주고 `--list`를 찍습니다 |
| `Context` | 저장소 루트, 작업 폴더, 환경 변수, 출력, 정리 목록. 테스트가 교체해 끼웁니다 |
| `Workspace` | 저장소 루트와 종류(KASL 저장소, 사이트 프로젝트) |
| `DevToolException` | 알림과 종료 코드로 중단됩니다 |
| `Exit` | 종료 코드 0, 1, 2, 3, 4, 77, 124, 128+신호 |
| `Proc`, `ProcResult`, `RunningProc`, `Sink` | 하위 프로세스: 출력 모으기·버리기·파일·tee, 표준 입력, 시간 제한, 실패하면 중단 |
| `Pipeline` | 파이프와 pipefail |
| `ProcessTree` | 하위 프로세스까지 통째로 종료합니다(TERM, 기다린 뒤 KILL) |
| `Cleanups`, `Signals` | 끝날 때(정상, Ctrl+C, TERM, HUP) 실행한 프로세스를 종료하고 등록한 정리를 역순으로 실행합니다. 두 번째 신호면 바로 KILL |
| `Tools` | 도구 찾기, 없으면 `도구가 없습니다: <이름>`. `gradlew`/`gradlew.bat`, `npm`/`npm.cmd` |
| `Ports` | 빈 포트 선택(정한 시작값부터 올라갑니다, 상한 65000). 선택한 포트는 프로세스가 끝날 때까지 PC 전체에 예약합니다 |
| `RunId`, `HostLocks` | 실행마다 다른 이름 조각(PID 36진수 5글자 + 무작위 1글자, 끝난 실행인지 판정), PC 전체 잠금(`~/.cache/kasl-dev/locks`) |
| `SystemInfo` | CPU 수, 사용할 수 있는 메모리 |
| `EnvFile` | `KEY=VALUE` 파일을 실행하지 않고 읽기, 권한 600으로 쓰기 |
| `Skips` | `SKIPPED: <검사>: <이유>` 줄을 내고 모읍니다 |
| `FileOps` | 임시 폴더, 통째로 삭제, sha256, 실행 비트, 잠금 |
| `Secrets` | 개발용 무작위 값(16진수) |
| `Podman` | run/rm/exec/port/inspect/volume/network를 이름으로만 다룹니다. `DOCKER_HOST` 찾기 |
| `Os` | 리눅스·macOS·Windows 가르기 |
| `Runner`, `Host` | 확인용 명령(`java -version`, `podman info` 등)의 실행기와 점검이 확인하는 PC(OS, `/etc/os-release`의 배포판, 환경 변수, 홈 폴더). 테스트는 가짜 실행기와 가짜 배포판을 끼웁니다 |

### 짧은 예

```java
public final class ExampleCommand implements Command {

    @Override
    public String name() {
        return "example";              // 명령 경로
    }

    @Override
    public String summary() {
        return "보기 명령: run | down";
    }

    @Override
    public int run(Context context, List<String> args) {
        Tools.require("podman");                                   // 없으면 "도구가 없습니다: podman"으로 멈춘다
        Path log = context.workspace()
                .buildDir()
                .resolve("example/run.log");                       // 기록은 build/ 아래
        context.cleanups()
                .register("컨테이너 내리기", () -> Podman.require()
                        .removeContainers("kasl-dev-example"));     // 끝날 때 돈다

        // 출력을 기록 파일로 보내고, 실패하면 멈춘다
        Proc.of(Tools.gradlew(context.root())
                .toString(), "--quiet", ":demo-site:bootDevJar")
                .dir(context.root())
                .stdout(Sink.file(log))
                .mergeStderr()
                .check();

        // 앱을 띄워 두고, 끝나면 하위 프로세스까지 꺼진다
        int port = Ports.freeFrom(18400);
        RunningProc app = Proc.of("java", "-jar", "app.jar", "--server.port=" + port)
                .stdout(Sink.file(log.resolveSibling("app.log")))
                .mergeStderr()
                .start();

        // 선택 도구가 없으면 건너뛴 검사로 적는다
        if (!Tools.has("squawk")) {
            Skips.report(context.out(), "squawk", "squawk가 설치돼 있지 않습니다");
        }
        app.stop(Duration.ofSeconds(30));
        return Exit.OK;
    }
}
```

- 출력은 `context.out()`/`context.err()`로 찍습니다(`System.out` 대신). 환경 변수는 `context.env("NAME")`(빈 값은 없음으로 처리합니다), `context.env("NAME", "기본")`, 경로는 `context.envPath(…)`(상대 경로는 작업 폴더 기준).
- `Proc`의 표준 입력은 기본으로 비어 있습니다. 사람이 입력해야 하는 명령(ssh, keepassxc-cli)은 `.stdinInherit()`.
- `Proc.check()`/`ProcResult.orThrow()`는 하위 프로세스의 종료 코드를 그대로 넘깁니다. 알림에 비밀 값이 들어갈 인자가 있으면 `.label("…")`로 표시를 변경합니다. 비밀 값은 명령줄 대신 `.stdin(…)`으로 넘깁니다.
- 실행한 프로세스(`start()`, 그리고 `run()` 중인 것)는 정리 목록에 자동으로 올라갑니다. 끝나면 제외됩니다.

## 명령을 더할 때

새 명령을 추가하거나 수정할 때 지키는 이름·출력·종료 코드의 규칙입니다.

### 지킬 것 (`check all`의 요약과 문서가 그대로 맞아야 합니다)

- **명령 경로**는 동사로 시작하는 1~3 단어입니다(`Command.name()`). 기록 폴더·잠금·상태 폴더의 이름은 변경하지 않습니다(`build/check-all/`, `build/e2e-real/`, `build/dev-services/`): 정리 코드와 문서가 그 이름으로 찾습니다.
- **출력 줄**은 글자까지 같게 합니다: 진행 줄(`== <단계> 시작`), 요약, 마지막 줄, 알림 문구, `SKIPPED:` 줄. `check all`, `check expected`, JUnit 테스트와 문서가 그 글자를 찾습니다. 다르게 해야 하면 찾는 쪽과 문서를 함께 수정합니다.
- **종료 코드**: 0 통과, 1 실패(`die`), 2 사용법 오류, 3·4는 스크립트마다 정한 뜻(예: `new site`의 4 = 값 검증 실패), 77 단계 전체 건너뜀, 124 시간 초과, 130/129/143 INT/HUP/TERM. 상수는 `Exit`.
- **건너뛴 검사**: `Skips.report(out, "<검사>", "<이유>")`. 단계 전체를 건너뛰면 그 줄을 낸 뒤 `Exit.SKIPPED`.
- **기록과 작업 폴더**는 `build/` 아래 자리(`build/check-all/<단계>.log`, `build/e2e-real/`, `build/dev-services/`, `build/template-check/` …). `/tmp`는 사용하지 않습니다(`FileOps.tempDir(build/…, 접두어)`).
- **컨테이너·볼륨·네트워크 이름 접두어**: 사이트 프로젝트와 KASL 저장소 모두 `<사이트>-<작업 트리 id>-dev-*`(KASL 저장소는 `demo-<id>-`, `demoe2e-<id>-`, `demoupg-<id>-`. id는 루트 경로의 해시 8글자, `WorkTreeId`). 0.1.x의 사이트는 `<사이트>-dev-*`를 사용했고, 그때 만든 데이터는 그것을 만든 작업 트리가 옛 이름으로 이어 사용합니다(`DevDataNames`), 새 사이트 검사 `tplchk<실행 id>`, 검사 도구 `kasl-dev-*`. 이 도구가 만든 것만 이름으로 삭제합니다. `prune` 같은 전체 정리는 사용하지 않습니다.
- **동시 실행**: 같은 PC에서 검사가 함께 실행됩니다(`check all` 대기열의 동시 작업, 다른 작업 트리의 검사, 다른 사이트). 그래서 ① 한 번 사용하고 삭제하는 컨테이너와 검사가 만드는 사이트의 이름에는 실행 id(`RunId.current()`)를 붙이고, 시작할 때의 정리는 이 실행의 것과 끝난 실행(`RunId.isStale`)의 것만 삭제합니다(test new-site의 샘플 사이트 코드 `tplchk<실행 id>`, check-deploy의 `kasl-dev-shellcheck-<실행 id>`) ② 이름으로 나눌 수 없는 자원(고정 서브넷의 네트워크: check-deploy ⑥의 Caddy 실험)은 `HostLocks.run(이름, …)` 안에서 한 번에 하나만 사용합니다 ③ 포트는 `Ports`가 PC 전체에 예약하고, 앱이 나중에 여는 imaging 원본 포트는 imaging 컨테이너가 있는 동안 표시를 남깁니다(`site.services.SourcePorts`) ④ 작업 폴더는 작업 트리의 `build/` 아래입니다 ⑤ 따로 실행한 명령끼리 다시 찾아야 하는 것(`dev-services`, `e2e-real`의 `up`·`test`·`down`, `test upgrade`)은 실행 id 대신 작업 트리 id(`CheckoutId`)를 이름에 붙입니다. 다른 작업 트리와는 겹치지 않고, 같은 작업 트리에서 겹치는 실행은 `CheckoutId.lockOrFail`이 기다리지 않고 중단합니다(e2e-real의 시작하고 중지하는 하위 명령, test upgrade).
- **서버 스크립트(bash)의 파이프**: `set -o pipefail` 아래에서 `명령 | grep -q`를 사용하지 않습니다. grep이 먼저 끝나면 앞 명령이 SIGPIPE(141)로 죽어 찾은 것을 "없다"고 판정합니다(부하가 있을 때만 드물게). 목록은 `kasl_in_list 값 "${목록[@]}"`(common.sh), 명령의 출력은 `grep -q … < <(명령)`. check-deploy ③이 이 모양을 찾아 실패합니다.
- **포트**는 고정하지 않고 정해진 시작값에서 `Ports.freeFrom(…)`으로 선택합니다: DB 15432, imgproxy 18080, imaging 원본 18181, 이메일 수신 11025·18025, e2e-real 앱 18400, test new-site 앱 18500, test upgrade·사이트 e2e-real 앱 18600. 선택한 포트는 선택한 프로세스가 끝날 때까지 다른 kasl-dev 프로세스가 선택하지 않습니다(`~/.cache/kasl-dev/locks/ports/`의 파일 잠금. 같은 프로세스도 같은 포트를 두 번 선택하지 않습니다).
- **상태 파일**은 `KEY=VALUE` 그대로(`EnvFile`). 읽는 쪽이 bash(서버 스크립트)이면 줄과 순서도 변경하지 않습니다.
- **환경 변수**(`KASL_E2E_SKIP_BUILD`, `KASL_DEV_SITE` …)의 이름과 뜻을 변경하지 않습니다.
- 문구는 코드에 직접 작성합니다(이 도구는 앱이 아니라 메시지 키를 사용하지 않습니다). 주석은 한다체, 출력 문구는 합니다체로 작성합니다.
- **다음 실행이 찾을 프로세스**: 이번 실행에서 시작한 것은 `RunningProc`을 들고 종료합니다(정리 목록에도 올라 있습니다. 종료하는 데 오래 걸리면 `.stopGrace(…)`). 다음 실행이 찾을 것은 `OwnedProcess.record(pidFile, app.handle())`로 기록하고 `OwnedProcess.lookup`·`find`·`stop(pidFile, jar, grace)`로 찾습니다: pid와 시작 시각으로 알아보고 명령줄은 아는 OS에서만 추가로 확인합니다(Windows의 JDK는 명령줄을 주지 않습니다). `UNPROVEN`(번호는 살아 있는데 자기 것임을 못 보임)이면 종료하지도 기록을 삭제하지도 않고 `unprovenNotice`로 알립니다. `ProcessHandle.Info`의 `commandLine()`·`arguments()`를 직접 읽지 않습니다(`ProcessInfoUsageTest`).

### 명령 더하기

1. 패키지를 만듭니다: kasl-repo-tools면 `dev.isaacwell.kasl.repotools.<이름>`(예: `repotools.checkmigrations`), 사이트용이면 `dev.isaacwell.kasl.devtools.site.<이름>`, 권장 인프라용이면 `dev.isaacwell.kasl.infra.<이름>`(kasl-infra-tools). `package-info.java`에 `@NullMarked`.
2. `Command`를 구현합니다(위 예). 순수한 계산(인자 해석, 줄 만들기, 요약 계산)은 따로 떼어 패키지 범위의 static 메서드나 record로 두고 JUnit으로 테스트합니다.
3. 한 곳에 등록합니다: `RepoCommands.all()`(kasl-repo-tools), `SiteCommands`·`FrameworkCommands`(kasl-devtools), `InfraCommands`(kasl-infra-tools). 등록 차례가 `--list`의 차례입니다(구역과 경로 순). `section()`과 `workspaces()`에는 기본값이 없습니다: 사이트 명령이 KASL 저장소에서 실행되는 실수를 등록에서 차단합니다. 한 클래스를 여러 경로로 나눌 때는 대상 클래스가 `CommandAction`만 구현하고 경로마다 `Alias`(고정 인자)로 등록합니다(예: `ImageCommand` → `build image`·`check image`). 사용법(`usage()`)은 `사용법: ./kasl <경로> …`로 작성합니다. 새 명령 제공자(모듈)를 만들면 `CommandProvider`를 구현하고 `META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider`에 등록합니다.
4. 아래 "의존성"의 라이브러리만 사용하면 잠금 파일과 `gradle/verification-metadata.xml`은 수정하지 않아도 됩니다.

### OS에 따라 다른 부분

- OS별 분기는 `Os.current()`로 하고, 되도록 core의 부품 안에 둡니다(명령 코드에 `if (Os.isWindows())`가 흩어지지 않게). 명령에만 해당하는 분기는 그 명령 클래스의 private 메서드 하나에 모읍니다.
- 리눅스 도구(`systemd-analyze`, Quadlet 생성기, `nft`+`unshare`, `visudo`)나 bash 스크립트를 실제로 실행해 보는 검사는 아래처럼 리눅스 검사 컨테이너에서 실행해 모든 OS에서 같은 결과를 냅니다. 다른 OS에서 건너뛴 검사로 기록하는 것은 **리눅스 호스트가 꼭 필요한 것**만이고, 지금은 그런 검사가 없습니다(브라우저도 컨테이너에서 실행됩니다). 새로 생기면 이렇게 작성합니다:
  ```java
  if (!Os.isLinux()) {
      Skips.report(context.out(), "<검사>", "리눅스에서만 실행합니다");
  } else {
      …
  }
  ```
  bash를 호출하는 검사(`check deploy`가 `common.sh`의 함수를 테스트하는 것 등)와 리눅스 도구(`systemd-analyze`, Quadlet 생성기, `visudo`, `nft`)가 필요한 검사는 OS와 상관없이 리눅스 검사 컨테이너(`repotools.linuxcheck.LinuxBox`)에서 실행합니다: 운영 서버와 같은 Ubuntu LTS 이미지를 저장소의 `tools/kasl-repo-tools/src/main/linux-check/Containerfile`로 이 PC에서 빌드하고(태그는 내용 해시), 이 PC의 폴더를 붙이지 않은 컨테이너(실행마다 만든 볼륨을 `/kasl`에)에 `Proc.via(LinuxBox.launcher(BoxIo))`로 `podman exec`합니다. 입력은 `LinuxBox.upload`로 `/kasl/src`에 넣고, 컨테이너 안의 경로는 `BoxPath`, 파일 다루기는 `BoxFs`(컨테이너 안의 파일 통로 `box-fs.py`)로 합니다. 명령의 단어는 base64로 싸 컨테이너 안의 `box-exec`가 풉니다(Windows의 명령줄 따옴표 규칙을 피합니다). 컨테이너 명령에 이 PC의 경로나 Windows 경로가 들어가면 `LinuxBox.requireBoxArgument`가 실행 전에 중단합니다. 컨테이너를 사용할 수 없으면 그 이유로 `SKIPPED:` 줄을 냅니다. 컨테이너 안의 환경 변수는 이 PC의 것을 물려받지 않습니다(가짜 명령 폴더를 PATH 앞에 붙일 때는 `LinuxBox.PATH`). Caddy 소켓 활성화 실험(`systemd-socket-activate`)도 이 이미지의 컨테이너 안에서 실행됩니다. 단계 전체가 리눅스 전용이면 `SKIPPED:` 줄을 내고 `Exit.SKIPPED`.
- Podman: macOS·Windows는 podman machine(가상 머신) 안에서 실행됩니다. 컨테이너에 건네는 호스트 경로는 머신이 나눠 받은 폴더 안이어야 하고(macOS 기본 `/Users`), Podman 전용 마운트 옵션(`:O`, `:Z`)과 `--network=host`의 뜻이 다릅니다. `test ui`처럼 저장소를 같은 경로로 마운트하는 것은 리눅스 경로를 가정합니다.
- Windows: `ProcessHandle.destroy()`는 바로 끝냅니다(정리 기회가 없습니다). 배치 파일(`.cmd`, `.bat`)은 `Proc`이 `PATHEXT`로 찾아 호출합니다. 경로 구분자는 `Path`로만 다루고 문자열로 `/`를 붙이지 않습니다. 줄바꿈: 저장소와 템플릿의 `.gitattributes`가 배치 파일만 CRLF, 나머지는 LF로 고정합니다. 그래도 사용자가 만든 파일은 CRLF일 수 있으니 파일을 줄 단위로 비교할 때 `\r`을 뗍니다(`EnvFile`, `Skips.collect`는 이미 뗍니다).
- **브라우저 컨테이너**: 화면 E2E(KASL 저장소의 `check all` E2E 단계·`test ui`·`test e2e demo`·`test new-site` ⑩-2, 사이트의 `test e2e`)의 브라우저는 OS와 관계없이 `BrowserContainer`가 실행하는 Playwright 공식 컨테이너(`kasl/dev-images.env`의 `IMAGE_BROWSERS`)의 `run-server`에서 실행됩니다. 붙는 방법과 버전 맞추기는 [docs/dev-setup/build-and-run.md](../../docs/dev-setup/build-and-run.md#브라우저-컨테이너) "브라우저 컨테이너"에 있습니다. 환경 변수 `KASL_BROWSERS_IMAGE`가 있으면 그 이미지를 실행합니다: KASL 저장소의 설명서 PDF(`build manual operator`)가 한글 글꼴과 한국어 UI 언어를 추가한 파생 이미지를 줍니다(kasl-repo-tools `ManualBrowser`). 화면 E2E는 주지 않습니다.
- **환경 점검 `doctor` (kasl-repo-tools)**: 버전 조건은 `gradle/libs.versions.toml`(JDK), `frontend/package.json`의 `engines`(Node·npm), `.nvmrc`(권장 버전)에서 읽습니다. 항목과 판정은 [docs/dev-setup/commands.md](../../docs/dev-setup/commands.md)와 OS 문서의 7절에 있습니다. sudo는 실행하지 않습니다. 모든 판단은 `Host`(가짜 실행기)로 테스트합니다(`DoctorTest`).

## 의존성

버전은 Spring Boot BOM(`kasl-bom`)과 `gradle/libs.versions.toml`을 따릅니다.

| 라이브러리 | 모듈 | 사용하는 곳 |
| --- | --- | --- |
| Jackson databind (`tools.jackson.core`) | kasl-devtools (api) | JSON: package.json, kasl-manifest.json, 작업 결과 파일, shots.json |
| zstd-jni | kasl-infra-tools | 운영자 PC `deploy`의 이미지 압축(zstd 명령이 없는 Windows). 가짜 `ssh`에서 `zstd -d`로 풀리는 것은 확인했고, 실제 서버의 `kasl-deploy load`로는 확인하지 못했습니다 |
| Jackson YAML (`tools.jackson.dataformat`) | kasl-repo-tools | application.yaml, 워크플로 읽기 |
| SnakeYAML (`org.yaml:snakeyaml`) | kasl-repo-tools | YAML 1.1 읽기(`check deploy` ⑦의 워크플로, `test new-site` ③-3의 application.yaml) |
| networknt json-schema-validator | kasl-repo-tools | 작업 결과 파일의 형식 정의(2020-12, format 검사) 검증 (`check deploy` ⑧) |
| commons-compress | kasl-repo-tools | npm 패키지(.tgz) 목록 (`test new-site` ②) |
| slf4j-nop | kasl-repo-tools (runtime) | json-schema-validator의 로그 경고 비활성화 |

추가하지 않은 것과 이유:

- **Jinja 엔진**: 새 사이트 생성기(`kasl-new-site`)의 템플릿 파일은 `{{이름}}`과 경로의 `__package__`만 채웁니다(조건문 없음).
- **SSH·KeePass 라이브러리**: 운영자 PC 명령은 시스템의 `ssh`(하드웨어 보안 키, OTP 입력, ssh-agent, known_hosts를 그대로 사용합니다)와 `keepassxc-cli`(비밀 값이 파이프로만 지나갑니다)를 호출합니다.
- **PDF**: 설명서 PDF는 Node(`frontend/scripts/manual/`)가 만듭니다. Java로는 같은 결과를 낼 수 없습니다.

## 테스트

```
./gradlew :kasl-devtools:build :kasl-infra-tools:build :kasl-repo-tools:build
```

- 하위 프로세스 테스트는 sh 대신 테스트 클래스 `Helper`(같은 JVM으로 실행합니다)를 사용해서 OS와 상관없이 실행됩니다.
- 고정 포트와 재사용 컨테이너를 사용하지 않습니다. 컨테이너를 실행하는 확인(실제 `podman`)은 JUnit에 추가하지 않습니다.

## 알아 둘 동작과 확인하지 못한 것

- **빈 포트 판단**: 0.0.0.0과 127.0.0.1에 실제로 열어 봅니다. TIME_WAIT 포트를 사용 중으로 볼 수 있고(다음 포트를 사용합니다), IPv6 `::1`에서만 듣는 포트는 비어 있다고 볼 수 있습니다.
- **Ctrl+C 두 번**: JDK의 신호 API(`sun.misc.Signal`)를 리플렉션으로 사용해서 두 번째 신호에 바로 KILL합니다. 사용할 수 없는 JDK면 종료 훅만 돌고 종료 코드(128+신호)는 같습니다.
- **건너뛴 검사의 순서**: `Skips.collect`는 문자 코드 순서로 정렬합니다(로캘 순서가 아닙니다).
- **`test upgrade`**: 모든 테이블의 행 수를 셉니다.
- **`dev`**: 터미널의 Ctrl+C는 리눅스·macOS에서 프로세스 그룹 전체(도구, 백엔드, Vite)에 닿습니다. 자식이 먼저 끝나도 신호를 받은 뒤라면 실패로 알리지 않고 종료 훅이 남은 것을 종료합니다. Windows도 같은 콘솔의 모든 프로세스에 닿지만 바깥 `kasl.cmd`의 "일괄 작업을 끝내시겠습니까" 물음은 남을 수 있습니다(확인하지 않았습니다). 앞선 실행이 남긴 프로세스는 pid와 시작 시각이 기록과 같을 때만 종료합니다. 명령줄을 아는 OS에서는 명령줄에 작업 트리 경로가 있는지도 확인합니다(`OwnedProcess`). 리눅스에서만 실행해 봤습니다(데모와 템플릿으로 만든 사이트, Vite 화면에서 설정 링크로 패스키 등록·로그인, HMR, Ctrl+C 뒤 포트·프로세스 없음).
- **macOS·Windows**: 실제 PC에서 확인한 범위와 아직 확인하지 못한 것은 [docs/dev-setup/macos.md](../../docs/dev-setup/macos.md)와 [docs/dev-setup/windows.md](../../docs/dev-setup/windows.md)의 16절에 있습니다. Gradle 테스트의 `DOCKER_HOST`는 공통 Gradle 플러그인이 리눅스의 사용자 소켓만 찾아 넣으므로 macOS에서는 직접 지정하고, Windows에서는 Testcontainers가 podman machine이 연 기본 파이프 `docker_engine`을 사용합니다.

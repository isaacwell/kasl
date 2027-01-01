# KASL 프로젝트 지침

국내 기업·단체 웹사이트를 위한 Spring Boot + React 코어와 새 사이트 생성기입니다. 개요는 `README.md`, 개발 환경과 일상 작업은 `docs/dev-setup/`, 사이트를 만드는 사람을 위한 안내는 `docs/site-guide/`에 있습니다.

## 저장소 구성

```
backend/gradle-plugin   Gradle 플러그인 (포함 빌드). 공통 빌드 규칙
backend/kasl-bom        의존성 버전 고정
backend/kasl-core       코어
backend/kasl-board      기본 게시판 (선택 모듈)
backend/kasl-member     회원 (선택 모듈)
backend/kasl-moderation 신고·임시조치·불법촬영물 처리 (선택 모듈, 회원·댓글이 데려온다)
backend/kasl-comment    댓글 (선택 모듈, 회원·비회원)
backend/kasl-commerce   주문·결제·정기 결제 (선택 모듈, 회원의 주문. 결제대행 업체의 구현은 사이트가 작성한다)
backend/kasl-commerce-mock 모의 결제 (개발·테스트용. 운영 환경에서는 앱이 시작하지 않는다)
backend/kasl-ai         AI (선택 모듈, 공급자는 kasl-ai-anthropic·kasl-ai-openai)
backend/kasl-test       테스트 지원 (계약 테스트, 테스트용 인증기)
frontend/               npm workspaces (@isaacwell/kasl, @isaacwell/kasl-config)
examples/demo-site/     견본 기능 (새 사이트 생성 결과 위에 얹어 검증)
tools/                  개발용 명령(Java): kasl-devtools(배포), kasl-new-site(새 사이트 생성기, 템플릿 원본은 src/main/site-template),
                        kasl-repo-tools(저장소 전용 검사)
infra/                  권장 인프라 (사이트가 kaslInfra=recommended일 때만 받는다. 프레임워크는 여기에 기대지 않는다)
infra/kasl-infra-tools  운영자 명령(ops deploy, push secrets, install server-tools, add server, check site-conf)과 pgaudit DB 이미지
infra/kasl-infra-server 서버 도구 번들(kasl-infra-server.tar.gz)을 같은 버전의 산출물로 내보낸다
infra/server/           서버 도구 번들의 원본(서버의 /opt/kasl, bash): 서버 설정·배포·백업·복원 스크립트와 배포 템플릿(deploy/)
kasl-repo, kasl-repo.cmd 개발용 명령의 실행 스크립트(./kasl-repo <동사>, Windows 명령 프롬프트는 kasl-repo)
scripts/                검사가 읽는 데이터 파일(check-expected.txt, *-released.txt, public/, public-api/, upgrade/)
```

## 명령

개발 환경 준비(버전 조건, OS별 설치, IDE 설정)와 일상 작업의 자세한 안내는 `docs/dev-setup/`에 있습니다.

- 개발용 명령: `./kasl-repo <동사> [하위 명령] [인자…]` (Windows PowerShell `.\kasl-repo.cmd <명령>`, 명령 프롬프트 `kasl-repo <명령>`. 사이트 프로젝트의 실행 스크립트는 `kasl`입니다). 목록은 `./kasl-repo help`(사람용)와 `./kasl-repo --list`(한 줄에 하나), 자세한 사용법은 `./kasl-repo help <명령>`. 코드와 OS별 차이는 `tools/kasl-devtools/README.md`
- 빌드: `./kasl-repo build` (백엔드 `./gradlew build`(포맷 검사, 컴파일, 테스트) 뒤에 프론트 `npm --prefix frontend run check`). 나눠서 `./kasl-repo build backend [--rerun-tests] [gradle 인자…]`(`--rerun-tests`는 앞선 결과를 쓰지 않고 테스트를 처음부터), `./kasl-repo build frontend`(API 타입은 다시 만들지 않습니다. 백엔드 빌드가 코어·데모의 생성 파일(API 타입, 데모 `build-settings.ts`)을 다시 만들고 바뀌면 끝에 "생성 파일이 변경되었습니다. 커밋에 추가하세요"와 목록을 알리므로 함께 커밋합니다. 프론트를 쓰는 명령은 `frontend/node_modules`가 없거나 `package-lock.json`과 다르면 `npm ci`를 먼저 합니다). 테스트만: `./kasl-repo test unit [backend|frontend]`. 개발용 명령의 테스트와 검사의 자기 검사도 백엔드 빌드에서 돕니다
- 모든 검사를 한 번에: `./kasl-repo check all` (리눅스에서 돌립니다. CI(`.github/workflows/ci.yml`)가 PR·main·매일 밤에 단계마다 작업 하나로 돌립니다. Windows·macOS에서는 권하지 않습니다. 요약의 "건너뛴 검사"를 봅니다. 화면 E2E(`ui-*`)와 실제 서버 E2E(`e2e`)의 기본은 Chromium 하나이고, 요약의 "브라우저 엔진" 줄이 돌리지 않은 엔진을 알립니다. 세 엔진은 `--all-engines`나 `--strict`일 때 돕니다(CI는 늘 세 엔진). 여러 화면이 함께 쓰는 코드를 고쳤으면 관련 테스트만 그 엔진으로 바로 돌립니다(`./kasl-repo test ui core --project=webkit e2e/<파일>`). 릴리스 전에는 `--strict`(= `--fail-on-skipped` + 뺀 단계 없음 + 세 엔진). 단계를 나눠 돌릴 때는 `--fail-on-skipped`. 앞 단계(`leaks`·`manual-operator`·`backend`·`frontend`. `leaks`는 `backend`와 함께 돕니다) 뒤의 E2E·새 사이트 검사(`new-site`)·정적 분석(`code`) 등 나머지 작업(기본 열, 세 엔진이면 열넷)은 CPU·메모리 예산에 맞춘 한 대기열에서 함께 돕니다. `--jobs N`은 동시 작업 수의 상한이고, 모두 차례로 돌리려면 `--jobs 1`. 단계 고르기는 `--only`·`--skip`(묶음 이름 `ui`·`ui-core`·`ui-demo`도 됩니다. 기본은 그 가운데 Chromium만). E2E는 기록(trace·스크린샷) 없이 돌리고 실패한 테스트만 기록을 켜고 다시 돌립니다. 처음부터 기록하려면 `--trace-first-run`). 검사 도구(gitleaks, squawk, shellcheck, Caddy, semgrep, hadolint, actionlint, zizmor)는 깔지 않습니다: 검사가 `tools/kasl-devtools/src/main/resources/kasl/check-images.env`·`infra/server/deploy/images.env`에 고정한 버전을 스스로 받아 돌리고, 받지 못할 때만 건너뛴 검사로 적힙니다. squawk와 zizmor는 uv로 받으므로 uv가 필요합니다. 서버 스크립트·systemd·Quadlet·visudo·nft 검사와 Caddy 소켓 활성화 실험은 모든 OS에서 Ubuntu LTS 컨테이너(`localhost/kasl-dev-linux-check`)로 돕니다. 브라우저도 모든 OS에서 컨테이너로 돕니다. macOS·Windows에서 건너뛰는 것은 이 PC가 x86_64가 아닐 때 `test new-site` ⑫의 x86_64 이미지(앱, DB) 확인(건너뛴 검사로 적힙니다)과 `:kasl-core:test`에서 서버 스크립트를 이 PC로 돌리는 테스트 3개(`SKIPPED`)입니다(`docs/dev-setup/macos.md`·`windows.md`)
- OS 확인: `./kasl-repo check os` (Windows·macOS PC에서 `doctor` → `build` → `test new-site --image --with-demo --check-generated` → `test e2e demo --project=chromium` → `test ui demo --project=chromium` → `check deploy`를 차례로, 첫 실패에서 멈춤. 통과하면 결과 한 줄을 `scripts/os-checked.txt`에 더해 커밋합니다. 마이너 릴리스의 `release freeze <x.y.0>`가 Windows·macOS 기록과 그 뒤 OS 민감 경로 변경을 봅니다. 버전은 늘 세 자리)
- 정적 분석: `./kasl-repo check code` (Semgrep의 SQL·XSS·명령 실행 규칙과 그 견본, hadolint, 사이트 템플릿과 저장소(`.github/workflows/`) 워크플로의 actionlint·zizmor). 예외는 그 줄에 `nosemgrep: <규칙 id> -- <이유>`로 적습니다. 사이트는 `./kasl check code`·`check leaks`
- 공개하면 안 되는 내용 찾기: `./kasl-repo check leaks` (gitleaks, 비밀 값·개인정보 형식, 내부 주소. 허용은 `scripts/public/allow.txt`에 근거와 함께)
- 새 사이트 만들기: `./kasl-repo new site <폴더> [--set 이름=값 …] [--yes]` (`build/repo`와 `build/npm`을 가리키고, 질문 뒤 쓰기 전에 둘을 채웁니다. `./kasl-repo build packages`와 같습니다. 이미 채웠으면 `--skip-build`). 템플릿 원본은 `tools/kasl-new-site/src/main/site-template`이고, 고치면 `./kasl-repo test new-site`(템플릿의 생성 파일이 바뀌면 이 명령이 다시 쓰고 알립니다)와 그 버전의 업그레이드 안내(`tools/kasl-devtools/src/main/resources/kasl/upgrade/<버전>.txt`)
- 포맷 맞추기: `./kasl-repo format` (백엔드 `./gradlew spotlessApply`, 프론트 `npm run format`. 커밋 전에 실행)
- 의존성을 바꾼 뒤: `./kasl-repo update dependency-locks [backend|frontend]` (백엔드는 Gradle 잠금 파일을 다시 쓰고 이어서 검증 파일 두 개를 빈 Gradle 캐시로 다시 만듭니다. 채워진 캐시에서 만들면 부모 POM·BOM이 빠집니다. 프론트는 `npm install`). 새 항목의 sha256을 대조하고 `./kasl-repo build backend`로 다시 확인한 뒤 잠금 파일·검증 파일을 함께 커밋합니다. 확인만 하려면 `./kasl-repo check dependency-locks` (`docs/dev-setup/daily-work.md` "의존성을 바꿀 때")
- 사이트용 API 목록: `./kasl-repo check public-api` (사이트 코드가 쓸 수 있는 Java 타입·멤버, 프론트 export, `kasl.*` 설정의 목록 `scripts/public-api/`를 직전 릴리스 `scripts/public-api-released.txt`와 비교합니다. 깨지는 변경의 이름이 이 버전의 업그레이드 안내에 나와야 통과합니다. 목록은 빌드가 다시 만들고 바뀌면 알리므로 함께 커밋합니다. 목록을 처음 만들거나 목록만 다시 만들 때는 `./kasl-repo update public-api`. `release freeze`가 고정합니다: `docs/dev-setup/daily-work.md` "사이트용 API 목록")
- 고정 버전 점검: `./kasl-repo check pins [--no-scan]` (Dependabot(`.github/dependabot.yml`)이 보지 못하는 고정 버전·다이제스트 `scripts/pins.txt`에 7일이 지난 새 버전·새 빌드, 고정 이미지의 고칠 수 있는 HIGH 이상 취약점이 있으면 실패합니다. 알리기만 합니다. 날짜에 따라 결과가 달라 `check all`에는 없고 `.github/workflows/pins.yml`이 주 1회 돌립니다. Dependabot PR에는 그 브랜치에서 `update dependency-locks` 결과를 덧붙입니다: `docs/dev-setup/daily-work.md` "Dependabot PR 받기")
- 법령 확인: `./kasl-repo check laws [--offline]` (반영한 법령·고시·안내서 `scripts/laws.txt`의 번호·시행일이 국가법령정보센터의 현행과 다르거나, 모르는 시행 예정이 있거나, 시행일이 된 예정이 남았거나, 원문을 대조한 지 6개월이 되어 가면 실패합니다. 알리기만 합니다. 조회에는 등록한 PC와 환경 변수 `KASL_LAW_API_KEY`가 필요하고, `--offline`은 날짜만 봅니다. `check all`에는 없고 `.github/workflows/laws.yml`이 월 1회 `--offline`으로 돌립니다. 릴리스 조건(`release freeze`, `release.yml`)이기도 합니다: `docs/dev-setup/daily-work.md` "법령 확인")
- 실제 서버 E2E: `./kasl-repo test e2e demo [--project=chromium|firefox|webkit | --all-engines] [-- <playwright 인자>]` (데모 사이트를 PostgreSQL 18·imgproxy와 함께 실제로 실행해 확인하고 중지합니다. 기본 Chromium, `--all-engines`면 세 엔진(`test ui core|demo`도 같습니다), 매번 빈 DB. 화면을 직접 보려면 이 PC의 개발용 실행 `./kasl-repo demo start`(`demo dev`와 같은 컨테이너·데이터, E2E와는 따로)로 실행해 두고 `./kasl-repo demo stop`으로 멈춥니다(`demo reset`은 데이터까지 지웁니다))
- 통합 테스트는 Testcontainers로 PostgreSQL 18을 띄웁니다. 루트 없는 Podman 소켓이 필요합니다(리눅스에서는 빌드가 `DOCKER_HOST`를 자동으로 잡고, Windows에서는 Testcontainers가 podman machine의 기본 파이프 `docker_engine`을 씁니다. macOS는 `DOCKER_HOST`를 줍니다).

## 규칙

- **핵심 가치**: `README.md` "KASL의 핵심 가치" 다섯 가지를 설계와 구현의 기준으로 삼습니다. 법에 근거해서만 처리, 품질의 상향 평준화, 절차는 화면에서 안내, 묻는 이유를 함께 보여 주기, 법의 빈틈은 고객이 고르기입니다. 설계안을 낼 때 이 원칙에 어긋나는 것(근거 없는 보관, 설명서에만 있는 절차, 이유 없는 질문, 빈틈을 KASL이 대신 정한 것)이 없는지 먼저 봅니다.
- **프로젝트 정책**: 설계나 기능을 제안하기 전에 `PROJECT_POLICY.md`(지원 대상과 범위, 설계와 구현 기준, 구현할 계획이 없는 기능, 버전 호환성과 릴리스)를 읽습니다. 제안이나 지시받은 변경이 이와 다르면 코드를 바꾸기 전에 프로젝트 관리자에게 묻습니다. `PROJECT_POLICY.md`는 프로젝트 관리자의 승인을 받아 고칩니다.
- **Lombok을 쓰지 않습니다**. DTO는 record, 엔티티의 getter와 생성자는 직접 씁니다.
- **null**: 모든 패키지에 `package-info.java`로 `@NullMarked`를 둡니다. null일 수 있는 곳만 `@Nullable`(JSpecify)을 붙입니다. NullAway가 컴파일 오류로 잡습니다.
- **패키지**: `dev.isaacwell.kasl.<영역>`이 공개 API, `dev.isaacwell.kasl.<영역>.internal`은 내부입니다. 사이트 코드는 내부 패키지를 쓰지 않습니다(ArchUnit).
- **DB**: 실제 PostgreSQL 18만 씁니다(H2 금지). 스키마 변경은 앱 시작 때가 아니라 `migrate` 모드에서 실행합니다. 코어 테이블은 `kasl`, 감사 로그는 `kasl_audit` 스키마입니다. PostgreSQL 전용 기능을 새로 쓰면 `docs/postgres-dependencies.md`를 함께 고칩니다(테스트가 코드와 비교합니다).
- **법에서 온 값**은 `ComplianceDefaults` 한 곳에 둡니다. 법령·고시의 번호, 시행일, 안내서의 버전은 `scripts/laws.txt`가 원본이고, 다른 번호를 인용하면 빌드의 테스트가 실패합니다.
- **문구**는 코드에 직접 쓰지 않고 메시지 키로 씁니다.
- **문체**: 문서(`*.md`)는 합니다체로, 코드 주석과 테스트 이름은 평서체(한다체)로 씁니다. 명령의 출력과 화면 문구, 예외·로그·테스트 실패 메시지는 합니다체입니다(`DeveloperMessageToneTest`가 봅니다).
- **용어**: 사이트를 운영하는 회사·단체는 "기관"이 아니라 "운영 주체"로 쓰거나 주어를 뺍니다. 읽는 사람이 할 일이면 "직접", 권장 인프라가 아닌 자기 쪽 장비·방식이면 "자체"로 씁니다. 공공기관·수사기관·인증기관처럼 다른 기관, 법령의 용어와 인용, 기능 이름 "기관 요청"은 그대로 둡니다.
- **이유는 그 자리에** 적습니다. 코드 주석, 테스트 이름, 문자열, 설정, 문서에서 공개하지 않는 내부 기록의 번호나 문서 이름을 가리키지 않습니다(`./kasl-repo check leaks`의 `internal-ref` 규칙이 모든 파일을 봅니다). 법 조문과 KWCAG 항목 번호는 적습니다.
- 테스트는 인증을 우회하지 않습니다. 불안정한 테스트를 두지 않습니다.

# 개발용 명령 치트 시트 (`./kasl-repo`)

KASL 저장소의 개발용 명령을 한 페이지에 모았습니다. 명령은 저장소 루트에서 `./kasl-repo <동사> [하위 명령] [인자…]`로 실행합니다. 사이트 프로젝트의 명령(`./kasl`)은 [사이트 명령 치트 시트](../site-guide/commands.md)에 있습니다.

- 이 표는 `./kasl-repo --list`(한 줄에 명령 하나)와 같은 명령을 빠짐없이 싣습니다. 둘이 어긋나면 빌드의 테스트가 실패합니다.
- 명령의 자세한 사용법과 옵션은 `./kasl-repo help <명령>`, 구역별 목록은 `./kasl-repo help`입니다.
- 시간은 유지보수자의 리눅스 개발 VM(CPU 12, 메모리 31GB)에서 의존성과 이미지를 받아 둔 뒤의 어림값입니다. 전체 검사의 단계는 다른 작업과 함께 돈 시간입니다. PC와 함께 실행되는 작업에 따라 크게 다릅니다. "—"는 재 두지 않은 것입니다.
- 명령이 무엇을 하는지 자세히 알고 싶으면 [build-and-run.md](build-and-run.md), 커밋 전에 할 일과 전체 검사는 [daily-work.md](daily-work.md)를 참고합니다.

## 매일: 빌드, 포맷, 테스트

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo build` | 백엔드(`./gradlew build`: 포맷 검사, 컴파일, 테스트)와 프론트(`npm run check`)를 빌드하고 검사합니다. push 전에 실행합니다 | 아래 둘의 합 |
| `./kasl-repo build backend` | 백엔드만. 뒤의 인자는 Gradle에 넘깁니다. `--rerun-tests`면 앞선 결과를 사용하지 않고 테스트를 처음부터 실행합니다. 생성 파일(API 타입 등)이 변경되면 끝에 알립니다 | 처음 수십 분, 변경된 것이 적으면 몇 분 |
| `./kasl-repo build frontend` | 프론트만(데모 사이트 포함). `frontend/node_modules`가 없거나 `package-lock.json`과 다르면 `npm ci`를 먼저 합니다 | 몇 분 |
| `./kasl-repo test unit` | 백엔드와 프론트의 단위·통합 테스트만 | — |
| `./kasl-repo test unit backend` | 백엔드 테스트만. 뒤의 인자는 Gradle에 넘깁니다(예: `--tests '*FooTest'`) | — |
| `./kasl-repo test unit frontend` | 프론트 테스트만(데모 사이트 포함) | — |
| `./kasl-repo format` | 백엔드와 프론트의 포맷을 맞춥니다. 커밋 전에 실행합니다 | 1분 안쪽 |
| `./kasl-repo format backend` | 백엔드만(`./gradlew spotlessApply`) | — |
| `./kasl-repo format frontend` | 프론트만(`npm run format`) | — |
| `./kasl-repo doctor` | 개발 환경(JDK, Node, Podman, 브라우저 컨테이너, 검사 도구)을 점검하고, 누락된 것마다 어느 검사가 못 도는지와 이 OS·배포판의 설치 명령을 찍습니다(sudo는 실행하지 않습니다). 필수 항목이 누락되면 1로 끝납니다. 프론트 의존성을 설치하기 전에는 Playwright 버전이 "확인 필요"로 표시됩니다 | 몇 초 |

## 데모 사이트를 이 PC에서 실행하기

데모 사이트는 이 PC에서만 실행되는 개발용 실행입니다. 개발용 컨테이너(DB, imgproxy, 이메일 수신 mailpit)도 명령이 스스로 실행합니다.

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo demo start` | 데모 사이트를 빌드하고 실행해 둡니다. 끝에 주소를 알립니다. `--no-app`이면 개발용 컨테이너만 실행하고 앱에 필요한 값을 모두 `build/run-dev/ide.env`에 작성합니다(앱은 IDE에서 실행할 때). `--selling`이면 상점과 주문·결제가 있는 판매하는 사이트로 실행합니다(모의 결제) | 몇 분 |
| `./kasl-repo demo status` | 실행해 둔 데모와 주소를 표시합니다 | 몇 초 |
| `./kasl-repo demo restart` | 다시 빌드하고 앱만 다시 실행합니다. `--config <구성>`으로 구성을 변경합니다 | — |
| `./kasl-repo demo stop` | 앱과 개발용 컨테이너를 중지합니다. 데이터는 남습니다 | 몇 초 |
| `./kasl-repo demo reset` | 데모의 개발용 데이터(DB, 업로드한 파일)를 삭제합니다. `demo stop` 뒤에 | 몇 초 |
| `./kasl-repo demo dev` | 수정하면서 확인하는 개발 서버: 개발용 컨테이너, 백엔드, Vite를 함께 실행합니다. Ctrl+C로 끝냅니다. `--no-app`이면 백엔드는 IDE에서 실행합니다 | — |
| `./kasl-repo styleguide dev` | 관리자 화면 부품의 스타일 가이드를 가짜 API로 실행합니다(백엔드 없음). Ctrl+C로 끝냅니다 | — |

## 화면 테스트

브라우저는 이 PC에 받지 않고 Playwright 컨테이너 이미지 안에서 실행됩니다. 엔진은 `--project=chromium|firefox|webkit`으로 정합니다. 주지 않으면 Chromium 하나이고, `--all-engines`면 세 엔진을 모두 실행합니다.

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo test ui core` | 코어 화면의 E2E(가짜 API) | 엔진마다 13~20분 |
| `./kasl-repo test ui demo` | 데모 사이트 화면의 E2E(가짜 API). 공개 화면 프로젝트는 `--project=public-chromium` 등 | 엔진마다 4~7분 |
| `./kasl-repo test e2e demo` | 데모를 실제로(PostgreSQL 18, imgproxy와 함께) 실행하고 E2E를 실행한 뒤 중지합니다. 매번 빈 DB입니다. `-- <Playwright 인자>`를 넘길 수 있습니다 | 엔진 하나에 약 10~24분(PC의 부하에 따라) |
| `./kasl-repo pull images` | 개발용 컨테이너 이미지(브라우저, 검사 도구, 개발용 서비스)를 미리 받습니다. `./kasl-repo pull images browsers`처럼 묶음 하나만 받을 수도 있습니다: `browsers`는 화면 E2E의 브라우저, `checks`는 검사 도구의 고정 이미지(gitleaks, shellcheck·Caddy·HAProxy, semgrep·hadolint·actionlint. squawk·zizmor는 이미지가 아니라 uv로 받으므로 제외됩니다), `services`는 개발용 컨테이너의 이미지입니다. 이미 있는 것은 받지 않고, 하나라도 받지 못하면 1로 끝납니다. 이 PC에서 빌드하는 리눅스 검사·설명서 브라우저 이미지는 받지 않습니다(사용하는 명령이 처음 실행될 때 빌드합니다) | 받는 크기에 따라(브라우저 약 3GB) |

## 검사

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo check all` | 전체 검사: 포맷, 빌드, 테스트, 화면 E2E, 배포·새 사이트 검사, 정적 분석. 요약의 "건너뛴 검사"를 확인합니다. 화면 E2E와 실제 서버 E2E는 기본이 Chromium이고 `--all-engines`면 세 엔진입니다. 릴리스·공개 전에는 `--strict`(세 엔진 포함). 단계를 나눠 실행할 때 선택한 단계의 건너뜀만 실패로 치려면 `--fail-on-skipped`입니다. 단계 선택은 `--only`·`--skip`, 동시 작업 수의 상한은 `--jobs N`, 단계 목록은 `--list`. `--public-tree`는 공개 트리를 꺼내 그 안에서 `--strict`로 실행합니다. 리눅스에서 실행합니다. Windows·macOS에서는 권하지 않습니다. 단계와 옵션은 [daily-work.md](daily-work.md#전체-검사-kasl-repo-check-all) | 유지보수자의 리눅스 개발 VM에서 세 엔진이면 약 47분. 기본(Chromium)은 재지 않았고 25~30분으로 예상합니다 |
| `./kasl-repo check os` | Windows·macOS에서 OS에 따라 달라지는 경로를 기존 명령(`doctor` → `build` → `test new-site --image --with-demo --check-generated` → `test e2e demo --project=chromium` → `test ui demo --project=chromium` → `check deploy`)으로 차례로 확인합니다. 첫 실패에서 중단되고, 통과하면 `scripts/os-checked.txt`에 추가할 결과 한 줄을 찍습니다 | Windows 16GB PC에서 1.5~2시간 |
| `./kasl-repo check leaks` | 공개하면 안 되는 내용을 찾습니다(gitleaks, 비밀 값·개인정보 형식, 내부 주소, 금지 단어). 설정은 `.gitleaks.toml`과 `scripts/public/` | 1분 안쪽 |
| `./kasl-repo check code` | 정적 분석(semgrep과 규칙의 샘플, hadolint, 사이트 템플릿과 저장소(`.github/workflows/`) 워크플로의 actionlint·zizmor). 예외는 그 줄에 `nosemgrep: <규칙 id> -- <이유>` | 약 30초 |
| `./kasl-repo check deploy` | 배포 파일과 서버 스크립트를 정적으로 검사합니다. 리눅스 검사 컨테이너(Ubuntu LTS) 안에서 실행됩니다. 서버에 설치하거나 실행하지 않습니다 | 약 4분 |
| `./kasl-repo check schema-sql` | 스키마 변경 SQL을 검사합니다(이름·번호, squawk, 릴리스된 파일, 릴리스하지 않은 KASL 모듈 파일의 첫 줄 표시). 점검 표시가 있는 새 파일이 있으면 이 버전의 업그레이드 안내에 점검 모드 배포 항목이 필요합니다. 릴리스된 파일 목록은 `scripts/migrations-released.txt`, 제외 목록은 `scripts/squawk-baseline.txt` | 몇 초 |
| `./kasl-repo check public-api` | 사이트용 API 목록(`scripts/public-api/`: Java 타입과 멤버, 프론트 export, `kasl.*` 설정)을 직전 릴리스(`scripts/public-api-released.txt`)와 비교합니다. 깨지는 변경의 이름이 이 버전의 업그레이드 안내에 없으면 실패합니다. 빌드하지 않습니다([daily-work.md](daily-work.md#사이트용-api-목록-kasl-repo-check-public-api)) | 몇 초 |
| `./kasl-repo check squashed-schema-sql` | 스키마 변경 파일을 `V1`로 합친 뒤, 합치기 전(`--compare-with <git 커밋>`, 기본 `HEAD`)과 지금의 DB 스키마가 같은지 `pg_dump`로 비교합니다(첫 릴리스 전에만 사용합니다). 덤프는 `build/check-schema-squash/` | — |
| `./kasl-repo check dependency-locks` | 잠금 파일이 의존성과 맞는지 확인합니다(백엔드 뒤에 프론트) | 변경된 것이 없으면 몇 초, 다시 돌면 약 6분 |
| `./kasl-repo check dependency-locks backend` | 빈 Gradle 캐시로 빌드해 의존성 검증 파일에 누락된 항목이 없는지 확인합니다 | 다시 돌면 약 6분 |
| `./kasl-repo check dependency-locks frontend` | `package-lock.json`이 `package.json`과 맞는지 확인합니다(설치하지 않습니다) | 몇 초 |
| `./kasl-repo check pins` | Dependabot이 보지 못하는 고정 버전(`scripts/pins.txt`)에 배포 뒤 7일이 지난 새 버전이나 같은 태그의 새 빌드가 있는지, 고정한 이미지에 수정할 수 있는 HIGH 이상 취약점이 있는지 알립니다. 고정 값은 변경하지 않습니다. 이미지 검사를 제외하려면 `--no-scan`입니다. 결과가 날짜에 따라 달라 전체 검사에는 포함하지 않았습니다 | 유지보수자의 리눅스 개발 VM에서 약 5분(이미지 검사 포함) |
| `./kasl-repo check laws` | 반영한 법령·고시(`scripts/laws.txt`)의 번호와 시행일이 국가법령정보센터의 현행과 같은지, 모르는 시행 예정이 있는지, 원문을 다시 대조할 때가 됐는지 알립니다. 아무것도 수정하지 않습니다. 조회에는 등록한 PC와 환경 변수 `KASL_LAW_API_KEY`가 필요하고, 날짜만 확인하려면 `--offline`입니다. 결과가 날짜에 따라 달라 전체 검사에는 포함하지 않았습니다([daily-work.md](daily-work.md#법령-확인-kasl-repo-check-laws)) | `--offline`은 몇 초 |
| `./kasl-repo check manual operator` | 운영자 설명서 원고를 검사합니다(브라우저 없이) | — |

## 의존성

의존성을 변경한 뒤에 실행하고, 새 항목의 sha256을 대조한 다음 잠금 파일·검증 파일을 함께 커밋합니다([daily-work.md](daily-work.md#의존성을-바꿀-때)).

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo update dependency-locks` | 백엔드와 프론트의 잠금 파일을 다시 생성합니다 | 아래 둘의 합 |
| `./kasl-repo update dependency-locks backend` | Gradle 잠금 파일과 의존성 검증 파일(빈 Gradle 캐시로)을 다시 생성하고 엄격한 검증으로 확인합니다 | 수 분 |
| `./kasl-repo update dependency-locks frontend` | `frontend/package-lock.json`을 다시 생성합니다(`npm install`) | — |
| `./kasl-repo update password-list` | 회원 비밀번호 검사의 흔한·유출 비밀번호 목록을 공개 목록에서 다시 만듭니다(KASL 버전을 업그레이드할 때). 원본은 커밋·SHA-256으로 고정한 공개 목록이고 받은 파일은 임시 폴더에서 글자로만 읽습니다. 고정값을 그대로 두면 같은 파일이 만들어지므로, 릴리스마다 원본(SecLists)이 갱신됐는지 먼저 확인하고 변경되었으면 `PasswordListCommand`의 고정값과 라이선스를 함께 수정한 뒤 실행합니다 | — |

## 새 사이트와 패키지

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo new site <폴더>` | 이 작업 트리의 KASL 패키지로 새 사이트를 만듭니다(질문에 답하거나 `--set 이름=값 … --yes`). 패키지를 이미 만들었으면 `--skip-build` | 몇 분 |
| `./kasl-repo build packages` | 새 사이트가 사용할 KASL 패키지(Maven 모듈·Gradle 플러그인 → `build/repo`, npm 패키지 파일 → `build/npm`)와 릴리스 첨부 파일(`build/release`: Maven 저장소 묶음 zip, npm 패키지 파일 둘, 생성기 jar, `SHA256SUMS`)을 만듭니다 | — |
| `./kasl-repo update public-api` | 사이트용 API 목록(`scripts/public-api/`)을 지금 코드로 만듭니다. 처음 한 번 실행하고, 그 뒤로는 `./kasl-repo build`가 다시 만드므로 전체 빌드 없이 목록만 확인할 때 사용합니다 | 약 1분 |
| `./kasl-repo test new-site` | 새 사이트를 만들어 빌드하고 시작해 봅니다. 사이트 템플릿을 수정한 뒤 실행합니다. 템플릿의 생성 파일이 변경되면 다시 만들고 알립니다. 앱 이미지와 릴리스 빌드까지는 `--image`, 샘플 기능과 게시판 모듈을 얹어 보기는 `--with-demo` | 약 9분 |
| `./kasl-repo test upgrade` | 업그레이드 테스트: 지난 버전의 기준선을 복원하고 스키마 변경을 적용한 뒤 앱을 시작합니다. 기준선은 `scripts/upgrade/` | 약 2분 |

## 릴리스, 설명서, 서버 도구

| 명령 | 하는 일 | 시간 |
| --- | --- | --- |
| `./kasl-repo release freeze` | 릴리스할 버전으로 스키마 변경 파일, 업그레이드 기준선, 템플릿 지문, 사이트용 API 목록을 고정합니다. 하나라도 실패하면 변경한 것을 되돌립니다(`scripts/upgrade/README.md`). 태그 직전에. 버전은 세 자리(`release freeze 0.1.0`)만 받습니다. 마이너 릴리스(`x.y.0`)는 먼저 `scripts/os-checked.txt`의 Windows·macOS `check os` 기록을 보고, 없거나 그 뒤로 OS에 따라 달라지는 파일이 변경되었으면 중단됩니다. 모든 릴리스는 `README.md`, `docs/status.md`, npm 패키지의 README에 기재한 지금 버전이 릴리스할 버전과 같은지와 법령 확인 조건도 확인합니다([daily-work.md](daily-work.md#법령-확인-kasl-repo-check-laws)) | — |
| `./kasl-repo release npm-plan` | npm 레지스트리를 확인하고 이번 버전을 단계 배포로 올릴지(첫 버전, 유지보수자가 npm에서 승인하면 공개) 신뢰된 배포로 올릴지(그 뒤) 정합니다. 아무것도 올리지 않습니다. 릴리스 워크플로가 호출합니다. 버전은 세 자리(`release npm-plan 0.1.0`) | 몇 초 |
| `./kasl-repo build public-tree [<폴더>]` | 공개 저장소에 업로드할 트리를 지금 커밋에서 꺼냅니다(기본 `build/public-tree`). 공개하지 않는 경로(`scripts/public/exclude.txt`)를 제외하고, 금지 단어·자리 표시(`scripts/public/placeholders.txt`)·`NOTICE`의 저작권자 줄을 확인해 하나라도 걸리면 만들지 않습니다. 커밋과 push는 사람이 합니다. 그 트리의 전체 검사는 `./kasl-repo check all --public-tree` | — |
| `./kasl-repo build manual operator` | 운영자 설명서 PDF를 만듭니다(`build/manual/operator.pdf`). 한글 글꼴과 한국어 UI 언어를 추가한 컨테이너의 브라우저를 사용합니다(이미지는 처음 한 번 빌드합니다). 원고와 만드는 법은 [docs/manual/README.md](../manual/README.md) | — |
| `./kasl-repo build server-tools` | 서버에 업로드할 서버 도구 번들을 만듭니다 | — |

## 명령 자체에 대해

| 명령 | 하는 일 |
| --- | --- |
| `./kasl-repo help` | 구역별 명령 목록. `./kasl-repo help <명령>`은 그 명령의 사용법 |
| `./kasl-repo --list` | 한 줄에 명령 하나와 한 줄 설명(스크립트용) |

## Windows에서

- PowerShell: `./kasl-repo`를 `.\kasl-repo.cmd`로, `./gradlew`를 `.\gradlew.bat`로 바꿔 읽습니다. 예: `.\kasl-repo.cmd build backend`.
- 명령 프롬프트: `kasl-repo build backend`.
- 환경 변수를 한 번만 줄 때: PowerShell은 `$env:KASL_TEST_JVMS=2; .\kasl-repo.cmd build backend`.
- 자세한 것은 [windows.md](windows.md).

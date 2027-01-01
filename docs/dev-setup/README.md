# 개발 환경 준비

KASL 저장소를 처음 받는 개발자가 빈 PC에서 도구를 갖추고, 저장소를 받아 빌드와 테스트를 통과시키고, 데모 사이트를 실행해 보는 안내입니다. KASL로 사이트를 만드는 개발자는 [사이트 안내](../site-guide/README.md)를 참고합니다. Java(Spring Boot)와 React(TypeScript)를 다뤄 본 개발자를 독자로 삼습니다.

## 먼저 읽을 문서

1. 아래 "OS 선택"에서 자기 OS의 문서를 하나 선택합니다. **그 문서 하나만 위에서 아래로 따라 하면** 도구 설치부터 첫 빌드, 데모 실행해 보기까지 끝납니다(화면 테스트는 선택). 다른 문서로 가야 할 때는 그 자리에서 링크합니다.
2. 준비가 끝난 뒤: [ide.md](ide.md)(IDE 설정), [daily-work.md](daily-work.md)(커밋 전 할 일, 의존성 변경, 전체 검사).
3. 명령의 목록: [commands.md](commands.md)(`./kasl-repo` 치트 시트). 명령이 무엇을 하는지 자세히 알고 싶을 때: [build-and-run.md](build-and-run.md).

- push하기 전의 검사는 개발자가 직접 실행합니다. 전체 검사를 누가 어디에서 실행하는지는 [daily-work.md](daily-work.md#전체-검사-kasl-repo-check-all)에 있습니다.
- 파일 경로는 모두 저장소 맨 위 폴더(이 문서에서는 "루트")에서부터 표기합니다.
- 내용은 2026년 12월의 저장소와 각 도구의 공식 문서를 기준으로 했습니다. 도구의 버전이 변경되면 명령이 달라질 수 있습니다.

## OS 선택

| 순서 | OS | 따라 할 문서 | 검증 여부 |
| --- | --- | --- | --- |
| 1 | 리눅스 (Fedora, Ubuntu) | [linux.md](linux.md) | Fedora 45 aarch64 한 대에서 문서의 모든 절과 전체 검사를 확인했습니다. Ubuntu와 x86_64 PC는 실행해 보지 않았습니다([linux.md](linux.md) 16절) |
| 2 | macOS | [macos.md](macos.md) | Homebrew와 podman machine 기준. Apple Silicon Mac 한 대에서 확인했습니다. Intel Mac은 실행해 보지 않았습니다([macos.md](macos.md) 16절) |
| 3 | Windows | [windows.md](windows.md) | PowerShell에서 직접, Podman Desktop(podman machine, WSL2) 기준. WSL2 안에 저장소를 둘 필요는 없습니다. Windows 11 PC 한 대에서 `doctor`, 백엔드 빌드, 새 사이트 검사, 실제 서버 E2E를 실행해 보았습니다. 프론트 검사와 전체 검사는 실행해서 발견한 실패를 수정했고, 수정한 뒤 통과를 다시 확인하지 않았습니다([windows.md](windows.md) 16절) |
| — | Windows의 WSL2 안 리눅스 | [linux.md](linux.md) "WSL2에서" | 리눅스 문서를 따르되 systemd를 활성화하고 저장소를 WSL 파일 시스템에 둡니다. 실행해 보지 않았습니다 |

가장 많이 실행해 본 것은 리눅스입니다. 릴리스·공개 전의 `--strict` 검사는 리눅스에서 실행하므로 리눅스를 권합니다.

## 꼭 맞출 것: 버전 조건

지켜야 하는 것은 **버전 조건**뿐입니다. 설치 방법은 권장이며, 버전 조건만 맞으면 다른 방법(배포판 패키지, 공식 설치 파일, nvm 등)으로 설치해도 됩니다. 설치 순서와 확인은 OS 문서가 안내하고, 저장소를 받은 뒤에는 `./kasl-repo doctor`(Windows `.\kasl-repo.cmd doctor`)가 한 번에 점검합니다.

| 도구 | 버전 조건 | 근거 | 권장 설치 방법 |
| --- | --- | --- | --- |
| JDK | 25. 실행만 하는 JRE가 아니라 컴파일러가 든 JDK | `gradle/libs.versions.toml`(`java = "25"`), 공통 Gradle 플러그인의 toolchain | OS 문서의 2절(리눅스·macOS는 [SDKMAN!](https://sdkman.io/)) |
| Node.js, npm | Node 24 LTS 기준. 22.12 이상 25 미만, npm 10 이상 (22는 지원이 끝나는 2027-04까지 당분간 허용) | `frontend/package.json`의 `engines`, `frontend/.nvmrc`(24.24.0) | OS 문서의 3절([fnm](https://github.com/Schniz/fnm)) |
| Podman | 루트 없는(rootless) 모드. 리눅스는 사용자 소켓, macOS·Windows는 podman machine | 통합 테스트가 Testcontainers로 PostgreSQL 18을 실행합니다 | OS 문서의 4절(리눅스는 배포판 패키지) |
| uv | 조건 없음 | squawk(`check schema-sql`)와 zizmor(`check code`)를 고정한 버전으로 받아 실행합니다 | [uv 공식 설치 방법](https://docs.astral.sh/uv/getting-started/installation/) |
| git | 조건 없음 | 공개 준비 검사, 서버 도구 번들, 전체 검사의 `--clean-clone`이 사용합니다 | 배포판 패키지, Git for Windows |
| Gradle | 9.9.4 | `gradle/wrapper/gradle-wrapper.properties` | 설치하지 않습니다. `./gradlew`가 받습니다 |

그 밖의 검사 도구(gitleaks, squawk, shellcheck, Caddy, semgrep, hadolint, actionlint, zizmor, 브라우저)는 설치하지 않습니다. 검사가 고정한 버전을 처음 실행할 때 받습니다(아래 "참고").

## 다음에 읽을 문서

| 문서 | 내용 |
| --- | --- |
| [commands.md](commands.md) | `./kasl-repo` 명령의 치트 시트: 명령마다 한 줄 설명과 대략 걸리는 시간 |
| [build-and-run.md](build-and-run.md) | `./kasl-repo build`(백엔드 `./gradlew build`와 프론트 `npm run check`)가 하는 일과 실패 유형, 개발용 컨테이너·데모 사이트·화면 테스트의 자세한 동작 |
| [ide.md](ide.md) | (준비가 끝난 뒤) STS(이클립스)와 VS Code 설정: 포맷 프로필, 이클립스 컴파일러가 하지 않는 검사, VS Code 확장과 설정 |
| [daily-work.md](daily-work.md) | (준비가 끝난 뒤) 일상 작업: 커밋 전 할 일, 레시피의 검사를 KASL 저장소에서 실행하기, 공개 API와 템플릿을 변경할 때의 약속, 의존성을 변경할 때, OS 확인 `./kasl-repo check os`, 전체 검사 `./kasl-repo check all`, 자주 막히는 곳 |
| [README.md](../../README.md) | KASL의 소개와 핵심 가치, 주요 기능, 지원 범위 |
| [docs/recipes/](../recipes/README.md) | 데모 사이트에 기능을 추가하는 방법. 기능을 추가한 뒤의 검사 순서는 [checks.md](../recipes/checks.md) |

## 참고: 버전 조건의 근거와 도구

처음 따라 할 때는 읽지 않아도 됩니다.

설치하지 않는 검사 도구의 버전은 다음 파일에 고정되어 있습니다. 모두 사용하는 검사가 처음 실행될 때 받고(인터넷 필요), 이 PC에 설치해 둔 같은 도구는 사용하지 않습니다(버전이 PC마다 달라 결과가 달라지지 않게). 받지 못하면 그 검사만 "건너뛴 검사"로 기록되고 `--strict`는 실패합니다. 이미지를 미리 받으려면 `./kasl-repo pull images`입니다.

| 파일 | 고정한 것 |
| --- | --- |
| `tools/kasl-devtools/src/main/resources/kasl/check-images.env` | gitleaks·shellcheck·semgrep·hadolint·actionlint 이미지(버전과 여러 아키텍처 목록의 다이제스트), squawk·zizmor의 PyPI 버전(`PYPI_SQUAWK` 등). squawk와 zizmor는 uv로 받습니다(`uv tool run --isolated --exclude-newer <날짜>`, 날짜는 같은 파일의 `PYPI_EXCLUDE_NEWER`). uv가 없으면 그 검사가 건너뛴 검사로 기록됩니다(squawk가 없으면 `check schema-sql`은 파일 이름·번호만 확인합니다) |
| `infra/server/deploy/images.env`(운영 이미지 목록) | `check deploy`의 Caddy·HAProxy. ⑥-4~⑥-7의 소켓 활성화 실험은 이 Caddy 이미지를 리눅스 검사 컨테이너 이미지에 붙여 그 안에서 실행됩니다 |
| kasl-devtools의 `kasl/dev-images.env` | 브라우저 컨테이너 이미지(`IMAGE_BROWSERS`, 약 3GB. 버전은 `@playwright/test`와 같아야 합니다)와 개발용 컨테이너의 이미지([build-and-run.md](build-and-run.md#브라우저-컨테이너)) |
| `tools/kasl-repo-tools/src/main/linux-check/Containerfile` | 리눅스 검사 컨테이너 이미지. 받지 않고 이 PC에서 빌드합니다(아래 "OS마다 다른 것") |

- 컨테이너 엔진은 **Podman만 지원하고 검증합니다.** Docker(Desktop, Engine)는 안내하지 않고 검증하지도 않습니다. 사용하는 것을 금지하지는 않지만, Docker Desktop은 일정 규모 이상의 조직에 유료이므로 라이선스 조건을 스스로 확인합니다. 개발용 명령은 `podman` 명령을 직접 호출하므로 Docker만으로는 `./gradlew build`의 통합 테스트 정도만 실행할 수 있습니다.
- `gradle.properties`가 Gradle의 JDK 자동 다운로드를 비활성화해 두었습니다(`org.gradle.java.installations.auto-download=false`). JDK 25를 먼저 설치해야 빌드가 시작됩니다. 비활성화해 둔 이유는 셋입니다. ① 활성화하면 맞는 JDK가 없을 때 Gradle이 JDK 전체를 인터넷에서 받아 바로 컴파일러로 사용하는데, 이 JDK는 의존성 잠금과 sha256 검증(`gradle/verification-metadata.xml`)의 대상이 아니라 빌드의 핵심 도구가 검증 없이 들어오는 길이 됩니다. ② 현재 Gradle은 받을 곳을 정하는 플러그인(foojay toolchain resolver 등)을 따로 두어야 내려받는데 KASL은 두지 않았으므로, 활성화해도 받지 못하고 알기 어려운 오류로 끝납니다. 비활성화해 두면 "Java 25 toolchain을 찾지 못한다"로 분명히 중단됩니다. ③ 개발 PC·CI·서버 빌드가 모두 OS 패키지나 SDKMAN!으로 직접 설치하고 버전을 확인한 JDK를 사용하게 합니다. 새 사이트의 `gradle.properties`에도 같은 설정이 들어갑니다.
- Java 컴파일은 Gradle 데몬 안에서 합니다. 그래서 `gradle.properties`의 `org.gradle.jvmargs`에 javac 내부 패키지를 여는 인자(`--add-exports=jdk.compiler/…`, `--add-opens=jdk.compiler/…`)가 있고, `gradle/gradle-daemon-jvm.properties`(`toolchainVersion=25`)가 데몬 JVM을 컴파일 툴체인과 같은 버전으로 선택합니다(받을 곳을 지정하지 않아 데몬 JVM도 내려받지 않습니다). 하나라도 누락되면 컴파일이 별도 프로세스(`Gradle Worker Daemon`)로 돌고, 그 프로세스는 셸·작업 트리마다 환경 변수가 다르면 빌드마다 새로 시작되어 데몬이 사는 동안 남습니다. 이때 `compileJava`가 무엇을 수정할지 알리며 실패합니다. IDE(STS·VS Code)도 같은 `gradle.properties`로 데몬을 실행하므로 따로 설정할 것이 없습니다.
- `frontend/.npmrc`의 `engine-strict=true` 때문에 버전 조건 밖의 Node에서는 `npm ci`가 설치를 중단합니다. 같은 파일의 `ignore-scripts=true` 때문에 의존성의 설치 스크립트는 실행되지 않습니다. 설치 스크립트가 꼭 필요한 의존성을 추가하면 그 패키지만 `npm rebuild <이름>`으로 실행합니다.
- 홀수 버전(23, 25)은 LTS가 되지 않으므로 받지 않습니다. 버전 조건의 위 끝(25 미만)이 그것을 제외합니다.
- fnm을 셸마다 `fnm env`로 활성화하는 대신 고정 경로 `~/.local/share/fnm/aliases/default/bin`(macOS·Windows는 `fnm env`가 안내하는 fnm 폴더의 `aliases/default`)을 PATH 앞에 두어도 됩니다. `fnm default <버전>`이 가리키는 버전이 IDE, 비대화형 셸, Gradle에도 같게 적용됩니다.
- 받은 Node를 확인하려면 [Node.js 배포처](https://nodejs.org/dist/)의 그 버전 폴더에서 `SHASUMS256.txt`와 `SHASUMS256.txt.sig`를 받아, [nodejs/release-keys](https://github.com/nodejs/release-keys)의 현재 릴리스 키로 서명을 확인하고(`gpgv --keyring <키링> SHASUMS256.txt.sig SHASUMS256.txt`) tarball의 sha256을 그 목록과 비교합니다(`sha256sum -c SHASUMS256.txt --ignore-missing`). fnm이 설치한 버전은 같은 tarball을 풀어 둔 것이라 내용(`bin/node`의 sha256)을 비교할 수 있습니다.
- `./kasl-repo doctor`의 필수 항목은 JDK 25, Node 버전 조건, 루트 없는 Podman, 통합 테스트의 소켓, 설치된 Playwright의 버전, 브라우저 컨테이너 이미지입니다. 빠지거나 맞지 않으면 종료 코드 1입니다("확인 필요"는 0). 선택 항목(리눅스 검사 컨테이너 이미지, uv)은 없어도 0이고, 없으면 `check all` 요약의 "건너뛴 검사"로 적히거나 처음 실행할 때 받거나 빌드합니다.
- 개발용 명령의 실행 스크립트(루트의 `kasl-repo`, `kasl-repo.cmd`)는 Java 도구를 호출하므로 실행 스크립트 자체는 JDK 25만 있으면 됩니다. 명령에 따라 podman(`demo start`, `test e2e demo`, `test ui`, `check deploy`, `build manual operator`), node·npm(`build`, `test e2e demo`, `build manual operator`), uv(`check schema-sql`)가 필요합니다. `check code`는 podman(고정 이미지로 semgrep·hadolint·actionlint를 실행합니다)과 uv(zizmor를 받습니다)를 사용합니다. Python, jq, curl, `ss`는 필요 없습니다.
- trivy는 설치하지 않습니다. 릴리스의 이미지 SBOM과 이미지 취약점 검사(사이트의 `release build`, `check image`, KASL 저장소의 `test new-site --image`)는 KASL이 버전과 다이제스트를 고정한 공식 trivy 이미지를 Podman으로 실행합니다(처음 한 번 이미지를 받습니다). PATH에 trivy가 있어도 사용하지 않습니다.

### OS마다 다른 것

개발용 명령(검사, 개발용 컨테이너, 화면 테스트)은 Java 도구(`tools/kasl-devtools`, `tools/kasl-repo-tools`)라 리눅스·macOS·Windows에서 같은 코드가 실행됩니다. 리눅스·macOS에서는 저장소 루트의 `./kasl-repo <명령>`, Windows PowerShell에서는 `.\kasl-repo.cmd <명령>`(명령 프롬프트는 `kasl-repo <명령>`)으로 실행합니다. 명령 목록은 `./kasl-repo help`입니다.

`check deploy`의 리눅스 검사(서버 스크립트를 실제로 실행해 보는 검사, `kasl-render`로 채운 서버 파일의 검사, 셸 문법 `bash -n`, `systemd-analyze verify`, Quadlet 생성기 dry-run, `visudo`, `nft --check`)는 **모든 OS에서 운영 서버와 같은 Ubuntu LTS 컨테이너**(리눅스 검사 컨테이너) 안에서 실행됩니다. 리눅스 PC도 같은 컨테이너를 사용합니다. 이미지는 처음 한 번 이 PC에서 빌드합니다(`tools/kasl-repo-tools/src/main/linux-check/Containerfile`, 이름 `localhost/kasl-dev-linux-check:<해시>`, 몇 분 걸리고 인터넷이 필요합니다). `check deploy`가 처음 실행될 때 스스로 빌드하고, 미리 만들어 두려면 `./kasl-repo doctor`의 "리눅스 검사 컨테이너 이미지" 항목이 찍는 `podman build …`를 루트에서 실행합니다(OS 문서의 끝 절). Containerfile을 수정하면 다음 실행이 새로 빌드합니다. 옛 태그는 자동으로 삭제하지 않습니다(`podman image ls localhost/kasl-dev-linux-check`로 보고 `podman image rm`). 컨테이너에는 이 PC의 폴더를 붙이지 않습니다: 실행마다 볼륨(`kasl-dev-linuxbox-<실행 id>`)을 만들어 필요한 저장소 파일을 복사하고 그 안에서 실행한 뒤, 작업 폴더를 `build/deploy-check/box-work`로 꺼내고 볼륨을 삭제합니다. 그래서 OS와 관계없이 경로와 권한이 운영 서버와 같습니다. 컨테이너를 실행할 수 없으면(Podman 없음, 빌드 실패) 그 이유로 건너뛴 검사가 됩니다. Podman이 5보다 낮으면(볼륨의 하위 폴더 붙이기가 없습니다) 건너뛰지 않고 실패합니다. 강제로 끝난 실행이 남긴 컨테이너·볼륨은 다음 실행이 삭제합니다.

그 밖에 리눅스 호스트가 꼭 필요한 검사는 다른 OS에서 실패가 아니라 `SKIPPED: <검사>: <이유>` 줄로 남고 `./kasl-repo check all`의 요약에 "건너뛴 검사"로 기록됩니다.

| 검사 | macOS | Windows |
| --- | --- | --- |
| `test new-site` ⑫ 안의 x86_64 이미지(앱, DB) 확인 (⑪·⑫는 사이트의 `./kasl build image`·`release build`로 돌아 OS를 가리지 않습니다) | PC가 x86_64가 아니면 건너뜁니다(x86_64 에뮬레이션을 리눅스의 binfmt로만 확인합니다, [macos.md](macos.md)) | PC가 x86_64가 아니면 건너뜁니다 |

- 그래서 건너뛴 검사가 있으면 실패하는 `./kasl-repo check all --strict`(릴리스·공개 전)는 리눅스에서 실행합니다.
- Windows·macOS에서 전체 검사 통과는 목표로 두지 않고 권하지 않습니다. 대신 OS에 따라 달라지는 경로만 차례로 확인하는 `./kasl-repo check os`를 실행합니다([daily-work.md](daily-work.md#os-확인-kasl-repo-check-os)). 마이너 릴리스 전에는 실제 Windows·macOS PC에서 이것을 통과시켜 결과 줄을 `scripts/os-checked.txt`에 남깁니다.
- 어느 OS에서든 push 전에는 `./kasl-repo build`가 통과해야 합니다.
- Windows에서 "돈다"로 표기한 것은 코드가 건너뛰지 않는다는 뜻입니다. 실제로 실행해 본 것은 그 일부입니다. macOS와 Windows에서 확인한 것과 확인하지 못한 것은 각 OS 문서의 끝 절([macos.md](macos.md) 16절, [windows.md](windows.md) 16절)에 있습니다.
- 빌드와 검사는 arm64(리눅스, Apple Silicon macOS)와 x86_64(CI의 Ubuntu 러너)에서 확인했습니다. Intel Mac은 실행해 보지 않았습니다.
- 확인하지 않은 길로 진행하다 막히거나 되는 것을 확인했다면, 그 내용을 이 문서들에 추가해 다음 사람이 같은 곳에서 막히지 않게 합니다.

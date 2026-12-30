# macOS에서 개발 환경 준비

빈 Mac에 Homebrew와 podman machine으로 도구를 갖추고, 저장소를 받아 첫 빌드와 데모 실행해 보기까지 하는 절차입니다. **이 문서 하나만 위에서 아래로 차례로 따라 하면 됩니다.** 각 단계는 그 앞 단계까지 갖춘 것만 사용합니다. 10절(데모 실행해 보기)까지 되면 준비가 끝납니다. 11절(화면 테스트)은 선택입니다.

- 단계마다 무엇을 하는지, 실행할 명령, 잘 됐는지 확인하는 법, 안 될 때의 순서로 작성했습니다. "(선택)"이 붙은 것은 건너뛰어도 다음 단계가 됩니다.
- 지켜야 하는 것은 버전 조건(JDK 25, Node 24 LTS(22.12 이상 25 미만), Podman)뿐입니다. 아래의 설치 방법은 권장이고, 조건과 근거는 [README.md](README.md#꼭-맞출-것-버전-조건)에 있습니다.
- 명령은 macOS의 기본 셸 zsh 기준입니다.
- 실제로 실행해 본 환경과 확인하지 않은 것은 끝의 [16절](#16-확인한-환경과-확인하지-못한-것)에 있습니다. 요약: Apple Silicon Mac 한 대에서 이 문서의 절차로 `doctor`, 백엔드 빌드, 화면 E2E, 실제 서버 E2E, 전체 검사의 모든 단계가 돌았습니다. Intel Mac은 실행해 보지 않았습니다.
- 명령의 목록은 [commands.md](commands.md)에 있습니다.

## 필요한 것

| 항목 | 크기 |
| --- | --- |
| 디스크 | 10절까지 약 8GB(Gradle 캐시와 의존성 약 3GB, 프론트 의존성 약 1GB, 빌드 결과 약 2GB, 개발용 컨테이너 이미지 약 1GB, JDK·Node). 11절의 브라우저 이미지가 약 3GB, 전체 검사의 검사 도구 이미지가 약 2GB를 더 사용합니다. 이미지는 podman machine의 디스크에 들어갑니다. 유지보수자의 리눅스 개발 VM에서 잰 크기를 더한 어림값입니다 |
| 메모리 | podman machine에 따로 줍니다. 확인한 크기는 CPU 7·메모리 6144MiB입니다(4-2). 테스트는 Mac과 머신의 메모리에 맞춰 동시에 실행되는 수를 줄입니다(14절) |
| 시간 | 확인한 Mac에서 첫 백엔드 빌드가 받는 시간을 제외하고 4분쯤이었습니다. 11절의 화면 테스트는 세 엔진 모두 실행하면 한 시간이 넘습니다 |
| 인터넷 | 처음 빌드와 검사가 Gradle·npm 의존성과 컨테이너 이미지를 받습니다. 받은 뒤에는 캐시를 사용합니다 |
| 권한 | 명령줄 도구와 Homebrew·Podman 설치에 관리자 암호를 물을 수 있습니다. 나머지는 일반 사용자로 합니다 |

## 1. 명령줄 도구와 Homebrew

git 등이 포함된 명령줄 도구와 Homebrew를 설치합니다.

```
xcode-select --install
```

Homebrew가 없으면 [brew.sh](https://brew.sh/)의 설치 명령으로 설치합니다.

확인: `git --version`과 `brew --version`이 버전을 찍습니다.

## 2. JDK 25

컴파일러가 든 JDK 25를 설치합니다. Gradle은 JDK를 스스로 받지 않으므로 이것이 없으면 빌드가 시작되지 않습니다.

**권장: SDKMAN!** (설치 명령 끝을 `zsh`로 지정합니다)

```
curl -s "https://get.sdkman.io" | zsh
```

새 터미널을 연 뒤:

```
sdk list java                  # 25로 시작하는 식별자를 선택한다
sdk install java 25.0.<n>-tem  # 끝의 tem은 Temurin 빌드
java -version
javac -version
```

확인: 두 명령이 모두 `25.`로 시작하는 버전을 찍습니다. 설치할 때 기본으로 사용할지 물으면 Y로 답합니다.

다른 설치 방법(Homebrew cask, Adoptium `.pkg`)은 [15절](#15-설치-방법의-다른-길)에 있습니다.

출처: [SDKMAN! 설치](https://sdkman.io/install/)

## 3. Node.js 24

fnm으로 Node 24.24.0(저장소 `frontend/.nvmrc`의 버전)을 설치하고 기본 버전으로 둡니다.

**권장: fnm**

```
brew install fnm
```

`~/.zshrc`에 한 줄을 둡니다.

```
eval "$(fnm env --use-on-cd --version-file-strategy=recursive --shell zsh)"
```

새 터미널을 연 뒤:

```
fnm install 24.24.0
fnm default 24.24.0
node --version         # v24.24.0
npm --version          # 10 이상
```

확인: `node --version`이 `v24.24.0`을 찍습니다. 저장소 루트에는 `.nvmrc`가 없어서, 루트에서 실행하는 개발용 명령, IDE, Gradle이 사용하는 Node는 `fnm default`가 정합니다.

안 되면: `node`를 찾지 못하면 `~/.zshrc`를 수정한 뒤 새 터미널을 열었는지 확인합니다. 설정의 뜻과 다른 설치 방법은 [15절](#15-설치-방법의-다른-길)에 있습니다.

출처: [fnm](https://github.com/Schniz/fnm)

## 4. Podman과 podman machine

macOS에서는 Podman이 작은 리눅스 VM(podman machine)을 실행해 그 안에서 컨테이너를 실행합니다. Podman을 설치하고, 머신을 만들고, 통합 테스트가 사용할 소켓을 설정합니다.

### 4-1. Podman 설치

Podman 공식 문서는 podman.io나 GitHub 릴리스의 설치 파일을 권합니다. 설치 파일로 설치하거나 `brew install podman`을 사용합니다(Homebrew는 커뮤니티가 관리하는 방법입니다).

확인: 새 터미널에서 `podman --version`이 버전을 찍습니다.

### 4-2. 머신 만들기

컨테이너(통합 테스트의 PostgreSQL, 개발용 컨테이너, 화면 E2E의 브라우저, 리눅스 검사 컨테이너)는 모두 이 머신 안에서 실행됩니다. 확인한 크기는 CPU 7·메모리 6144MiB입니다. Mac에 여유가 있으면 이 크기로 만듭니다.

```
podman machine init --cpus 7 --memory 6144
podman machine start
podman info
```

확인: `podman info`가 오류 없이 끝나고, `podman info --format "{{.Host.CPUs}} {{.Host.MemTotal}}"`가 머신의 CPU 수와 메모리(바이트)를 찍습니다.

- 머신은 루트 없는(rootless) 기본값으로 둡니다.
- 크기를 나중에 변경하려면 `podman machine stop`, `podman machine set --cpus <수> --memory <MiB>`, `podman machine start`.
- Mac을 다시 켠 뒤에는 `podman machine start`로 머신을 다시 실행합니다.

### 4-3. 테스트가 쓸 소켓을 알려 주기

macOS에서는 빌드가 Podman 소켓을 스스로 찾지 못합니다. Testcontainers 문서가 podman machine에 안내하는 두 줄을 `~/.zshrc`에 추가합니다(4-2에서 머신을 만든 뒤라야 첫 줄이 경로를 읽습니다).

```
export DOCKER_HOST=unix://$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}')
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

확인: 새 터미널에서 `echo "$DOCKER_HOST"`가 `unix://`로 시작하는 경로를 찍습니다.

출처: [Podman 설치](https://podman.io/docs/installation), [Testcontainers: Supported Docker environments](https://java.testcontainers.org/supported_docker_environment/)

## 5. uv

uv를 설치합니다. 스키마 변경 SQL 검사와 정적 분석(`check code`)이 uv로 고정한 버전의 squawk와 zizmor를 받아 실행합니다. 다른 검사 도구(gitleaks, shellcheck, Caddy)는 설치하지 않습니다: 검사가 처음 실행될 때 고정한 버전을 스스로 받습니다.

```
brew install uv
```

확인: `uv --version`이 버전을 찍습니다.

출처: [uv 설치](https://docs.astral.sh/uv/getting-started/installation/)

## 6. 저장소 받기

홈 폴더(`/Users/…`) 아래에 받습니다. `check deploy`의 shellcheck 등 저장소를 컨테이너에 붙이는 검사는 podman machine이 나눠 받은 폴더(기본 `/Users`) 안의 저장소만 붙일 수 있습니다.

```
cd ~
git clone https://github.com/isaacwell/kasl kasl
cd kasl
```

- 이제부터 명령은 저장소 맨 위 폴더(루트)에서 실행합니다. 프론트 명령만 `frontend/`에서 실행합니다.
- Gradle은 설치하지 않습니다. 루트의 `./gradlew`가 정해진 버전(9.9.4)을 받아 사용합니다.

확인: `cat frontend/.nvmrc`가 3절에서 설치한 `24.24.0`을 찍습니다. 다르면 그 버전으로 3절의 `fnm install`, `fnm default`를 다시 합니다.

## 7. 설치 확인: `doctor`

지금까지 설치한 것을 한 번에 점검합니다.

```
./kasl-repo doctor
```

처음 실행할 때 실행 스크립트가 개발용 명령을 빌드하므로 잠시 걸립니다(`./gradlew --quiet :kasl-repo-tools:installDist`).

확인: 맨 아래에 `결과: 필수 항목 6개를 모두 갖췄습니다`로 시작하는 줄이 표시되고 종료 코드가 0입니다. 이 시점에는 다음 둘이 `[확인 필요]`로 표시되는 것이 정상입니다.

- `Playwright 버전`: 9절의 프론트 검사가 프론트 의존성을 설치한 뒤에 통과합니다.
- `브라우저 컨테이너 이미지`: 11절의 화면 테스트가 처음 실행될 때 받습니다.

`(선택)`이 붙은 항목(리눅스 검사 컨테이너 이미지, uv)은 없어도 됩니다.

안 되면: 항목 아래의 "설치·조치"에 이 OS에서 실행할 명령이 찍힙니다. `컨테이너 소켓(DOCKER_HOST)`이 없음이면 4-3을 한 뒤 **새 터미널**에서 다시 실행합니다. `Podman`이 문제면 `podman machine start`.

## 8. 첫 백엔드 빌드

포맷 검사, 컴파일, 단위·통합 테스트, API 명세 내보내기까지 합니다. 처음에는 Gradle, 의존성, `postgres:18` 이미지를 받아 오래 걸립니다(확인한 Mac에서 4분쯤, 받는 시간 제외).

```
./kasl-repo build backend
```

확인: 끝에 `BUILD SUCCESSFUL`이 표시됩니다. 빌드 앞쪽의 `테스트 JVM: 동시에 N개까지(…)` 줄은 동시에 실행하는 테스트 수입니다([14절](#14-알아-둘-것)).

안 되면:

- 통합 테스트가 "컨테이너 환경을 찾지 못한다"며 실패하면 머신이 떠 있는지(`podman machine start`), 이 터미널에 `DOCKER_HOST`가 있는지(4-3) 확인합니다.
- 통합 테스트가 컨테이너를 실행하지 못하거나 메모리 부족으로 끝나면 테스트 수를 줄입니다: `KASL_TEST_JVMS=2 ./kasl-repo build backend`.
- 그 밖의 실패 유형은 [build-and-run.md](build-and-run.md#백엔드-빌드가-실패하는-대표적인-경우)와 [13절](#13-문제-해결)에 있습니다.

## 9. 프론트 검사

```
./kasl-repo build frontend
```

`frontend/node_modules`가 없거나 `package-lock.json`과 다르면 먼저 `npm ci`를 스스로 실행합니다(`frontend/node_modules가 없어 npm ci를 먼저 실행합니다`). 그다음 `npm --prefix frontend run check`를 실행합니다.

프론트 명령은 루트에서 돌므로 이 터미널의 기본 Node(3절의 `fnm default`)로 실행됩니다. `frontend/.nvmrc`의 버전과 다르면 3절의 `fnm install`, `fnm default`를 그 버전으로 다시 합니다.

확인: 오류 없이 끝납니다(코어 빌드, 린트, 단위 테스트, 데모 검사. [build-and-run.md](build-and-run.md#프론트-kasl-repo-build-frontend)). 이어서 루트에서 `./kasl-repo doctor`를 다시 실행하면 `Playwright 버전`이 `[통과]`가 됩니다.

안 되면: `npm ci`가 엔진이 맞지 않는다며 중단되면 `node --version`을 확인합니다.

## 10. 데모 사이트 띄워 보기

데모 사이트를 이 PC에서 실행해 브라우저로 엽니다(운영 서버와는 관계없는 개발용 실행입니다). DB 등 개발용 컨테이너도 이 명령이 스스로 실행합니다.

```
./kasl-repo demo start
```

확인: 끝에 `사이트를 실행했습니다`와 주소 두 개(`사이트`, `관리자 화면`)가 표시됩니다. `사이트` 주소를 브라우저로 엽니다(컨테이너의 포트는 podman machine이 Mac의 `127.0.0.1`로 넘겨 줍니다). `./kasl-repo demo status`로 주소를 다시 확인합니다.

- 관리자 화면은 `http://localhost:<포트>/admin`이고 패스키로만 로그인합니다. 첫 관리자 설정 링크는 `cat build/run-dev/setup-link`로 확인합니다. 직접 확인할 때는 Chrome 개발자 도구의 WebAuthn 탭(가상 인증기)을 사용하면 패스키가 iCloud 키체인에 남지 않습니다([build-and-run.md](build-and-run.md#손으로-패스키를-쓸-때-가상-인증기와-초기화-뒤의-예전-패스키)).

다 확인했으면 중지합니다(11절의 실제 서버 E2E는 이것과 따로라 중지하지 않아도 됩니다):

```
./kasl-repo demo stop      # 앱과 컨테이너를 멈춘다(데이터는 남는다)
./kasl-repo demo reset     # 데이터까지 지우려면 stop 뒤에: DB 볼륨·업로드한 파일·기록과 상태 파일
```

안 되면: 앱 로그는 `build/run-dev/start-app.log`, 빌드 기록은 `build/run-dev/start-build.log`에 있습니다.

여기까지 되면 개발 환경 준비가 끝났습니다.

## 11. (선택) 화면 테스트까지 확인하기

화면을 수정하거나 push 전에 전체 검사를 실행할 것이라면 화면 테스트가 이 Mac에서 도는지 한 번 확인합니다. 가짜 API로 실행되는 화면 E2E와 실제 서버 E2E가 있습니다. 브라우저(Chromium·Firefox·WebKit)는 이 Mac에 받지 않고 Playwright 공식 컨테이너 이미지 안(podman machine)에서 실행됩니다. 이미지(약 3GB)는 처음 실행할 때 받습니다(인터넷 필요).

먼저 엔진 하나(Chromium)로 실행해 봅니다:

```
./kasl-repo test ui demo --project=chromium --project=public-chromium  # 데모 화면, Chromium 하나
./kasl-repo test e2e demo --project=chromium                            # 실제 서버 E2E, Chromium 하나
```

되면 코어 화면과 다른 엔진도 실행해 봅니다. 엔진을 정하지 않으면 Chromium 하나이고 `--all-engines`면 세 엔진입니다:

```
./kasl-repo test ui core --all-engines                           # 코어 화면, 세 엔진을 엔진마다 따로 함께
./kasl-repo test ui core --project=webkit                        # 코어 화면의 WebKit 하나
./kasl-repo test ui demo --all-engines                           # 데모, 세 엔진
./kasl-repo test ui demo --project=webkit --project=public-webkit  # 데모의 WebKit 하나
./kasl-repo test e2e demo --all-engines                          # 실제 서버 E2E, 세 엔진(띄우기 → 엔진마다 기본·점검·둘째·셋째·넷째 구성 → 내리기)
```

확인: 각 명령이 Playwright의 `passed` 요약으로 끝나고 실패가 없습니다. 시간이 오래 걸립니다: 확인한 Mac에서 전체 검사의 단계로 WebKit 약 55분, 실제 서버 E2E 약 26분이었습니다([daily-work.md](daily-work.md#대기열-예산에-맞춰-함께)). 마지막으로 `./kasl-repo doctor`를 다시 실행해 필수 항목이 모두 `[통과]`인지 확인합니다(`브라우저 컨테이너 이미지`는 이 절에서 받습니다).

안 되면: 포트, Playwright와 이미지의 버전 맞추기, 결과(trace) 위치(`build/e2e-container/<묶음>-<엔진>/`)는 [build-and-run.md](build-and-run.md#화면-테스트)에 있습니다.

## 12. 다음 단계

다음 문서는 준비가 끝난 뒤에 확인합니다.

1. IDE 설정: [ide.md](ide.md). Dock·Finder로 연 IDE는 `~/.zshrc`의 `DOCKER_HOST`를 보지 못할 수 있습니다([13절](#13-문제-해결)).
2. 커밋 전 할 일, 의존성 변경: [daily-work.md](daily-work.md). push 전에는 `./kasl-repo build`가 통과해야 합니다. OS에 닿는 코드를 고쳤거나 릴리스 전이면 `./kasl-repo check os`를 실행합니다([daily-work.md](daily-work.md#os-확인-kasl-repo-check-os)). 전체 검사(`check all`)는 리눅스에서 돌므로 macOS에서는 권하지 않습니다. 화면 E2E와 엔진을 함께 실행하는 명령의 예산은 머신 크기에도 묶입니다([14절](#14-알아-둘-것)).
3. (선택) 백엔드는 IDE에서, 화면은 Vite로 개발하기(`./kasl-repo demo dev --no-app`): [build-and-run.md](build-and-run.md#ide에서-백엔드를-실행할-때). 명령줄로 앱을 직접 실행하는 길(`demo start --no-app`)은 [build-and-run.md](build-and-run.md#개발용-컨테이너-위에-데모-앱-띄우기)
4. (선택) 백엔드 없이 화면 부품만 보기(스타일 가이드): 아래와 [build-and-run.md](build-and-run.md#백엔드-없이-화면만-스타일-가이드)

   ```
   ./kasl-repo styleguide dev              # 5330부터 빈 포트를 찾아 실행한다. Ctrl+C로 끝낸다
   ```

5. 기능 추가하기: [docs/recipes/](../recipes/README.md)

## 13. 문제 해결

| 증상 | 해결 |
| --- | --- |
| Gradle이 Java 25 toolchain을 찾지 못합니다 | 2절. `java -version`과 `javac -version`이 25인지 확인합니다 |
| 통합 테스트의 컨테이너 시작이 `Could not create/start container` … `NoHttpResponseException: localhost:2375 failed to respond`로 실패합니다 | podman machine의 API가 응답 없이 연결을 닫은 것입니다(테스트 내용과는 관계없습니다). 테스트의 컨테이너 입구(`kasl-test`의 `ContainerStarts`)가 이 경우만 잠깐 쉬고 두 번 더 실행하며 표준 오류에 `[kasl-test] … 시작을 다시 한다` 줄을 남깁니다. 그래도 실패하면 `podman machine stop`·`podman machine start`로 머신을 다시 실행합니다 |
| `lsof`가 `WARNING: can't stat() apfs file system` 경고를 찍습니다 | Time Machine 로컬 스냅숏(`/Volumes/com.apple.TimeMachine.localsnapshots/…`)을 읽지 못했다는 것으로 포트 확인과 관계없습니다. `2>/dev/null`로 숨깁니다. 포트를 사용하고 있으면 `COMMAND PID …` 머리줄과 그 포트를 연 프로그램이 표시됩니다 |
| Dock·Finder로 연 IDE에서 실행한 통합 테스트만 소켓을 못 찾습니다 | 그렇게 연 IDE는 `~/.zshrc`의 `DOCKER_HOST`를 보지 못합니다. 터미널에서 IDE를 엽니다(`open -a "IntelliJ IDEA"`, `code .`). Podman Desktop을 쓴다면 도커 호환 도우미(`/var/run/docker.sock`을 Podman 소켓으로 연결하는 것)를 활성화하는 길도 있습니다(확인하지 않았습니다) |
| 관리자 로그인 선택 창에 같은 이름(`dev-owner`·`e2e-owner`)의 패스키가 여럿 표시됩니다 | iCloud 키체인에 등록했다면 데모 데이터를 삭제하고(`demo reset`) 다시 실행할 때마다 예전 패스키가 쌓입니다. 암호 앱에서 `localhost` 항목을 찾아 편집 → 삭제합니다(로그인 화면의 "삭제하는 법 보기"에도 있습니다. 기기에 자동으로 알리지 않습니다) |

### Podman 올리기

설치 파일로 깔았으면 자동 업데이트가 없습니다. 새 버전(출시 7일이 지난 것)의 설치 파일을 받아 릴리스의 체크섬으로 확인하고 실행하면 기존 버전을 덮어씁니다(Homebrew로 깔았으면 `brew upgrade podman`). 새 터미널에서 `podman --version`을 확인합니다.

머신 안의 리눅스에도 Podman이 따로 있습니다. `podman machine stop`, `podman machine start` 뒤 `podman version`의 Client와 Server 버전이 다르면 맞춥니다: 새 버전에 머신 OS를 올리는 명령이 있으면 그것을 사용하고(`podman machine os --help`로 확인합니다. 버전마다 다릅니다), 없으면 `podman machine rm` 뒤 `podman machine init --cpus <수> --memory <MiB>`, `podman machine start`로 새로 만듭니다. 새로 만들면 머신 안의 이미지와 컨테이너가 삭제되어 처음 빌드·E2E가 다시 받느라 느립니다. 소켓 경로가 변경되어도 4-3의 `DOCKER_HOST` 줄이 `podman machine inspect`로 그때 경로를 읽으므로 새 터미널을 열면 따라옵니다.

Podman Desktop(화면이 있는 관리 도구)은 사용하지 않아도 됩니다. 설치하면 처음 실행할 때 위 설치 파일로 엔진(CLI 포함)을 설치하거나 이미 있는 것을 알아보고, 업데이트도 안내합니다. 도커 호환 도우미는 KASL이 `DOCKER_HOST`를 사용하므로 필요 없습니다.

모든 OS에 같은 증상(Gradle 데몬과 JDK·Node, 프론트 의존성, 포트, 예전 Playwright 브라우저)은 [daily-work.md](daily-work.md#자주-막히는-곳)에, 리눅스 검사 컨테이너 이미지를 미리 만드는 법은 [README.md](README.md#os마다-다른-것)에 있습니다(macOS에서는 머신 안에서 빌드합니다).

## 14. 알아 둘 것

- 모든 OS에 같은 것은 한 곳에 있습니다: Podman만 지원하는 것, 검사 도구를 스스로 받는 방식, `doctor`의 필수 항목, 명령마다 필요한 도구는 [README.md](README.md#참고-버전-조건의-근거와-도구)에, 브라우저 컨테이너와 `demo` 명령의 차이는 [build-and-run.md](build-and-run.md#데모-사이트와-개발용-컨테이너-명령-선택)에 있습니다.
- `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE`(4-3)는 Testcontainers가 정리용 컨테이너(Ryuk) 같은 보조 컨테이너에 연결해 줄 소켓 경로입니다.
- 화면 E2E의 브라우저를 이 Mac에 받지 않는 이유: 이 Mac의 WebKit은 macOS의 키보드 탐색 설정(기본 꺼짐)을 따라 Tab이 버튼·링크·체크박스를 건너뛰어 키보드 테스트가 리눅스와 다르게 동작합니다(Safari와 같습니다. 이 Mac의 WebKit으로 실행했을 때 키보드 테스트 110건이 실패했습니다, 2026-12-14). 그래서 Playwright 테스트 러너와 개발 서버만 이 Mac에서 돌고 브라우저는 컨테이너에서 실행됩니다. 브라우저가 여는 `localhost` 연결을 Playwright가 이 Mac의 테스트 러너로 넘겨 이 Mac에서 열므로 주소가 그대로 `http://localhost:<포트>`이고 패스키(가상 인증기)가 통합니다. 그래서 실제 서버의 WebKit도 이 Mac에서 실행됩니다.
- 빈 포트는 `lsof -nP -iTCP -sTCP:LISTEN 2>/dev/null`로 확인합니다.

### 머신 크기와 동시 실행 수

동시에 실행되는 테스트 JVM의 수와 전체 검사 대기열의 예산은 macOS와 머신을 함께 확인하고 정합니다. 계산식은 [daily-work.md](daily-work.md#동시에-도는-수-테스트-jvm과-podman-machine)에 있고, 여기에는 macOS에서 다른 것만 설명합니다.

- 사용할 수 있는 메모리는 `vm_stat`의 free + inactive + speculative + purgeable 페이지입니다(활성 상태 보기의 "사용된 메모리"를 제외한, 비우면 사용할 수 있는 몫). JDK가 알려 주는 빈 메모리는 macOS가 남는 메모리를 캐시로 채워 항상 아주 작으므로 사용하지 않습니다.
- 예: CPU 14개 Mac에 머신 CPU 7개·메모리 6144MiB면 머신의 CPU 7이 상한입니다(macOS에 사용할 수 있는 메모리가 약 12.8GB 이상일 때. 그보다 적으면 메모리로 정한 수). 머신의 CPU를 늘리면 따라 늘어납니다.
- 머신의 크기는 `podman machine inspect`로도 확인합니다. 기본값은 Podman 버전마다 다릅니다. 키우려면 `podman machine stop`, `podman machine set --cpus <수> --memory <MiB>`, `podman machine start`입니다.
- 머신 CPU 7·메모리 6144MiB에서 `./gradlew build`가 통과했습니다(테스트 JVM 7개, 2026-12-12). 이보다 작은 머신은 실행해 보지 않아 통합 테스트만 보고 권할 가장 작은 크기는 정하지 않았습니다.

## 15. 설치 방법의 다른 길

- **JDK**: `brew install --cask temurin@25`나 Adoptium의 `.pkg` 설치 파일. 출처: [Homebrew: temurin@25](https://formulae.brew.sh/cask/temurin@25), [Adoptium: macOS 설치](https://adoptium.net/installation/macOS/)
- **Node**: nvm, Node.js 공식 설치 파일. 버전이 조건 안이면 됩니다.
- **fnm 설정의 뜻**: `--use-on-cd`는 들어간 폴더의 `.nvmrc`를 따라 버전을 변경합니다. `--version-file-strategy=recursive`는 들어간 폴더에 `.nvmrc`가 없으면 상위 폴더로 올라가며 찾게 합니다. 저장소의 버전 파일은 `frontend/.nvmrc` 하나라, 이것이 없으면 `frontend/packages/kasl`처럼 하위 폴더로 바로 들어가거나 IDE 터미널이 하위 폴더에서 열릴 때 버전이 변경되지 않습니다.

출처: [squawk](https://squawkhq.com/docs/), [gitleaks](https://github.com/gitleaks/gitleaks), [Playwright: Browsers](https://playwright.dev/docs/browsers), [Playwright: Docker(원격 연결)](https://playwright.dev/docs/docker)

## 16. 확인한 환경과 확인하지 못한 것

확인한 환경:

| 항목 | 값 |
| --- | --- |
| Mac | Apple Silicon(arm64, CPU 14) 한 대 |
| JDK | Temurin 25.0.5.1+2, SDKMAN!으로 설치 |
| Node | 24.19.0으로 적어 두었습니다. 아래 "확인하지 못한 것"의 fnm 항목에는 `fnm default 24.23.0`으로 기재되어 있어 기록이 서로 다릅니다 |
| Podman | 6.2.1, podman machine(libkrun, 루트 없는 모드, CPU 7·메모리 6144MiB) |

확인한 명령:

| 명령 | 결과 |
| --- | --- |
| `./kasl-repo doctor` | 필수 항목 모두 통과 |
| 백엔드 빌드(통합 테스트 포함) | 통과(4분 4초). 테스트 JVM은 7개로 정해졌습니다(14절) |
| `./kasl-repo check deploy` | 통과, 건너뛴 검사 없음(두 번 연속) |
| 화면 E2E(코어·데모, 세 엔진, 컨테이너의 브라우저) | 통과 |
| 실제 서버 E2E(세 엔진) | 통과 |
| 전체 검사의 모든 단계 | 통과. 화면 E2E 세 단계와 실제 서버 E2E는 동시 작업 2개로 실행했습니다(62분 47초) |
| `./kasl-repo check os` | 통과(52분 53초, 2026-12-29). 결과 줄은 `scripts/os-checked.txt`에 있습니다 |
| 데모 실행해 두기와 중지, 데이터 삭제 | 데모가 뜨고 보안 키로 첫 관리자 패스키를 등록해 복구 코드 화면까지 갔습니다. 데이터를 남기는 중지와 데이터 삭제가 정상이었습니다 |

함께 확인된 것: podman machine이 나눠 받은 `/Users` 안의 저장소를 컨테이너에 붙이기, 리눅스 검사 컨테이너의 권한 확인과 nft 문법 검사, 컨테이너 포트를 macOS의 `127.0.0.1`로 넘기기, `DOCKER_HOST`를 머신의 소켓으로 둔 통합 테스트.

### macOS에서 건너뛰는 검사

`check deploy`의 리눅스 검사는 macOS에서도 리눅스 검사 컨테이너(Ubuntu LTS)에서 실행됩니다([README.md](README.md#os마다-다른-것)). shellcheck만 저장소를 읽기 전용으로 붙이므로 저장소는 podman machine이 나눠 받은 폴더(기본 `/Users`) 안에 둡니다. 그 밖에 리눅스 호스트가 꼭 필요한 검사는 macOS에서 `SKIPPED:` 줄을 내고 건너뜁니다.

| 명령 | macOS에서 건너뛰는 것 | 이유 |
| --- | --- | --- |
| `./kasl-repo test new-site` ⑫ | x86_64 이미지(앱, DB) 확인(이 PC가 x86_64가 아니면 이 PC의 CPU로 빌드합니다) | x86_64 에뮬레이션을 리눅스의 binfmt로만 확인합니다 |
| `./kasl-repo build backend` (`:kasl-core:test`) | `ReplayFilesTest`의 read 테스트 중 서버의 올리기 스크립트(`infra/server/container/audit-upload.sh`)를 이 PC에서 실행하는 3개. 테스트 로그에 `SKIPPED`로 남습니다 | 서버 스크립트는 Ubuntu LTS의 GNU 도구(`stat -c` 등)를 사용합니다. macOS의 BSD 도구로는 실행되지 않습니다. 스크립트 자체는 `check deploy`가 리눅스 검사 컨테이너에서 확인합니다 |

테스트에서 서버 스크립트를 이 PC로 실행하는 곳은 `backend/kasl-core`의 `ServerScripts` 하나로 모았고(리눅스가 아니면 이유를 남기고 건너뜁니다), `kasl-repo-tools`의 `HostShellTestsTest`가 그 밖에서 셸·GNU 전용 옵션·systemd·리눅스 전용 경로를 사용하는 테스트를 실패로 잡습니다.

### 확인하지 못한 것

- Intel Mac. 위 확인은 Apple Silicon 한 대뿐입니다.
- 지금의 `demo start`·`demo stop`·`demo reset`과 한 대기열 방식의 전체 검사. 위 확인은 `check os`를 제외하면 명령 이름을 `./kasl-repo <동사>`로 변경하기 전의 실행 스크립트(같은 Java 코드)로 했고, 그 뒤 이 Mac에서 다시 실행해 보지 않았습니다.
- `./kasl-repo demo dev`: Ctrl+C 뒤 `lsof -nP -iTCP -sTCP:LISTEN`에 백엔드·Vite의 포트가 남지 않는지, podman machine이 떠 있지 않을 때의 알림.
- `brew install podman`으로 설치한 Podman과 설치 파일로 설치한 Podman의 차이, 머신의 다른 제공자(applehv)나 다른 크기. 이 Mac보다 작은 머신으로 백엔드 빌드가 통과하는지와 권할 가장 작은 크기(14절). 전체 검사 대기열의 머신 예산. 맞지 않으면 `--jobs`(동시 작업 수의 상한)와 `KASL_TEST_JVMS`를 직접 지정합니다.
- `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE` 줄을 제외해도 되는지, 그 줄 없이 Testcontainers의 정리용 컨테이너(Ryuk)가 도는지(4-3).
- Dock·Finder로 연 IDE에서 실행한 통합 테스트가 `DOCKER_HOST`를 보는지(13절).
- iCloud 키체인으로 관리자 패스키를 등록·로그인하는 것(10절). 보안 키로 등록한 것만 확인했습니다.
- 스타일 가이드 개발 서버(`./kasl-repo styleguide dev`)와 새 사이트 생성기를 이 Mac에서 직접 실행하는 것(전체 검사의 `new-site` 단계 밖).
- 3절처럼 저장소를 받기 전에 버전을 주고 `fnm install <버전>`을 하는 순서. 확인한 Mac은 저장소를 받은 뒤 `frontend/`에서 `fnm install`(버전 없이)과 `fnm default 24.23.0`을 했습니다. `fnm install`이 첫 버전을 기본(default)으로 자동으로 두는지도 확인하지 않았습니다(3절은 `fnm default`를 직접 하게 했습니다).
- `podman machine init`에 `--cpus 7 --memory 6144`를 처음부터 주는 것. 확인한 Mac의 머신이 그 크기였지만 만든 명령은 기록이 없습니다.

# 리눅스에서 개발 환경 준비

빈 리눅스 PC에 도구를 설치하고, 저장소를 받아 첫 빌드와 데모 실행해 보기까지 하는 절차입니다. **이 문서 하나만 위에서 아래로 차례로 따라 하면 됩니다.** 각 단계는 그 앞 단계까지 갖춘 것만 사용합니다. 10절(데모 실행해 보기)까지 되면 준비가 끝납니다. 11절(화면 테스트)은 선택입니다.

- 단계마다 무엇을 하는지, 실행할 명령, 잘 됐는지 확인하는 법, 안 될 때의 순서로 작성했습니다. "(선택)"이 붙은 것은 건너뛰어도 다음 단계가 됩니다.
- 지켜야 하는 것은 버전 조건(JDK 25, Node 24 LTS(22.12 이상 25 미만), 루트 없는 Podman과 사용자 소켓)뿐입니다. 아래의 설치 방법은 권장이고, 조건과 근거는 [README.md](README.md#꼭-맞출-것-버전-조건)에 있습니다.
- Windows의 WSL2 안 리눅스로 개발한다면 1절 전에 [16절 "WSL2에서"](#wsl2에서)를 먼저 확인합니다.
- 실제로 실행해 본 환경과 확인하지 않은 것은 끝의 [16절](#16-확인한-환경과-확인하지-못한-것)에 있습니다. Ubuntu와 x86_64 PC에서는 실행해 보지 않았습니다.
- 명령의 목록은 [commands.md](commands.md)에 있습니다.

## 필요한 것

| 항목 | 크기 |
| --- | --- |
| 디스크 | 10절까지 약 8GB(Gradle 캐시와 의존성 약 3GB, 프론트 의존성 약 1GB, 빌드 결과 약 2GB, 개발용 컨테이너 이미지 약 1GB, JDK·Node). 11절의 브라우저 이미지가 약 3GB, 전체 검사의 검사 도구 이미지가 약 2GB를 더 사용합니다. 유지보수자의 개발 VM에서 잰 크기를 더한 어림값입니다 |
| 메모리 | 테스트는 사용할 수 있는 메모리에 맞춰 동시에 실행되는 수를 줄입니다(1.5GB에 하나). 확인한 리눅스 PC는 메모리 31GB였습니다. 8GB쯤이면 테스트가 하나씩 돌아 오래 걸립니다 |
| 시간 | 도구 설치 뒤 첫 백엔드 빌드는 받는 것(Gradle, 의존성, 컨테이너 이미지)이 많아 오래 걸립니다. 11절의 화면 테스트는 세 엔진 모두 실행하면 한 시간쯤입니다 |
| 인터넷 | 처음 빌드와 검사가 Gradle·npm 의존성과 컨테이너 이미지를 받습니다. 받은 뒤에는 캐시를 사용합니다 |
| 권한 | 도구 설치(dnf·apt)에만 sudo. 나머지는 일반 사용자로 합니다 |

## 1. 기본 도구

git, 설치 스크립트가 사용하는 curl, SDKMAN!·fnm 설치 스크립트가 사용하는 zip·unzip을 설치합니다.

Fedora:

```
sudo dnf install git curl zip unzip
```

Ubuntu:

```
sudo apt-get update
sudo apt-get install git curl zip unzip
```

확인: `git --version`이 버전을 찍습니다.

## 2. JDK 25

컴파일러가 든 JDK 25를 설치합니다. Gradle은 JDK를 스스로 받지 않으므로 이것이 없으면 빌드가 시작되지 않습니다.

**권장: SDKMAN!** (Fedora, Ubuntu 같음)

```
curl -s "https://get.sdkman.io" | bash
```

새 터미널을 연 뒤:

```
sdk list java                  # 25로 시작하는 식별자를 선택한다
sdk install java 25.0.<n>-tem  # 끝의 tem은 Temurin 빌드
java -version
javac -version
```

확인: 두 명령이 모두 `25.`로 시작하는 버전을 찍습니다. 설치할 때 기본으로 사용할지 물으면 Y로 답합니다(나중에 `sdk default java <식별자>`로 변경할 수 있습니다).

(선택) SDKMAN!이 셸 설정 파일(`~/.bashrc` 등)을 수정하지 않게 하려면 위 설치 명령 대신 `curl -s "https://get.sdkman.io?rcupdate=false" | bash`로 설치하고 셸 설정에 다음을 직접 둡니다. `current`는 기본 버전을 가리키는 고정 경로라 Gradle 데몬이나 IDE에서 실행한 명령도 같은 JDK를 찾습니다.

```
export SDKMAN_DIR="$HOME/.sdkman"
export JAVA_HOME="$SDKMAN_DIR/candidates/java/current"
export PATH="$JAVA_HOME/bin:$PATH"
[ -s "$SDKMAN_DIR/bin/sdkman-init.sh" ] && . "$SDKMAN_DIR/bin/sdkman-init.sh"   # sdk 명령
```

다른 설치 방법(dnf, Adoptium 저장소)과 받은 JDK의 체크섬 확인은 [15절](#15-설치-방법의-다른-길)에 있습니다.

출처: [SDKMAN! 설치](https://sdkman.io/install/), [SDKMAN! 사용법](https://sdkman.io/usage/)

## 3. Node.js 24

fnm으로 Node 24.24.0(저장소 `frontend/.nvmrc`의 버전)을 설치하고 기본 버전으로 둡니다.

**권장: fnm** (Fedora, Ubuntu 같음)

```
curl -fsSL https://fnm.vercel.app/install | bash
```

셸 설정(`~/.bashrc`, 또는 `~/.bashrc.d/fnm.sh`. zsh면 `~/.zshrc`)에 둘 중 하나를 둡니다.

```
# ① 폴더마다 .nvmrc를 따라 버전을 바꾼다
eval "$(fnm env --use-on-cd --version-file-strategy=recursive --shell bash)"

# ② 검증한 PC의 방법: fnm default가 가리키는 버전을 고정 경로로 쓴다
export PATH="$HOME/.local/share/fnm/aliases/default/bin:$PATH"
```

새 터미널을 연 뒤:

```
fnm install 24.24.0
fnm default 24.24.0
node --version         # v24.24.0
npm --version          # 10 이상
```

확인: `node --version`이 `v24.24.0`을 찍습니다. 루트에서 실행하는 개발용 명령, IDE, Gradle이 사용하는 Node는 `fnm default`가 정합니다.

안 되면: `node`를 찾지 못하면 셸 설정을 추가한 뒤 새 터미널을 열었는지 확인합니다. 두 설정의 차이, 다른 설치 방법(dnf, nvm)은 [15절](#15-설치-방법의-다른-길)에 있습니다.

출처: [fnm](https://github.com/Schniz/fnm), [fnm 명령](https://github.com/Schniz/fnm/blob/master/docs/commands.md)

## 4. 루트 없는 Podman과 사용자 소켓

Podman을 설치하고, 통합 테스트(Testcontainers)가 사용할 사용자 소켓을 활성화합니다. 모두 sudo 없이 일반 사용자로 실행합니다(설치만 sudo).

Fedora:

```
sudo dnf install podman
```

Ubuntu:

```
sudo apt-get install podman
```

사용자 소켓을 활성화합니다:

```
systemctl --user enable --now podman.socket
systemctl --user status podman.socket
podman info
```

확인: `status` 출력에 `Listen: /run/user/<uid>/podman/podman.sock`이 보이고, `podman info`가 오류 없이 끝납니다. 빌드는 `DOCKER_HOST`가 없을 때 이 소켓을 스스로 찾아 사용하므로 따로 설정할 것이 없습니다([build-and-run.md](build-and-run.md#testcontainers와-docker_host)).

- (선택) 로그아웃한 뒤에도 소켓을 살려 두려면 `loginctl enable-linger`를 사용합니다.
- 안 되면: WSL2에서 `systemctl --user`가 실패하면 [16절 "WSL2에서"](#wsl2에서)의 systemd 설정을 합니다.

출처: [Podman 설치](https://podman.io/docs/installation), [Red Hat: Using the container-tools API](https://docs.redhat.com/en/documentation/red_hat_enterprise_linux/10/html/building_running_and_managing_containers/using-the-container-tools-api)

## 5. uv

uv를 설치합니다. 스키마 변경 SQL 검사와 정적 분석(`check code`)이 uv로 고정한 버전의 squawk와 zizmor를 받아 실행합니다. 다른 검사 도구(gitleaks, shellcheck, Caddy)는 설치하지 않습니다: 검사가 처음 실행될 때 고정한 버전을 스스로 받습니다.

```
curl -LsSf https://astral.sh/uv/install.sh | sh
```

확인: 새 터미널에서 `uv --version`이 버전을 찍습니다.

출처: [uv 설치](https://docs.astral.sh/uv/getting-started/installation/)

## 6. 저장소 받기

```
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

처음 실행할 때 실행 스크립트가 개발용 명령을 빌드하므로 잠시 걸립니다(`./gradlew --quiet :kasl-repo-tools:installDist`, 다음부터는 변경된 것이 없으면 바로 넘어갑니다).

확인: 맨 아래에 `결과: 필수 항목 6개를 모두 갖췄습니다`로 시작하는 줄이 표시되고 종료 코드가 0입니다. 이 시점에는 다음 둘이 `[확인 필요]`로 표시되는 것이 정상입니다.

- `Playwright 버전`: 9절의 프론트 검사가 프론트 의존성을 설치한 뒤에 통과합니다.
- `브라우저 컨테이너 이미지`: 11절의 화면 테스트가 처음 실행될 때 받습니다.

`(선택)`이 붙은 항목(리눅스 검사 컨테이너 이미지, uv)은 없어도 됩니다.

안 되면: `[없음]`·`[버전 맞지 않음]`·`[문제]` 항목 아래의 "설치·조치"에 그 배포판에서 실행할 명령이 찍힙니다(sudo가 포함된 명령은 찍기만 합니다). 실행한 뒤 다시 `./kasl-repo doctor`를 실행합니다.

## 8. 첫 백엔드 빌드

포맷 검사, 컴파일, 단위·통합 테스트, API 명세 내보내기까지 합니다. 처음에는 Gradle, 의존성, `postgres:18` 이미지를 받아 오래 걸립니다.

```
./kasl-repo build backend
```

확인: 끝에 `BUILD SUCCESSFUL`이 표시됩니다.

안 되면: 통합 테스트가 "컨테이너 환경을 찾지 못한다"며 실패하면 4절의 사용자 소켓이 활성화되어 있는지 확인합니다. 그 밖의 실패 유형은 [build-and-run.md](build-and-run.md#백엔드-빌드가-실패하는-대표적인-경우)에 있습니다.

## 9. 프론트 검사

```
./kasl-repo build frontend
```

`frontend/node_modules`가 없거나 `package-lock.json`과 다르면 먼저 `npm ci`를 스스로 실행합니다(`frontend/node_modules가 없어 npm ci를 먼저 실행합니다`). 그다음 `npm --prefix frontend run check`를 실행합니다.

확인: 오류 없이 끝납니다(코어 빌드, 린트, 단위 테스트, 데모 검사. [build-and-run.md](build-and-run.md#프론트-kasl-repo-build-frontend)). 이어서 루트에서 `./kasl-repo doctor`를 다시 실행하면 `Playwright 버전`이 `[통과]`가 됩니다.

안 되면: `npm ci`가 엔진이 맞지 않는다며 중단되면 `node --version`이 3절의 버전인지 확인합니다.

## 10. 데모 사이트 띄워 보기

데모 사이트를 이 PC에서 실행해 브라우저로 엽니다(운영 서버와는 관계없는 개발용 실행입니다). DB 등 개발용 컨테이너도 이 명령이 스스로 실행합니다.

```
./kasl-repo demo start
```

확인: 끝에 `사이트를 실행했습니다`와 주소 두 개(`사이트`, `관리자 화면`)가 표시됩니다. `사이트` 주소를 브라우저로 엽니다. `./kasl-repo demo status`로 주소를 다시 확인합니다.

- 관리자 화면은 `http://localhost:<포트>/admin`이고 패스키로만 로그인합니다. 첫 관리자 설정 링크는 `cat build/run-dev/setup-link`로 확인합니다. 직접 확인할 때는 Chrome 개발자 도구의 WebAuthn 탭(가상 인증기)을 권합니다([build-and-run.md](build-and-run.md#손으로-패스키를-쓸-때-가상-인증기와-초기화-뒤의-예전-패스키)).

다 확인했으면 중지합니다(11절의 실제 서버 E2E는 이것과 따로라 중지하지 않아도 됩니다):

```
./kasl-repo demo stop      # 앱과 컨테이너를 멈춘다(데이터는 남는다)
./kasl-repo demo reset     # 데이터까지 지우려면 stop 뒤에: DB 볼륨·업로드한 파일·기록과 상태 파일
```

안 되면: 앱 로그는 `build/run-dev/start-app.log`, 빌드 기록은 `build/run-dev/start-build.log`에 있습니다.

여기까지 되면 개발 환경 준비가 끝났습니다.

## 11. (선택) 화면 테스트까지 확인하기

화면을 수정하거나 push 전에 전체 검사를 실행할 것이라면 화면 테스트가 이 PC에서 도는지 한 번 확인합니다. 가짜 API로 실행되는 화면 E2E와 실제 서버 E2E가 있습니다. 브라우저(Chromium·Firefox·WebKit)는 이 PC에 받지 않고 Playwright 공식 컨테이너 이미지 안에서 실행됩니다. 이미지(약 3GB)는 처음 실행할 때 받습니다(인터넷 필요).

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

확인: 각 명령이 Playwright의 `passed` 요약으로 끝나고 실패가 없습니다. 시간이 오래 걸립니다. 어림 시간은 [commands.md](commands.md#화면-테스트)에 있고, 실제로 걸리는 시간은 PC와 함께 실행되는 작업에 따라 다릅니다. 마지막으로 `./kasl-repo doctor`를 다시 실행해 필수 항목이 모두 `[통과]`인지 확인합니다(`브라우저 컨테이너 이미지`는 이 절에서 받습니다).

안 되면: 포트, Playwright와 이미지의 버전 맞추기, 결과(trace) 위치는 [build-and-run.md](build-and-run.md#화면-테스트)에 있습니다.

## 12. 다음 단계

다음 문서는 준비가 끝난 뒤에 확인합니다.

1. IDE 설정: [ide.md](ide.md)
2. 커밋 전 할 일, 의존성 변경, 전체 검사 `./kasl-repo check all`: [daily-work.md](daily-work.md). 전체 검사는 리눅스에서 실행합니다. Windows·macOS의 `check os`는 리눅스에서 실행할 필요가 없습니다
3. (선택) 백엔드는 IDE에서, 화면은 Vite로 개발하기(`./kasl-repo demo dev --no-app`): [build-and-run.md](build-and-run.md#ide에서-백엔드를-실행할-때). 명령줄로 앱을 직접 실행하는 길(`demo start --no-app`)은 [build-and-run.md](build-and-run.md#개발용-컨테이너-위에-데모-앱-띄우기)
4. (선택) 백엔드 없이 화면 부품만 보기(스타일 가이드): [build-and-run.md](build-and-run.md#백엔드-없이-화면만-스타일-가이드)
5. 기능 추가하기: [docs/recipes/](../recipes/README.md)

## 13. 문제 해결

| 증상 | 해결 |
| --- | --- |
| Gradle이 Java 25 toolchain을 찾지 못합니다 | 2절. `java -version`과 `javac -version`이 25인지 확인합니다 |
| 통합 테스트가 컨테이너 환경을 찾지 못합니다 | `systemctl --user enable --now podman.socket`(4절) |

모든 OS에 같은 증상(Gradle 데몬과 JDK·Node, 프론트 의존성, 포트, 예전 Playwright 브라우저)은 [daily-work.md](daily-work.md#자주-막히는-곳)에, 리눅스 검사 컨테이너 이미지를 미리 만드는 법은 [README.md](README.md#os마다-다른-것)에 있습니다.

## 14. 알아 둘 것

모든 OS에 같은 것은 한 곳에 있습니다: Podman만 지원하는 것, 검사 도구를 스스로 받는 방식, `doctor`의 필수 항목, 명령마다 필요한 도구는 [README.md](README.md#참고-버전-조건의-근거와-도구)에, 브라우저 컨테이너와 `demo` 명령의 차이는 [build-and-run.md](build-and-run.md#데모-사이트와-개발용-컨테이너-명령-선택)에 있습니다.

## 15. 설치 방법의 다른 길

### JDK

- **Fedora dnf** (예전에 검증한 방법, Fedora 45의 25.0.4.1): `sudo dnf install java-25-openjdk-devel`
- **Adoptium(Temurin)의 dnf·apt 저장소**를 등록하고 `temurin-25-jdk`를 설치해도 됩니다. 저장소 등록 절차는 Adoptium 문서를 따릅니다.
- 받은 JDK를 확인하려면 같은 버전의 tarball을 [Adoptium API](https://api.adoptium.net/)(`/v3/assets/feature_releases/25/ga`)가 안내하는 sha256과 비교하고, 풀어서 `~/.sdkman/candidates/java/<식별자>`와 `diff -r`로 같은지 확인합니다(검증한 VM에서 25.0.5.1+2-tem으로 확인했습니다).
- SDKMAN!의 식별자는 "버전-공급자" 형식입니다. JDK 버전을 변경한 뒤에는 떠 있는 Gradle 데몬을 새로 실행합니다(`./gradlew --stop`).

출처: [Adoptium: Linux 설치](https://adoptium.net/installation/linux/)

### Node

- 3절의 ①은 `--use-on-cd`로 들어간 폴더의 `.nvmrc`를 따라 버전을 변경합니다. `--version-file-strategy=recursive`는 들어간 폴더에 `.nvmrc`가 없으면 상위 폴더로 올라가며 찾게 합니다. 저장소의 버전 파일은 `frontend/.nvmrc` 하나라, 이것이 없으면 `frontend/packages/kasl`처럼 하위 폴더로 바로 들어가거나 IDE 터미널이 하위 폴더에서 열릴 때 버전이 변경되지 않습니다. 루트에는 `.nvmrc`가 없습니다.
- ②는 폴더를 따라 변경하지 않습니다. IDE, 비대화형 셸, Gradle이 호출하는 `node`·`npm`이 모두 같은 버전을 보게 합니다. 버전을 변경할 때는 `fnm default <버전>`만 수정합니다.
- 검증한 VM은 설치 스크립트 대신 [fnm 릴리스](https://github.com/Schniz/fnm/releases)의 바이너리를 받아 sha256을 확인하고 `~/.local/bin/fnm`에 두었습니다.
- 받은 Node의 서명 확인 방법은 [README.md](README.md#참고-버전-조건의-근거와-도구)에 있습니다.
- **Fedora dnf**: `sudo dnf install nodejs24-bin nodejs24-npm-bin`. Fedora 45에는 `nodejs24`(`node-24` 명령)과 `node`·`npm` 명령을 주는 `nodejs24-bin`·`nodejs24-npm-bin` 패키지가 있습니다. 기본 `nodejs` 패키지는 다른 버전(Fedora 45에서는 22)일 수 있으니 `node --version`으로 확인합니다. 이 버전으로는 실행해 보지 않았습니다(예전에 Node 22를 `nodejs22`, `nodejs`, `nodejs-npm`으로 검증했습니다).
- nvm이나 Node.js 공식 설치 파일을 사용해도 됩니다. 버전이 조건 안이면 됩니다.

### uv

- Fedora 배포판 패키지 `sudo dnf install uv`도 됩니다(버전이 늦게 따라옵니다).

출처: [squawk](https://squawkhq.com/docs/), [gitleaks](https://github.com/gitleaks/gitleaks)

## 16. 확인한 환경과 확인하지 못한 것

확인한 환경:

| 항목 | 값 |
| --- | --- |
| OS | Fedora 45 aarch64 |
| JDK | Temurin 25.0.5.1+2, SDKMAN! 5.24.0으로 설치 |
| Node | 24.23.0(npm 11.21.3), fnm 1.39.0(GitHub 릴리스 바이너리)으로 설치. 그 뒤 `frontend/.nvmrc`가 24.24.0으로 올랐고, 그 버전으로 이 문서의 절을 처음부터 다시 따라 했는지는 기록하지 않았습니다 |
| uv | 0.13.10, 공식 설치 스크립트로 설치 |
| Podman | 6.1.3, 배포판 패키지(dnf). 루트 없는 모드와 사용자 소켓 |

확인한 명령: 이 환경에서 배포판의 JDK·Node 패키지를 삭제한 상태로 이 문서의 1~11절과 `./kasl-repo check all`(모든 단계)이 정상적으로 실행됩니다. Testcontainers의 정리용 컨테이너(Ryuk)는 추가 설정 없이 동작했습니다.

확인하지 못한 것:

| 항목 | 상태 |
| --- | --- |
| Ubuntu | 실행해 보지 않았습니다. 절차는 각 도구의 공식 문서를 확인하고 작성했습니다. 배포판의 Podman 버전이 6.1.3보다 낮을 수 있습니다 |
| x86_64 PC | 개발 빌드를 실행해 보지 않았습니다 |
| WSL2 안의 리눅스 | 실행해 보지 않았습니다(아래 "WSL2에서") |
| Adoptium 저장소, dnf의 `nodejs24-bin`·`uv` | 실행해 보지 않았습니다. 버전 조건이 같으므로 될 것으로 봅니다 |
| dnf의 `java-25-openjdk-devel` | 예전 버전(25.0.4.1)으로만 확인했습니다 |
| 다른 Podman 버전의 Ryuk | 확인하지 않았습니다 |
| Podman 대신 Docker | 지원하지 않습니다. 금지하지는 않지만 안내·확인하지 않습니다([README.md](README.md#꼭-맞출-것-버전-조건)) |

화면 E2E의 브라우저는 세 엔진 모두 컨테이너 안에서 실행됩니다. Fedora에서는 Playwright의 WebKit이 이 PC에서 바로 뜨지도 않습니다. 이 PC의 브라우저를 사용하는 길은 저장소의 명령이 사용하지 않습니다.

### WSL2에서

Windows PC의 WSL2 안 리눅스(예: Ubuntu)를 개발 환경으로 사용할 때도 이 문서를 1절부터 그대로 따릅니다. 다만 1절 전에 다음을 맞춥니다. **WSL2에서는 실행해 보지 않았습니다.**

- **systemd를 활성화합니다.** 4절의 `systemctl --user enable --now podman.socket`은 systemd가 돌아야 동작합니다. WSL 배포판의 `/etc/wsl.conf`에 아래를 두고(sudo 필요), Windows의 PowerShell에서 `wsl --shutdown`으로 WSL을 다시 실행합니다.

  ```
  [boot]
  systemd=true
  ```

- **저장소는 WSL 파일 시스템(`~/…`)에 받습니다(6절).** `/mnt/c/…`(Windows 드라이브) 아래에 두면 파일 접근이 느리고 실행 권한이 리눅스와 다르게 보여 서버 스크립트 검사가 어긋날 수 있습니다.
- **소켓 확인은 7절의 `doctor`로 합니다.** `XDG_RUNTIME_DIR`이 없으면 doctor가 "Podman 사용자 소켓이 없습니다(XDG_RUNTIME_DIR가 없습니다)"로 알립니다. systemd를 활성화한 뒤 새로 로그인하면 보통 생깁니다.
- Windows 쪽에 Podman Desktop(podman machine)이 있어도 WSL 안에서는 WSL 안의 `podman`(배포판 패키지)을 사용합니다. 둘을 섞지 않습니다.
- 화면 E2E의 브라우저는 컨테이너에서 창 없이(headless) 실행됩니다(11절).

출처: [Microsoft: WSL의 systemd](https://learn.microsoft.com/windows/wsl/systemd), [Microsoft: WSL 파일 시스템 간 작업](https://learn.microsoft.com/windows/wsl/filesystems)

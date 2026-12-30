# Windows에서 개발 환경 준비

빈 Windows PC에 PowerShell로 도구를 갖추고, 저장소를 받아 첫 빌드와 데모 실행해 보기까지 하는 절차입니다. **이 문서 하나만 위에서 아래로 차례로 따라 하면 됩니다.** 각 단계는 그 앞 단계까지 갖춘 것만 사용합니다. 10절(데모 실행해 보기)까지 되면 준비가 끝납니다. 11절(화면 테스트)은 선택입니다.

- 단계마다 무엇을 하는지, 실행할 명령, 잘 됐는지 확인하는 법, 안 될 때의 순서로 작성했습니다. "(선택)"이 붙은 것은 건너뛰어도 다음 단계가 됩니다.
- 지켜야 하는 것은 버전 조건(JDK 25, Node 24 LTS(22.12 이상 25 미만), Podman)뿐입니다. 아래의 설치 방법은 권장이고, 조건과 근거는 [README.md](README.md#꼭-맞출-것-버전-조건)에 있습니다.
- 명령은 PowerShell 기준입니다. 저장소의 개발용 명령은 루트에서 `.\kasl-repo.cmd <명령>`으로 실행합니다(명령 프롬프트에서는 `kasl-repo <명령>`). 다른 문서의 `./kasl-repo check all`, `./kasl-repo test e2e demo` 같은 명령은 `.\kasl-repo.cmd check all`, `.\kasl-repo.cmd test e2e demo`로, `./gradlew`는 `.\gradlew.bat`으로 바꿔 읽습니다. PowerShell의 `.\kasl-repo`가 확장자 없는 sh 실행 스크립트 `kasl-repo`가 아니라 `kasl-repo.cmd`를 선택하는지는 확인하지 않았으므로 `.\kasl-repo.cmd`로 표기합니다.
- 저장소는 Windows 쪽 폴더에 둡니다. WSL2 안의 리눅스로 개발하려면 이 문서 대신 [linux.md](linux.md)와 그 문서의 "WSL2에서"를 따릅니다.
- 실제로 실행해 본 것과 확인하지 않은 것은 끝의 [16절](#16-확인한-환경과-확인하지-못한-것)에 있습니다. 요약: Windows PC 한 대에서 `doctor`, 백엔드 빌드, 새 사이트 검사, 실제 서버 E2E를 실행해 보았습니다. 프론트 검사와 전체 검사는 실행해서 발견한 실패를 수정했고, 수정한 뒤에는 Windows에서 다시 확인하지 않았습니다.
- 명령의 목록은 [commands.md](commands.md)에 있습니다.

## 필요한 것

| 항목 | 크기 |
| --- | --- |
| 디스크 | 10절까지 약 8GB(Gradle 캐시와 의존성 약 3GB, 프론트 의존성 약 1GB, 빌드 결과 약 2GB, 개발용 컨테이너 이미지 약 1GB, JDK·Node). 11절의 브라우저 이미지가 약 3GB, 전체 검사의 검사 도구 이미지가 약 2GB를 더 사용합니다. 이미지는 podman machine(WSL2)의 디스크에 들어갑니다. 유지보수자의 리눅스 개발 VM에서 잰 크기를 더한 어림값입니다 |
| 메모리 | podman machine은 WSL2 전체의 한도를 따릅니다(4-3). 테스트는 Windows와 머신의 메모리에 맞춰 동시에 실행되는 수를 줄입니다(14절). 사용할 수 있는 메모리가 약 5GB인 PC에서는 테스트가 하나씩 돌았습니다 |
| 시간 | 확인한 PC에서 첫 백엔드 빌드가 35분(머신 CPU 12·메모리 약 8GB)에서 52분(테스트가 하나씩 돈 때)이었습니다. 11절의 화면 테스트는 세 엔진 모두 실행하면 한 시간이 넘을 것으로 봅니다(Windows에서는 재 보지 않았습니다) |
| 인터넷 | 처음 빌드와 검사가 Gradle·npm 의존성과 컨테이너 이미지를 받습니다. 받은 뒤에는 캐시를 사용합니다 |
| 권한 | 도구는 사용자 범위로 설치합니다. WSL2를 처음 활성화할 때 관리자 권한과 재부팅이 필요할 수 있습니다(4-2) |

## 1. Git과 PowerShell 준비

### 1-1. Git

[Git for Windows](https://git-scm.com/download/win)를 설치합니다(`winget install --id Git.Git -e`로도 됩니다).

확인: 새 PowerShell 창에서 `git --version`이 버전을 찍습니다.

### 1-2. PowerShell 프로필과 한글 출력

이 문서에서 PowerShell 프로필(창을 열 때마다 실행되는 파일)에 줄을 몇 개 추가합니다. 먼저 프로필을 열고, 한글이 깨지지 않게 출력 인코딩을 UTF-8로 두는 줄을 추가합니다.

```
notepad $PROFILE
```

파일이 없다고 물으면 만듭니다(폴더가 없어 만들지 못하면 먼저 `New-Item -ItemType File -Force $PROFILE`). 추가할 줄:

```
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
```

저장한 뒤 새 PowerShell 창을 엽니다.

- 이 줄이 없으면 `.\gradlew.bat build`가 찍는 한글(예: `> Configure project :demo-site` 아래의 `테스트 JVM: …` 줄)이 `?뚯뒪??JVM: ...`처럼 깨집니다(2026-12-15 확인). 개발용 명령(당시 실행 스크립트)의 한글은 이 줄 없이도 깨지지 않았습니다.
- 이 줄은 그 PowerShell 창의 출력 인코딩만 변경합니다.
- 한글을 CP949로 직접 내보내는 오래된 프로그램은 이 줄 때문에 출력이 깨질 수 있습니다. 그때는 그 줄을 삭제하거나 `[Console]::OutputEncoding = [System.Text.Encoding]::GetEncoding(949)`로 되돌립니다.
- 시스템 전체 설정인 "Beta: Unicode UTF-8 사용"은 권하지 않습니다.
- 프로필 실행이 막혀 있다는 오류가 나면 PowerShell의 실행 정책 문제입니다. [Microsoft: 실행 정책](https://learn.microsoft.com/powershell/module/microsoft.powershell.core/about/about_execution_policies)을 확인하고 사용자 범위(`-Scope CurrentUser`)로만 변경합니다(이 문서의 절차로는 확인하지 않았습니다).

## 2. JDK 25

컴파일러가 든 JDK 25를 설치합니다. Gradle은 JDK를 스스로 받지 않으므로 이것이 없으면 빌드가 시작되지 않습니다.

**권장: Adoptium(Temurin)** — winget 또는 [Adoptium](https://adoptium.net/installation/windows/)의 설치 파일(.msi). 설치 파일로 설치할 때는 `JAVA_HOME` 설정과 `PATH`에 추가하기를 선택합니다.

```
winget search Temurin          # 25 JDK의 식별자를 선택한다
winget install --id <식별자> -e
```

새 PowerShell 창에서:

```
java -version
javac -version
```

확인: 두 명령이 모두 `25.`로 시작하는 버전을 찍습니다.

## 3. Node.js 24

fnm으로 Node 24.24.0(저장소 `frontend\.nvmrc`의 버전)을 설치하고 기본 버전으로 둡니다.

**권장: fnm**

```
winget install Schniz.fnm
```

PowerShell 프로필(`notepad $PROFILE`, 1-2에서 만든 파일)에 한 줄을 추가합니다.

```
fnm env --use-on-cd --version-file-strategy=recursive --shell powershell | Out-String | Invoke-Expression
```

새 PowerShell 창에서:

```
fnm install 24.24.0
fnm default 24.24.0
node --version         # v24.24.0
npm --version          # 10 이상
```

확인: `node --version`이 `v24.24.0`을 찍습니다. 저장소 루트에는 `.nvmrc`가 없어서, 루트에서 실행하는 개발용 명령, IDE, Gradle이 사용하는 Node는 `fnm default`가 정합니다.

안 되면: `fnm`이나 `node`를 찾지 못하면 새 PowerShell 창을 열었는지 확인합니다(열려 있던 창은 새 PATH와 프로필을 모릅니다).

**명령 프롬프트와 Git Bash에서도 사용하려면**: 위의 프로필 줄은 PowerShell에만 적용됩니다. 셸마다 설정이 따로라서, 명령 프롬프트(`kasl-repo <명령>`)나 Git Bash에서 `node`를 찾지 못하면(`doctor`의 Node.js가 `[없음]`) 그 셸에 fnm 설정을 추가합니다. 명령은 [fnm 공식 README의 셸 설정](https://github.com/Schniz/fnm#shell-setup)을 따랐습니다(2026-12-17, Windows에서 실행해 보지 않았습니다).

- Git Bash: `~/.bashrc`(없으면 만듭니다)에 한 줄을 추가하고 새 Git Bash 창을 엽니다.

  ```
  eval "$(fnm env --use-on-cd --version-file-strategy=recursive --shell bash)"
  ```

- 명령 프롬프트: 명령 프롬프트는 프로필이 없어서, 창을 열 때 실행할 파일을 레지스트리의 `AutoRun`에 등록합니다(`cmd /?`의 "AutoRun"). 먼저 메모장으로 `%USERPROFILE%\fnm-init.cmd`를 만들어 아래를 입력합니다. `fnm env`의 출력을 한 줄씩 실행하는데, `for /f`가 명령 프롬프트를 하나 더 실행하므로 같은 파일이 되풀이해 실행되지 않게 하는 변수(`FNM_AUTORUN_GUARD`)를 둡니다(공식 README와 같습니다). 공식 README의 첫 줄 `@echo off`는 제외하고 줄마다 `@`를 붙였습니다: `AutoRun`에서 `echo off`를 하면 명령 프롬프트 창의 프롬프트까지 사라집니다.

  ```
  @if not defined FNM_AUTORUN_GUARD (
      set "FNM_AUTORUN_GUARD=AutorunGuard"
      for /f "tokens=*" %%z in ('fnm env --use-on-cd --version-file-strategy=recursive --shell cmd') do @call %%z
  )
  ```

  그다음 명령 프롬프트에서 한 번 실행하고 새 명령 프롬프트 창을 엽니다.

  ```
  reg add "HKCU\Software\Microsoft\Command Processor" /v AutoRun /t REG_EXPAND_SZ /d "\"%USERPROFILE%\fnm-init.cmd\"" /f
  ```

  `AutoRun`은 다른 프로그램이 실행하는 명령 프롬프트(`cmd /c`)에서도 실행됩니다. 그래서 창을 열 때마다 `fnm env`가 한 번 더 돌아 조금 느려집니다. 삭제하려면 `reg delete "HKCU\Software\Microsoft\Command Processor" /v AutoRun /f`.

- 셸 설정 대신: `fnm env`가 안내하는 fnm 폴더(`FNM_DIR`)의 `aliases\default`를 사용자 환경 변수 PATH에 넣어도 됩니다. `fnm default`가 가리키는 버전이 모든 셸과 IDE에 같게 보이고, 폴더마다 버전을 변경하지는 않습니다([README.md](README.md)).

확인: 새 명령 프롬프트·Git Bash 창에서 `node --version`이 `v24.24.0`을 찍습니다.

## 4. Podman과 podman machine

Windows에서는 Podman이 리눅스 가상 머신(podman machine. WSL2 위에서 실행됩니다)을 실행해 그 안에서 컨테이너를 실행합니다. 저장소와 도구는 Windows 쪽에 두고, `podman` 명령만 그 머신에 컨테이너를 맡깁니다.

### 4-1. Podman Desktop 설치

[Podman Desktop](https://podman-desktop.io/docs/installation/windows-install)을 설치합니다(Podman의 Windows 설치 파일도 됩니다). 설치할 때 선택하는 것:

- 설치 범위: 사용자 전용이면 됩니다.
- 구성 요소: podman만 선택합니다. kubectl CLI와 Compose는 KASL이 사용하지 않습니다.
- Docker 호환 기능은 활성화하지 않아도 됩니다.

확인: 새 PowerShell 창에서 `podman --version`이 버전을 찍습니다(열려 있던 창은 새 PATH를 모릅니다).

### 4-2. 머신 만들기

Podman Desktop의 화면에서 만들거나 PowerShell에서 만듭니다. 화면에서 만들 때 선택하는 것:

- 가상화: 기본인 **WSL2**.
- "Machine with root privileges": **비활성화합니다.** 7절의 `doctor`가 루트 없는 Podman을 요구합니다.
- "Import host trusted CA certificates": 기본(켬) 그대로 둡니다. HTTPS를 검사하는 백신이나 회사망에서는 이것이 없으면 이미지를 받을 때 x509 인증서 오류가 납니다.

PowerShell에서는:

```
podman machine init
podman machine start
podman info
```

확인: `podman info`가 오류 없이 끝나고, `podman machine list`의 VM TYPE 열이 `wsl`입니다.

안 되면: 가상화 기능(WSL2)이 비활성화되어 있으면 설치 프로그램이나 `podman machine init`이 알립니다. 활성화하는 데 관리자 권한과 재부팅이 필요할 수 있습니다.

### 4-3. 머신 크기 확인 (늘리기는 선택)

컨테이너(통합 테스트의 PostgreSQL, 개발용 컨테이너, 화면 E2E의 브라우저, 리눅스 검사 컨테이너)는 모두 이 머신 안에서 실행됩니다. 머신의 실제 크기를 확인합니다.

```
podman info --format "{{.Host.CPUs}} {{.Host.MemTotal}}"
```

CPU 수와 메모리(바이트)가 표시됩니다. `podman machine inspect`의 `Resources`는 WSL2 머신에서 실제와 다르므로 확인하지 않습니다(16절).

(선택) 늘리려면: WSL2 위의 머신은 `podman machine set --cpus`/`--memory`로 변경하지 못합니다. 크기는 WSL2 전체의 한도인 `%USERPROFILE%\.wslconfig`를 따릅니다. 파일(없으면 만듭니다)에 다음을 적고:

```
[wsl2]
memory=5GB
processors=6
```

PowerShell에서:

```
wsl --shutdown
podman machine start
podman info --format "{{.Host.CPUs}} {{.Host.MemTotal}}"
```

확인: 입력한 값이 표시됩니다(위 값으로 `6 5159100416`, 2026-12-15 확인). Hyper-V 위의 머신이면 `podman machine set`으로 변경합니다(15절 "Hyper-V 머신"). `.wslconfig`는 같은 PC의 다른 WSL 배포판에도 걸립니다. 권할 크기는 아직 정하지 않았습니다(macOS에서 확인한 크기는 CPU 7·메모리 6GB입니다. 14절).

### 4-4. 테스트가 쓸 소켓: 따로 할 일 없음

통합 테스트(Testcontainers)는 `DOCKER_HOST`가 없으면 Windows의 기본 파이프(`npipe:////./pipe/docker_engine`)를 사용하고, podman machine은 시작할 때 그 파이프가 비어 있으면 거기서도 API를 받습니다. 그래서 따로 설정하지 않아도 됩니다(2026-12-15 확인: `DOCKER_HOST`가 빈 창에서 `.\gradlew.bat build`의 통합 테스트가 통과했습니다).

확인: `podman machine start`의 출력에 `API forwarding listening on: npipe:////./pipe/docker_engine`이 있습니다. 7절의 `doctor`도 `컨테이너 소켓(DOCKER_HOST)`을 `[통과]`(기본 파이프 docker_engine)로 표시합니다.

#### (선택) 기본 파이프를 쓰지 못할 때: 머신의 파이프를 저장하기

다른 프로그램(Docker Desktop 등)이 `docker_engine` 파이프를 먼저 차지하면 podman machine이 그 파이프를 열지 못합니다. `podman machine start`의 출력에 위 줄이 없으면 이때입니다. 그러면 머신의 파이프를 `DOCKER_HOST`로 사용자 환경 변수에 한 번 저장합니다.

```
[Environment]::SetEnvironmentVariable("DOCKER_HOST", "npipe://" + ((podman machine inspect --format "{{.ConnectionInfo.PodmanPipe.Path}}") -replace '\\', '/'), "User")
```

새 PowerShell 창을 열고 확인합니다.

```
$env:DOCKER_HOST
```

확인: `npipe:////./pipe/podman-machine-default`처럼 머신의 파이프가 표시됩니다.

- 사용자 환경 변수는 저장한 뒤에 여는 창과 프로그램(IDE 포함)부터 적용됩니다. 열려 있던 창과 IDE는 다시 엽니다.
- `$env:DOCKER_HOST = …`로 지정한 값은 **그 PowerShell 창에서만** 유지됩니다. 다른 창이나 IDE에서 실행하는 빌드는 그 값을 보지 못합니다.
- 머신 이름을 변경하거나 머신을 새로 만들면 파이프 이름이 변경될 수 있으니 위 줄을 다시 실행합니다. 삭제하려면 `[Environment]::SetEnvironmentVariable("DOCKER_HOST", $null, "User")`.
- 머신의 파이프로 통합 테스트가 도는지는 확인하지 않았습니다(16절).

출처: [Podman 설치](https://podman.io/docs/installation), [Testcontainers: Supported Docker environments](https://java.testcontainers.org/supported_docker_environment/), [Microsoft: WSL 고급 설정(.wslconfig)](https://learn.microsoft.com/windows/wsl/wsl-config)

## 5. uv

uv를 설치합니다. 스키마 변경 SQL 검사와 정적 분석(`check code`)이 uv로 고정한 버전의 squawk와 zizmor를 받아 실행합니다. 다른 검사 도구(gitleaks, shellcheck, Caddy)는 설치하지 않습니다: 검사가 처음 실행될 때 고정한 버전을 스스로 받습니다.

```
winget install --id astral-sh.uv -e
```

확인: 새 PowerShell 창에서 `uv --version`이 버전을 찍습니다.

출처: [uv 설치](https://docs.astral.sh/uv/getting-started/installation/)

## 6. 저장소 받기

경로가 짧은 폴더(예: `C:\src`)에 받습니다. `node_modules`와 Gradle의 빌드 폴더는 경로가 길어지기 쉽습니다. 드라이브 문자가 있는 경로에 둡니다(UNC 경로 `\\server\…`는 저장소를 컨테이너에 붙이는 검사(`check deploy`의 shellcheck 등)가 붙이지 못합니다).

```
mkdir C:\src
cd C:\src
git clone https://github.com/isaacwell/kasl kasl
cd kasl
```

- 이제부터 명령은 저장소 맨 위 폴더(루트)에서 실행합니다. 프론트 명령만 `frontend\`에서 실행합니다.
- Gradle은 설치하지 않습니다. 루트의 `.\gradlew.bat`이 정해진 버전(9.9.4)을 받아 사용합니다.

확인: `type frontend\.nvmrc`가 3절에서 설치한 `24.24.0`을 찍습니다. 다르면 그 버전으로 3절의 `fnm install`, `fnm default`를 다시 합니다.

## 7. 설치 확인: `doctor`

지금까지 설치한 것을 한 번에 점검합니다.

```
.\kasl-repo.cmd doctor
```

처음 실행할 때 실행 스크립트가 개발용 명령을 빌드하므로 잠시 걸립니다(`gradlew.bat --quiet :kasl-repo-tools:installDist`, 다음부터는 변경된 것이 없으면 바로 넘어갑니다).

확인: 맨 아래에 `결과: 필수 항목 6개를 모두 갖췄습니다`로 시작하는 줄이 표시되고 JDK·Node.js·Podman이 `[통과]`입니다. 이 시점에는 다음 둘이 `[확인 필요]`로 표시되는 것이 정상입니다.

- `Playwright 버전`: 9절의 프론트 검사가 프론트 의존성을 설치한 뒤에 통과합니다.
- `브라우저 컨테이너 이미지`: 11절의 화면 테스트가 처음 실행될 때 받습니다.

`(선택)`이 붙은 항목(리눅스 검사 컨테이너 이미지, uv)은 없어도 됩니다. `컨테이너 소켓(DOCKER_HOST)`은 `DOCKER_HOST`가 없을 때 기본 파이프 `docker_engine`이 있으면 `[통과]`입니다. 그 파이프가 없으면(머신이 꺼졌거나 다른 프로그램이 차지했습니다) `[확인 필요]`로 표시되고 4-4 "(선택)"의 사용자 환경 변수 저장 명령을 찍습니다.

안 되면: 항목 아래의 "설치·조치"에 Windows에서 실행할 명령이 찍힙니다. `Podman`이 문제면 `podman machine start`. 수정한 뒤 다시 `.\kasl-repo.cmd doctor`를 실행합니다.

## 8. 첫 백엔드 빌드

포맷 검사, 컴파일, 단위·통합 테스트, API 명세 내보내기까지 합니다. 처음에는 Gradle, 의존성, `postgres:18` 이미지를 받아 오래 걸립니다.

```
.\kasl-repo.cmd build backend
```

확인: 끝에 `BUILD SUCCESSFUL`이 표시됩니다. 앞쪽의 `테스트 JVM: 동시에 N개까지(…)` 줄은 동시에 실행하는 테스트 수입니다(14절).

Windows에서 건너뛰는(`SKIPPED`) 테스트가 있습니다. 실패가 아닙니다. 심볼릭 링크를 만드는 테스트는 개발자 모드를 켜면 실행됩니다(설정 → 시스템 → 개발자용 → 개발자 모드. 비활성화되어 있으면 "이 PC는 심볼릭 링크를 만들 수 없습니다"로 건너뜁니다). 실시간 검사를 하는 백신이 테스트용 EICAR 파일을 삭제하거나 차단해도 업로드 차단을 확인하는 테스트는 건너뛰지 않습니다: 앱이 백신이 차단한 임시 파일을 422 `blocked`로 답합니다(16절). POSIX 권한·읽기 전용 폴더·TERM 신호처럼 리눅스에만 있는 동작을 확인하는 테스트도 건너뜁니다(16절 "Windows에서 건너뛰는 테스트").

안 되면:

- 한글이 `?뚯뒪??`처럼 깨지면 1-2의 줄이 이 창에 적용됐는지 확인합니다(프로필을 수정한 뒤 새 창).
- 통합 테스트가 "컨테이너 환경을 찾지 못한다"며 실패하면 머신이 떠 있는지(`podman machine start`), `podman machine start`가 기본 파이프를 열었는지(4-4) 확인합니다. 열지 못했으면 4-4 "(선택)"으로 머신의 파이프를 저장하고 새 창에서 다시 실행합니다.
- 통합 테스트가 컨테이너를 실행하지 못하거나 메모리 부족으로 끝나면 테스트 수를 줄입니다: `$env:KASL_TEST_JVMS=2; .\kasl-repo.cmd build backend`. 또는 4-3에서 머신을 키웁니다.
- 그 밖의 실패 유형은 [build-and-run.md](build-and-run.md#백엔드-빌드가-실패하는-대표적인-경우)에 있습니다.

## 9. 프론트 검사

```
.\kasl-repo.cmd build frontend
```

`frontend\node_modules`가 없거나 `package-lock.json`과 다르면 먼저 `npm ci`를 스스로 실행합니다(`frontend/node_modules가 없어 npm ci를 먼저 실행합니다`). 그다음 `npm --prefix frontend run check`를 실행합니다.

프론트 명령은 루트에서 돌므로 이 창의 기본 Node(3절의 `fnm default`)로 실행됩니다. 6절에서 본 `frontend\.nvmrc`의 버전과 다르면 3절의 `fnm install`, `fnm default`를 그 버전으로 다시 합니다.

확인: 오류 없이 끝납니다(코어 빌드, 린트, 단위 테스트, 데모 검사. [build-and-run.md](build-and-run.md#프론트-kasl-repo-build-frontend)). 이어서 루트에서 `.\kasl-repo.cmd doctor`를 다시 실행하면 `Playwright 버전`이 `[통과]`가 됩니다.

안 되면: `npm ci`가 엔진이 맞지 않는다며 중단되면 `node --version`을 확인합니다. 데모 링크(정션)에서 중단되면 13절.

## 10. 데모 사이트 띄워 보기

데모 사이트를 이 PC에서 실행해 브라우저로 엽니다(운영 서버와는 관계없는 개발용 실행입니다). DB 등 개발용 컨테이너도 이 명령이 스스로 실행합니다.

```
.\kasl-repo.cmd demo start
```

확인: 끝에 `사이트를 실행했습니다`와 주소 두 개(`사이트`, `관리자 화면`)가 표시됩니다. `사이트` 주소를 브라우저로 엽니다(컨테이너의 포트는 podman machine이 Windows의 `127.0.0.1`로 넘겨 줍니다). `.\kasl-repo.cmd demo status`로 주소를 다시 확인합니다.

- 관리자 화면은 `http://localhost:<포트>/admin`이고 패스키로만 로그인합니다. 첫 관리자 설정 링크는 `type build\run-dev\setup-link`로 확인합니다. 직접 확인할 때는 Chrome·Edge 개발자 도구의 WebAuthn 탭(가상 인증기)을 사용하면 패스키가 Windows Hello에 남지 않습니다([build-and-run.md](build-and-run.md#손으로-패스키를-쓸-때-가상-인증기와-초기화-뒤의-예전-패스키)).

다 확인했으면 중지합니다(11절의 실제 서버 E2E는 이것과 따로라 중지하지 않아도 됩니다):

```
.\kasl-repo.cmd demo stop      # 앱과 컨테이너를 멈춘다(데이터는 남는다)
.\kasl-repo.cmd demo reset     # 데이터까지 지우려면 stop 뒤에: DB 볼륨·업로드한 파일·기록과 상태 파일
```

안 되면: 앱 로그는 `build\run-dev\start-app.log`, 빌드 기록은 `build\run-dev\start-build.log`에 있습니다.

여기까지 되면 개발 환경 준비가 끝났습니다.

## 11. (선택) 화면 테스트까지 확인하기

화면을 수정하거나 push 전에 전체 검사를 실행할 것이라면 화면 테스트가 이 PC에서 도는지 한 번 확인합니다. 가짜 API로 실행되는 화면 E2E와 실제 서버 E2E가 있습니다. 브라우저(Chromium·Firefox·WebKit)는 이 PC에 받지 않고 Playwright 공식 컨테이너 이미지 안(podman machine)에서 실행됩니다. 이미지(약 3GB)는 처음 실행할 때 받습니다(인터넷 필요).

먼저 엔진 하나(Chromium)로 실행해 봅니다:

```
.\kasl-repo.cmd test ui demo --project=chromium --project=public-chromium
.\kasl-repo.cmd test e2e demo --project=chromium
```

되면 코어 화면과 다른 엔진도 실행해 봅니다:

```
.\kasl-repo.cmd test ui core --all-engines
.\kasl-repo.cmd test ui core --project=webkit
.\kasl-repo.cmd test ui demo --all-engines
.\kasl-repo.cmd test ui demo --project=webkit --project=public-webkit
.\kasl-repo.cmd test e2e demo --all-engines
```

엔진을 정하지 않으면 Chromium 하나로 바로 돌고, `--all-engines`면 세 엔진을 엔진마다 따로 함께 실행합니다. 엔진 하나의 프로젝트만 주면 그 엔진만 실행됩니다. 실제 서버 E2E(`test e2e demo`)는 엔진마다 데모를 따로 실행해 기본·점검·둘째·셋째·넷째 구성을 차례로 실행한 뒤 내립니다(세 엔진의 테스트는 동시에 실행됩니다).

확인: 각 명령이 Playwright의 `passed` 요약으로 끝나고 실패가 없습니다. 시간이 오래 걸립니다. 유지보수자의 리눅스 개발 VM에서 잰 어림 시간은 [commands.md](commands.md#화면-테스트)에 있고, Windows에서는 재 보지 않았습니다. 마지막으로 `.\kasl-repo.cmd doctor`를 다시 실행해 필수 항목이 모두 `[통과]`인지 확인합니다(`브라우저 컨테이너 이미지`는 이 절에서 받습니다).

안 되면: 포트, Playwright와 이미지의 버전 맞추기, 결과(trace) 위치(`build\e2e-container\<묶음>-<엔진>\`)는 [build-and-run.md](build-and-run.md#화면-테스트)에 있습니다.

## 12. 다음 단계

다음 문서는 준비가 끝난 뒤에 확인합니다.

1. IDE 설정: [ide.md](ide.md)(Windows에서 주의할 것은 그 문서의 끝 절)
2. 커밋 전 할 일, 의존성 변경: [daily-work.md](daily-work.md). push 전에는 `.\kasl-repo.cmd build`가 통과해야 합니다. OS에 닿는 코드를 고쳤거나 릴리스 전이면 `.\kasl-repo.cmd check os`를 실행합니다([daily-work.md](daily-work.md#os-확인-kasl-repo-check-os)). 전체 검사(`check all`)는 리눅스에서 돌므로 Windows에서는 권하지 않습니다(16GB PC에서 약 4시간, 부하로 불안정한 실패가 많았습니다). Windows에서 건너뛰는 검사와 머신 크기에 따른 예산은 14절.
3. (선택) 백엔드는 IDE에서, 화면은 Vite로 개발하기(`.\kasl-repo.cmd demo dev --no-app`): [build-and-run.md](build-and-run.md#ide에서-백엔드를-실행할-때). 명령줄로 앱을 직접 실행하는 길(`demo start --no-app`)은 [build-and-run.md](build-and-run.md#개발용-컨테이너-위에-데모-앱-띄우기)이고, 그 문서의 명령줄 예는 bash 문법입니다. IDE 실행 구성으로 환경 변수를 주는 길은 Windows에서도 같지만 확인하지 않았습니다.
4. (선택) 백엔드 없이 화면 부품만 보기(스타일 가이드, [build-and-run.md](build-and-run.md#백엔드-없이-화면만-스타일-가이드)):

   ```
   .\kasl-repo.cmd styleguide dev              # 5330부터 빈 포트를 찾아 실행한다. Ctrl+C로 끝낸다
   ```

5. 기능 추가하기: [docs/recipes/](../recipes/README.md)

## 13. 문제 해결

| 증상 | 해결 |
| --- | --- |
| Gradle이 Java 25 toolchain을 찾지 못합니다 | 2절. 새 창에서 `java -version`과 `javac -version`이 25인지 확인합니다 |
| `podman machine set --cpus`나 `--memory`가 `changing CPUs not supported for WSL machines`(`changing memory …`)로 거부됩니다 | WSL2 머신은 `.wslconfig`로 크기를 변경합니다(4-3) |
| `podman machine list`가 보통 PowerShell에서 경고를 냅니다 | Hyper-V 머신을 함께 만든 경우입니다. 15절 "Hyper-V 머신" |
| 데모 링크(정션)에서 "이미 있고 이 작업 공간을 가리키지 않습니다"로 중단됩니다 | `examples\demo-site\frontend\node_modules`를 삭제하고 다시 실행합니다. 되풀이되면 16절의 표에 기록합니다 |
| `check deploy` ③이 셸 스크립트의 줄 끝(CRLF)을 실패로 알립니다 | `git add --renormalize .` |
| 관리자 로그인 선택 창에 같은 이름(`dev-owner`·`e2e-owner`)의 패스키가 여럿 표시됩니다 | Windows Hello에 등록했다면 데모 데이터를 삭제하고(`demo reset`) 다시 실행할 때마다 예전 패스키가 쌓입니다. 설정 → 계정 → 패스키에서 `localhost`를 찾아 삭제합니다(로그인 화면의 "삭제하는 법 보기"에도 있습니다. 기기에 자동으로 알리지 않습니다) |
| Ctrl+C로 중단한 뒤 앱·컨테이너가 남았습니다 | `.\kasl-repo.cmd demo stop`으로 중지합니다(`demo dev`는 개발용 컨테이너를 남기는 것이 정상입니다). 바깥 `kasl-repo.cmd`가 "일괄 작업을 끝내시겠습니까 (Y/N)?"를 물으면 Y를 누릅니다 |

모든 OS에 같은 증상(Gradle 데몬과 JDK·Node, 프론트 의존성, 포트, 예전 Playwright 브라우저)은 [daily-work.md](daily-work.md#자주-막히는-곳)에 있습니다(그 문서의 `./gradlew`는 `.\gradlew.bat`로 읽습니다). 리눅스 검사 컨테이너 이미지를 미리 만드는 법은 [README.md](README.md#os마다-다른-것)에 있습니다(Windows에서는 머신 안에서 빌드합니다).

## 14. 알아 둘 것

- 모든 OS에 같은 것은 한 곳에 있습니다: Podman만 지원하는 것, 검사 도구를 스스로 받는 방식, `doctor`의 필수 항목, 명령마다 필요한 도구는 [README.md](README.md#참고-버전-조건의-근거와-도구)에, 브라우저 컨테이너와 `demo` 명령의 차이는 [build-and-run.md](build-and-run.md#데모-사이트와-개발용-컨테이너-명령-선택)에 있습니다.
- 저장소의 `.gitattributes`가 줄 끝을 정합니다: 배치 파일(`.cmd`, `.bat`)만 CRLF이고 나머지는 Git for Windows의 기본 설정(`core.autocrlf=true`)과 관계없이 LF로 풀립니다. 그래서 `prettier --check`(줄 끝 LF)와 새 사이트 검사(`test new-site`)의 파일 비교가 OS에 따라 달라지지 않습니다. Windows용 배치 파일(저장소 루트의 `kasl-repo.cmd`, 새 사이트 템플릿의 `kasl.cmd`)은 ASCII로 작성했습니다.
- `doctor`의 통합 테스트 소켓 항목: Windows에서 `DOCKER_HOST`가 없으면 `doctor`는 기본 파이프 `docker_engine`이 있는지 확인합니다: Testcontainers는 `DOCKER_HOST`가 없으면 Windows의 기본 파이프(`npipe:////./pipe/docker_engine`)를 사용하고, podman machine은 시작할 때 그 이름이 비어 있으면 그 파이프에서도 API를 받습니다. 파이프는 열지 않고 파이프 목록(`\\.\pipe\`)만 읽습니다(열면 서버 쪽 연결 하나를 소비할 수 있습니다). 있으면 통과, 없거나 목록을 읽지 못하면 "확인 필요"입니다. 빌드가 `DOCKER_HOST`를 스스로 찾는 것은 리눅스뿐입니다(`backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.base.gradle.kts`는 `$XDG_RUNTIME_DIR/podman/podman.sock`만 확인합니다).
- `npm run check`와 `npm run e2e`는 데모 사이트 프론트가 `frontend\node_modules`를 사용하도록 링크를 만듭니다(`frontend\scripts\link-demo-site.js`). Windows에서는 관리자 권한이나 개발자 모드가 필요 없는 디렉터리 정션(junction)으로 만듭니다.
- 중단(Ctrl+C): Windows에는 한 프로세스에 보내는 TERM이 없고, 도구가 프로세스를 종료하면 정리 기회 없이 바로 끝납니다(`taskkill /T /F`와 같습니다). 정리할 기회는 콘솔의 Ctrl+C가 이 창의 모든 프로세스에 함께 가는 것뿐입니다. 그래서 `check all`은 Ctrl+C를 받으면 단계에 따로 보내지 않고 단계가 스스로 정리하기를 최대 180초 기다립니다(단계의 명령도 같은 Ctrl+C를 받습니다). 한 번 더 누르면 기다리지 않고 남은 프로세스를 종료하며, 그때는 컨테이너가 남을 수 있습니다(요약의 "남은 컨테이너:" 줄에 이름과 내리는 명령이 표시됩니다). 창을 닫으면 Windows가 몇 초 뒤 모든 프로세스를 종료하므로 정리를 장담할 수 없습니다.
- 빈 포트는 `netstat -ano | findstr LISTENING`으로 확인합니다.

### OS 확인과 리눅스 검사 컨테이너

Windows에서는 전체 검사 대신 `.\kasl-repo.cmd check os`를 실행합니다(단계와 결과 줄은 [daily-work.md](daily-work.md#os-확인-kasl-repo-check-os)). 16GB PC에서 1.5~2시간쯤 걸립니다. 통과하면 찍는 결과 한 줄(`kasl-os-check …`)을 복사해 유지보수자에게 전합니다. 압축 파일로 옮긴 작업 트리처럼 git으로 커밋을 알 수 없으면 결과 줄의 커밋이 `unknown`이 되어 릴리스 조건으로 치지 않습니다.

`check deploy`의 리눅스 검사(서버 스크립트 실행, systemd·Quadlet·visudo·nftables 등)는 Windows에서도 리눅스 검사 컨테이너(Ubuntu LTS)에서 실행됩니다. 저장소 폴더를 컨테이너에 붙이지 않고 실행마다 만든 볼륨에 필요한 파일을 복사해 그 안에서 실행됩니다(붙인 Windows 폴더는 모든 파일이 0777로 표시되고 리눅스 경로가 아닙니다). 복사하는 파일의 실행 권한은 내용으로 정합니다: 첫 줄이 `#!`이면 755, 그 밖은 644이고(예외 목록 `ExecutableBits.NOT_EXECUTABLE`) git의 기록은 읽지 않습니다. 서버 도구 번들(`package-server-tools`)도 같은 규칙입니다. 그래서 zip으로 받아 `git init`한 저장소(모든 파일이 100644)에서도 권한이 리눅스·macOS와 같고, 새 서버 스크립트도 첫 줄에 `#!`만 있으면 됩니다. git의 실행 비트는 리눅스·macOS의 빌드(`ExecutableBitsRepositoryTest`)가 같은 규칙과 맞는지 확인합니다. 검사 뒤 컨테이너 안의 작업 폴더는 `build\deploy-check\box-work`에 꺼내 둡니다. Caddy 실험이 볼륨의 하위 폴더를 붙이므로(`subpath`) podman machine의 Podman은 5 이상이어야 합니다(`podman --version`). 이미지(`localhost/kasl-dev-linux-check:<해시>`)는 `check deploy`가 처음 실행할 때 머신 안에서 빌드합니다.

Windows에서 건너뛰는 검사와 테스트는 16절 "Windows에서 건너뛰는 테스트"에 있습니다. 서버 스크립트를 이 PC로 실행하는 테스트는 `backend/kasl-core`의 `ServerScripts` 하나로만 실행하고, `kasl-repo-tools`의 `HostShellTestsTest`가 그 밖의 것을 실패로 잡습니다.

### 머신 크기와 동시 실행 수

동시에 실행되는 테스트 JVM의 수와 전체 검사 대기열의 예산은 Windows와 머신을 함께 확인하고 정합니다. 계산식은 [daily-work.md](daily-work.md#동시에-도는-수-테스트-jvm과-podman-machine)에 있고, 여기에는 Windows에서 다른 것만 설명합니다.

- 사용할 수 있는 메모리는 작업 관리자의 "사용 가능"과 같은 값(대기 목록을 포함한 것, JDK가 `GlobalMemoryStatusEx`로 읽습니다)입니다.
- 직접 정하려면 `$env:KASL_TEST_JVMS=<수>; .\kasl-repo.cmd build backend`(`.\gradlew.bat`을 직접 사용할 때는 `-Pkasl.testJvms=<수>`)를 줍니다.
- 머신이 Windows보다 작아 예산이 줄면 `check all`이 키우는 법을 찍습니다([daily-work.md](daily-work.md#옵션)). 머신 종류는 `podman machine list --format json`에서 기본 연결의 머신(`Default`, 없으면 머신이 하나일 때 그것)의 `VMType`으로 압니다. WSL2 머신이면 `.wslconfig`에 입력할 `memory=<GB>GB`, `processors=<수>`와 `wsl --shutdown` 뒤 `podman machine start`를, 그 밖이면 `podman machine stop` / `podman machine set --cpus <수> --memory <MiB>` / `podman machine start`를(Hyper-V 머신이면 앞에 "관리자 PowerShell에서(Hyper-V 머신은 관리자 권한이 있어야 크기를 바꿀 수 있습니다)"를 붙여), 종류를 읽지 못하면 두 방법을 모두 찍습니다.
- 머신이 WSL2 위에 있는지는 `podman machine list`의 VM TYPE 열(`wsl`, `hyperv`)로 확인합니다. `podman machine inspect`의 `ConfigDir`도 `…\containers\podman\machine\wsl`처럼 종류의 폴더로 끝납니다.

## 15. 설치 방법의 다른 길

- **JDK**: SDKMAN!은 Windows에 직접 설치되지 않습니다(WSL이나 Git Bash 안에서 사용합니다). 출처: [Adoptium: Windows 설치](https://adoptium.net/installation/windows/)
- **Node**: Node.js 공식 설치 파일(24.x). 버전이 조건 안이면 됩니다.
- **fnm 설정의 뜻**: `--use-on-cd`는 들어간 폴더의 `.nvmrc`를 따라 버전을 변경하고, 그 버전이 없으면 설치할지 묻습니다(`frontend\`로 들어갈 때). `--version-file-strategy=recursive`는 들어간 폴더에 `.nvmrc`가 없으면 상위 폴더로 올라가며 찾게 합니다. 저장소의 버전 파일은 `frontend\.nvmrc` 하나라, 이것이 없으면 `frontend\packages\kasl`처럼 하위 폴더로 바로 들어가거나 IDE 터미널이 하위 폴더에서 열릴 때 버전이 변경되지 않습니다.
- **Podman**: Podman Desktop 대신 Podman의 Windows 설치 파일. Podman Desktop은 podman 명령과 머신 설정을 함께 설치합니다.

### Hyper-V 머신

Windows Pro 이상에서는 WSL2 대신 Hyper-V 위에 머신을 만들 수 있습니다(2026-12-15 확인, Podman 6.2.0). 관리자 PowerShell에서:

```
$env:CONTAINERS_MACHINE_PROVIDER="hyperv"
podman machine init --cpus 4 --memory 4096 <머신 이름>
podman machine start <머신 이름>
```

- `start` 때 이 머신을 기본 연결로 변경할지 묻습니다.
- Hyper-V 머신은 관리자 PowerShell에서 머신을 중지하고 `podman machine set --cpus <수> --memory <MiB>`로 크기를 변경합니다(`--cpus 6 --memory 5120`이 반영되어 `podman info`가 `6 5140135936`을 보였습니다).
- 머신 관리(`start`/`stop`/`set`/`rm`)는 관리자 PowerShell이나 Hyper-V Administrators 그룹이 필요합니다. 보통 PowerShell에서는 머신 관리가 "Hyper-V machines require Hyper-V admin rights" 경고로 실패하지만(`podman machine list`에도 경고가 납니다) `podman info`와 `podman run`은 됩니다. 그래서 `check all`이 머신 때문에 예산이 줄었다고 알릴 때 Hyper-V 머신이면 `podman machine set` 안내 앞에 "관리자 PowerShell에서"를 붙입니다(14절 "머신 크기와 동시 실행 수").
- `podman machine list --format json`은 보통 창에서도 두 방식의 머신과 `VMType`·`Default`를 표시합니다. `--all-providers` 옵션은 이 버전에 없습니다.
- 이 머신으로 KASL의 빌드와 검사를 실행해 보지는 않았습니다.

## 16. 확인한 환경과 확인하지 못한 것

KASL 전체를 확인한 환경은 리눅스([linux.md](linux.md) 16절)이고, Windows에서는 PC 한 대에서 아래를 실행해 보았습니다.

### 확인한 환경

| 항목 | 값 |
| --- | --- |
| Windows | Windows 11 Pro, 실시간 검사를 하는 백신 설치, 개발자 모드 끔, 보통 권한의 PowerShell 창 |
| JDK | Temurin 25.0.5.1 |
| Node | 기본 버전 24.11.1(`frontend\`에서는 fnm이 24.23.0으로 바꿈) |
| Podman | Podman Desktop(Podman 6.2.0 클라이언트, 6.2.1 서버), WSL2 머신(루트 없는 모드, "Import host trusted CA certificates" 켬) |
| 머신 크기 | `.wslconfig`로 변경해 CPU 6·메모리 약 5GB, 나중에 CPU 12·메모리 약 8GB |

### 확인한 명령

| 명령 | 결과 |
| --- | --- |
| `.\kasl-repo.cmd doctor` | 필수 6개와 선택 2개 통과(`npm ci` 전에는 Playwright 버전이 "확인 필요") |
| `.\kasl-repo.cmd build backend` | 통과. 35분(머신 CPU 12·메모리 약 8GB), 테스트가 하나씩 돈 때(사용할 수 있는 메모리 약 5GB) 51분 50초 |
| 통합 테스트의 소켓 | `DOCKER_HOST` 없이 기본 파이프로 통과(4-4). 정리용 컨테이너(Ryuk)를 비활성화하지 않은 채 |
| `.\kasl-repo.cmd test new-site` | 통과. 만든 사이트에서 `new site`·`update dependency-locks`·`build`(3분 44초)·`start`·`stop`·다시 `start`·`reset`이 정상이었습니다 |
| `.\kasl-repo.cmd test e2e demo` | 세 엔진에서 75개 중 74개가 통과했습니다. 실패한 하나(백신이 업로드 임시 파일을 삭제한 경우)는 앱이 422 `blocked`로 답하게 수정했고, 수정한 뒤 그 테스트가 세 엔진에서 통과했습니다 |
| `.\kasl-repo.cmd check os` | 통과(86분 14초, 2026-12-29). `build` 10분 25초(백엔드는 앞선 실행의 결과를 다시 사용했습니다. 처음부터 실행하면 50분 남짓), `new-site` 27분 56초, `e2e-chromium` 24분 54초, `ui-demo-chromium` 7분 34초, `deploy` 15분 20초. 프론트 검사와 리눅스 검사 컨테이너(`check deploy`)도 여기서 통과했습니다. 결과 줄은 `scripts/os-checked.txt`에 있습니다 |
| 머신 크기 변경하기 | `podman machine set`은 WSL2 머신에서 거부되고, `.wslconfig` → `wsl --shutdown` → `podman machine start`로 변경되었습니다(4-3). `podman machine inspect`의 `Resources`는 실제와 달랐습니다(inspect는 CPU 8·메모리 2048MiB, `podman info`는 CPU 16·메모리 약 2.84GiB) |
| Hyper-V 머신 | 만들기와 크기 변경하기(15절). 이 머신으로 빌드와 검사는 실행해 보지 않았습니다 |
| 한글 출력 | 1-2의 줄 없이는 Gradle의 한글이 깨지고, 그 줄 뒤에는 제대로 보였습니다 |
| fnm의 `--use-on-cd` | `cd frontend`에서 `.nvmrc`의 버전을 설치할지 묻고, 루트의 기본 버전은 그대로였습니다(9절) |

### 확인하지 못한 것

| 항목 | 상태 |
| --- | --- |
| 전체 검사의 통과 | 전체 검사(`check all`)는 실행해서 발견한 실패를 수정했고, 수정한 뒤 통과를 다시 확인하지 않았습니다. 2026-12-22부터 Windows의 전체 검사 통과는 목표로 두지 않습니다(전체 검사는 리눅스에서 실행합니다). 대신 `check os`를 실행합니다 |
| `demo dev` | Ctrl+C가 같은 콘솔의 백엔드(java)·Vite(node)에도 닿습니다. 바깥 `kasl-repo.cmd`가 "일괄 작업을 끝내시겠습니까 (Y/N)?"를 물을 수 있습니다(그때 Y). 끝난 뒤 `netstat -ano`에 백엔드·Vite의 포트가 남지 않는지 확인합니다 |
| 중단(Ctrl+C) | 도구가 실행한 앱·컨테이너가 남는지, `check all`이 Ctrl+C 뒤 단계의 정리를 기다리는지(14절). 남으면 개발용 실행은 `.\kasl-repo.cmd demo stop`으로 중지하고, `test e2e demo`·`test upgrade`는 다음 실행이 시작할 때 스스로 치웁니다 |
| `test new-site` ⑪의 `/run` 볼륨 | 이 PC의 빌드 폴더를 붙입니다. Windows 폴더는 권한이 0777로 표시되므로 권한을 확인하는 검사가 추가되면 실패할 수 있습니다 |
| 이미지 취약점 검사(`check image`, 사이트의 `release scan`) | 이미지 파일을 SELinux 레이블(`:z`)과 함께 붙입니다. WSL2 머신은 SELinux가 없어 될 것으로 봅니다. Hyper-V 머신(SELinux가 켜짐)에서는 확인하지 않았습니다 |
| 머신의 파이프로 통합 테스트 | 4-4 "(선택)"처럼 `DOCKER_HOST`를 머신의 파이프로 둔 통합 테스트, 사용자 환경 변수로 저장하는 명령, `doctor`가 파이프 목록으로 `docker_engine`을 찾는 것 |
| Hyper-V 머신의 `check all` 안내 | `check all`이 Hyper-V 머신을 알아보고 "관리자 PowerShell에서"를 붙이는 것은 단위 테스트로만 봤습니다 |
| podman machine의 크기 | 기본 크기로 통합 테스트가 통과하는지, 권할 크기(4-3) |
| 데모 링크의 정션 | `link-demo-site.js`가 정션을 만들고 다시 실행할 때 같은 대상으로 알아보는지(13절) |
| 개발자 모드를 켠 PC | 심볼릭 링크 테스트가 도는지 |
| `fnm default` | `fnm install`이 첫 버전을 기본으로 자동으로 두는지. 3절처럼 버전을 주고 설치하는 순서 |
| 명령 프롬프트·Git Bash의 fnm 설정 | 3절의 설정은 fnm 공식 안내를 따랐고 Windows에서 실행해 보지 않았습니다 |
| 한글 출력의 나머지 | 1-2의 줄을 둔 창에서 개발용 명령 전체와 테스트 출력이 깨지지 않는지 |
| 그 밖의 개발용 명령 | 위 표 밖의 명령, 실행 중에 사이트의 `upgrade`가 `kasl.cmd`를 덮어써도 되는지, PowerShell의 `.\kasl`이 선택하는 파일. 리눅스와 같은 Java 코드가 돌고 OS에 따라 다른 부분(`gradlew.bat`, `npm.cmd`, `PATHEXT`로 배치 파일 찾기, `java.exe`)만 코드로 맞췄습니다 |
| 비밀 파일의 권한 | Windows에는 POSIX 권한이 없어 개발 도구가 600으로 만드는 파일(개발용 컨테이너의 접속 정보 등)은 폴더의 권한(ACL)을 이어받습니다. 저장소를 사용자 프로필 밖(`C:\src` 등)에 두면 그 폴더의 기본 ACL이 다른 사용자에게 수정 권한을 부여할 수 있습니다. 운영자 명령의 `~/.kasl/operator.conf` 권한 검사도 Windows에서는 하지 않습니다 |
| Windows에서 빌드한 이미지의 파일 권한 | 원격 Podman은 Windows의 빌드 폴더를 넘길 때 모든 파일을 실행 권한(755)으로 포함합니다. 릴리스 이미지는 권한을 직접 정해 영향이 없습니다. 릴리스 빌드는 리눅스에서 합니다 |
| 사이트의 `kasl.cmd build image`·`release build`, 운영자 명령 | Windows에서 실행해 보지 않았습니다 |
| Windows Hello 패스키 | 로그인 화면의 "삭제하는 법 보기"에 기재한 경로(설정 → 계정 → 패스키)도 확인하지 않았습니다 |
| STS·VS Code | Windows용을 그대로 사용합니다([ide.md](ide.md)). 확인하지 않았습니다 |
| 프로필 실행 정책 | 1-2의 실행 정책 안내 |
| kasl-config 테스트의 "파일 열기" 창 | 프론트 검사의 `@isaacwell/kasl-config` 테스트 중 원인을 모르는 "파일 열기" 창이 한 번 떴습니다. 원인을 찾지 못했습니다 |

### Windows에서 건너뛰는 테스트

건너뛰는 테스트는 테스트 로그에 `SKIPPED`로 남습니다. 실패가 아닙니다.

| 테스트 | 건너뛰는 때 | 이유 |
| --- | --- | --- |
| 심볼릭 링크를 만드는 테스트 | 개발자 모드가 꺼져 있을 때("이 PC는 심볼릭 링크를 만들 수 없습니다") | 보통 권한으로는 심볼릭 링크를 만들 수 없습니다. 설정 → 시스템 → 개발자용 → 개발자 모드를 켜면 실행됩니다 |
| POSIX 권한·읽기 전용 폴더를 확인하는 테스트 | 항상 | Windows에는 POSIX 권한이 없고, 읽기 전용 속성은 폴더 안의 쓰기를 차단하지 않습니다 |
| 하위 프로세스에 TERM을 보내 정리를 기다리는 테스트 | 항상 | Windows에는 한 프로세스에 보내는 TERM이 없습니다(14절 "중단") |
| `:kasl-core:test`의 `ReplayFilesTest` read 테스트 3개 | 항상 | 서버의 올리기 스크립트(`infra/server/container/audit-upload.sh`)는 Ubuntu LTS의 GNU 도구를 사용합니다. 스크립트 자체는 `check deploy`가 리눅스 검사 컨테이너에서 확인합니다 |
| `test new-site` ⑫의 x86_64 이미지(앱, DB) 확인 | 이 PC가 x86_64가 아닐 때 | x86_64 에뮬레이션을 리눅스의 binfmt로만 확인합니다 |
| PATH의 실행 파일 찾기, semgrep 규칙 테스트 | 해당 도구가 이 PC에 없을 때 | 이 PC의 도구를 확인하는 테스트입니다 |

# 릴리스와 배포

> **아직 실제 서버에서 확인하지 않았습니다.** 이 문서의 릴리스 빌드 VM·운영자 PC·서버 단계는 개발 PC와 테스트 컨테이너에서만 실행해 보았고, 실제 운영 서버(x86_64 Ubuntu)에서 처음부터 끝까지 따라 해 본 적이 없습니다. 처음 배포할 때는 단계마다 출력을 확인하고, 다른 것이 표시되면 KASL에 알립니다.

운영에 사용하는 산출물(릴리스)을 만들어 배포로 넘기는 순서입니다. 릴리스(1~4단계)는 두 운영 방식이 같고 이 문서에서 자세히 설명합니다. 배포(5단계부터)는 사이트의 `kaslInfra`에 따라 다릅니다([new-site.md](new-site.md) "운영 방식 고르기").

- 권장 인프라(`recommended`): 이 문서에는 요약만 있습니다. 서버에 배포하는 절차와 출력, 실패했을 때의 대처는 운영자 설명서 [배포](../manual/operator/04-deploy.md)에 있습니다.
- 자체 방식(`none`): 아래 ["5~6. 배포: 자체 방식"](#56-배포-자체-방식-kaslinfranone)을 따릅니다. 운영자 설명서는 필요하지 않습니다.

명령만 확인하려면 [commands.md](commands.md)(치트 시트)를 참고합니다.

| 단계 | 어디에서 | 하는 일 |
| --- | --- | --- |
| 1 | 개발 PC, 사이트 프로젝트 폴더 | 릴리스 전 검사, 태그, CI 확인 |
| 2 | 릴리스 빌드 VM | 태그한 커밋을 다시 빌드 (`./kasl release build`) |
| 3 | 릴리스 빌드 VM | 이미지와 화면 패키지의 취약점 검사 (`./kasl release scan`) |
| 4 | 운영자 PC | 파일을 옮겨 받아 불러오기 (`./kasl release load`) |
| 5~7 | 운영자 PC와 서버 | 권장 인프라: 배포(`./kasl ops deploy`), 확인 링크로 확인, 점검 모드 해제([운영자 설명서](../manual/operator/04-deploy.md)). 자체 방식: 자체 절차 |

CI가 만든 이미지는 운영에 사용하지 않습니다. CI는 외부 도구와 의존성을 실행하므로 오염될 수 있고, 그 결과물이 개인정보를 처리하는 운영 서버에 바로 설치되면 안 되기 때문입니다. 사이트 CI(`kaslCi`가 선택한 곳의 워크플로, KASL이 관리하는 파일)는 빌드·테스트, 정적 분석과 비밀 값 유출 검사, 이미지와 화면 패키지의 취약점 검사만 하고 사이트를 서버에 배포하지는 않습니다. 그래서 서버 접속 키나 비밀번호를 CI에 등록하지 않아도 됩니다. 운영에 사용하는 산출물은 배포할 커밋을 **릴리스 빌드 VM**(깨끗한 이미지에서 새로 만든 x86_64 VM)에서 다시 빌드해 만듭니다. 이미지는 레지스트리에 업로드하지 않고 파일로 옮기며, 이미지 id는 VM·운영자 PC·서버에서 같아야 합니다.

CI 워크플로는 새 사이트 생성기의 질문 `ci`로 선택합니다([new-site.md](new-site.md) "CI 고르기"): `github`(GitHub Actions, GitHub이 제공하는 러너), `forgejo`(Forgejo Actions, 직접 운영하는 러너), `none`(KASL이 CI 파일을 만들지 않음). 두 워크플로 모두 실제 러너에서 아직 실행해 보지 않았습니다. GitLab처럼 다른 곳의 CI나 직접 운영하는 러너를 사용하려면 `none`을 선택하고 워크플로를 직접 만듭니다. 이때도 위의 원칙(비밀 값을 두지 않고 배포하지 않으며, 컨테이너 소켓은 테스트 작업에만 줍니다)을 지킵니다.

아래 예의 `<사이트>`는 사이트 코드(`application.yaml`의 `kasl.site.code`), `1.4.0`은 이번 버전입니다. Windows PowerShell에서는 `./kasl` 대신 `.\kasl.cmd`를 사용합니다.

## 1. 릴리스 전 검사와 태그 (개발 PC)

릴리스 빌드는 테스트를 실행하지 않습니다. 테스트와 생성 파일 비교는 태그할 커밋의 CI와 이 단계가 담당합니다.

```
./kasl upgrade --check          # KASL 버전을 올렸다면: KASL이 관리하는 파일이 이 버전과 같은지
./kasl test e2e                 # 화면 E2E는 CI에 없다. 직접 돌린다
./kasl check all --strict       # CI와 같은 검사. 건너뛴 검사도 실패로 본다
git tag v1.4.0
git push origin v1.4.0
```

- 확인: 사이트 CI에서 그 커밋의 작업(빌드와 테스트, 정적 분석)이 모두 통과했습니다. 이미지 작업은 `main` 브랜치에서만 실행됩니다.
- KASL이 만든 CI가 없는 사이트(`kaslCi=none`)는 확인할 CI 결과가 없으므로, 그 커밋에서 위의 `./kasl check all --strict`(또는 직접 둔 CI)가 통과했는지가 확인입니다. 2단계의 `./kasl release build`가 빌드 전에 이것을 묻고(묻지 않고 실행하려면 `--checks-passed`), 기록 파일에 `CI=none`과 `CHECKS_CONFIRMED=1`을 남깁니다. 이것은 실행한 사람의 자기 확인일 뿐 검증이 아닙니다(릴리스 빌드 VM은 컨테이너 소켓이 없어 테스트를 직접 실행하지 않습니다). `github`·`forgejo` 사이트의 기록 파일에는 `CI=<값>`만 남습니다.
- 안 되면: `./kasl upgrade`의 필수 항목이 남았으면 2단계가 거부합니다. 끝내고 커밋한 뒤 그 커밋에 태그를 붙입니다. 생성 파일(`frontend/src/generated/`)이 다르다고 실패하면 `./kasl build`가 알린 파일을 커밋합니다.

## 릴리스 빌드 VM 만들기

릴리스할 때마다 새 VM을 만들고, 만든 파일을 운영자 PC로 옮긴 뒤(4단계) 삭제합니다. 개발이나 CI에 사용하던 VM과 운영 서버는 사용하지 않습니다. 의존성이나 도구가 오염되어 있으면 운영 이미지에도 들어가기 때문입니다.

### 만드는 곳

| PC | 방법 |
| --- | --- |
| x86_64 PC | PC의 가상 머신이나 클라우드의 VM |
| Arm PC(Apple Silicon Mac, Windows on Arm) | **클라우드의 x86_64 VM**. AWS EC2나 Lightsail이면 x86_64 종류를 선택합니다(EC2의 `t4g`처럼 이름에 `g`가 있는 Graviton은 Arm입니다) |

Arm PC에서 x86_64 이미지를 에뮬레이션(qemu)으로 빌드하는 방법은 Arm 리눅스에서만 확인했습니다. macOS와 Windows에서는 확인하지 않았으므로 권하지 않습니다. `KASL_IMAGE_PLATFORM=linux/arm64`로 만든 이미지는 x86_64 운영 서버에서 실행되지 않습니다.

### 사양

| 항목 | 값 |
| --- | --- |
| 운영체제 | Ubuntu 24.04 LTS, x86_64 |
| CPU, 메모리 | 2코어, 8GB부터 시작합니다 |
| 디스크 | 40GB |
| 네트워크 | 인터넷으로 나가는 연결(패키지와 이미지를 받습니다). 들어오는 연결은 SSH만, 자기 IP에서만 허용합니다 |

<!-- 확인 필요: 사양은 측정한 값이 아니라 시작점이다. 릴리스 빌드만 실행할 때의 메모리와 디스크 사용량을 재고 수정한다 -->

### 도구 설치

일반 사용자로 로그인해 실행합니다. `sudo`는 패키지를 설치할 때만 사용합니다.

1. git과 Podman을 설치합니다.

   ```
   sudo apt-get update
   sudo apt-get install git curl zip unzip podman
   ```

2. SDKMAN!으로 JDK 25를 설치합니다. `<n>`은 `sdk list java`에 표시되는 25의 최신 수정 버전입니다.

   ```
   curl -s "https://get.sdkman.io" | bash
   source ~/.sdkman/bin/sdkman-init.sh
   sdk install java 25.0.<n>-tem
   ```

3. fnm으로 Node.js를 설치합니다. 버전은 사이트 CI와 같은 24.24.0입니다.

   ```
   curl -fsSL https://fnm.vercel.app/install | bash
   source ~/.bashrc
   fnm install 24.24.0
   fnm default 24.24.0
   ```

4. 확인합니다.

   ```
   uname -m                                          # x86_64
   java -version                                     # 25
   node --version                                    # v24.24.0
   podman info --format '{{.Host.Security.Rootless}}'  # true
   ```

trivy와 uv는 설치하지 않습니다. 컨테이너 소켓(`podman.socket`)도 활성화하지 않습니다. 릴리스 빌드는 테스트를 실행하지 않아 소켓을 사용하지 않습니다.

사이트의 git 저장소에는 **읽기 권한만** 있는 배포 키(deploy key)나 토큰으로 접속합니다. 운영 서버의 접속 키와 비밀 값은 이 VM에 두지 않습니다.

<!-- 확인 필요: KASL의 CI는 ubuntu-24.04(x86_64) 러너에서 새 사이트의 `release build`까지 실행하게 되어 있다. 그러나 새 VM을 만들어 이 절차를 처음부터 따라 해 보지는 않았다 -->

## 2. 릴리스 빌드 (릴리스 빌드 VM)

VM은 위의 "릴리스 빌드 VM 만들기"대로 준비합니다. 운영 서버와 같은 x86_64여야 합니다: 앱 이미지와 권장 인프라의 DB 이미지 빌드에 실행 단계(패키지 갱신과 설치)가 있어 다른 CPU에서는 에뮬레이션이 필요합니다. 앱 이미지를 빌드할 때 Ubuntu 보안 수정본을 받으므로 VM에서 `snapshot.ubuntu.com`, `archive.ubuntu.com`, `security.ubuntu.com`에 접속할 수 있어야 합니다. 사이트 CI와 개발 PC에서 `./kasl build image`를 실행할 때도 같습니다.

```
git clone <사이트 저장소 주소> site
cd site
git checkout v1.4.0
./kasl release build v1.4.0
```

- 작업 트리가 깨끗하고 그 태그인지, 업그레이드 안내의 필수 항목이 남지 않았는지 먼저 확인합니다. `kaslCi=none`이면 이어서 그 커밋에서 `./kasl check all --strict`(또는 직접 둔 CI)가 통과했는지 묻습니다(1단계의 확인. 묻지 않고 실행하려면 `--checks-passed`). 남은 `frontend/node_modules`·`frontend/dist`를 삭제하고 컴파일·포맷 검사·프론트 빌드·실행 jar 생성까지 실행합니다(컨테이너 소켓을 사용하는 테스트는 실행하지 않습니다. 같은 커밋의 CI나 1단계에서 실행했습니다).
- 확인: 아래와 같이 출력되고 `release/` 폴더에 파일이 생깁니다. DB 이미지는 권장 인프라 사이트에서만 만듭니다.

```
DB 이미지 파일을 만들었습니다 (… 바이트)
  이미지 파일   release/<사이트>-db-1.4.0.tar

릴리스 이미지 파일을 만들었습니다 (… 바이트)

  이미지 파일   release/<사이트>-1.4.0.tar
  jar           release/<사이트>-1.4.0.jar
  기록          release/<사이트>-1.4.0.tar.release

이어서 할 일
  …
```

| 파일 | 내용 |
| --- | --- |
| `<사이트>-1.4.0.tar` | 앱 이미지(linux/amd64) |
| `<사이트>-1.4.0.jar` | 실행 jar(컨테이너 없이 배포할 때 사용합니다) |
| `<사이트>-1.4.0.sbom-backend.cdx.json`, `…sbom-frontend.cdx.json` | 실행 jar에서 추출한 오픈소스 목록(SBOM, CycloneDX): 서버 라이브러리와 화면 번들의 npm 패키지 |
| `<사이트>-1.4.0.sbom-image.cdx.json` | trivy로 만든 앱 이미지의 SBOM: 운영체제 패키지와 이미지 안의 프로그램(jar 안의 라이브러리는 `backend` SBOM에 있습니다) |
| `<사이트>-1.4.0.tar.release` | 기록 파일: 태그, 커밋, 이미지 id(권장 인프라는 두 이미지), 체크섬(이미지와 SBOM), 앱 이미지의 Containerfile 출처(`CONTAINERFILE=kasl`이면 KASL 기본값, `site`이면 사이트 프로젝트 루트의 `Containerfile`). 비밀 값은 없습니다 |
| (권장 인프라) `<사이트>-db-1.4.0.tar`, `…sbom-db-image.cdx.json` | pgaudit이 포함된 DB 이미지와 그 SBOM |

- 안 되면: KASL 버전을 업그레이드한 사이트에서 업그레이드 안내의 필수 항목이 남아 있으면 `업그레이드 안내의 필수 항목이 남았습니다: ./kasl upgrade`로 거부합니다. `./kasl upgrade`를 통과시킨 커밋에 태그를 다시 붙입니다([upgrade.md](upgrade.md)). 빌드가 커밋된 생성 파일(`frontend/src/generated/`의 `build-settings.ts`)을 다시 만들어 내용이 달라지면 중단됩니다. 개발 PC에서 `./kasl build` 뒤 커밋하고 태그를 다시 붙입니다. GPL·AGPL·LGPL 같은 라이선스의 의존성이 섞여도 실패합니다(아래 "오픈소스 고지").

## 3. 취약점 검사 (릴리스 빌드 VM)

```
./kasl release scan release/<사이트>-1.4.0.tar
```

- 확인: 0으로 끝나고, 끝의 "검사 결과"에 대상마다 `통과`가 표시됩니다. 대상은 앱 이미지(권장 인프라는 DB 이미지도)와 화면 패키지입니다.
- 화면 패키지는 화면 번들에 든 npm 패키지(React, 라우터 등)입니다. 번들에는 패키지 폴더가 남지 않아 이미지 검사로는 찾을 수 없으므로, 릴리스의 `…sbom-frontend.cdx.json`을 같은 기준으로 따로 검사합니다. 이 파일이 없거나 읽지 못하면 통과가 아니라 실패입니다. 개발에만 사용하는 패키지(Vite, Playwright 등)는 번들에 포함되지 않아 검사하지 않습니다.
- 검사할 때 취약점 DB를 내려받으므로 인터넷 연결이 필요합니다.
- 안 되면: 수정할 수 있는 HIGH 이상의 취약점이 있으면 실패합니다. 화면 패키지는 패키지마다 수정할 방법이 표시됩니다. KASL이 버전을 정하는 패키지에서 왔으면 KASL 버전을 업그레이드하고([upgrade.md](upgrade.md)), 사이트가 추가한 패키지에서 왔으면 `frontend/package.json`에서 그 패키지를 올립니다. 이미지에서 발견된 것은 사이트가 추가한 서버 라이브러리면 그 버전을, 그 밖(운영체제 패키지 등)은 KASL 버전을 업그레이드합니다. 올린 커밋으로 1단계부터 다시 합니다. 취약점을 예외로 두는 목록은 없습니다.

## 4. 운영자 PC로 옮겨 불러오기

`release/` 폴더 전체를 운영자 PC로 옮깁니다(scp 등). 이미지, 기록 파일, SBOM이 같은 폴더에 있어야 합니다. 레지스트리에는 업로드하지 않습니다. 기록 파일에는 서명이 없습니다: 체크섬은 옮기다 깨진 것을 잡을 뿐 바꿔치기를 방지하지 못하므로, 옮기는 길을 믿을 수 있어야 합니다.

사이트 프로젝트 폴더에서, 옮긴 파일을 지정해 실행합니다.

```
./kasl release verify <폴더>/<사이트>-1.4.0.tar   # 체크섬만 본다(Podman에 불러오지 않는다)
./kasl release load <폴더>/<사이트>-1.4.0.tar     # 체크섬 확인 → Podman에 불러오기 → 이미지 id 대조
```

- 확인: 이미지 이름과 이어서 실행할 명령이 표시됩니다. DB 이미지에 대한 줄은 권장 인프라 사이트에서만 표시됩니다.

  ```
  체크섬 확인: <사이트>-1.4.0.tar
  체크섬 확인: ./<사이트>-1.4.0.sbom-backend.cdx.json
  …
  체크섬 확인: ./<사이트>-db-1.4.0.tar
  이미지를 불러왔습니다.
    이미지   localhost/<사이트>:1.4.0
    id       <이미지 id>
    태그     v1.4.0
    커밋     <커밋>
  DB 이미지를 불러왔습니다.
    이미지   localhost/<사이트>-db:1.4.0
    id       <DB 이미지 id>
  기록과 SBOM을 보관했습니다.
    SBOM   backend, frontend, image, db-image
    폴더   /home/<사용자>/.kasl/releases/<사이트>/releases/1.4.0
  …
  ```

- 기록과 SBOM은 이 PC의 보관소(`~/.kasl/releases/<사이트>/releases/<버전>/`, 변경하려면 환경 변수 `KASL_RELEASES_DIR`)에 저장됩니다. 권장 인프라의 배포는 이것을 서버로 함께 보냅니다. 취약점이 알려졌을 때의 `./kasl sbom find <패키지> [버전]`과 매월의 `./kasl sbom scan`도 이 보관소를 읽습니다.
- 안 되면: 검사용 건너뛰기(`KASL_RELEASE_SKIP_BUILD`, `KASL_RELEASE_ALLOW_DIRTY`, `KASL_RELEASE_SKIP_IMAGE_SBOM`)로 만든 릴리스는 `검사용으로 만든 릴리스입니다`로 거부합니다. 태그한 커밋에서 건너뛰기 없이 2단계를 다시 실행합니다. macOS·Windows에서는 릴리스 폴더가 podman machine이 나눠 받은 폴더(macOS 기본 `/Users`) 안이어야 합니다.

## 5~7. 배포: 권장 인프라 (`kaslInfra=recommended`)

사이트 프로젝트 폴더와 서버에서 실행하는 명령의 요약입니다. 처음 배포한다면 먼저 운영자 설명서 [서버 준비](../manual/operator/02-server-setup.md)와 [비밀 값 넣기와 변경하기](../manual/operator/03-secrets.md)의 순서로 서버를 갖춥니다(서버 만들기, 서버 파일, 서버 도구, 비밀 값, 사이트 설치, 백업 저장소).

| 단계 | 어디에서 | 명령 | 자세한 절차 |
| --- | --- | --- | --- |
| 5 | 운영자 PC | `./kasl ops deploy <별칭> localhost/<사이트>:1.4.0`. 첫 배포와 DB 이미지가 변경된 버전에는 `--db-image localhost/<사이트>-db:1.4.0`을 붙입니다 | [배포 (운영자 PC)](../manual/operator/04-deploy.md#4-배포-운영자-pc) |
| 6 | 서버 | `kasl-cmd <사이트> issue-preview-link --reason="배포 확인"` | [확인 링크로 확인](../manual/operator/04-deploy.md#5-확인-링크로-확인) |
| 7 | 서버 | 이상이 없으면 `maint off <사이트>`, 문제가 있으면 `kasl-deploy rollback <사이트>` | [다시 열기](../manual/operator/04-deploy.md#6-다시-열기), [문제가 있을 때](../manual/operator/04-deploy.md#문제가-있을-때) |

- KASL 버전을 업그레이드한 릴리스면 배포 **전에** `./kasl ops install server-tools <별칭>`으로 서버 도구를 먼저 업데이트합니다([KASL 버전 올리기](../manual/operator/09-upgrade.md)). 버전이 다르면 배포 명령이 서버를 변경하기 전에 중단됩니다.
- 배포가 끝나도 **점검 모드는 켜져 있습니다.** 7단계에서 해제해야 방문자가 사이트를 볼 수 있습니다.
- 운영 주체의 법적 성격에 답변이 없거나 잘못된 값이 있으면 배포 명령이 경고합니다. 배포를 차단하지는 않지만 앱이 시작하지 않으므로 값을 입력하고 다시 빌드합니다([new-site.md](new-site.md) "운영 주체의 법적 성격").
- 첫 배포 뒤에는 서버에서 첫 관리자의 설정 링크를 발급해 첫 관리자에게 전달합니다([서버 준비의 "첫 배포와 첫 관리자"](../manual/operator/02-server-setup.md#9-첫-배포와-첫-관리자)). 링크는 비밀번호와 같으므로 대화·이슈·로그에 붙여 넣지 않습니다.

## 5~6. 배포: 자체 방식 (`kaslInfra=none`)

`ops deploy` 같은 배포 명령은 없습니다. 4단계의 앱 이미지(`<사이트>-1.4.0.tar`)나 실행 jar(`<사이트>-1.4.0.jar`)를 자체 절차로 서버에 업로드합니다. [운영 환경 조건](../environment/README.md)의 다음을 지킵니다.

- "실행 차례": 스키마 변경(`--kasl.mode=migrate`)을 앱보다 먼저, 한 번만 실행합니다. 점검 모드가 필요한 변경과 되돌리기의 차례도 이 절에 있습니다.
- "앱 설정 키"·"비밀 값": 운영 환경(`kasl.environment=production`)에서 꼭 입력할 값, 서버 구성에 묶인 값(환경 변수), 비밀 값 폴더.
- "포트, 헤더, 경로": 앞단 프록시가 맞출 헤더·경로·본문 한도.

```
java -jar <사이트>-1.4.0.jar --kasl.mode=migrate     # 스키마 변경(운영 설정과 같은 환경 변수로)
java -jar <사이트>-1.4.0.jar                         # 앱
```

첫 배포 뒤 첫 관리자: 앱의 서버 명령으로 설정 링크를 받습니다(운영 설정과 같은 환경 변수로). 서버 명령의 기록과 사용법은 같은 문서 "실행 차례"를 참고합니다.

```
java -jar <사이트>-1.4.0.jar --kasl.ops=issue-reset-link --username=<첫 관리자 아이디> --reason="사이트 개설"
```

## 알아 둘 것

- **trivy는 설치하지 않습니다**(PATH에 있어도 사용하지 않습니다): `release build`의 이미지 SBOM과 `release scan`·`check image`는 KASL이 버전과 다이제스트를 고정한 공식 trivy 이미지를 루트 없는 Podman으로 실행합니다. 이미지 파일은 읽기 전용으로만 넘기고 컨테이너 소켓·비밀 값은 넘기지 않습니다. SBOM은 네트워크 없이 만들고, 취약점 검사는 DB를 받아 Podman 볼륨 `kasl-dev-trivy-cache`에 둡니다.
- **Containerfile**: 앱 이미지의 Containerfile은 `kasl-devtools`가 줍니다. 사이트 루트에 `Containerfile`을 두면 앱 이미지는 그것으로 만들고 경고합니다(기록에 `CONTAINERFILE=site`). 권장 인프라의 DB 이미지 Containerfile은 변경할 수 없습니다. 이 이미지는 PostgreSQL 공식 저장소(PGDG)에서 KASL이 버전을 고정한 pgaudit 패키지를 받습니다. 저장소가 옛 버전을 내리면 DB 이미지를 만들지 못하므로, 그때는 pgaudit 버전을 업그레이드한 새 KASL 버전으로 업그레이드합니다. 이미 만들어 둔 DB 이미지는 계속 사용할 수 있습니다.
- **환경 변수**: `KASL_RELEASE_DIR`(기본 `release`), `KASL_IMAGE_PLATFORM`(기본 `linux/amd64`. x86_64 에뮬레이션이 없는 ARM PC에서 `./kasl build image`나 `./kasl check all`의 이미지 단계를 실행하려면 `linux/arm64`를 지정합니다. 그렇게 만든 이미지는 x86_64 서버에서 사용할 수 없습니다). 검사용 건너뛰기로 만든 릴리스는 `load`가 거부합니다.
- **오픈소스 고지**: 사이트가 파일을 갖지 않고 KASL이 합니다. 실행 jar에 `META-INF/THIRD-PARTY-NOTICES.txt`(서버 쪽)와 화면 번들의 `/assets/licenses.txt`가 들어가고, GPL·AGPL·LGPL 같은 의존성이 섞이면 `./kasl build`가 실패합니다(백엔드의 `checkKaslLicenses`, 화면 빌드의 고지 검사). 라이선스를 확인해 받아들일 수 있으면 백엔드는 `kasl { licenses { allow("group:name", "사유") } }`, 화면은 `kasl({ licenses: { allow: { "패키지": "사유" } } })`에 사유와 함께 작성합니다.
- **배포한 뒤에도 매월 검사합니다**: 운영자 PC의 `./kasl sbom scan`이 운영 중 버전의 SBOM(이미지의 운영체제 패키지, 서버 라이브러리, 화면 패키지)을 지금의 취약점 정보와 대조합니다. 이미지 파일은 필요 없고, 기준은 3단계와 같습니다. Java 실행 환경(JRE)의 취약점은 이 검사도 3단계의 이미지 검사도 찾지 못하므로 KASL 새 버전의 변경 내역으로 확인합니다.
- **취약점이 알려지면** 운영 중 버전에 그 패키지가 있는지 찾습니다: 운영자 PC `./kasl sbom find <패키지> [버전]`, 서버 `kasl-cmd <사이트> sbom`(앱 jar 안), 권장 인프라 서버 `kasl-sbom find <패키지> [버전]`(모든 사이트, 이미지 포함). 운영자 설명서 [알림 받기와 장애 대응의 "취약점이 알려졌을 때"](../manual/operator/08-alerts-incidents.md#취약점이-알려졌을-때).
- **기록 파일은 배포 기록과 함께 보관합니다.** 무엇을 언제 배포했고 그 안에 무엇이 들었는지의 근거입니다.

사이트를 열기 전에 [opening-checklist.md](opening-checklist.md)를 참고합니다.

# 릴리스와 배포

> **아직 실제 서버에서 확인하지 않았습니다.** 이 문서의 릴리스 빌드 VM·운영자 PC·서버 단계는 개발 PC와 테스트 컨테이너에서만 돌려 보았고, 실제 운영 서버(x86_64 Ubuntu)에서 처음부터 끝까지 따라 해 본 적이 없습니다. 처음 배포할 때는 단계마다 출력을 확인하고, 다른 것이 나오면 KASL에 알립니다.

운영에 쓰는 산출물을 만들어 서버에 올리는 순서입니다. 릴리스(1~4단계)는 두 운영 방식이 같고, 배포(5단계부터)는 사이트의 `kaslInfra`에 따라 다릅니다([new-site.md](new-site.md) "운영 방식 고르기"). 명령만 한눈에 보려면 [commands.md](commands.md)(치트 시트)를 봅니다.

| 단계 | 어디서 | 하는 일 |
| --- | --- | --- |
| 1 | 개발 PC, 사이트 저장소 | 릴리스 전 검사, 태그, CI 확인 |
| 2 | 릴리스 빌드 VM | 태그한 커밋을 다시 빌드 (`./kasl release build`) |
| 3 | 릴리스 빌드 VM | 이미지와 화면 패키지의 취약점 검사 (`./kasl release scan`) |
| 4 | 운영자 PC | 파일을 옮겨 받아 불러오기 (`./kasl release load`) |
| 5~7 | 운영자 PC와 서버 | 권장 인프라: 배포(`./kasl ops deploy`), 확인 링크로 확인, 점검 모드 끄기. 기관 방식: 기관의 절차 |

CI가 만든 이미지는 운영에 쓰지 않습니다. 사이트 CI(`kaslCi`가 고른 곳의 워크플로, 관리 사본)는 빌드·테스트, 정적 분석과 비밀 값 유출 검사, 이미지와 화면 패키지의 취약점 검사를 하고 배포하지 않으며 비밀 값을 갖지 않습니다. 운영에 쓰는 산출물은 배포할 커밋을 **릴리스 빌드 VM**(깨끗한 이미지에서 새로 만든 x86_64 VM)에서 다시 빌드해 만듭니다. 이미지는 레지스트리에 올리지 않고 파일로 옮기며, 이미지 id는 VM·운영자 PC·서버에서 같아야 합니다.

CI 워크플로는 새 사이트 생성기의 질문 `ci`로 고릅니다([new-site.md](new-site.md) "CI 고르기"): `github`(GitHub Actions, GitHub이 주는 러너), `forgejo`(Forgejo Actions, 직접 둔 러너), `none`(KASL이 CI 파일을 만들지 않음). 두 워크플로 모두 실제 러너에서 아직 돌려 보지 않았습니다. GitLab처럼 다른 곳의 CI나 직접 둔 러너를 쓰려면 `none`을 고르고 워크플로를 직접 만듭니다. 이때도 위의 원칙(비밀 값을 두지 않고 배포하지 않으며, 컨테이너 소켓은 테스트 작업에만 줍니다)을 지킵니다.

아래 예의 `<사이트>`는 사이트 코드(`application.yaml`의 `kasl.site.code`), `1.4.0`은 이번 버전입니다. Windows PowerShell에서는 `./kasl` 대신 `.\kasl.cmd`를 씁니다.

## 1. 릴리스 전 검사와 태그 (개발 PC)

릴리스 빌드는 테스트를 돌리지 않습니다. 테스트와 생성 파일 비교는 태그할 커밋의 CI와 이 단계가 맡습니다.

```
./kasl upgrade --check          # KASL 버전을 올렸다면: 관리 사본이 이 버전과 같은지
./kasl test e2e                 # 화면 E2E는 CI에 없다. 직접 돌린다
./kasl check all --strict       # CI와 같은 검사. 건너뛴 검사도 실패로 본다
git tag v1.4.0
git push origin v1.4.0
```

- 확인: 사이트 CI에서 그 커밋의 작업(빌드와 테스트, 정적 분석)이 모두 통과했습니다. 이미지 작업은 `main` 브랜치에서만 돕니다.
- KASL이 만든 CI가 없는 사이트(`kaslCi=none`)는 확인할 CI 결과가 없으므로, 그 커밋에서 위의 `./kasl check all --strict`(또는 직접 둔 CI)가 통과했는지가 확인입니다. 2단계의 `./kasl release build`가 빌드 전에 이것을 묻고(묻지 않고 실행하려면 `--checks-passed`), 기록 파일에 `CI=none`과 `CHECKS_CONFIRMED=1`을 남깁니다. 이것은 실행한 사람의 자기 확인일 뿐 검증이 아닙니다(릴리스 빌드 VM은 컨테이너 소켓이 없어 테스트를 직접 돌리지 않습니다). `github`·`forgejo` 사이트의 기록 파일에는 `CI=<값>`만 남습니다.
- 안 되면: `./kasl upgrade`의 필수 항목이 남았으면 2단계가 거부합니다. 끝내고 커밋한 뒤 그 커밋에 태그를 붙입니다. 생성 파일(`frontend/src/generated/`)이 다르다고 실패하면 `./kasl build`가 알린 파일을 커밋합니다.

## 2. 릴리스 빌드 (릴리스 빌드 VM)

VM에는 git, JDK 25, Node.js, 루트 없는 Podman이 있어야 합니다(trivy는 설치하지 않습니다). 운영 서버와 같은 x86_64여야 합니다: 앱 이미지와 권장 인프라의 DB 이미지 빌드에 실행 단계(패키지 갱신과 설치)가 있어 다른 CPU에서는 에뮬레이션이 필요합니다. 앱 이미지를 빌드할 때 Ubuntu 보안 수정본을 받으므로 VM에서 `snapshot.ubuntu.com`, `archive.ubuntu.com`, `security.ubuntu.com`에 접속할 수 있어야 합니다. 사이트 CI와 개발 PC에서 `./kasl build image`를 돌릴 때도 같습니다.

```
git clone <사이트 저장소 주소> site
cd site
git checkout v1.4.0
./kasl release build v1.4.0
```

- 작업 트리가 깨끗하고 그 태그인지, 업그레이드 안내의 필수 항목이 남지 않았는지 먼저 봅니다. `kaslCi=none`이면 이어서 그 커밋에서 `./kasl check all --strict`(또는 직접 둔 CI)가 통과했는지 묻습니다(1단계의 확인. 묻지 않고 실행하려면 `--checks-passed`). 남은 `frontend/node_modules`·`frontend/dist`를 지우고 컴파일·포맷 검사·프론트 빌드·실행 jar까지 돕니다(컨테이너 소켓을 쓰는 테스트는 돌리지 않습니다).
- 확인: `release/` 폴더에 아래 파일이 생깁니다.

| 파일 | 내용 |
| --- | --- |
| `<사이트>-1.4.0.tar` | 앱 이미지(linux/amd64) |
| `<사이트>-1.4.0.jar` | 실행 jar(컨테이너 없이 배포하는 곳이 씁니다) |
| `<사이트>-1.4.0.sbom-backend.cdx.json`, `…sbom-frontend.cdx.json`, `…sbom-image.cdx.json` | 오픈소스 목록(SBOM, CycloneDX): 실행 jar에서 꺼낸 서버 쪽·화면 쪽, trivy 컨테이너로 만든 이미지 |
| `<사이트>-1.4.0.tar.release` | 기록 파일: 태그, 커밋, 이미지 id, 체크섬, 앱 이미지의 Containerfile 출처(`CONTAINERFILE=kasl\|site`). 비밀 값은 없습니다 |
| (권장 인프라) `<사이트>-db-1.4.0.tar`, `…sbom-db-image.cdx.json` | pgaudit이 든 DB 이미지와 그 SBOM |

- 안 되면: 빌드가 커밋된 생성 파일(`frontend/src/generated/`의 `build-settings.ts`)을 다시 만들어 내용이 달라지면 멈춥니다. 개발 PC에서 `./kasl build` 뒤 커밋하고 태그를 다시 붙입니다. GPL·AGPL·LGPL 같은 라이선스의 의존성이 섞여도 실패합니다(아래 "오픈소스 고지").

## 3. 취약점 검사 (릴리스 빌드 VM)

```
./kasl release scan release/<사이트>-1.4.0.tar
```

- 확인: 0으로 끝나고, 끝의 "검사 결과"에 대상마다 `통과`가 나옵니다. 대상은 앱 이미지(권장 인프라는 DB 이미지도)와 화면 패키지입니다.
- 화면 패키지는 화면 번들에 든 npm 패키지(React, 라우터 등)입니다. 번들에는 패키지 폴더가 남지 않아 이미지 검사로는 찾을 수 없으므로, 릴리스의 `…sbom-frontend.cdx.json`을 같은 기준으로 따로 검사합니다. 이 파일이 없거나 읽지 못하면 통과가 아니라 실패입니다. 개발에만 쓰는 패키지(Vite, Playwright 등)는 번들에 들지 않아 검사하지 않습니다.
- 안 되면: 고칠 수 있는 HIGH 이상의 취약점이 있으면 실패합니다. 화면 패키지는 패키지마다 고칠 방법이 나옵니다. KASL이 버전을 정하는 패키지에서 왔으면 KASL 버전을 올리고([upgrade.md](upgrade.md)), 사이트가 더한 패키지에서 왔으면 `frontend/package.json`에서 그 패키지를 올립니다. 이미지에서 나온 것은 사이트가 더한 서버 라이브러리면 그 버전을, 그 밖(운영체제 패키지 등)은 KASL 버전을 올립니다. 올린 커밋으로 1단계부터 다시 합니다. 취약점을 예외로 두는 목록은 없습니다.

## 4. 운영자 PC로 옮겨 불러오기

`release/` 폴더를 통째로 운영자 PC로 옮깁니다(scp 등). 기록 파일에는 서명이 없습니다: 체크섬은 옮기다 깨진 것을 잡을 뿐 바꿔치기를 막지 못하므로, 옮기는 길을 믿을 수 있어야 합니다.

사이트 저장소에서, 옮긴 파일을 가리켜 부릅니다.

```
./kasl release verify <폴더>/<사이트>-1.4.0.tar   # 체크섬만 본다(Podman에 불러오지 않는다)
./kasl release load <폴더>/<사이트>-1.4.0.tar     # 체크섬 확인 → Podman에 불러오기 → 이미지 id 대조
```

- 확인: `이미지를 불러왔습니다.`와 이미지 이름, 이어서 실행할 명령이 나옵니다. 기록과 SBOM은 이 PC의 보관소(`~/.kasl/releases/<사이트>/releases/<버전>/`, 바꾸려면 `KASL_RELEASES_DIR`)에 들어갑니다. 배포가 이것을 서버로 함께 보내고, 취약점이 알려졌을 때의 `./kasl sbom find <패키지> [버전]`과 매월의 `./kasl sbom scan`이 이것을 읽습니다.
- 안 되면: 검사용 건너뛰기(`KASL_RELEASE_SKIP_BUILD`, `KASL_RELEASE_ALLOW_DIRTY`, `KASL_RELEASE_SKIP_IMAGE_SBOM`)로 만든 릴리스는 거부합니다. 2단계를 건너뛰기 없이 다시 합니다. macOS·Windows에서는 릴리스 폴더가 podman machine이 나눠 받은 폴더(macOS 기본 `/Users`) 안이어야 합니다.

## 5~7. 배포: 권장 인프라 (`kaslInfra=recommended`)

서버를 처음 갖추는 일(서버 만들기, 서버 파일, 서버 도구, 비밀 값, 사이트 설치, 백업 저장소)은 운영자 설명서 [2장 서버 준비](../manual/operator/02-server-setup.md)와 [3장 비밀 값](../manual/operator/03-secrets.md)의 순서를 따릅니다. 사이트 저장소에서 부르는 명령은 다음입니다.

```
./kasl ops check site-conf                     # deploy/site.conf 검사
./kasl ops add server <별칭>                    # 서버 파일 deploy/servers/<별칭>.conf (이 PC에만 둔다)
./kasl ops install server-tools <별칭>          # 서버 도구를 보내고 server-setup 실행
./kasl ops push secrets <별칭>                  # 보관소의 비밀 값을 서버의 Podman secret으로
```

KASL 버전을 올린 릴리스면 배포 **전에** `./kasl ops install server-tools <별칭>`으로 서버 도구를 먼저 올립니다([upgrade.md](upgrade.md) "권장 인프라").

### 5. 배포 (운영자 PC)

```
./kasl ops deploy <별칭> localhost/<사이트>:1.4.0
./kasl ops deploy <별칭> localhost/<사이트>:1.4.0 --db-image localhost/<사이트>-db:1.4.0   # 첫 배포와 DB 이미지가 바뀐 버전
```

- 서버 도구의 버전이 사이트의 `kaslVersion`과 다르거나, 이 PC의 보관소에 그 버전의 SBOM이 없거나, 서버의 기록(사이트, 별칭, 운영 서버인지)이 다르면 서버를 바꾸기 전에 멈춥니다. 운영 서버는 별칭을 다시 입력해야 진행합니다. SSH 키가 하드웨어 보안 키에 있으면 중간에 터치합니다.
- 서버는 배포 직전 DB 덤프 → 점검 모드 켜기와 기존 앱 중지 → 스키마 변경 → 새 앱 시작과 상태 확인 → 배포 기록 차례로 합니다. 끝나도 **점검 모드는 켜져 있습니다.**
- 기관의 법적 성격의 답이 없거나 잘못되었으면 앱이 시작하지 않는다고 경고합니다(배포는 막지 않습니다. [new-site.md](new-site.md) "기관의 법적 성격").
- 자세한 출력과 실패했을 때는 운영자 설명서 [4장 배포](../manual/operator/04-deploy.md)에 있습니다.

### 6. 확인 링크로 확인 (서버)

```
kasl-cmd <사이트> issue-preview-link --reason="배포 확인"
```

받은 링크를 연 브라우저는 점검 중에도 평소 주소로 공개 화면과 관리자 화면을 씁니다. 바뀐 화면, 관리자 로그인, 주요 공개 화면을 봅니다.

### 7. 점검 모드 끄기 또는 되돌리기 (서버)

```
maint off <사이트>                   # 이상이 없으면
kasl-deploy rollback <사이트>        # 문제가 있으면 직전 이미지로(점검 모드는 켜진 채, 확인한 뒤 maint off)
```

첫 배포 뒤 첫 관리자: 서버에서 설정 링크를 받아 첫 관리자에게 전합니다. 링크는 비밀번호와 같아서 대화·이슈·로그에 붙여 넣지 않습니다.

```
kasl-cmd <사이트> issue-reset-link --username=<첫 관리자 아이디> --reason="사이트 개설"
```

## 5~6. 배포: 기관 방식 (`kaslInfra=none`)

`ops deploy` 같은 배포 명령은 없습니다. 4단계의 앱 이미지(`<사이트>-1.4.0.tar`)나 실행 jar(`<사이트>-1.4.0.jar`)를 기관의 절차로 서버에 올립니다. [운영 환경 조건](../environment/README.md)의 다음을 지킵니다.

- "실행 차례": 스키마 변경(`--kasl.mode=migrate`)을 앱보다 먼저, 한 번만 돌립니다. 점검 모드가 필요한 변경과 되돌리기의 차례도 이 절에 있습니다.
- "앱 설정 키"·"비밀 값": 운영 환경(`kasl.environment=production`)에서 꼭 적을 값, 서버 구성에 묶인 값(환경 변수), 비밀 값 폴더.
- "포트, 헤더, 경로": 앞단 프록시가 맞출 헤더·경로·본문 한도.

```
java -jar <사이트>-1.4.0.jar --kasl.mode=migrate     # 스키마 변경(운영 설정과 같은 환경 변수로)
java -jar <사이트>-1.4.0.jar                         # 앱
```

첫 배포 뒤 첫 관리자: 앱의 서버 명령으로 설정 링크를 받습니다(운영 설정과 같은 환경 변수로). 서버 명령의 기록과 사용법은 같은 문서 "실행 차례"를 봅니다.

```
java -jar <사이트>-1.4.0.jar --kasl.ops=issue-reset-link --username=<첫 관리자 아이디> --reason="사이트 개설"
```

## 알아 둘 것

- **trivy는 설치하지 않습니다**(PATH에 있어도 쓰지 않습니다): `release build`의 이미지 SBOM과 `release scan`·`check image`는 KASL이 버전과 다이제스트를 고정한 공식 trivy 이미지를 루트 없는 Podman으로 돌립니다. 이미지 파일은 읽기 전용으로만 넘기고 컨테이너 소켓·비밀 값은 넘기지 않습니다. SBOM은 네트워크 없이 만들고, 취약점 검사는 DB를 받아 Podman 볼륨 `kasl-dev-trivy-cache`에 둡니다.
- **Containerfile**: 앱 이미지의 Containerfile은 `kasl-devtools`가 줍니다. 사이트 루트에 `Containerfile`을 두면 앱 이미지는 그것으로 만들고 경고합니다(기록에 `CONTAINERFILE=site`). 권장 인프라의 DB 이미지 Containerfile은 바꿀 수 없습니다. 이 이미지는 PostgreSQL 공식 저장소(PGDG)에서 KASL이 버전을 고정한 pgaudit 패키지를 받습니다. 저장소가 옛 버전을 내리면 DB 이미지를 만들지 못하므로, 그때는 pgaudit 버전을 올린 새 KASL 버전으로 올립니다. 이미 만들어 둔 DB 이미지는 계속 쓸 수 있습니다.
- **환경 변수**: `KASL_RELEASE_DIR`(기본 `release`), `KASL_IMAGE_PLATFORM`(기본 `linux/amd64`. x86_64 에뮬레이션이 없는 ARM PC에서 `./kasl build image`나 `./kasl check all`의 이미지 단계를 돌리려면 `linux/arm64`를 줍니다. 그렇게 만든 이미지는 x86_64 서버에 쓸 수 없습니다). 검사용 건너뛰기로 만든 릴리스는 `load`가 거부합니다.
- **오픈소스 고지**: 사이트가 파일을 갖지 않고 KASL이 합니다. 실행 jar에 `META-INF/THIRD-PARTY-NOTICES.txt`(서버 쪽)와 화면 번들의 `/assets/licenses.txt`가 들어가고, GPL·AGPL·LGPL 같은 의존성이 섞이면 `./kasl build`가 실패합니다(백엔드의 `checkKaslLicenses`, 화면 빌드의 고지 검사). 라이선스를 확인해 받아들일 수 있으면 백엔드는 `kasl { licenses { allow("group:name", "사유") } }`, 화면은 `kasl({ licenses: { allow: { "패키지": "사유" } } })`에 사유와 함께 적습니다.
- **배포한 뒤에도 매월 검사합니다**: 운영자 PC의 `./kasl sbom scan`이 운영 중 버전의 SBOM(이미지의 운영체제 패키지, 서버 라이브러리, 화면 패키지)을 지금의 취약점 정보와 대조합니다. 이미지 파일은 필요 없고, 기준은 3단계와 같습니다. Java 실행 환경(JRE)의 취약점은 이 검사도 3단계의 이미지 검사도 찾지 못하므로 KASL 새 버전의 변경 내역으로 확인합니다.
- **취약점이 알려지면** 운영 중 버전에 그 패키지가 있는지 찾습니다: 운영자 PC `./kasl sbom find <패키지> [버전]`, 서버 `kasl-cmd <사이트> sbom`(앱 jar 안), 권장 인프라 서버 `kasl-sbom find <패키지> [버전]`(모든 사이트, 이미지 포함). 운영자 설명서 [8장](../manual/operator/08-alerts-incidents.md) "취약점이 알려졌을 때".
- **기록 파일은 배포 기록과 함께 보관합니다.** 무엇을 언제 배포했고 그 안에 무엇이 들었는지의 근거입니다.

사이트를 열기 전에 [opening-checklist.md](opening-checklist.md)를 봅니다.

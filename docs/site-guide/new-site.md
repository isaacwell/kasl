# 새 사이트 만들기

새 사이트는 KASL의 새 사이트 생성기(`kasl-new-site`)로 만듭니다. 생성기는 사이트가 정하거나 수정하는 파일만 만들고, 나머지는 같은 버전의 KASL 의존성이 줍니다([README.md](README.md) "사이트 프로젝트의 구조"). 만든 뒤의 일상 개발은 [develop.md](develop.md), 테스트는 [testing.md](testing.md), 배포는 [release-deploy.md](release-deploy.md)에 있습니다.

## 준비

- Java 25(JDK), Node.js 24 LTS(22.12 이상 25 미만), git, Podman(루트 없는 모드. macOS·Windows는 podman machine).
- 설치 방법은 KASL 저장소의 [개발 환경 준비](../dev-setup/README.md)에서 자기 OS 문서의 **1~5절**(기본 도구, JDK, Node.js, Podman, uv)만 따라 합니다. uv는 정적 분석(`./kasl check code`)의 검사 도구를 받을 때 사용합니다.
- 그 문서의 6절부터는 KASL 자체를 수정하는 사람을 위한 순서입니다. 사이트를 만들 때는 첫 빌드, 프론트 검사, 데모 사이트 실행하기를 하지 않아도 됩니다.

## 생성기를 받는 길

### 릴리스에서 받기

[KASL 릴리스](https://github.com/isaacwell/kasl/releases)에서 `kasl-new-site-<버전>.jar`와 `SHA256SUMS`를 같은 폴더에 받습니다. KASL 저장소는 받지 않아도 됩니다. 만든 사이트는 KASL 모듈을 Maven Central에서, `@isaacwell/kasl`·`@isaacwell/kasl-config`를 npm 레지스트리에서 받습니다.

```
sha256sum --ignore-missing -c SHA256SUMS     # 받은 파일이 릴리스의 것과 같은지 (macOS는 shasum -a 256 --ignore-missing -c SHA256SUMS)
java -jar kasl-new-site-<버전>.jar <폴더>
```

- Windows PowerShell에서는 `Get-FileHash kasl-new-site-<버전>.jar`의 값을 `SHA256SUMS`의 값과 비교합니다.
- GitHub CLI가 있으면 KASL의 릴리스 워크플로가 만든 파일인지도 확인합니다: `gh attestation verify kasl-new-site-<버전>.jar --repo isaacwell/kasl`
- 만든 뒤에는 사이트 README의 "처음 한 번"을 따라 합니다. 잠금 파일을 먼저 만들어 커밋해야(`./kasl update dependency-locks`) 빌드됩니다.

사이트를 웹에서 만들어 내려 주는 방식(KASL 웹사이트가 생성기를 대신 실행합니다)도 계획하고 있습니다.

### KASL 저장소에서 만들기

아직 릴리스하지 않은 KASL의 변경을 사용해 볼 때의 방법입니다. KASL 저장소를 받아(OS 문서의 6절) 그 안에서 같은 생성기를 실행합니다. 저장소를 미리 빌드할 필요는 없습니다. 아래 명령이 사이트에 필요한 KASL 패키지를 만듭니다.

```
./kasl-repo new site <폴더> [--set 이름=값 …] [--answers <파일>] [--yes] [--no-git] [--skip-build]
./kasl-repo new site --answers-template <파일>   # 모든 질문의 설명·값·기본값을 답변 파일 견본으로
```

- Windows PowerShell은 `.\kasl-repo.cmd new site …`, 명령 프롬프트는 `kasl-repo new site …`입니다.
- 질문을 마친 뒤, 파일을 쓰기 전에 그 작업 트리에서 KASL 패키지를 만듭니다(`./kasl-repo build packages`와 같습니다: KASL 모듈·kasl-devtools·사이트용 Gradle 플러그인 → `build/repo`, npm 패키지 파일 → `build/npm`). 그 작업 트리를 빌드한 뒤라면 30초쯤, 처음이면 몇 분 걸립니다. 준비가 실패하면 폴더를 만들지 않습니다.
- 이미 만들었거나 오프라인이면 `--skip-build`로 건너뜁니다. 그때 `build/repo`나 `build/npm`이 없으면 질문 전에 중단됩니다.
- 만든 사이트는 이 두 폴더에서 KASL을 받습니다: `gradle.properties`의 `kaslRepo`가 `build/repo`를, `frontend/package.json`의 KASL 두 패키지가 `build/npm`의 패키지 파일(`file:…/isaacwell-kasl-<버전>.tgz`)을 가리킵니다. **둘 다 이 PC의 절대 경로라 다른 PC나 CI에서는 그대로 빌드되지 않습니다.** KASL 저장소의 그 폴더를 삭제하거나 옮기지 않습니다. 레지스트리에 올라온 뒤 변경할 방법은 사이트 README의 "처음 한 번"(npm 패키지)과 `gradle.properties`의 `kaslRepo` 위 주석에 기재됩니다.
- KASL 저장소를 수정해 패키지를 다시 만든 뒤(`./kasl-repo build packages`) 이미 만든 사이트에서 새 패키지를 사용하려면 그 사이트에서 `./kasl update dependency-locks frontend`를 실행합니다.

릴리스 jar로 만들 때의 인자도 같습니다(`java -jar kasl-new-site-<버전>.jar <폴더> …`). 다른 것은 KASL 패키지를 받을 곳을 `--kasl-repo <폴더>`(Maven 폴더 저장소, `gradle.properties`의 `kaslRepo`로 기록됩니다)와 `--npm-dir <폴더>`(npm 패키지 파일이 있는 폴더)로 직접 지정하는 것이고, 주지 않으면 공개 레지스트리에서 받는 사이트를 만듭니다. `./kasl-repo new site`는 이 둘을 주지 않으면 그 저장소의 `build/repo`·`build/npm`을 지정합니다.

## 생성기가 묻는 값

| 이름 | 내용 | 기본값 |
| --- | --- | --- |
| `site_code` | 사이트 코드. DB 이름, 서버의 유닛·폴더 이름에 사용합니다(소문자로 시작하는 소문자·숫자 2~16자) | 없음(꼭 지정합니다) |
| `site_name` | 사이트 이름(README와 설정 파일의 설명). 화면의 사이트 이름은 관리자 화면에서 정합니다 | 사이트 코드 |
| `site_domain` | 본 사이트 도메인(www 없이) | 없음(꼭 지정합니다) |
| `media_domain` | 업로드 파일을 내주는 도메인. **회원이 파일을 업로드하는 사이트**(`kasl.member.upload.enabled`)는 본 사이트의 하위 도메인이 아니라 따로 등록한 도메인(예: `example-media.or.kr`)이어야 합니다. 회원이 업로드한 파일이 본 사이트의 로그인 쿠키에 영향을 주지 못하게 하기 위해서이고, 하위 도메인이면 앱이 시작하지 않습니다. 관리자만 파일을 업로드하면 기본값을 사용합니다 | `media.<본 도메인>` |
| `admin_path` | 관리자 화면의 주소(아래 "관리자 주소") | 이 PC에서 암호용 난수 96비트로 만듭니다 |
| `admin_username` | 첫 최고관리자의 아이디. `admin` 같은 흔한 이름은 사용할 수 없습니다 | 이 PC에서 무작위로 만듭니다 |
| `infra` | 운영 방식(아래 "운영 방식 고르기"): `recommended`(권장 인프라) 또는 `none`(자체 방식). `gradle.properties`의 `kaslInfra`로 기록됩니다 | `recommended` |
| `ci` | 사이트 저장소의 CI를 어디에서 실행하는지(아래 "CI 고르기"): `github`(GitHub Actions), `forgejo`(Forgejo Actions), `none`(KASL이 CI 파일을 만들지 않음). `gradle.properties`의 `kaslCi`로 기록됩니다 | 없음(꼭 지정합니다) |
| `site_locales` | "이 사이트를 어떤 언어로 운영하나요?": `ko`(한국어만) 또는 `ko,en`(한국어와 영어). 언어는 나중에도 활성화할 수 있고, 활성화한 뒤에는 언어마다 글을 따로 작성합니다. 답변은 `application.yaml`의 `kasl.i18n.locales`, 프론트의 사이트 설정(`src/generated/build-settings.ts`)과 사전(`src/i18n.ts`의 영어 사전)으로 들어가고, 영어면 백엔드 사전 `messages/site_en.properties`도 만듭니다 | `ko` |
| `theme_dark` | "공개 화면에서 다크 모드(어두운 화면)를 지원할까요?": `system-with-toggle`(지원함. 처음에는 방문자 기기 설정을 따르고, 방문자가 "화면 모드" 메뉴에서 변경할 수 있음), `off`(지원하지 않음. 항상 밝은 화면). 공개 화면의 디자인은 사이트마다 다르므로 사이트가 선택합니다. 지원하면 웹 접근성 인증 심사에서 어두운 화면도 보므로 두 화면 모두 대비·초점 기준을 지키고 디자인(색, 로고, 이미지)을 두 화면으로 확인합니다. 빌드의 대비 검사도 두 화면을 확인합니다. 관리자 화면의 다크 모드와 공개 화면의 "선명하게"는 답변과 관계없이 항상 있습니다. 답변은 `application.yaml`의 `kasl.theme.dark`와 프론트의 빌드 설정(`src/generated/build-settings.ts`)으로 들어가고, 나중에 `kasl.theme.dark`를 수정하고 `./kasl build`로 다시 빌드해 변경할 수 있습니다. 기기 설정만 따르게 하려면 만든 뒤에 `kasl.theme.dark`를 `system`으로 지정하고 다시 빌드합니다(생성기의 답으로는 받지 않습니다) | `off` |

- **Java 패키지는 묻지 않습니다**: 백엔드의 Java 패키지(`gradle.properties`의 `group`, `backend/src/main/java/` 아래 폴더)는 본 사이트 도메인을 거꾸로 읽어 만듭니다. Java 패키지 이름의 관례(Java 언어 명세 6.1)라 도메인이 다른 사이트끼리 겹치지 않습니다. 예: `myorg.or.kr` → `kr.or.myorg`, `youth.myorg.or.kr` → `kr.or.myorg.youth`. 맨 앞의 `www`는 제외합니다. 하이픈은 `_`로 변경하고(`my-org.or.kr` → `kr.or.my_org`), 숫자로 시작하는 세그먼트는 앞에 `_`를 붙이며(`2026expo.kr` → `kr._2026expo`), Java 예약어나 Windows 장치 이름(`con` 등)인 세그먼트는 뒤에 `_`를 붙입니다(`new.myorg.kr` → `kr.myorg.new_`). 한글 도메인은 퓨니코드(`xn--…`)로 주므로 `kr.xn__…`처럼 읽기 어려운 이름이 됩니다.
  - 도메인을 아직 정하지 않아 개발용 도메인(`example`이 포함된 도메인, `.test`·`.local`·`.internal`·`.lan`·`.localhost`·`.invalid`·`.home.arpa` 등)을 주면 끝에 사이트 코드를 덧붙입니다(`example.org` + `church` → `org.example.church`). 개발용 도메인은 누구의 것도 아니라 여러 사이트가 같은 패키지가 되기 때문입니다. 이때 생성기가 경고합니다: 패키지는 나중에 변경하기 어렵습니다(모든 Java 파일의 패키지와 폴더). 실제 도메인이 정해졌으면 그 도메인으로 다시 만듭니다.
  - 만든 패키지는 대화형이면 도메인을 답한 바로 뒤에, `--yes`면 만든 뒤 요약에 한 줄로 알립니다. 다른 패키지를 사용하려면 `--set package_name=kr.or.example`(또는 답변 파일의 `package_name=…` 줄)로 줍니다. 이 값은 수정하지 않고 검증만 합니다(예약어 세그먼트는 `_`를 붙이지 않고 거부).
  - IP 주소 모양의 도메인, 만든 패키지가 100자를 넘거나 프레임워크·Java 표준의 패키지(`dev.isaacwell.kasl`, `java`, `javax`)가 되는 도메인은 값 검증 오류(4)로 중단되고 `--set package_name=…`을 안내합니다.
- `--set 이름=값`으로 지정하거나, `--answers <파일>`(한 줄에 `이름=값`)로 줍니다. `--set`이 이깁니다. `--yes`면 묻지 않고 기본값을 사용합니다. 기본값이 없는 값(사이트 코드, 도메인, 운영 주체의 종류, 개인정보처리자 이름, CI(`ci`), `infra=none`이면 백업 날수)이 누락되면 사용법 오류(2)로 중단되면서, 누락된 값을 모두 한 번에 질문의 제목·형식·받는 값과 함께 알리고 그대로 붙여 사용할 `--set 이름=<값>` 예를 표시합니다.
- Windows에서는 java 실행기가 명령줄을 ANSI 코드 페이지(한국어 Windows는 MS949)로 변환해 받아 그 코드 페이지에 없는 글자가 `?`로 변경됩니다. 그래서 명령줄 인코딩이 UTF-8이 아니면 `?`가 든 `--set` 값은 값 검증 오류(4)로 중단되고 답변 파일로 주라고 알립니다. 한글이 아닌 특수 문자가 포함된 값은 `--answers <파일>`(UTF-8)로 줍니다.
- 모든 질문과 값을 미리 확인하려면 답변 파일 샘플을 받습니다: `./kasl-repo new site --answers-template answers.txt`(릴리스 jar는 `java -jar kasl-new-site-<버전>.jar --answers-template answers.txt`). 질문마다 대화형과 같은 설명 전문, 받는 값, 기본값이 주석으로 포함되어 있고 값 줄은 `#이름=기본값`으로 주석 처리되어 있습니다. 정할 값만 맨 앞의 `#`을 삭제하고 채운 뒤 `--answers answers.txt --yes`로 만듭니다(주석으로 남긴 값은 기본값을 사용합니다). 있는 파일은 덮어쓰지 않습니다.
- 대화형에서는 앞의 답변 때문에 묻지 않는 질문을 건너뛰고 그 이유를 바로 알립니다: 질문 4(부가통신사업자)가 `no`면 질문 7(사전조치의무사업자)은 `no`, `yes`면 접속 로그 날수는 93일, 권장 인프라면 백업 날수는 60일입니다. 앞의 답변과 맞지 않는 답변은 그 자리에서 알리고 다시 묻습니다. 질문의 번호(예: `7/7`)는 건너뛴 질문도 센 번호입니다.
- 언어를 나중에 추가하거나 제외할 때: `kasl.i18n.locales`를 수정하면 `./kasl build`(또는 `dev`·`start`)가 프론트의 사이트 설정(`frontend/src/generated/build-settings.ts`)으로 옮깁니다. 변경된 파일을 함께 커밋합니다. 추가한 언어마다 프론트 사전(`src/i18n.ts`와 기능의 `messages.ts`)과 백엔드 사전(`messages/site_<언어>.properties`, 기능의 `messages/site/<기능>_<언어>.properties`)을 둡니다. 백엔드 사전 파일이 없으면 앱이 시작할 때 WARN을 남깁니다. 제외한 언어의 글은 삭제되지 않고 남으며, 관리자 대시보드에 "꺼진 언어의 글" 알림이 뜹니다.
- KASL 버전(`kaslVersion`)은 묻지 않습니다: 생성기 jar의 버전입니다. 서버 규모와 배포·백업 방식은 권장 인프라의 설정이라 생성기가 묻지 않습니다(아래 "처음 한 번"의 권장 인프라 구성). 옛 질문 `server_size`를 지정하면 사용법 오류로 "서버 규모는 서버마다 다르므로 `./kasl ops add server`에서 정한다"를 알립니다.
- 종료 코드: 0 만들었습니다, 2 사용법, 4 값 검증(관리자 주소가 이미 사용하는 주소와 겹침, 흔한 관리자 아이디, 잘못된 사이트 코드 등), 1 그 밖(대상 폴더가 비어 있지 않음 등).
- git이 있으면 저장소를 만들고 파일을 추가합니다(`git add`, 실행 비트 포함). 첫 커밋은 아래 "처음 한 번"을 마친 뒤에 합니다.
- 만든 뒤에는 선택한 운영 방식에 맞는 다음 할 일을 알립니다(권장 인프라면 만든 `deploy/site.conf`와 `ops add server`, 자체 방식이면 운영 환경 조건 문서). 선택한 CI에 맞는 안내(만든 CI 파일과 러너 조건, `none`이면 push 전의 `./kasl check all`)도 한 줄로 알립니다.

## 운영 방식 고르기

| `infra` | 선택할 때 | 받는 것 | 운영 서버와 배포 |
| --- | --- | --- | --- |
| `recommended`(권장 인프라) | KASL이 보안상 권장하는 서버 구성(루트 없는 Podman Quadlet, Caddy, Cloudflare, pgaudit DB 이미지, 서버 도구 번들)을 그대로 사용하거나 역할 일부만 자체 구성으로 변경할 때 | 사이트 설정 `deploy/site.conf`를 만들고, 개발 도구에 사이트 설정 확인(`ops check site-conf`), 서버 파일(`ops add server`), 서버 도구(`ops install server-tools`), 비밀 값 넣기(`ops push secrets`), 배포(`ops deploy`) 명령과 같은 버전의 서버 도구 번들이 함께 설치됩니다. 릴리스가 pgaudit DB 이미지도 만듭니다 | 운영자 설명서(`docs/manual/operator/`)의 순서. 역할 일부를 변경하는 법은 [운영 환경 조건](../environment/README.md) "역할 목록" |
| `none`(자체 방식) | 직접 정한 서버·장비·배포 절차(자체 웹서버, 자체 DB 등)로 운영할 때 | 개발·릴리스 명령만. 릴리스는 앱의 실행 jar와 앱 이미지까지 만듭니다 | 직접 갖춥니다. 앱이 기대는 조건과 대신 갖출 법적 의무는 [운영 환경 조건](../environment/README.md)에 있습니다 |

나중에 변경하려면 `gradle.properties`의 `kaslInfra`를 수정합니다(값이 없거나 모르는 값이면 빌드가 중단됩니다). `none` 사이트에서 권장 인프라의 명령(`deploy` 등)을 치면 개발 도구가 `kaslInfra`를 안내합니다.

## CI 고르기

CI 워크플로 파일은 저장소를 두는 곳마다 자리와 형식이 다릅니다. 맞지 않는 곳의 파일은 아무 일도 하지 않아 검사가 실행되는 줄 알고 지나치기 쉬우므로, 생성기는 기본값 없이 묻고 선택한 곳의 파일만 만듭니다. 어느 것을 선택해도 검사 내용은 `./kasl check all` 하나(빌드와 테스트, 비밀 값 유출, 정적 분석, 이미지 취약점)입니다. CI는 검사만 하고 사이트를 서버에 배포하지는 않습니다. 그래서 서버 접속 키나 비밀번호를 CI에 등록하지 않아도 됩니다.

| `ci` | 만드는 파일(KASL이 관리하는 파일) | 러너와 조건 |
| --- | --- | --- |
| `github` | `.github/workflows/ci.yml` | GitHub이 제공하는 러너(ubuntu-24.04) 전용입니다. `main`에 push할 때, pull request마다, 직접 실행할 때 실행됩니다. 기능 브랜치는 pull request를 열어야 검사가 실행됩니다. `main`에서는 테스트가 두 번 실행됩니다(빌드 작업과 이미지 작업). 비공개 저장소는 사용 시간에 요금이 듭니다 |
| `forgejo` | `.forgejo/workflows/ci.yml`, `.forgejo/actionlint.yaml` | 직접 운영하는 Forgejo 러너(라벨 `docker`)에 JDK 25, Node.js, uv, tar와 루트 없는 Podman 소켓(`/run/podman/podman.sock`)이 있어야 합니다. 모든 push와 pull request에서 실행됩니다 |
| `none` | 없음 | KASL이 CI 파일을 만들지 않습니다. 직접 둔 CI가 없다면 push 전에 `./kasl check all`을 실행합니다. 직접 운영하는 러너(self-hosted)나 GitLab처럼 다른 곳의 CI는 이 값을 선택하고 직접 만듭니다(작업마다 `./kasl check all --only <단계>`를 실행합니다) |

- 두 워크플로 모두 실제 러너에서 아직 실행해 보지 않았습니다.
- 직접 만드는 워크플로는 `ci.yml`이 아닌 이름으로 둡니다. `renovate.json`이 KASL의 CI 파일 이름(`.github/workflows/ci.yml`, `.forgejo/workflows/ci.yml`)을 갱신 대상에서 제외하기 때문입니다.
- GitHub에서 Dependabot을 사용하면 `.github/workflows/ci.yml`을 갱신 대상에서 제외합니다. KASL이 관리하는 파일이라 Dependabot이 수정한 pull request는 빌드가 실패합니다(Action은 `./kasl upgrade`가 올립니다).
- GitHub이 제공하는 러너는 밖으로 나가는 네트워크를 차단할 수 없습니다. 그래도 워크플로에 비밀 값이 없고 권한은 읽기뿐이며 러너는 작업마다 새로 만들어집니다. 저장소·조직의 Actions 비밀 값을 이 워크플로에 연결하지 않고, 사이트가 추가하는 다른 워크플로도 캐시를 두지 않습니다.
- 나중에 변경하려면 `gradle.properties`의 `kaslCi`를 수정하고 `./kasl upgrade`를 실행합니다. 선택한 곳의 파일을 만들고, 앞의 것은 첫 줄에 `kasl-managed` 표시가 있을 때만 삭제합니다(표시가 없는 파일은 사이트가 직접 작성한 것으로 보고 둡니다). 표시가 있는 파일을 복사해 수정해 사용하면 삭제되므로 표시 줄을 삭제하고 사용합니다. 값만 변경하고 `./kasl upgrade`를 잊으면 다음 빌드가 안내합니다. `kaslCi`가 없거나 모르는 값이면 `./kasl upgrade`와 빌드가 세 값을 안내하며 중단됩니다.
- `none` 사이트의 `./kasl release build`는 빌드 전에 이 커밋에서 `./kasl check all --strict`(또는 직접 둔 CI)가 통과했는지 묻고, 기록 파일에 `CI=none`과 `CHECKS_CONFIRMED=1`을 남깁니다([릴리스와 배포](release-deploy.md)).

## 처음 한 번

1. `./kasl update dependency-locks`로 잠금 파일을 만듭니다: 백엔드 의존성 잠금 파일(`backend/gradle.lockfile`, `./gradlew backend:dependencies --write-locks`) 뒤에 프론트 잠금 파일(`frontend/package-lock.json`, `npm install`). 그 뒤로 빌드는 `npm ci`로 잠금 파일대로 설치합니다. 백엔드 잠금 파일은 빌드가 아니라 의존성 목록 작업으로 작성하므로 첫 빌드가 통과하기 전에도 만들어집니다.
2. `./kasl build`로 첫 빌드를 해 봅니다.
3. 운영 방식에 따라 아래 둘 가운데 하나를 합니다.
4. 첫 커밋을 합니다.
5. 사이트의 `CLAUDE.md`에 이 사이트만의 규칙을 작성합니다(KASL 공통 지침은 `.claude/kasl/KASL.md`에서 가져옵니다).

### 권장 인프라 (`kaslInfra=recommended`)

서버에 업로드할 사이트 설정 `deploy/site.conf`(와 안내 `deploy/README.md`)는 생성기가 이미 만들었습니다: 사이트 코드, 두 도메인, 방문자 접속 로그를 삭제하는 날수는 답한 값이고, 선택 모듈(`MODULES`)은 비어 있으며 역할 스위치는 모두 권장 구성입니다. 자체 장비·외부 DB를 사용하면 역할 스위치를 수정하고 확인합니다.

```
./kasl ops check site-conf                # 값과 역할별 스위치의 조합, MODULES와 백엔드 의존성, 업로드 한도와 앱의 한도, 이 PC의 서버 파일을 본다
```

`deploy/site.conf`를 첫 커밋에 포함합니다. 삭제하면 빌드가 중단됩니다(따로 만드는 명령이 없습니다). 서버 규모처럼 서버마다 다른 값은 이 파일에 없습니다: 서버를 준비하면 운영자가 `./kasl ops add server <별칭>`으로 서버 파일 `deploy/servers/<별칭>.conf`를 만듭니다(운영자 PC에만 두는 파일이라 `.gitignore`에 있습니다). 배포 템플릿(Quadlet·Caddy 등)은 사이트에 두지 않습니다: 같은 버전의 서버 도구 번들에 있습니다. 역할 일부를 자체 구성으로 변경하는 법은 [운영 환경 조건](../environment/README.md) "역할 목록"입니다. 서버를 갖추는 순서는 운영자 설명서(`docs/manual/operator/`)입니다.

### 자체 방식 (`kaslInfra=none`)

사이트 프로젝트에 따로 만들 것은 없습니다(`deploy/`도 없습니다). 운영 서버, 앞단 프록시, DB, 백업, 배포 절차는 직접 갖춥니다. [운영 환경 조건](../environment/README.md)에서 다음을 먼저 확인합니다.

- "실행 환경"과 "WAS를 지원하지 않는 이유": 앱은 실행 jar(또는 KASL이 만드는 앱 이미지)로 실행됩니다.
- "실행 차례", "앱 설정 키", "폴더와 파일", "포트, 헤더, 경로", "바깥 서비스", "서버 작업 결과 파일": 자체 서버·장비가 맞출 것.
- "권장 인프라 없이 배포할 때의 법적 의무": 권장 인프라가 대신하던 의무를 직접 지킵니다.

## 운영 주체의 법적 성격

생성기는 일곱 질문(운영 주체의 종류, 아청법 제34조 ②의 기관·시설, 회원 사실이 민감정보인지, 부가통신사업자인지, 손해배상책임 보장(`damage-guarantee`), 정보보호 최고책임자(`ciso`), 사전조치의무사업자(`preventive-measure-operator`))을 묻고 `application.yaml`의 `kasl.legal`에 작성합니다. 질문마다 왜 묻는지와 답변에 따라 달라지는 것을 보이고, 개발자가 따로 할 일이 생기는 질문에는 개발에 미치는 것도 표시합니다(생성기에만 있고, 사이트의 관리자가 확인하는 관리자 화면에는 없습니다). 질문 1(운영 주체의 종류)은 영리(`commercial`)와 민간 비영리(`nonprofit`, 종교 단체 포함) 가운데 하나를 꼭 선택합니다. 공공기관·학교는 지원 대상이 아니어서 선택지에 없고, 그 이유를 질문의 안내로 표시합니다(이 절 아래의 공공기관 안내). 일곱 질문 모두 기본값과 "모름"이 없습니다. 답변이 누락되면 생성기는 누락된 질문을 한 번에 모두 알리고 아무 파일도 만들지 않고 중단되며, 설정에 답변이 없으면 개발·운영 모두 앱이 시작하지 않습니다(질문 7은 질문 4가 아니요면 묻지 않고 아니요입니다). 답변은 이 설정 파일에만 있습니다. 관리자 화면 "운영 주체의 법적 성격"은 보기만 합니다.

정하는 흐름:

1. 고객에게 확인하면서 일곱 질문에 답합니다. 만들 때 확인하지 못했으면 우선 하나를 선택합니다. 생성기가 끝에 선택한 답변을 모아 보입니다.
2. 개발·시범 서버에서 고객이 관리자 화면 "운영 주체의 법적 성격"의 설명을 보며 답변을 확인합니다.
3. 공개 전에 확정합니다. 다르면 개발자가 설정을 수정합니다. 실제 이용자의 데이터가 아직 없어 검토할 것이 없습니다.

질문 4(부가통신사업자인지)는 비영리 단체의 게시판이나 회사 소개 사이트에 해당하는지 법령에 분명한 기준이 없습니다. 생성기와 관리자 화면이 판단 기준과 그 사실을 함께 보이고, 고객이 선택합니다. KASL은 정하지 않습니다. 접속 로그의 보관 기간과 함께 불법촬영물 신고의 처리도 이 답변으로 달라집니다: 예면 판단하기 어려운 신고를 방송미디어통신심의위원회에 심의 요청할 수 있고 그때 신고인의 정보가 전달될 수 있음을 신고서와 처리방침에 기재합니다. 아니요면 심의 요청 없이 관리자가 직접 판단하고, 신고서의 정보를 위원회에 보내지 않습니다.

질문 4와 질문 6(정보보호 최고책임자)은 함께 확인합니다. 질문 4가 `yes`면 질문 6에 `not-provider`라고 답할 수 없습니다: 전기통신사업자는 신고가 면제되었어도 정보통신서비스 제공자입니다(정보통신망법 제2조 ① 3호, 전기통신사업법 제2조 8호). 영리 사업자(`commercial`)가 `not-provider`라고 답하면 차단하지 않고 다시 확인하라고 알립니다. 영리를 목적으로 인터넷에서 정보를 제공하면 정보통신서비스 제공자이지만, 해당하지 않는 사정이 있을 수 있기 때문입니다.

공개 뒤에 운영 주체의 성격이 변경되면 설정을 수정해 배포합니다. 앱이 시작할 때 변경된 답변을 감사 로그에 남기고, 어긋난 데이터(별도 동의가 없는 회원 등)를 점검 알림으로 알립니다. 자동으로 수정하지는 않으니 알림을 확인하고 하나씩 검토합니다.

```yaml
kasl:
  legal:
    organization-type: nonprofit            # nonprofit, commercial (공공기관·학교의 public이면 앱이 시작하지 않음)
    child-protection-facilities: [none]     # 해당 없음은 [none], 예: [school, academy]
    sensitive-membership: "no"              # "yes" / "no" (따옴표: YAML이 참·거짓으로 읽지 않게)
    telecom-business: "no"                  # "yes" / "no"
    damage-guarantee: below                 # required / exempt / below
    ciso: designate                         # report / designate / not-provider
    preventive-measure-operator: "no"       # "yes" / "no". telecom-business가 "no"면 "no"
    sales:
      kinds: [none]                         # 물건이나 유료 서비스의 판매. 판매하지 않으면 [none](selling.md)
    records-retention-years: 3              # 처리 기록: 정보주체 요구·유출 통지·제공 기록, 침해사고 기록, 신고 기록, 기관 요청 처리 경과(처리를 마친 뒤, 년)
    records-retention-reason: "…"           # 고른 이유(처리방침에 적힌다)
    request-documents-retention-months: 6   # 기관 요청의 연락처·받은 서류(요청이 끝난 뒤, 개월. 기본값 없음, 처리 기록 이하)
    request-documents-retention-reason: "…"
    review-records-retention-years: 3       # 점검 기록(기록한 날부터, 년. 정기 권한 점검은 3 미만이어도 3년)
    review-records-retention-reason: "…"    # 고른 이유(내부 관리계획에 적힌다)
    access-log-keep-days: 93                # 방문자 접속 로그(일). telecom-business가 "yes"면 93 고정
    backup-retention-days: 60               # 삭제한 정보가 백업에 남는 최대 날수. 백업이 없으면 0. 권장 인프라는 60 고정(외부 DB는 DBA의 날수와 60 가운데 큰 값)
    processor-name: "재단법인 데모재단"       # 처리방침에 개인정보처리자로 적히는 이름(처음 값)
```

질문 7은 **사전조치의무사업자**인지입니다(전기통신사업법 시행령 제30조의6 ①). 웹하드·P2P처럼 이용자끼리 파일을 주고받게 하는 것이 주된 목적인 서비스(「저작권법」 제104조)는 규모와 관계없이 예입니다(1호). 그 밖에는 부가통신사업 신고자(신고한 것으로 보는 경우 포함)로서 SNS·커뮤니티·대화방, 개인방송, 검색 서비스를 제공하고 전년도 부가통신 매출 10억 원 이상이거나 전년도 말 기준 직전 3개월 하루 평균 이용자 10만 명 이상이면 예입니다(2호). 둘 다 부가통신사업자 가운데 정해지므로 질문 4가 아니요면 묻지 않고 아니요입니다. 1호의 서비스는 신고가 아니라 등록 대상이고(「전기통신사업법」 제22조 ②) 질문 4도 예입니다. 예면 불법촬영물등 유통방지 고시의 의무를 지킵니다: 신고 모듈을 활성화했으면 불법촬영물등 신고 기록은 처리 기록 값이 3보다 작아도 3년 보관합니다(제5조 ④. 다른 신고는 선택한 값이고, 생성기는 답변 직후 적용 값을 알립니다). 댓글 모듈을 활성화했으면 `kasl.comment.illegal-filming-notice`를 `false`로 둘 수 없고 어기면 앱이 시작하지 않습니다(제8조). 검색 제한·영상 걸러내기·유통방지 계획(고시 제3·6·7조)은 KASL에 없어 운영 주체가 따로 갖춥니다. 질문 4가 예인데 값이 없으면 앱이 시작하지 않습니다.

일곱 질문 뒤에 생성기는 **물건이나 유료 서비스를 판매하는지**(`legal_sales_kinds`)를 묻습니다. 기본 답변은 판매하지 않음(`none`)입니다. 판매하면 주문할 수 있는 사람, 정기 결제, 사이트의 서버를 제공하거나 관리하는 업체(호스팅서비스 제공자)의 상호를 이어서 묻습니다. 판매하는 사이트는 주문·결제 모듈을 추가하거나, 주문 기능을 만들고 거래 기록을 연결해야 앱이 시작합니다. 할 일과 지원하지 않는 판매는 [물건이나 유료 서비스를 판매하는 사이트](selling.md)에 있습니다.

이어서 생성기는 **기록의 보관 기간** 네 가지를 묻습니다. 법이 기간을 정하지 않은 기록이라 KASL이 정하지 않고 사이트가 선택합니다. 질문마다 왜 묻는지, 답변에 따라 달라지는 것, 참고할 법정 기한이 표시됩니다.

1. **처리 기록**(`legal_records_retention_years`·`_reason`): 정보주체 요구·유출 통지·제공 기록, 침해사고 기록, 신고 기록, 기관 요청 처리 경과. 기간(1~10년, 제안 3년)과 이유. 신고 기능을 추가한 사이트에서는 이유가 처리방침의 두 곳(정보주체 요구, 신고)에 같은 문장으로 들어갑니다.
2. **기관 요청 서류**(`legal_request_documents_retention_months`·`_reason`): 기관 요청의 요청자 연락처와 받은 서류. 기간(1~120개월, 처리 기록 이하)과 이유. 기본 답변이 없습니다. 이유를 물을 때 선택한 기간에 맞는 예시를 근거 조문과 함께 표시합니다. 저작권 게시중단을 요청한 사람의 자료에도 같은 기간이 적용되니 그 이유도 작성합니다. 신고 모듈이 없는 사이트는 빈 답(`--yes`는 `later`)으로 "지금 정하지 않음"을 선택할 수 있고, 템플릿에 두 줄이 주석으로 남습니다. 나중에 신고 모듈(회원·댓글 모듈이 데려옵니다)을 추가하면 값을 적기 전에는 앱이 시작하지 않습니다.
3. **점검 기록**(`legal_review_records_retention_years`·`_reason`): 정기 권한 점검, 접속기록 점검, 이행 점검과 조치, 교육, 이용·제공 내역 통지, 악성프로그램 검사 요약. 기간(1~10년, 제안 3년)과 이유. 이유는 3년일 때만 제안하고, 다른 기간이면 직접 작성합니다. 정기 권한 점검은 3년보다 짧게 선택해도 법에 따라 3년입니다(안전성 확보조치 기준 제5조 ③). 1년을 선택하면 다음 점검 기한이 되는 날 직전 기록이 삭제되어 지난 답변과 미흡 항목을 이어 볼 수 없습니다. 내부 관리계획 13호에 기재됩니다.
4. **방문자 접속 로그**: 날수(1~3650, 권장 93).

`--yes`(묻지 않는 생성)에서도 운영 주체의 법적 성격의 답변과, 처리 기록·기관 요청 서류·점검 기록의 값과 이유 여섯 개는 `--set`이나 답변 파일로 꼭 지정합니다. 질문 4가 예면 접속 로그는 통신비밀보호법에 따라 93일로 고정되어 묻지 않습니다. 값과 이유는 처리방침 초안에 기재되고, 관리자 화면에서는 변경할 수 없습니다(계정을 빼앗은 사람이 기간을 줄여 기록을 삭제하지 못하게). 운영 환경(`kasl.environment=production`)에서 값이 없으면 앱이 시작하지 않습니다(기관 요청 서류는 신고 모듈을 활성화한 사이트에서 모든 환경). 관리자 화면은 보기만 합니다(점검 기록은 사이트 설정 "정기 점검" 탭, 기관 요청은 기관 요청 기록 화면). 권장 인프라를 사용하면 생성기가 접속 로그 날수를 `deploy/site.conf`의 `ACCESS_LOG_KEEP_DAYS`에도 적고, 둘이 다르면 `ops check site-conf`와 서버의 앱 시작이 실패합니다. 날수를 변경하면 두 곳을 함께 수정합니다.

**백업 보관 날수**(`legal_backup_retention_days`)는 처리방침의 파기 항목에 "삭제한 정보도 백업에는 N일까지 남는다"로 기재됩니다. 권장 인프라(`kaslInfra=recommended`)는 서버 도구가 백업을 60일 두므로 묻지 않고 60을 사용하며, 다른 값을 지정하면 생성기가 거부합니다. 그 밖의 인프라는 사이트의 백업 방식대로 날수(0~3650, 백업이 없으면 0)를 묻습니다. 운영 환경에서 값이 없으면 앱이 시작하지 않습니다.

**개인정보처리자 이름**(`legal_processor_name`)은 운영 주체의 종류 바로 다음에 묻는 필수 질문입니다. 처리방침·아동용 안내·내부 관리계획의 본문과 공개 처리방침의 제목("〈이름〉 개인정보 처리방침")에 사용됩니다. 영리면 상호를, 그 밖에는 법인·단체 이름을 입력합니다. 법인이면 등기된 이름입니다. 사이트 이름과 다를 수 있어 사이트 이름을 대신 사용하지 않습니다. 1~100자의 한 줄이고 `[` `]` `<` `>` `"` `{` `}` `$` 같은 기호와 제어 문자는 사용할 수 없습니다. 이 값은 처음 값입니다: 공개 뒤에는 최고관리자가 관리자 화면의 사이트 설정 "개인정보 처리방침에 기재하는 정보"에서 변경하고, 화면의 값이 우선합니다. 운영 환경에서 값이 없으면 앱이 시작하지 않습니다.

개인정보 보호책임자와 열람 청구 접수 부서는 생성기가 묻지 않습니다. 사람의 이름과 연락처라 저장소의 설정 파일에 두지 않고, 담당자가 변경되면 바로 수정할 수 있게 관리자 화면의 같은 구역에서 입력합니다. 보호책임자(또는 담당부서)와 그 연락처가 비어 있으면 초안 작성 도우미로 처리방침 초안을 만들 수 없습니다. 열람 청구를 따로 받는 부서가 없으면 "개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다"를 선택한 채로 둡니다.

공공기관(공공기록물법 시행령 제3조의 공공기관: 국가기관·지방자치단체, 공공기관의 운영에 관한 법률의 공공기관, 지방공사·지방공단, 지방자치단체 출자·출연기관, 특별법으로 설립된 법인, 법률에 따라 세운 각급 학교. 사립 학교도 포함됩니다)은 KASL의 지원 대상이 아닙니다. 공공 발주는 전자정부 표준프레임워크와 범정부 디자인 시스템(KRDS)을 사실상 요구하고, 공공기록물법의 폐기 절차가 KASL의 삭제 정책과 맞지 않기 때문입니다. 이런 사이트를 만든다면 발주 조건을 확인하고 [전자정부 표준프레임워크](https://www.egovframe.go.kr/)와 [KRDS](https://www.krds.go.kr/) 쪽을 검토하세요. 생성기에 `public`이라고 답하거나 `--set legal_organization_type=public`으로 지정하면 이 안내와 근거 조문을 표시하고 사이트를 만들지 않고 중단됩니다(아무 파일도 만들지 않고 종료 코드 4). 설정 파일을 `public`으로 수정하면 앱이 같은 안내와 함께 시작하지 않습니다.

## 개발 PC에서 띄우기

```
./kasl dev                 # 개발용 컨테이너, 백엔드, Vite 개발 서버를 함께 실행한다. Ctrl+C로 모두 끝낸다
```

- 차례: 빌드(`./gradlew --quiet frontendInstall generateBuildSettings extractBootstrapSql bootDevJar -x frontendBuild`, `--skip-build`면 건너뜁니다) → 개발용 컨테이너(`./kasl start --no-app`과 같습니다. PostgreSQL 18, imgproxy, 이메일 수신 mailpit, 빈 포트. 접속 정보는 `build/dev-services/<사이트 코드>.env`) → 스키마 변경(`--kasl.mode=migrate`) → 백엔드(8080부터 빈 포트, 기록 `build/run-dev/app.log`) → 첫 관리자 설정 링크 → Vite 개발 서버(5173부터 빈 포트, `--strictPort`).
- 끝에 화면 주소(`http://localhost:<포트>/`), 관리자 화면(`http://localhost:<포트>/admin`. 개발 서버의 관리자 주소는 `application.yaml`의 값이 아니라 `/admin`입니다), 백엔드 주소, 설정 링크가 있는 곳을 알립니다. 화면(`frontend/src`)을 수정하면 바로 반영됩니다. 백엔드 코드를 수정했으면 Ctrl+C 뒤 다시 실행합니다.
- 사이트가 `/` 라우트를 두기 전의 기본 첫 화면에는 다음에 할 일(관리자 화면 열기, 기능 만들기, 첫 화면·메뉴·푸터 변경하기)을 알리는 개발 안내가 함께 표시됩니다. `./kasl dev`에서만 표시되고 배포하는 빌드(`./kasl start` 포함)에는 없습니다.
- 포트를 정하려면 `--app-port N`·`--web-port N`(사용되고 있으면 다른 포트로 변경하지 않고 실패합니다). 설정 링크를 새로 받으려면 `--setup-link`.
- 앱이 보내는 이메일(초대, 인증 코드, 알림)은 외부로 나가지 않고 개발용 컨테이너의 mailpit이 받습니다. 실행할 때 안내하는 "이메일 보기" 주소에서 확인합니다. 개발 환경의 앱도 SMTP로 보내므로 `spring.mail.host`가 없으면 시작하지 않습니다(`dev`·`start`와 `ide.env`가 mailpit의 주소를 지정합니다).
- Ctrl+C면 백엔드와 Vite를 종료합니다. 컨테이너와 DB는 남습니다(시작과 끝에 이것을 알립니다. 컨테이너까지 중지하려면 `./kasl stop`, 데이터를 삭제하려면 그 뒤 `./kasl reset`). 같은 사이트의 다른 작업 트리(git worktree)에서 함께 실행해도 됩니다: 포트와 상태 폴더뿐 아니라 개발용 컨테이너와 DB도 작업 트리마다 따로입니다(이름 `<사이트 코드>-<작업 트리 id>-dev-*`, id는 폴더 경로의 해시 8글자. `./kasl status`가 표시합니다). `start`·`stop`·`reset`·`test e2e`도 같습니다. 새 작업 트리는 빈 DB로 시작하므로 첫 관리자 설정도 따로 합니다. 같은 작업 트리에서는 하나만 실행됩니다.
- 0.1.x에서 만든 개발용 데이터는 그것을 만든 작업 트리가 이어 사용합니다. 여러 작업 트리가 함께 사용하던 데이터는 먼저 실행한 작업 트리가 이어 사용하고, 나머지는 빈 DB로 시작한다고 알립니다. 환경 변수 `KASL_DEV_SITE`(DB 이름과 접속 정보 파일의 이름을 변경합니다)로 작업 트리를 나눠 왔다면 그대로 사용해도 되고, 이제는 없어도 나뉩니다. 제외하면 그 값으로 만든 데이터 대신 빈 DB로 시작합니다.
- 개발 PC에는 media 도메인이 없으므로 `dev`·`start`·`test e2e`는 `kasl.media.base-url`을 비워 업로드한 파일을 사이트의 `/uploads/` 아래로 내줍니다(`dev`에서는 Vite가 백엔드로 넘깁니다). `application.yaml`의 값은 운영 서버에서 그대로 사용됩니다.
- 공개 화면의 서버 첫 HTML·메타는 Vite에 없습니다. 그것까지 운영과 같게 확인하려면 `./kasl start`를 사용합니다.
- `start`·`stop`·`status`·`restart`·`reset`·`dev`는 모두 이 PC의 개발용 실행입니다. 운영 서버와는 관계없습니다. 같은 개발용 컨테이너와 데이터를 사용합니다.
  - `./kasl start`: 빌드하고(`--skip-build`면 건너뜁니다) 개발용 컨테이너, 스키마 변경, 실행 jar의 앱(8080부터 빈 포트, 관리자 화면 `/admin`)을 실행해 둡니다. 끝에 주소와 첫 관리자 설정 링크가 있는 곳(`build/run-dev/setup-link`, `dev`와 같은 파일)을 알립니다. `--no-app`이면 개발용 컨테이너만 실행하고, IDE에서 실행하는 앱에 필요한 값(접속 정보, 사이트 코드, 업로드 폴더, 관리자 주소, 첫 관리자, 포트와 사이트 주소)을 모두 `build/run-dev/ide.env`에 작성합니다. 포트는 `--app-port`(기본 8080)로 정합니다. 스키마 변경은 실행하지 않으므로 빈 DB이거나 스키마 변경 파일을 수정했으면 같은 실행 설정에 `--kasl.mode=migrate` 인자를 지정해 먼저 한 번 실행합니다.
  - `./kasl status`: 실행 중인 것과 주소. `./kasl restart`: 다시 빌드하고 앱만 다시 실행합니다(데이터와 포트는 그대로).
  - `./kasl stop`: 앱과 컨테이너를 중지합니다. 데이터(DB, 업로드한 파일)는 남습니다. `dev`가 실행 중이면 거부하고 그 터미널에서 Ctrl+C로 끝내라고 알립니다.
  - `./kasl reset`: 이 PC의 개발용 데이터(DB 볼륨, 업로드한 파일, 기록과 상태 파일)를 삭제하고 삭제한 것을 나열합니다. 확인을 묻지 않는 대신 무엇이든 실행 중이면 거부합니다(먼저 `stop`). 기기에 등록한 패스키는 남습니다.
- Windows에서 Ctrl+C를 누르면 명령 프롬프트가 "일괄 작업을 끝내시겠습니까 (Y/N)?"를 물을 수 있습니다. Y를 누릅니다(확인 필요).
- **첫 관리자**: `application.yaml`의 `kasl.admin.bootstrap-username`(사이트를 만들 때 정한 이름)입니다. 관리자 계정이 하나도 없을 때 앱이 이 이름의 계정을 설정 대기로 만들고, 서버 명령으로 만든 설정 링크로 패스키를 등록합니다(`java -jar … --kasl.ops=issue-reset-link --username=<그 이름> --reason=…`, 운영 서버에서는 `kasl-cmd <사이트> issue-reset-link …`). 로그인을 건너뛰는 장치는 없습니다. 운영 환경의 앱은 관리자가 없을 때 이 값이 없으면 시작하지 않습니다.
- 백엔드를 IDE에서 실행할 때(디버거, 핫스왑): `./kasl dev --no-app [--app-port N]`. 개발용 컨테이너, 스키마 변경, 첫 관리자 설정 링크, Vite 개발 서버는 `dev`와 같이 실행하고 백엔드만 실행하지 않습니다. IDE의 앱 포트는 `--app-port`(기본 8080)이고, 이 명령은 그 포트를 열지 않습니다. 비어 있으면 다른 개발용 실행(컨테이너 포트 등)가 사용하지 않게 이 PC에 예약만 해 두고(소켓은 열지 않아 IDE가 그대로 엽니다), 이미 열려 있으면 알리기만 합니다. IDE에 줄 환경 변수(DB 접속 정보, 이메일 수신의 SMTP 주소, 포트·주소 설정)는 시작할 때마다 `build/run-dev/ide.env`에 작성합니다(비밀번호가 포함되어 있어 화면에 찍지 않습니다). VS Code는 `launch.json`에 `"envFile": "${workspaceFolder}/build/run-dev/ide.env"`를 둡니다. 화면 포트가 지난번과 달라지면 알리므로 그때는 IDE의 앱을 다시 시작합니다. 스키마 변경 파일을 수정했으면 Ctrl+C 뒤 다시 실행합니다.
- 실제 서버 E2E: `./kasl test e2e`(실행하고 → Playwright → 중지합니다). 브라우저는 이 PC에 받지 않고 Playwright 공식 컨테이너 안에서 실행됩니다(처음 실행할 때 이미지를 받습니다, Podman 필요). 템플릿은 `frontend/e2e/real/`(첫 관리자, 첫 화면, 관리자 로그인, 팝업존 공지가 첫 화면에 보이는지, 화면의 axe 검사)에 있고, 기능을 추가하면 그 흐름을 `e2e/real/<기능>.spec.ts`로 추가합니다([checks.md](../recipes/checks.md) "E2E"). `test e2e`는 `start`·`dev`와 컨테이너·데이터가 따로이고, 시작할 때 앞선 실행이 강제로 끝나 남긴 것이 있으면 알리고 삭제합니다. 직접 확인할 때는 `./kasl start`로 실행해 둡니다: 첫 관리자 설정 링크는 비밀번호와 같아서 화면에 찍지 않습니다. `cat build/run-dev/setup-link`(Windows는 `type build\run-dev\setup-link`)로 보고, 대화·이슈·로그에 붙여 넣지 않습니다. 다 보면 `./kasl stop`. E2E를 다시 실행하려면 `./kasl test e2e`를 다시 실행합니다(매번 빈 DB로 시작합니다).

## 관리자 주소

관리자 주소(`application.yaml`의 `kasl.admin.path`)는 로그인 앞의 한 겹입니다. 관리자 주소는 200, 없는 주소는 404로 답하므로 짧거나 뜻이 있는 값은 훑어서 찾을 수 있습니다.

- 생성기의 기본값은 이 PC의 암호용 난수 96비트(`/mgr-` + 16진수 24자리)입니다. **직접 정할 때도 단어나 회사·단체 이름으로 짓지 말고 암호용 난수로 만듭니다**(예: `openssl rand -hex 12`의 출력을 `/mgr-` 뒤에 붙입니다).
- `/api`, `/assets`, `/health`, `/uploads`, `/error`, 공개 화면의 주소(첫 구간), 언어 접두어와 겹치는 값이면 앱이 시작하지 않습니다. 생성기도 코어의 주소와 템플릿·코어의 공개 주소(`/about`, `/privacy`, `/privacy-request`, `/form-reply`, `/site-map`, `/styleguide`)를 거부합니다.
- 값을 변경하면 운영 문서와 비밀 값 보관소의 기록을 함께 변경합니다. 관리자 주소는 빌드 파일에 들어가지 않습니다(빌드가 그 글자가 없는지 확인합니다).

## 설정

- 사이트 설정은 `backend/src/main/resources/application.yaml`에 둡니다. 비밀 값과 접속 정보는 추가하지 않습니다. 속성의 설명과 기본값은 IDE가 표시합니다.
- 언어 목록(`kasl.i18n`), 공개 다크 모드(`kasl.theme.dark`), 이미지 슬롯(`kasl.image-slots`)은 프론트 빌드도 사용합니다. 변경하면 `./kasl build`(또는 `dev`·`start`)가 `frontend/src/generated/build-settings.ts`를 다시 만들고 알립니다. 함께 커밋합니다. 커밋에 포함하지 않으면 `./kasl check all`(CI)이 실패합니다. 공개 다크 모드의 진입 HTML·스타일은 KASL이 이 값으로 맞춥니다.
- 백엔드 문구 사전(`backend/src/main/resources/messages/`의 `site.properties`와 기능마다의 `site/<기능>.properties`)은 한글을 글자 그대로 작성한 UTF-8 파일입니다(코어가 UTF-8로 읽습니다). STS(이클립스)는 `.properties`를 ISO-8859-1로 여는 것이 기본이므로 Window › Preferences › General › Content Types › Text › Java Properties File의 Default encoding을 `UTF-8`로 입력하고 Update합니다. 잘못된 UTF-8, BOM, `\uXXXX` 이스케이프는 `./kasl build`(`checkKaslMessages`)가 파일과 줄 번호로 알리며 실패합니다.
- 프론트의 `src/generated/`는 만든 파일입니다(`build-settings.ts`와 `site-api.ts`). `./kasl build`가 둘 다 다시 만듭니다. 직접 수정하지 않습니다.
- 화면의 모양(토큰, 배치)과 KASL 기본값을 변경하는 법은 [overrides.md](../recipes/overrides.md)입니다. 화면에 표시되는 사이트 이름은 관리자 화면의 사이트 설정에서 정합니다(정하기 전에는 `src/i18n.ts`의 `site.name`).
- 서버 구성에 묶인 값(폴더, DB 주소, 프록시 주소)은 운영 서버가 환경 변수로 지정합니다([운영 환경 조건](../environment/README.md) "앱 설정 키"). 권장 인프라는 사이트의 `deploy/site.conf`(사이트의 `deploy/README.md`)와 서버의 `server.conf`로 그 값을 만듭니다.

## 선택 모듈 켜기

새 사이트는 선택 모듈을 사용하지 않습니다. 생성기도 묻지 않으므로, 사이트를 만든 뒤 필요한 것만 추가합니다. 여기에서는 무엇을 선택할지만 설명합니다. 추가하는 순서와 사용 방법은 [modules.md](../recipes/modules.md)에 있습니다.

| 모듈 | 선택할 때 | 함께 고려할 것 |
| --- | --- | --- |
| 기본 게시판 `kasl-board` | 공지사항, 자료실처럼 관리자가 글을 작성하는 평범한 게시판(제목, 본문, 첨부, 분류)이 필요할 때 | 항목이나 화면이 다르면 게시판 대신 기능을 만듭니다(아래 "기능 만들기") |
| 회원 `kasl-member` | 회원 가입과 로그인, 회원만 열람하는 내용이나 회원이 글을 작성하는 기능이 필요할 때 | 신고 모듈이 함께 추가됩니다. 이용약관을 시행해야 가입을 받을 수 있고, 만 14세 미만의 가입을 받으려면 본인인증 업체와 계약해야 합니다 |
| 댓글 `kasl-comment` | 글에 회원이나 비회원의 댓글을 받을 때 | 신고 모듈이 함께 추가됩니다. 비회원 댓글도 이용약관을 시행한 뒤에 받습니다 |
| 신고 `kasl-moderation` | 방문자가 글을 작성하는 기능을 직접 만들 때. 회원·댓글 모듈을 사용하면 자동으로 추가됩니다 | 기관 요청 서류의 보관 기간과 이유를 정해야 앱이 시작합니다(위 "운영 주체의 법적 성격") |
| 주문·결제 `kasl-commerce` | 회원에게 물건, 디지털 콘텐츠, 용역·이용권을 판매하고 신용카드로 대금을 받을 때 | 회원 모듈이 필요합니다. 결제대행 업체와 계약하고 연결하는 코드를 사이트가 작성합니다([selling.md](selling.md)) |
| AI `kasl-ai` | 관리자의 글쓰기·번역 도움이나 방문자의 질문에 답하는 챗봇이 필요할 때 | AI 서비스 업체의 키가 필요합니다 |

모듈을 추가하면 백엔드 의존성, 프론트의 `src/site.ts`, `application.yaml`, 잠금 파일을 함께 변경합니다. 운영 설정도 필요합니다: 권장 인프라는 `deploy/site.conf`의 `MODULES`에 적고, 자체 방식은 모듈의 비밀 값을 비밀 값 폴더에 둡니다([운영 환경 조건](../environment/README.md) "비밀 값"). 관리자 화면, 공개 라우트, 배치의 부품(회원 링크, 방문자 AI)은 모듈이 자동으로 추가하므로 사이트가 연결할 곳은 없습니다.

## 기능 만들기

일상의 개발 순서, Claude Code 스킬, 지켜야 할 규칙은 [develop.md](develop.md)에 있습니다. 기능은 [레시피](../recipes/README.md)와 샘플(데모 사이트 `examples/demo-site/`)을 따라 만듭니다. 사이트 프로젝트에서는 `./kasl new feature <기능> --type post|ordered|page`가 샘플을 복사해 이름을 변경하고, `./kasl extract samples`가 샘플 전체를 저장소 안의 `build/kasl-samples/`에 꺼냅니다. Claude Code에서는 사이트의 `new-feature` 스킬이 순서를 안내합니다. 기능을 추가한 뒤의 순서: `./kasl build`(백엔드 API를 변경했으면 알림에 표시된 `site-api.ts`를 함께 커밋합니다) → 위 "개발 PC에서 띄우기"로 실행해 공개 주소의 첫 HTML과 관리자 메뉴를 확인합니다. 프론트의 라우트와 백엔드의 `PublicPageProvider`가 어긋나면 앱이 시작하지 않습니다. `./kasl build`의 KASL 기본 테스트(`kaslSuites()`)가 같은 대조를 해 먼저 알립니다.

사이트를 열기 전에는 [opening-checklist.md](opening-checklist.md)를 참고합니다.

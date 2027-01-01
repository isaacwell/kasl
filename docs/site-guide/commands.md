# 사이트 명령 치트 시트 (`./kasl`)

사이트 프로젝트의 명령을 한 페이지에 모았습니다. 명령은 사이트 프로젝트 폴더에서 `./kasl <동사> [하위 명령] [인자…]`로 실행합니다. Windows PowerShell에서는 `.\kasl.cmd <명령>`, 명령 프롬프트에서는 `kasl <명령>`입니다.

- 이 표는 사이트의 `./kasl --list`(한 줄에 명령 하나)와 같은 명령을 빠짐없이 싣습니다(권장 인프라 사이트 기준). 둘이 어긋나면 KASL 저장소의 빌드 테스트가 실패합니다.
- 명령의 자세한 사용법과 옵션은 `./kasl help <명령>`, 구역별 목록은 `./kasl help`입니다.
- 어디에서 실행하는지에 따라 개발 PC, 릴리스 빌드 VM, 운영자 PC, 서버로 나눴습니다. `ops` 명령은 권장 인프라 사이트(`gradle.properties`의 `kaslInfra=recommended`)에만 있습니다.
- **배포 쪽 명령(운영자 PC의 `ops`와 서버 명령)은 아직 실제 서버에서 확인하지 않았습니다.** 그런 줄에는 "실제 서버 미확인"을 붙였습니다.

## 개발 PC: 빌드, 포맷, 테스트

| 명령 | 하는 일 |
| --- | --- |
| `./kasl build` | 사이트 전체를 빌드하고 검사합니다(`./gradlew build`: 포맷·린트·컴파일·테스트, 프론트 검사와 빌드, 실행 jar). 커밋 전에 실행합니다 |
| `./kasl build backend` | 백엔드만. 뒤의 인자는 Gradle에 넘깁니다 |
| `./kasl build frontend` | 프론트만 검사하고 빌드합니다 |
| `./kasl test unit` | 백엔드와 프론트의 단위·통합 테스트만 |
| `./kasl test unit backend` | 백엔드 테스트만. 뒤의 인자는 Gradle에 넘깁니다 |
| `./kasl test unit frontend` | 프론트 테스트만 |
| `./kasl test e2e` | 사이트를 실제로 실행하고 브라우저 E2E를 실행한 뒤 중지합니다. `-- <Playwright 인자>`를 넘길 수 있습니다. `--only-browser=chromium\|firefox\|webkit`이면 그 엔진 하나만 실행합니다. 실행하지 않은 엔진은 끝에 표시합니다 |
| `./kasl format` | 백엔드와 프론트의 포맷을 맞춥니다. 커밋 전에 실행합니다 |
| `./kasl format backend` | 백엔드만(`./gradlew spotlessApply`) |
| `./kasl format frontend` | 프론트만(`npm run format`) |

## 개발 PC: 이 PC에서 실행하기

개발용 실행입니다. 개발용 컨테이너(DB, imgproxy, 이메일 수신 mailpit)도 명령이 스스로 실행합니다. 앱이 보내는 이메일은 외부로 나가지 않고 mailpit이 받습니다. 실행할 때 안내하는 "이메일 보기" 주소에서 확인합니다.

| 명령 | 하는 일 |
| --- | --- |
| `./kasl start` | 사이트를 빌드하고 실행해 둡니다. 끝에 주소를 알립니다. `--no-app`이면 개발용 컨테이너만 실행하고 IDE의 앱에 필요한 값을 모두 `build/run-dev/ide.env`에 작성합니다(`--app-port N`: IDE의 앱이 사용할 포트, 기본 8080) |
| `./kasl status` | 실행해 둔 것과 주소를 표시합니다 |
| `./kasl restart` | 다시 빌드하고 앱만 다시 실행합니다 |
| `./kasl stop` | 앱과 개발용 컨테이너를 중지합니다. 데이터는 남습니다 |
| `./kasl reset` | 개발용 데이터(DB, 업로드한 파일)를 삭제합니다. `./kasl stop` 뒤에 |
| `./kasl dev` | 수정하면서 확인하는 개발 서버: 개발용 컨테이너, 백엔드, Vite를 함께 실행합니다. Ctrl+C로 끝냅니다 |
| `./kasl pull images` | 개발용 컨테이너 이미지(브라우저, 검사 도구, 개발용 서비스)를 미리 받습니다 |

## 개발 PC: 기능 만들기와 사이트 설정

| 명령 | 하는 일 |
| --- | --- |
| `./kasl site init` | 관리자 주소와 첫 관리자 아이디가 비어 있는(자리 표시가 남아 있어 앱이 시작하지 않는) 사이트에 두 값을 채웁니다. 새 사이트 생성기로 만든 사이트는 명령줄에서 만들었든 웹에서 만들었든 이미 채워져 있어 실행할 필요가 없습니다 |
| `./kasl new feature <이름> --type post\|ordered\|page` | 샘플 기능을 복사하고 이름을 변경해 새 기능을 만듭니다([레시피](../recipes/README.md)) |
| `./kasl extract samples` | 이 KASL 버전의 샘플 기능을 `build/kasl-samples/`에 꺼냅니다 |
| `./kasl site customize` | KASL의 기본 화면 부품을 사이트로 복사합니다. 인자 없이 실행하면 꺼낼 수 있는 부품의 목록 |
| `./kasl site conditions` | 활성화된 모듈, 덮어쓴 빈·부품, 설정의 출처를 표시합니다 |

## 개발 PC: 검사

| 명령 | 하는 일 |
| --- | --- |
| `./kasl check all` | 사이트 CI가 하는 검사를 모두: 빌드, 비밀 값, 정적 분석, 이미지. 릴리스 전에는 `--strict`. KASL이 만든 CI가 없는 사이트(`kaslCi=none`)는 push 전에 이것을 직접 실행합니다 |
| `./kasl check leaks` | git 기록에서 비밀 값 유출을 찾습니다(gitleaks) |
| `./kasl check code` | 정적 분석(semgrep, shellcheck, hadolint, actionlint, zizmor, squawk) |
| `./kasl build image <이미지 파일>` | CI용 앱 이미지를 빌드해 이미지 파일로 저장합니다. 운영에는 사용하지 않습니다 |
| `./kasl check image <이미지 파일>` | `build image`로 만든 이미지 파일과 화면 패키지(화면 번들의 npm 패키지)의 취약점을 검사합니다(trivy 컨테이너). 수정할 수 있는 HIGH 이상이면 실패. 화면 패키지의 목록은 `build image`가 이미지 파일 옆에 둔 `<이미지 파일>.sbom-frontend.cdx.json`이고, 없으면 실패합니다 |

## 개발 PC: 의존성과 KASL 버전

| 명령 | 하는 일 |
| --- | --- |
| `./kasl update dependency-locks` | 의존성을 변경한 뒤 잠금 파일을 다시 작성합니다(`backend/gradle.lockfile`, `frontend/package-lock.json`) |
| `./kasl update dependency-locks backend` | Gradle 잠금 파일만 |
| `./kasl update dependency-locks frontend` | `frontend/package-lock.json`만(`npm install`) |
| `./kasl upgrade` | KASL 버전을 변경한 뒤 KASL이 관리하는 파일을 맞추고 업그레이드 안내를 검사합니다. `--check`는 비교만([upgrade.md](upgrade.md)) |

## 릴리스 빌드 VM

운영에 사용하는 이미지는 태그한 커밋을 릴리스 빌드 VM에서 다시 빌드해 만듭니다([release-deploy.md](release-deploy.md)).

| 명령 | 하는 일 |
| --- | --- |
| `./kasl release build <태그> [--checks-passed]` | 태그한 커밋을 다시 빌드해 운영 이미지 파일, 실행 jar, 기록 파일을 만듭니다. `kaslCi=none`이면 빌드 전에 그 커밋의 검사 통과를 묻습니다(`--checks-passed`는 묻지 않고 답합니다) |
| `./kasl release scan <이미지 파일>` | 만든 운영 이미지들과 화면 패키지의 취약점을 검사합니다 |

## 운영자 PC

| 명령 | 하는 일 |
| --- | --- |
| `./kasl release verify <이미지 파일>` | 이미지 파일들이 기록 파일의 체크섬과 같은지 확인합니다(어디에서나) |
| `./kasl release load <이미지 파일>` | 체크섬을 확인하고 운영 이미지를 Podman으로 불러옵니다 |
| `./kasl sbom find <패키지> [버전]` | 운영 중 버전의 SBOM에서 패키지를 찾습니다(취약점이 알려졌을 때) |
| `./kasl sbom scan [--release <버전>]` | 운영 중 버전에 지금 알려진 취약점이 있는지 이 PC에 보관한 SBOM으로 검사합니다(운영자 PC, 매월). 수정할 수 있는 HIGH 이상이 있거나 검사하지 못한 것이 있으면 실패 |
| `./kasl ops check site-conf` | `deploy/site.conf`의 값과 역할 스위치의 조합, 서버 파일을 검사합니다(권장 인프라) |
| `./kasl ops prepare server <별칭>` | 새 서버를 만들 때 클라우드에 입력할 시작 스크립트 `deploy/servers/<별칭>.user-data.sh`를 묻고 답해 만듭니다(권장 인프라). 실제 서버 미확인 |
| `./kasl ops add server <별칭>` | 서버 파일 `deploy/servers/<별칭>.conf`를 묻고 답해 만듭니다(권장 인프라). `--from-server <자기 계정>@<주소>`로 서버의 기록을 받아 만드는 길은 실제 서버 미확인 |
| `./kasl ops install server-tools <별칭>` | 서버 도구를 서버에 보내고 `server-setup`을 실행합니다(권장 인프라). 실제 서버 미확인 |
| `./kasl ops push secrets <별칭>` | 비밀 값을 보관소(KeePassXC)에서 서버의 Podman secret으로 등록합니다(권장 인프라). 실제 서버 미확인 |
| `./kasl ops deploy <별칭> <이미지>` | 운영 서버에 배포합니다(권장 인프라). 자동 배포는 없습니다. 실제 서버 미확인 |

## 서버 (권장 인프라)

서버의 명령은 `./kasl`이 아니라 서버 도구 번들이 설치한 명령입니다. 모두 실제 서버 미확인입니다. 자세한 것은 운영자 설명서(KASL 저장소 `docs/manual/operator/`)에 있습니다.

| 명령 | 하는 일 |
| --- | --- |
| `kasl-cmd <사이트> issue-preview-link --reason="<이유>"` | 점검 모드에서 배포를 확인할 링크를 받습니다 |
| `kasl-cmd <사이트> issue-reset-link --username=<이름> --reason="<이유>"` | 관리자의 패스키 재설정 링크를 받습니다(첫 배포 뒤 첫 관리자도 이것으로) |
| `kasl-cmd <사이트> sbom` | 앱 jar 안의 SBOM을 확인합니다 |
| `kasl-cmd <사이트> list-commands` | 서버 명령의 목록 |
| `kasl-sbom find <패키지> [버전]` | 서버의 모든 사이트(이미지 포함)에서 패키지를 찾습니다 |

## 명령 자체에 대해

| 명령 | 하는 일 |
| --- | --- |
| `./kasl help` | 구역별 명령 목록. `./kasl help <명령>`은 그 명령의 사용법 |
| `./kasl --list` | 한 줄에 명령 하나와 한 줄 설명(스크립트용) |

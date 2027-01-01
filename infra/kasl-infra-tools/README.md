# kasl-infra-tools — 권장 인프라의 운영자 PC 명령

**권장 인프라**는 KASL이 보안상 권장하는 서버 구성(루트 없는 Podman Quadlet, Caddy, Cloudflare, pgaudit DB 이미지, imgproxy, clamd, restic·rclone 백업, 서버 도구)의 참고 구현입니다. 프레임워크(코어, 선택 모듈, `kasl-devtools`, 새 사이트 생성기)와 떼어 두고, 사이트가 고를 때만 받습니다.

이 모듈은 그중 운영자 PC와 릴리스 빌드 VM에서 도는 부분입니다.

| 무엇 | 패키지 | 붙는 곳 |
| --- | --- | --- |
| `ops deploy <서버 별칭> <이미지>`: 서버의 신원을 대조한 뒤 이미지와 그 버전의 SBOM을 서버로 보내고 서버의 `kasl-deploy run`을 부릅니다 | `dev.isaacwell.kasl.infra.deploy` | 명령 제공자 `InfraCommands` |
| `ops push secrets <서버 별칭>`: 비밀 값 보관소(KeePassXC)를 한 번 열어 그룹 `<사이트>/<별칭>`의 값을 서버의 Podman secret으로 | `dev.isaacwell.kasl.infra.secretspush` | 명령 제공자 `InfraCommands` |
| `ops install server-tools <서버 별칭>`: 서버 도구 번들을 서버에 올리고 서버 파일의 값으로 `server-setup` 실행 | `dev.isaacwell.kasl.infra.servertools` | 명령 제공자 `InfraCommands` |
| `ops prepare server <별칭>`: 새 서버의 시작 스크립트 `deploy/servers/<별칭>.user-data.sh`를 만듭니다. 원본은 서버 도구 번들의 `server/user-data.sh`이고, 값의 형식(`StartScript`)은 그 스크립트의 검사와 같습니다(테스트가 대조합니다). `ops add server`가 이 파일에서 서버 번호·계정·포트를 읽습니다 | `dev.isaacwell.kasl.infra.servers` | 명령 제공자 `InfraCommands` |
| `ops add server <별칭>`: 서버 파일 `deploy/servers/<별칭>.conf`를 만듭니다. 서버 파일 읽기(`ServersConf`), 서버 신원 대조(`ServerInfo`), 운영 서버 확인(`ProductionConfirm`), SSH 대상과 연결 재사용(`SshTarget`)은 세 명령이 함께 씁니다 | `dev.isaacwell.kasl.infra.servers` | 명령 제공자 `InfraCommands` |
| `ops check site-conf`: 사이트의 `deploy/site.conf`(새 사이트 생성기가 만듭니다)와 서버 파일의 값과 역할별 스위치를 봅니다 | `dev.isaacwell.kasl.infra.site` | 명령 제공자 `InfraCommands` |
| 릴리스의 pgaudit DB 이미지 | `dev.isaacwell.kasl.infra.dbimage` | 릴리스 확장 `PgauditDbImage` |

- Gradle 프로젝트 `:kasl-infra-tools`(`infra/kasl-infra-tools`), 산출물 `dev.isaacwell.kasl:kasl-infra-tools`. KASL과 같은 버전으로 내보냅니다(BOM에 들어 있습니다). `dev.isaacwell.kasl.library` 규칙(Spotless, Error Prone, NullAway, JUnit).
- `kasl-devtools`에 기댑니다(`api`). 쓰는 것은 공통 부품(`devtools.core`)과 릴리스의 확장점(`devtools.release`)뿐입니다(`InfraCommandsTest`의 ArchUnit 규칙). 반대로 프레임워크는 이 모듈을 가리키지 않습니다(`kasl-repo-tools`의 `InfraBoundaryTest`).
- 등록: `META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider`(`InfraCommands`, 차례 100: 프레임워크 명령 뒤), `META-INF/services/dev.isaacwell.kasl.devtools.release.ReleaseExtension`(`PgauditDbImage`). 진입점(`KaslDevtools`)와 `release`가 `ServiceLoader`로 찾습니다.
- 이 모듈의 명령은 사이트의 `deploy/`와 서버 폴더(`/opt/kasl`)를 읽어도 됩니다. 배포 템플릿과 이미지 목록은 서버 도구 번들(`infra/server/deploy/`)에 있습니다. 이미지 목록의 자리는 `dbimage.ImagesEnv` 한 곳에 적습니다.

## 사이트에서

사이트의 `gradle.properties`에 `kaslInfra=recommended`가 있으면 사이트 Gradle 플러그인의 `installKaslDev`가 이 모듈(과 같은 버전의 서버 도구 번들)을 `build/kasl-dev/`에 함께 설치합니다. `kaslInfra=none`이면 설치하지 않고, 이 명령을 치면 진입점이 `kaslInfra`를 안내합니다. 값이 없거나 모르는 값이면 빌드가 멈춥니다. 설치와 실행 스크립트는 [kasl-devtools README](../../tools/kasl-devtools/README.md) "사이트 프로젝트와 운영자 PC"를 봅니다.

KASL 저장소의 `./kasl-repo`에는 `ops` 명령이 없습니다(아래 "KASL 저장소에서 고쳐 테스트하기"). 명령 경로는 모두 `ops …`입니다. 사이트 프로젝트에서만 씁니다.

## 명령

- 운영자는 사이트 프로젝트 폴더에서 `./kasl ops deploy <서버 별칭> …`, `./kasl ops push secrets <서버 별칭>`으로 부릅니다. 서버의 주소·사용자·포트는 서버 파일에서 읽고, 한 명령 안의 SSH 연결은 `ControlMaster`로 하나를 다시 사용해 보안 키 터치나 OTP 입력이 한 번입니다(`SshTarget`, `~/.kasl/run/<무작위>/s`, `ControlPersist=60`, 끝에 `-O exit`. Windows의 OpenSSH는 지원하지 않아 사용하지 않습니다. 보안 키는 접속마다 터치하고, OTP는 서버가 5분 동안 다시 묻지 않습니다). 시스템의 `ssh`(하드웨어 보안 키, OTP 입력, ssh-agent, known_hosts)와 `keepassxc-cli`를 부릅니다. 이미지 압축은 zstd 명령 대신 zstd-jni로 이 프로세스 안에서 합니다(서버의 `zstd --decompress`가 받는 표준 프레임). 비밀 값: 보관소를 `keepassxc-cli export --format csv`로 한 번만 열어(`KeePassExport`, 비밀번호·터치 한 번) 이 프로세스의 `byte[]`(`SecretBytes`, 쓴 뒤 0으로 지웁니다)로만 읽습니다. 디스크에는 쓰지 않습니다. 그룹 `<사이트>/<별칭>`에 정확히 있는 항목만 고르고(휴지통 제외), 서버 목록의 이름이 빠졌거나 겹치거나 비었으면 아무것도 보내지 않습니다. 값은 `kasl-secret set-batch <사이트>`의 표준 입력(`이름 base64` 줄, `SecretBatch`)으로 한 번에 보내고, 참조 항목(`{REF:…}`)만 `keepassxc-cli show`의 출력을 파이프로 `kasl-secret set`에 잇습니다. 그룹 밖·목록 밖 항목은 개수만 알립니다. `keepassxc-cli`는 2.7.4 이상이어야 합니다. 값이 메모리에 있는 동안 다른 프로세스가 JVM에 붙거나 core dump로 남지 않게 실행 스크립트가 `-XX:+DisableAttachMechanism -XX:-CreateCoredumpOnCrash`를 주고, 없으면 `MemoryGuard`가 멈춥니다. 보관소 파일·YubiKey 슬롯·키 파일·`keepassxc-cli`의 자리는 사람별 설정 `~/.kasl/operator.conf`(`secretspush.OperatorConf`)에 두고 인자(`--keepass`, `--yubikey`, `--key-file`)가 앞섭니다. `keepassxc-cli`는 `KEEPASSXC_CLI`(여러 단어) → PATH → macOS `/Applications/KeePassXC.app/Contents/MacOS/keepassxc-cli` 차례로 찾습니다(`KeePassCli`). `--quiet`은 보관소를 열 때의 오류까지 지우므로 쓰지 않습니다.
- **서버 파일**: `deploy/servers/<별칭>.conf`(운영자 PC에만, `.gitignore`)에 서버마다 다른 값(`PRODUCTION`, `SSH_HOST`·`SSH_USER`·`SSH_PORT`, `SIZE`, `PROVIDER`, `WG_ADDRESS`, `WG_PORT`, `EDGE_LISTEN`·`EDGE_TRUSTED`, `EGRESS_PORTS`, `TUNNEL_ADDR`)을 둡니다. 별칭은 `[a-z][a-z0-9-]{0,19}`. `./kasl ops add server <별칭>`이 묻고("왜 묻나요?"·"나중에 변경할 수 있나요?") 만듭니다(`--set 이름=값 … --yes`, 이미 설치된 서버에서 읽는 `--from-server <자기 계정>@<주소> [--ssh-port N]`). `SSH_USER`는 운영자마다 다른 자기 서버 계정이라 기본값이 없습니다.
- **서버 도구**: `./kasl ops install server-tools <서버 별칭> [--yes] [--bundle <파일>]`. 서버 파일의 값으로 `server-setup`의 인자를 만듭니다. 먼저 서버의 `kasl-deploy info`로 설치된 값(`/etc/kasl/setup.conf`)을 읽어, 다른 사이트면 멈추고 서버 파일과 다른 값이 있으면 표로 보여 바뀌는 이름을 입력하게 합니다(`--yes`로 건너뛰지 못합니다). 운영 서버면 별칭을 다시 입력하게 합니다(`ProductionConfirm`). `EDGE=recommended`이면 늘 `--edge-off`를 보냅니다(비상 `--edge-direct`는 서버에서 직접 합니다). 번들을 `ssh <대상> 'rm -rf kasl-infra-server && tar -xzf -'`로 접속한 운영자의 홈 폴더에 풀고 `ssh -t <대상> 'sudo kasl-infra-server/server/server-setup <인자…>'`를 부릅니다(sudo 비밀번호와 키 터치는 사람이 합니다). `server-setup`의 인자는 서버의 셸에 그대로 가므로 영문자·숫자와 `._:/=@+-`만 받고, 꼭 필요한 값이 없으면 서버에 닿기 전에 멈춥니다. 번들의 기본 자리는 사이트에서 `build/kasl-dev/share/kasl-infra-server.tar.gz`, KASL 저장소에서 `build/kasl-infra-server.tar.gz`(`./kasl-repo build server-tools`의 결과).
- **사이트 설정**: `deploy/site.conf`는 새 사이트 생성기가 답한 값(사이트 코드, 두 도메인, 접속 로그 날수)으로 만듭니다(템플릿 원본 `tools/kasl-new-site/src/main/site-template/deploy/site.conf.tmpl`). 서버 규모는 서버마다 다르므로 `site.conf`가 아니라 서버 파일의 `SIZE`입니다(서버의 `/etc/kasl/setup.conf`에 남습니다). `./kasl ops check site-conf`는 `site.conf`의 값(모르는 이름 포함)과 역할별 스위치(`Role`: `EDGE`, `PROXY`, `MALWARE_SCAN`, `BACKUP`, `AUDIT_UPLOAD`, `KR_IP`)의 조합을 보고 `[문제]`(종료 코드 1)와 `external`마다 `[알림]`(KASL이 보증하지 않는 것, 역할 문서)을 찍습니다. 사이트와도 비교합니다: `MODULES`가 백엔드 의존성과 다르면, `UPLOAD_MAX_MIB`(앞단 Caddy의 업로드 한도, MiB 정수 1~100, 기본 27)가 틀렸거나 앱의 요청 한도(`application.yaml`의 `spring.servlet.multipart.max-request-size`, 없으면 코어 기본값 27MB)보다 작으면, `ACCESS_LOG_KEEP_DAYS`가 앱의 값(`kasl.legal.access-log-keep-days`)과 다르면 문제입니다. `PROXY=external`이면 비교하지 않고 자체 프록시에 둘 바이트 수를, `EDGE=external`이면 외부 진입 장비도 통과시킬 크기를 알립니다. `site.conf`가 없으면 사이트 Gradle 플러그인이 빌드를 멈춥니다(`kaslInfra=recommended`).
- **선택 모듈 목록**: 백엔드 의존성은 빌드 파일을 정규식으로 읽지 않습니다(주석·변수·다른 설정·AI 공급자 모듈이 함께 데려오는 `kasl-ai`에 깨집니다). 사이트 Gradle 플러그인의 `writeKaslModules`가 빌드 파일에 **적은** 의존성(`productionRuntimeClasspath`가 물려받는 설정. 개발 전용 의존성은 제외합니다. 풀지 않습니다: 잠금 파일을 갱신하기 전에도 `./kasl`이 돌아야 합니다)에서 선택 모듈(`kasl-board`→`board`, `kasl-moderation`→`moderation`, `kasl-member`→`member`, `kasl-comment`→`comment`, `kasl-commerce`→`commerce`, `kasl-ai`·`kasl-ai-<공급자>`→`ai`. 회원·댓글이 있으면 `moderation`도)을 골라 `build/kasl/kasl-modules.txt`에 쓰고, `installKaslDev`가 `kaslInfra=recommended`일 때 `build/kasl-dev/share/kasl-modules.txt`로 설치합니다. 실행 스크립트 `./kasl`은 명령마다 `installKaslDev`를 먼저 부르므로 목록은 늘 지금 빌드 파일과 같습니다. 이 도구는 그 파일(`InfraCommand.MODULES_FILE`)만 읽고, 없으면(실행 스크립트 밖에서 불렀거나 옛 플러그인) 비었다고 보지 않고 멈춥니다. 규칙과 알림 문구는 서버의 `common.sh`(`kasl_role_settings`, `kasl_role_notices`)와 같게 둡니다. 서버마다 다른 주소(`server.conf`)는 서버의 `kasl-render`만 봅니다.
- **배포 전 신원·버전 확인**: `ops deploy`는 이미지를 보내기 전에 `ssh <대상> 'sudo -u kasl -H /opt/kasl/tools/kasl-deploy info <사이트>'`로 서버의 기록(`SETUP_SITE`·`SETUP_NAME`·`SETUP_PRODUCTION` 등, `CURRENT_IMAGE`, `SITE_CONF_SHA256`)과 서버 도구의 버전(`share/VERSION`의 `KASL_VERSION=`)을 읽습니다(`ServerInfo`). 사이트·서버 이름·운영 여부가 서버 파일과 다르면 멈추고, 운영 서버면 별칭을 다시 입력하게 하며, 서버의 `site.conf`가 이 저장소의 것과 다르면 알립니다. 버전은 이 도구의 버전(`core.KaslVersion`, kasl-devtools의 빌드가 `kasl-version.properties`에 적습니다. 같은 버전입니다)과 비교합니다. 다르면 서버 도구를 먼저 설치하라고(`./kasl ops install server-tools <별칭>`) 멈춥니다(1). 버전을 알 수 없는 서버(`kasl-deploy info`가 없는 옛 서버 도구, `KASL_VERSION=` 줄이 없는 옛 `VERSION`)도 같게 멈춥니다: 버전을 알리는 기능보다 옛 서버 도구는 배포하는 버전과 같을 수 없고, 서버 도구를 올리면 풀립니다. ssh 접속 실패(255)는 그 종료 코드로 멈춥니다.
- **SBOM 보내기**: `ops deploy`는 이미지 이름의 태그를 버전으로 보고, `release load`가 이 PC의 보관소(`ReleaseStore`)에 둔 그 버전의 SBOM(`backend`·`frontend`·`image`는 꼭, `db-image`는 있으면)을 찾습니다. 없으면 이미지를 보내기 전에 멈춥니다. 이미지 다음에 종류마다 `ssh <대상> 'sudo -u kasl -H /opt/kasl/tools/kasl-deploy sbom <사이트> <버전> <종류>' < 파일`로 보내고(`SbomTransfer`), 서버의 `run`이 성공하면 보관소의 `<사이트>/deployments.log`에 시각, 서버 별칭, 대상, 운영 여부, 이미지, id, 버전을 적습니다. `./kasl sbom find`가 운영 서버의 배포 기록으로 운영 중 버전을 압니다.
- **서버 도구 번들의 내보내기**: `:kasl-infra-server`(`infra/kasl-infra-server`, 코드 없음. 원본은 `infra/server/`)가 `kasl-repo-tools`의 번들 명령(`./kasl-repo build server-tools`)을 `JavaExec`로 불러 번들을 만들고 `dev.isaacwell.kasl:kasl-infra-server:<버전>`(`tar.gz`)로 내보냅니다. `./gradlew publishAllPublicationsToLocalRepository`가 `build/repo`에 함께 넣습니다. 번들의 `share/VERSION`은 `KASL_VERSION=<버전>`, `COMMIT=<커밋>` 두 줄입니다.

## 릴리스의 pgaudit DB 이미지

프레임워크의 `./kasl release`는 앱 이미지와 실행 jar만 만듭니다. 이 모듈의 `PgauditDbImage`가 확장점(`ReleaseExtension`)으로 붙어 DB 이미지를 더합니다.

- `build`: 리소스 `dbimage/Containerfile`(기반 이미지는 다이제스트로 고정)로 앱 이미지 다음에 캐시 없이 빌드해 `<사이트>-db-<버전>.tar`로 저장하고 기록 끝에 `DB_IMAGE`, `DB_IMAGE_ID`, `DB_PLATFORM`, `DB_ARCHIVE`, `DB_ARCHIVE_SHA256`과 DB 이미지의 SBOM(`SBOM_DB_IMAGE`·`SBOM_DB_IMAGE_SHA256`, 앱 이미지와 같은 고정 trivy 컨테이너)을 더합니다. `KASL_RELEASE_DB_PLATFORM`은 DB 이미지만 다른 CPU로 만듭니다(검사용). DB 이미지의 기반은 서버 도구 번들의 `images.env`(`infra/server/deploy/images.env`)의 `IMAGE_DB`와 같은 다이제스트여야 합니다(`PgauditDbImageTest`). 사이트에 `deploy/images.env`가 남아 있으면 쓰이지 않는다고 경고합니다.
- `verify`·`scan`: DB 이미지 파일의 체크섬, trivy 컨테이너 검사.
- `load`: DB 이미지의 CPU 종류가 앱과 다르면 검사용 릴리스로 거부하고, 올린 뒤 id가 기록과 같은지 봅니다. 끝에 `./kasl ops deploy` 명령(`--db-image`는 DB를 pgaudit 이미지로 변경할 때만)을 알립니다.

## KASL 저장소에서 고쳐 테스트하기

KASL 저장소의 `./kasl-repo`에는 `ops` 명령이 없습니다: 운영 명령은 사이트의 파일(`deploy/site.conf`, `deploy/servers/`, `application.yaml`)을 읽으므로 생성한 사이트에서 테스트합니다. 단위 테스트(`./gradlew :kasl-infra-tools:test`)와 `./kasl-repo test new-site`(생성한 사이트에서 `ops check site-conf`, `ops add server`, 없는 별칭의 `ops deploy`), `./kasl-repo check deploy`(서버 bash)는 저장소에서 돕니다. 서버에 닿는 것은 이 순서로 봅니다.

1. 테스트용 사이트를 한 번 만듭니다: `build/repo`·`build/npm`을 채우고(`docs/site-guide/new-site.md`) `./kasl-repo new site <폴더> --set …`. 서버 파일은 그 사이트에서 `./kasl ops add server <별칭>`으로 만듭니다.
2. Java 도구(`kasl-infra-tools`)를 고친 뒤: KASL 저장소에서 `./gradlew publishAllPublicationsToLocalRepository`로 `build/repo`에 다시 넣습니다. 사이트의 `./kasl`은 실행할 때마다 `installKaslDev`를 부르고, 폴더 저장소의 jar는 Gradle이 캐시하지 않으므로 같은 버전이라도 새 jar를 설치합니다.
3. 서버 bash(`infra/server/`)를 고친 뒤: KASL 저장소에서 `./kasl-repo build server-tools`로 번들을 만들고, 사이트에서 `./kasl ops install server-tools <별칭> --bundle <KASL 저장소>/build/kasl-infra-server.tar.gz`로 올립니다. 배포는 번들의 `share/VERSION`이 사이트의 `kaslVersion`과 같아야 됩니다.
4. 서버에서 확인할 것은 `infra/server/README.md` "검증용 서버에서 확인할 것"입니다.

## 테스트

```
./gradlew :kasl-infra-tools:test
```

- `InfraCommandsTest`: 진입점이 `ServiceLoader`로 프레임워크 명령 뒤에 이 모듈의 명령을 찾는지, 이름이 겹치지 않는지, 릴리스가 확장을 찾는지, 묶음의 경계(ArchUnit).
- `PgauditDbImageTest`: 프레임워크의 `ReleaseCommand`에 이 확장을 붙여 기록 줄·거부 규칙·알림(가짜 `podman`). DB 이미지의 기반이 템플릿 원본의 `images.env`와 같은 다이제스트인지.
- `ops deploy`·`ops push secrets`·`ops install server-tools`의 테스트는 가짜 `ssh`·`keepassxc-cli`(같은 JVM으로 띄우는 도우미)로 돕니다.

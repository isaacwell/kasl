# 운영 환경 조건

KASL 앱이 운영 환경에서 기대는 조건을 모은 문서입니다. KASL로 만든 사이트를 **권장 인프라 없이** 자체 서버·장비에 올리거나, 권장 인프라의 역할 일부를 자체 구성으로 변경하려는 개발자와 운영 담당자를 위해 작성했습니다.

> **법률 자문이 아닙니다.** 아래의 법령 조항은 KASL의 설계가 따르는 기준을 소개한 것입니다. 어떤 의무의 대상인지, 이 문서의 해석이 맞는지는 운영 주체(개인정보처리자)가 법률 검토를 거쳐 판단합니다. 조문은 2026년 12월 3일까지 확인한 버전을 기준으로 합니다.

## 권장 인프라란

**권장 인프라**는 KASL이 보안상 권장하는 서버 구성의 참고 구현입니다. KASL 저장소 안의 별도 폴더(`infra/`)와 산출물로 두며, 프레임워크(코어와 선택 모듈, 개발 도구)는 권장 인프라에 기대지 않습니다.

역할마다의 구현과 문서, 변경할 수 있는 스위치는 아래 "역할 목록"의 표에 있습니다.

사이트를 만들 때 선택합니다. `gradle.properties`의 `kaslInfra`가 그 값입니다.

| 값 | 뜻 |
| --- | --- |
| `kaslInfra=recommended` | 권장 인프라를 사용합니다. 역할 일부를 자체 구성으로 변경할 수 있습니다(`deploy/site.conf`의 스위치, 아래 "역할 목록") |
| `kaslInfra=none` | 권장 인프라를 사용하지 않습니다. 서버 구성 전체를 직접 갖추고, 이 문서의 조건과 법적 의무를 스스로 지킵니다 |

값을 지정하지 않거나 모르는 값이면 빌드가 실패합니다. 새 사이트 생성기가 질문 `infra`의 답변(기본 `recommended`)으로 항상 지정합니다.

**KASL이 테스트하는 것은 권장 인프라뿐입니다.** 다른 제품이나 구성을 위한 적합성 테스트와 설정 예시는 두지 않습니다. 대신 역할마다 지켜야 할 약속과 변경할 때 유의할 것을 아래 역할 문서에 자세히 설명했습니다.

## 실행 환경

| 항목 | 조건 |
| --- | --- |
| Java | **Java 25** (JRE). 권장 인프라의 앱 이미지는 `eclipse-temurin:25-jre`(다이제스트 고정) 위에 만듭니다 |
| 산출물 | Spring Boot 4.2의 **실행 jar 하나**. 프론트엔드 빌드 산출물(첫 HTML, 스크립트, 프리렌더한 페이지)이 jar 안(`kasl-frontend/`)에 포함되어 있습니다. 운영 환경에서 산출물이 없으면 앱이 시작하지 않습니다 |
| 실행 | `java -jar app.jar [인자]`. 인자는 앱에 그대로 넘어갑니다(`--kasl.mode=migrate`, `--kasl.ops=…`). JVM 옵션은 `JAVA_TOOL_OPTIONS`로 지정합니다(권장 인프라: `-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8`) |
| 컨테이너 이미지 | `./kasl release build`가 만드는 이미지를 권합니다. jar를 root 소유·읽기 전용(`0444`)으로 넣고 `USER 10001:10001`, `EXPOSE 8080`, `ENTRYPOINT ["java", "-jar", "/app/app.jar"]`만 둡니다. 상태 확인 명령에 `bash`를 사용합니다(`curl` 없음) |
| 파일시스템 | **읽기 전용 루트**에서 실행됩니다. 파일을 기록하는 곳은 아래 "폴더와 파일"의 쓰기 폴더와 `/tmp`(업로드 임시 파일과 JVM 임시 파일, 권장 인프라는 128MB의 `noexec` tmpfs)뿐입니다 |
| 사용자·권한 | **루트가 아닌 사용자**(권장 인프라는 숫자 사용자 10001), 모든 capability 제거, `no-new-privileges`. 낮은 포트(1024 미만)를 열지 않습니다 |
| 메모리 | 권장 인프라는 앱 컨테이너에 1GB 상한을 두고 힙을 그 60%로 둡니다. 서버 명령(아래)을 함께 실행하면 384MB(4GB 서버)를 더 사용합니다 |
| 시간 | 앱은 UTC로 기록합니다. 서버 시계는 NTP로 맞춥니다(감사 로그와 접속기록의 시각이 근거가 됩니다) |
| 운영 표시 | `kasl.environment`의 기본값이 `production`입니다. 운영 환경에서는 필요한 설정이 누락되면 앱이 시작하지 않습니다(아래). 개발 PC와 테스트만 `development`로 둡니다 |

### WAS를 지원하지 않는 이유

JEUS, WebLogic, WebSphere 같은 WAS에 war로 올리는 배포는 지원하지 않습니다. 이유는 코드의 구조에 있습니다.

1. **산출물이 실행 jar입니다.** KASL의 Gradle 플러그인은 Spring Boot 실행 jar(`bootJar`)만 만들고 war를 만들지 않습니다. 사이트의 시작점은 `KaslApplication.run`입니다. 이 메소드는 명령줄 인자로 실행 모드를 가릅니다: 앱(웹 서버와 예약 작업), 스키마 변경(`--kasl.mode=migrate`), 그 뒷정리(`migrate-repair`), 서버 명령(`--kasl.ops=…`), 조건 보고(`conditions`). 앱이 아닌 모드는 웹 서버 없이 일을 마치고 **종료 코드로 JVM을 끝냅니다**(`System.exit`). 배포 절차가 이 종료 코드를 확인하고 다음 단계로 갑니다. WAS 안의 웹 애플리케이션은 이렇게 실행할 수 없습니다.
2. **Spring Boot 4.2, Jakarta EE 11, Java 25가 필요합니다.** Spring Boot 4.2는 Spring Framework 7 위에 있고 서블릿 6.1(Jakarta EE 11, 내장 Tomcat 11)을 사용합니다. `javax.*` 패키지를 사용하는 WAS 버전에서는 동작하지 않습니다. KASL은 어떤 WAS 버전에서도 테스트하지 않습니다.
3. **내장 서버에 기대는 기능이 있습니다.**
   - `server.*` 설정을 코어가 기본값으로 설정합니다: 세션 id는 쿠키로만(`server.servlet.session.tracking-modes=cookie`), 기본 오류 화면 끔, 앞단의 `X-Forwarded-*` 헤더를 믿지 않음(`server.forward-headers-strategy=none`). 업로드 한도도 `spring.servlet.multipart.*`(파일 26MB, 요청 27MB)로 겁니다. 이 값들은 내장 서버에만 적용됩니다. WAS에서는 WAS의 설정이 대신하므로 KASL이 보장하던 동작이 사라집니다.
   - 이미지 처리기가 원본을 가지러 오는 **전용 포트**(기본 8081)를 앱이 JDK의 내장 HTTP 서버로 따로 엽니다. 웹 포트(8080)와 다른 네트워크에서만 닿게 하는 구조입니다.
   - 운영 환경의 웹 포트는 **신뢰 프록시에서 직접 온 연결만** 받습니다. 연결의 원격 주소로 가릅니다. WAS 앞의 웹서버 연동 모듈이 원격 주소를 변경하면 이 판정과 방문자 IP 판정(IP 접근 제어, 횟수 제한, 감사 로그)이 깨집니다.
   - 비밀 값을 컨테이너 안의 폴더(`kasl.secrets.dir`, 기본 `/run/kasl/secrets`)에서 파일 하나에 값 하나로 읽습니다. 상태 확인은 컨테이너 안의 루프백에서 `/health`를 호출합니다.
4. **격리 조건을 지키기 어렵습니다.** 앱은 읽기 전용 루트, 루트가 아닌 사용자, capability 없음, 한 컨테이너에 한 사이트를 전제로 합니다. 여러 애플리케이션이 한 JVM과 한 파일시스템을 함께 사용하는 WAS에서는 이 전제를 KASL이 확인할 수 없습니다.

자체 웹서버(WebToB 등)는 WAS가 아니라 **앞단 프록시** 역할로 사용할 수 있습니다. 앱은 그 뒤에서 실행 jar로 실행됩니다([roles/proxy.md](roles/proxy.md)).

## 실행 차례

| 차례 | 하는 일 | 사용하는 DB 계정 |
| --- | --- | --- |
| 1 | DB와 역할 만들기: KASL의 부트스트랩 SQL(`bootstrap.sql`)을 그대로 실행합니다. 사이트를 처음 열 때 한 번. 여러 번 실행해도 결과가 같습니다 | DB 관리자 |
| 2 | **스키마 변경**: `java -jar app.jar --kasl.mode=migrate`. 웹 서버 없이 변경을 적용하고 끝납니다. 성공 0, 실패 1 | `migrator`(비밀번호 `kasl.migrate.password`는 이 단계에만 줍니다) |
| 3 | **앱**: 인자 없이 실행. 앱은 스키마를 변경하지 않습니다 | `app` |
| 4 | 상태 확인: `GET /health`가 200 `{"status":"ok"}`인지 확인합니다. DB가 답하지 않으면 503 `{"status":"down"}`입니다 | — |

- 2와 3을 함께 실행하지 않습니다. 배포는 점검 모드를 켜고 → 기존 앱을 중지하고 → 2 → 3 → 확인 → 점검 모드를 끕니다. 2가 실패하면 3으로 가지 않고 직전 이미지로 앱을 되돌립니다.
- 스키마 변경 파일에 `-- kasl:maintenance-required` 표시가 있으면 `KASL_MIGRATE_ALLOWMAINTENANCE=true`를 지정해야 실행됩니다(점검 모드 안에서만). 스키마 변경을 한 번도 적용하지 않은 DB(새 설치)에는 지정하지 않아도 됩니다. 잠금 대기 5초, 문장 실행 60초, `CONCURRENTLY` 문장 30분이 기본 한도입니다.
- 이전 앱을 실행한 채 스키마를 변경하려면 `KASL_MIGRATE_REQUIRECOMPATIBILITYMARK=true`를 지정합니다(기본 `false`). 아직 적용하지 않은 파일 가운데 첫 줄에 `-- kasl:compatible-with-previous-app: <이유>` 표시가 없는 파일이 있으면 아무것도 적용하지 않고 그 파일 이름을 알리며 실패합니다. 이때는 점검 모드에서 이전 앱을 중지하고 이 설정 없이 다시 실행합니다.
- **서버 명령**(`--kasl.ops=<명령> --reason=…`, 예: 관리자 재설정 링크, 점검 중 확인 링크, IP 허용, 복원 뒤 다시 적용)은 같은 이미지를 앱과 같은 네트워크·비밀 값으로 **일회용 프로세스**로 실행합니다. 웹 서버와 예약 작업을 실행하지 않습니다. 출력은 터미널에만 보내고 로그로 보내지 않습니다(링크가 로그에 남지 않게). 종료 코드는 성공 0, 실패 1, 사용법 오류 2입니다. 실행한 사람·명령·사유를 서버 접속기록에 남기는 것은 실행하는 쪽의 몫입니다([roles/server-access.md](roles/server-access.md)). `regenerate-images`(이미지 사본 다시 만들기)만 이미지 처리기가 **앱이 아니라 이 일회용 프로세스로** 원본을 가지러 오므로 조건이 더 있습니다([roles/imaging.md](roles/imaging.md#사본-다시-만들기regenerate-images)).

## 앱 설정 키

설정은 Spring Boot의 방식으로 읽습니다: 사이트의 `application.yaml`(jar 안), 환경 변수(점은 `_`, 줄표는 제외하고 대문자. 예: `kasl.files.dir` → `KASL_FILES_DIR`), 명령줄 인자, 비밀 값 폴더. 비밀 값은 `kasl.secrets.dir`(기본 `/run/kasl/secrets`)에 **파일 이름이 설정 이름**인 파일로 둡니다(예: `/run/kasl/secrets/spring.datasource.password`). 환경 변수와 명령줄 인자가 비밀 값 폴더보다 앞서고, 비밀 값 폴더가 설정 파일보다 앞섭니다. 앱은 비밀 값을 Spring 설정 값으로만 읽으므로, 폴더 대신 외부 비밀 저장소(Vault, 클라우드 비밀 저장소 등)의 값을 다른 설정 출처로 붙여도 됩니다. 그때의 약속(설정 이름, 시작 전 필수 값 검사, 순서, KASL이 보증하지 않는 것)은 [roles/server-access.md](roles/server-access.md#비밀-값을-외부-저장소로-줄-때)에 있습니다.

`kasl.` 아래에 KASL과 설치한 모듈이 모르는 이름이 있으면 앱이 시작하지 않고 그 이름과 지정된 곳을 알립니다(설정 파일, 명령줄 인자, 비밀 값 폴더). 모듈을 제외하면 그 모듈의 설정과 비밀 값 파일도 함께 삭제합니다. 환경 변수 때문에 시작이 중단되지는 않습니다. 운영 환경에서 `KASL_`로 시작하는 환경 변수 가운데 어느 설정에도 맞지 않는 이름이 있으면, 앱이 시작할 때 그 이름과 가까운 이름을 로그에 WARN으로 남깁니다(값은 남기지 않습니다). 앱이 읽지 않는 이름이라는 뜻이므로 이 문서의 표와 대조해 수정합니다. 사이트가 만든 설정은 `kasl.` 아래에 두지 않고 자기 접두어에 둡니다.

"운영 필수"는 운영 환경(`kasl.environment=production`)에서 값이 없으면 앱이 시작하지 않는다는 뜻입니다.

### 사이트 정보 (사이트의 `application.yaml`)

| 키 | 뜻 | 운영 필수 |
| --- | --- | --- |
| `kasl.site.code` | 사이트 코드. DB 이름과 같아야 합니다. 소문자로 시작하는 소문자·숫자 31자까지이고 밑줄은 사용할 수 없습니다 | ● |
| `kasl.site.base-url` | 사이트 주소(`https://example.org`). 패스키의 origin과 링크의 기준 | ● |
| `kasl.admin.path` | 관리자 주소(사이트마다 다르게) | ● |
| `kasl.media.base-url` | 업로드 파일을 내주는 media 도메인(`https://media.example.org`). **https**이고 본 사이트와 다른 호스트여야 합니다 | ● |
| `kasl.media.browser-max-age` | 방문자의 브라우저가 공개 파일을 보관하는 시간. 기본 `1d`이고 `0s`~`1d`에서 줄이기만 할 수 있습니다. 파일을 삭제하거나 비공개로 변경하면 엣지 캐시는 앱이 바로 지우지만, 이미 본 사람의 브라우저에는 이 시간까지 남습니다. 줄이면 다시 방문한 사람이 같은 파일을 더 자주 받아 전송량이 늘어납니다. `0s`이면 볼 때마다 다시 받습니다 | |
| `kasl.cache-purge.provider` | 캐시를 삭제하는 방법: `cloudflare` 또는 `none`. **운영 환경에서는 명시해야 합니다** | ● |
| `kasl.seo.ai-crawlers-edge-sync` | AI 크롤러 설정을 변경하면 운영자에게 "앞단(CDN·WAF)에도 맞춰 주세요"를 알릴지. 기본 `true`. 앞단에 봇 차단 기능이 없으면 `false` | |
| `kasl.seo.share-image.path`·`kasl.seo.share-image.alt.<언어>` | 메신저와 SNS에 공유한 주소의 미리 보기에 표시될 사이트의 기본 그림과 대체 텍스트. 자기 이미지가 없는 화면에 사용됩니다. 프론트의 `public/`에 PNG나 JPEG를 두고(1200×630 권장) 그 주소를 지정합니다(`public/share.png` → `/share.png`). 대체 텍스트는 활성화한 언어마다 지정합니다. 파일이나 대체 텍스트가 없으면 앱이 시작하지 않습니다 | |
| `kasl.maintenance.notice-lead-time` | 관리자가 입력한 점검 일정의 안내를 시작 몇 시간 전부터 보일지. 기본 `72h`, `0`~`30d` | |
| `kasl.popup-zone.placements` | 사이트 화면에 놓은 팝업존 자리: `TOP`, `LEFT`, `RIGHT`, `CONTENT` 가운데 하나 이상. 기본 `CONTENT`. 화면에 `PopupZone`을 놓은 자리와 같게 지정합니다. 관리자 화면은 여기 지정된 자리만 표시합니다 | |
| `spring.servlet.multipart.max-file-size`·`max-request-size` | 기본 26MB·27MB. 올리면 앞단 프록시의 본문 한도도 함께 올립니다(권장 인프라는 `deploy/site.conf`의 `UPLOAD_MAX_MIB`. `ops check site-conf`가 비교합니다) | |

### 서버 구성에 묶인 값 (환경 변수)

| 키 | 권장 인프라의 값 | 뜻 | 운영 필수 |
| --- | --- | --- | --- |
| `spring.datasource.url` | `jdbc:postgresql://<DB>:5432/<사이트 코드>?currentSchema=site` | DB 주소. 외부 DB는 `sslmode=verify-full` 등을 붙입니다 | ● |
| `spring.datasource.username` | `app` | 앱 계정 | ● |
| `kasl.proxy.trusted-addresses` | 앞단 프록시의 고정 주소(예: `192.0.2.10`) | 이 주소(또는 대역)에서 온 연결만 웹 포트가 받습니다 | ● |
| `kasl.proxy.client-ip-header` | `CF-Connecting-IP`(기본) | 방문자 IP를 담은 헤더 이름. 신뢰 프록시에서 온 연결에서만 읽습니다 | |
| `kasl.files.dir` | `/data/uploads` | 업로드 파일 폴더(쓰기) | ● |
| `kasl.replay.dir` | `/data/replay` | 복원 뒤 다시 적용할 기록(쓰기) | ● |
| `kasl.replay.keep-days` (`KASL_REPLAY_KEEPDAYS`) | 두지 않습니다(기본 60). 외부 PostgreSQL이면 `kasl-render`가 `DB_BACKUP_KEEP_DAYS`와 60 가운데 큰 값을 설정합니다 | 다시 적용 기록을 서버에 두는 날수(60~3650). DB를 되돌릴 수 있는 기간보다 짧으면 그때 삭제한 개인정보가 복원 뒤에 되살아납니다. 권장 인프라를 사용하지 않는데 DB 백업이 60일보다 오래 남으면 직접 지정합니다 | |
| `kasl.audit.export-dir` | `/data/export/audit` | 감사 로그 봉인 단위 내보내기(쓰기) | ● |
| `kasl.status.dir` | `/data/status` | 서버 작업 결과 파일(읽기) | ● |
| `kasl.status.external-roles` | `site.conf`에서 `external`인 역할(예: `backup,audit-upload`). `kasl-render`가 설정합니다 | 이 역할의 결과 파일이 없어도 "결과 없음"으로 알리지 않습니다 | |
| `kasl.maintenance.marker` | `/data/maint/on` | 점검 모드 표시 파일(읽기) | ● |
| `kasl.access.kr-ip-ranges-file` | `/data/site-data/kr-ip-ranges` | 국내 IP 대역 목록(읽기). 경로는 필수, 파일은 첫 갱신 전이면 없어도 됩니다 | ● |
| `kasl.files.clamd.socket` (또는 `host`·`port`) | `/run/clamav/clamd.ctl` | 기본 업로드 검사기의 `clamd` 주소 | ●(기본 검사기를 사용할 때) |
| `kasl.files.clamd.stream-max-length` | `30MB` | `clamd`의 `StreamMaxLength`와 같은 값. 업로드 한도보다 작으면 시작하지 않습니다 | |
| `kasl.imaging.base-url` | `http://<imaging>:8080` | 기본 이미지 처리기(imgproxy)의 주소 | ●(기본 처리기를 사용할 때) |
| `kasl.imaging.source-base-url`, `kasl.imaging.source-port` | `http://<앱>:8081`, `8081` | 이미지 처리기가 원본을 가지러 올 앱의 주소와 포트. 서버 명령 `regenerate-images`에는 그 명령의 컨테이너에 닿는 주소를 따로 줍니다([roles/imaging.md](roles/imaging.md#사본-다시-만들기regenerate-images)) | ●(기본 처리기를 사용할 때) |
| `kasl.cache-purge.cloudflare.zone-id` | media 도메인의 zone id | `provider=cloudflare`일 때 | ● |
| `spring.mail.host`, `spring.mail.port` 등 | SES의 SMTP 주소, 587, STARTTLS 필수 | 메일 서버. 없으면 앱이 시작하지 않습니다(개발 환경도 같습니다) | ● |
| `kasl.ops-alert.recipients` | 운영자 주소(쉼표로 나눔) | 운영 알림 메일을 받는 사람 | |
| `kasl.retention.access-log-request-file` (`KASL_RETENTION_ACCESSLOGREQUESTFILE`) | `/data/log-preserve/access-log.json`(배포 유닛이 `PROXY=recommended`일 때만 설정합니다) | 방문자 접속 로그 보전 요청 파일(쓰기). 정하면 법적 보류 화면에 "접속 로그" 종류가 생기고 앱이 살아 있는 보전을 이 파일에 기록합니다. 비우면 그 종류를 받지 않고, 등록 화면이 접속 로그를 남기는 곳에 보전을 요청하라고 안내합니다(개발, 자체 프록시) | |
| `kasl.security.lost-master-key-ids` (`KASL_SECURITY_LOSTMASTERKEYIDS`) | (평소에는 두지 않습니다) | 다시 찾을 수 없는 예전 마스터 키의 지문(쉼표로 나눔). 지정한 키로 암호화한 값은 열 수 없는 채로 두고 앱을 시작합니다 | |
| `kasl.member.abandoned-pepper-ids` (`KASL_MEMBER_ABANDONEDPEPPERIDS`) | (평소에는 두지 않습니다) | (회원 모듈) 남은 회원이 있어도 더 두지 않기로 한 예전 페퍼의 지문(쉼표로 나눔). 남은 회원은 비밀번호를 재설정해야 로그인합니다 | |
| `kasl.instance-id` | `<사이트>-app` | 앱 인스턴스 이름(다시 적용 기록 파일 이름에 들어갑니다) | |

### 비밀 값 (비밀 값 폴더)

| 키 | 뜻 | 운영 필수 |
| --- | --- | --- |
| `spring.datasource.password` | `app` 비밀번호 | ● |
| `kasl.migrate.password` | `migrator` 비밀번호. **스키마 변경 단계에만** 줍니다. 앱에는 주지 않습니다 | (migrate에서) |
| `kasl.security.master-key` | 마스터 키, 32자 이상. 암호화해 두는 값의 키가 모두 여기서 파생됩니다. 잃으면 그 값을 되돌릴 수 없습니다 | ● |
| `kasl.security.previous-master-keys.<라벨>` | 변경하기 전의 마스터 키(라벨은 소문자와 숫자). 앱이 그 키로 암호화한 값을 지금 키로 다시 암호화하고, 끝나면 삭제해도 된다고 운영 알림으로 알립니다. 그 키로 암호화한 값이 남아 있는데 없으면 운영 환경에서 앱이 시작하지 않습니다 | (변경한 뒤) |
| `kasl.security.rate-limit.callers.<이름>.secret` | 공개 API의 횟수를 따로 집계하는 서버 호출자의 비밀 값, 32자 이상([다른 서버에서 공개 API 호출하기](../recipes/public-api-clients.md)) | ●(호출자를 등록한 사이트) |
| `kasl.security.rate-limit.callers.<이름>.previous-secret` | 교체하는 동안 함께 허용할 이전 값 | (교체하는 동안) |
| `kasl.inbound.callers.<이름>.secret` | 사이트를 호출하는 외부 서버를 확인하는 비밀 값, 32자 이상(업체가 발급한 값이면 16자 이상)([외부 서버가 보내는 요청 받기](../recipes/inbound-calls.md)) | ●(비밀 값으로 확인하는 호출자가 있는 사이트) |
| `kasl.inbound.callers.<이름>.previous-secret` | 교체하는 동안 함께 허용할 이전 값 | (교체하는 동안) |
| `kasl.media.signing-key` | 비공개 파일의 서명된 임시 주소 키, 32자 이상 | ● |
| `kasl.cache-purge.cloudflare.api-token` | 캐시 퍼지 권한만 가진 토큰(`provider=cloudflare`일 때) | ● |
| `spring.mail.username`, `spring.mail.password` | SMTP 자격 증명(발송 권한만) | ● |
| `kasl.member.password-pepper` | (회원 모듈) 비밀번호 페퍼, 32자 이상 | ●(회원 모듈) |
| `kasl.member.previous-peppers.<라벨>` | (회원 모듈) 변경하기 전의 페퍼(라벨은 소문자와 숫자). 회원이 로그인할 때마다 지금 페퍼로 변경됩니다. 그 페퍼로 저장한 비밀번호가 남아 있는데 없으면 운영 환경에서 앱이 시작하지 않습니다 | (변경한 뒤) |
| `kasl.member.identity.di-hmac-key` | (회원 모듈) 본인인증 결과(DI)의 HMAC 키, 32자 이상. **변경하지 않습니다**: 변경하거나 잃으면 같은 사람의 중복 가입을 방지하지 못하고 보호자 동의를 대조할 수 없습니다 | ●(본인인증 업체를 연동한 사이트) |
| `kasl.ai.<공급자>.api-key.<쓰임>` | (AI 모듈) 공급자 API 키 | (AI 모듈) |

이 키들은 비밀 값 폴더 대신 외부 비밀 저장소에서 같은 이름으로 줄 수 있습니다([roles/server-access.md](roles/server-access.md#비밀-값을-외부-저장소로-줄-때)).

### 운영 환경에서 끌 수 없는 것

`kasl.security.secure-cookies`(쿠키의 `Secure`와 `__Host-` 접두어), `kasl.security.rate-limit.enabled`(횟수 제한), 엄격한 CSP(`kasl.security.csp.mode=strict`). 사이트가 비활성화하려고 하면 앱이 시작하지 않습니다.

### 바꿀 수 있는 구현

업로드 검사기(`MalwareScanner`)와 이미지 처리기(`ImageProcessor`)는 인터페이스입니다. 사이트가 같은 타입의 빈을 하나 등록하면 기본 구현(`clamd`, imgproxy) 대신 그것을 사용합니다. 운영 환경에서 앱이 거부하는 것은 **테스트 전용 구현**(구현이 스스로 테스트 전용이라고 밝힌 것)뿐입니다. 지켜야 할 약속은 각 인터페이스의 javadoc과 [roles/malware-scan.md](roles/malware-scan.md), [roles/imaging.md](roles/imaging.md)에 있습니다. 캐시 퍼지(`CachePurger`)와 메일 발송(`MailSender`)도 빈으로 변경할 수 있습니다. 변경할 수 있는 빈의 전체 목록은 [overrides.md](../recipes/overrides.md)입니다.

## 폴더와 파일

권장 인프라는 서버의 `/srv/<사이트>/`를 아래처럼 컨테이너에 붙입니다. 다른 구성도 **앱에서 본 쓰기·읽기 구분**을 지킵니다.

| 서버 폴더 | 앱 안의 경로 | 앱 | 누가 기록하나 | 보관 |
| --- | --- | --- | --- | --- |
| `uploads/` | `/data/uploads` | 읽기·쓰기 | 앱 | 백업 대상 |
| `replay/` | `/data/replay` | 읽기·쓰기 | 앱(쓰기 실패면 트랜잭션을 되돌립니다) | 백업 제외, 1시간마다 서버 밖으로, 서버에 60일(외부 DB의 백업이 더 오래 남으면 그 날수, `kasl.replay.keep-days`) |
| `export/audit/` | `/data/export/audit` | 읽기·쓰기 | 앱(봉인 단위 `audit-<순번>-<봉인 값 앞 16자>.jsonl`과 `….manifest.json`) | 서버 밖 3년 잠금 보관 뒤 삭제 |
| `status/` | `/data/status` | **읽기 전용** | 서버 작업 | 다시 만들어지는 값 |
| `data/` | `/data/site-data` | **읽기 전용** | 국내 IP 목록 갱신 | — |
| `site-cache/<이름>/` | `/data/site-cache/<이름>` | 읽기·쓰기(실행 불가) | 앱(사이트 기능). `site.conf`의 `SITE_CACHE_VOLUMES`에 지정한 이름만 연결합니다([app-runtime.md](roles/app-runtime.md#사이트의-산출물-폴더)) | **백업 제외, 복원 안 함**. KASL이 삭제하지 않습니다 |
| `maint/` | `/data/maint` | **읽기 전용** | 점검 모드 도구(`maint on`/`off`) | — |
| `export/host/` | (앱에 붙이지 않음) | — | 호스트 작업(서버 접속기록, 검사 요약) | 서버에 60일(올린 것이 확인된 파일만 삭제합니다), 서버 밖 3년 뒤 삭제 |
| `logs/access/` | (앱에 붙이지 않음) | — | 앞단 프록시(방문자 접속 로그) | **3개월 뒤 삭제, 백업 제외** |
| `log-preserve/requests/` | `/data/log-preserve` | 읽기·쓰기 | 앱(살아 있는 접속 로그 보전의 목록 `access-log.json`). `PROXY=recommended`일 때만 앱에 붙입니다 | 백업 제외 |
| `log-preserve/access/` | (앱에 붙이지 않음) | — | 서버 작업(`kasl-log-preserve`: 보전요청의 기간·IP에 맞는 줄을 93일 파기 밖으로 옮긴 사본) | 보전이 해제·만료되면 삭제, 백업 제외. 복원으로 보류를 잃은 사본은 `unlinked-…` 폴더로 옮겨 원래 만료일까지 둡니다 |
| `backup/` | (앱에 붙이지 않음) | — | 백업 작업 | 매일 덤프는 서버에 3일, 배포 직전 덤프 3개 |
| `db/` | (앱에 붙이지 않음) | — | DB | — |

- 운영 환경에서 쓰기 폴더와 `status/`가 없으면 앱이 시작하지 않습니다. 앱은 없는 폴더를 만들지 않습니다(마운트가 누락된 채 사라지는 디스크에 저장하지 않게).
- 앱 컨테이너가 서버 파일의 주인(권장 인프라는 `kasl` 사용자)과 같은 숫자 사용자로 파일을 쓰게 합니다. 권장 인프라는 사용자 네임스페이스로 컨테이너의 10001을 호스트의 `kasl`에 맞춥니다.
- 기본 업로드 검사기를 사용하면 `clamd`의 소켓 폴더(`/run/clamav`)를 읽기 전용으로 붙이고, 앱 사용자가 소켓에 쓸 수 있게 합니다.

## 포트, 헤더, 경로

### 앱이 듣는 포트

| 포트 | 쓰임 | 닿아야 하는 쪽 |
| --- | --- | --- |
| 8080 | 웹(본 사이트와 media 도메인을 함께 받습니다) | 앞단 프록시만. 운영 환경에서는 `kasl.proxy.trusted-addresses`가 아닌 출발지의 연결을 본문 없이 **403**으로 거부합니다. 예외는 앱 안의 루프백에서 호출한 `/health` 하나입니다 |
| 8081 (`kasl.imaging.source-port`) | 이미지 처리기의 원본 전용. 한 번 사용하면 사라지는 32바이트 토큰의 주소만 답하고 나머지는 404 | 이미지 처리기만 |

### 앞단 프록시와 주고받는 헤더

| 헤더 | 방향 | 약속 |
| --- | --- | --- |
| 방문자 IP(`kasl.proxy.client-ip-header`, 기본 `CF-Connecting-IP`) | 프록시 → 앱 | 프록시가 **실제 방문자의 IP 하나**를 기록합니다. 방문자가 보낸 같은 이름의 헤더는 삭제하거나 덮어씁니다. 같은 헤더가 둘이거나 IP가 아니면 앱이 버리고 연결 주소를 사용합니다. `X-Forwarded-For`는 읽지 않습니다 |
| `X-Kasl-State: maintenance` / `down` | 앱·프록시 → 밖 | 점검과 장애의 503을 가릅니다. 앱은 점검 중 확인 쿠키를 거절할 때 `maintenance`를 붙입니다 |
| `Retry-After` | 앱·프록시 → 밖 | 점검·장애 503에 붙입니다(권장 인프라 600초) |
| `Cache-Control` | 앱 → 밖 | 앱이 정한 값을 변경하지 않습니다: 서명된 임시 주소와 비공개 파일은 `private, no-store`, 점검 중 확인 쿠키로 받은 응답도 `private, no-store`, `/health`는 `no-store` |
| 보안 헤더(CSP, HSTS 등) | 앱 → 밖 | 앱이 붙입니다. 프록시는 자기가 만든 응답(점검·장애 안내)에만 붙입니다 |

### 앞단이 알아야 할 경로와 쿠키

| 경로·쿠키 | 왜 |
| --- | --- |
| `/api/admin/files/*`, `/api/member/uploads/*`, `/api/admin/legal-requests/with-files`, `/api/admin/legal-requests/*/files` | 파일을 업로드하는 API. 본문 한도를 앱의 요청 한도(기본 27MiB) 이상으로 둡니다. 그 밖은 2MB(권장 인프라. 업로드 경로의 한도는 `site.conf`의 `UPLOAD_MAX_MIB`). 권장 인프라에는 이 경로를 추가하는 설정이 없으므로 사이트 기능은 코어의 업로드 API로 파일을 받습니다 |
| `/maintenance-preview`, `/api/public/maintenance-preview` | 점검 중 확인 링크의 화면과 API. 점검 중에도 앱으로 넘깁니다 |
| 쿠키 `__Host-KASL-PREVIEW` | 점검 중 확인 쿠키. 있으면 점검 중에도 앱으로 넘깁니다(서명은 앱이 확인합니다) |
| `/health` | 상태 확인. 로그인 없이 호출하고 캐시하지 않습니다 |

## 바깥 서비스

앱이 밖으로 나가는 연결입니다. 권장 인프라에서는 앱이 인터넷 없는 `outbound` 네트워크에 붙고, 아웃바운드 프록시(`<사이트>-outbound`, HAProxy)가 허용한 이름(443)과 고정 포트 목적지로만 연결합니다. 표에 없는 바깥 API(소셜 로그인, 본인인증 등)를 호출하는 사이트는 `site.conf`의 `OUTBOUND_EXTRA`에 이름을 추가합니다. 자체 방화벽을 사용하는 서버도 아래 목적지만 열면 됩니다.

고정 포트 목적지(SMTP, 외부 DB)에 연결할 주소만 변경하는 프레임워크 설정이 `kasl.outbound.connect-to`입니다(`원래호스트:원래포트:연결호스트:연결포트`, curl `--connect-to`와 같은 형식). 이름 확인과 TLS 인증서 확인은 원래 이름으로 합니다. 권장 인프라는 `kasl-render`가 채우고, 내부망의 포트 전달 장비를 거칠 때도 같은 설정을 사용합니다.

| 연결 | 언제 | 권장 인프라 |
| --- | --- | --- |
| DB(PostgreSQL 18) | 항상 | 같은 서버의 컨테이너 또는 자체 DB(TLS) |
| SMTP | 관리자 초대, 보안 알림, 운영 알림, (회원 모듈) 회원 메일 | AWS SES(서울 리전), 587, STARTTLS 필수 |
| 캐시 퍼지 API | 파일을 삭제하거나 비공개로 변경할 때 | Cloudflare API(`api.cloudflare.com`) |
| AI 공급자 API | (AI 모듈을 활성화한 사이트만) | Anthropic 또는 OpenAI |
| 이미지 처리기 | 이미지를 업로드할 때 | imgproxy(인터넷 없는 네트워크) |
| 업로드 검사기 | 파일을 업로드할 때 | 호스트 `clamd`(유닉스 소켓) |

앱에는 백업 저장소와 감사 버킷의 자격 증명을 주지 않습니다. 서버 밖으로 올리는 것은 서버 작업이 합니다.

## 서버 작업 결과 파일

서버 작업은 결과를 `status/<작업>.json`에 남기고 앱은 그 폴더를 읽기만 합니다. 형식은 JSON 스키마 파일 [`host-job-status.schema.json`](../../backend/kasl-core/src/main/resources/kasl/schema/host-job-status.schema.json)입니다(앱의 jar에도 포함되어 있습니다).

| 항목 | 약속 |
| --- | --- |
| 파일 | 작업마다 하나. 임시 파일에 기록한 뒤 이름을 변경해 통째로 교체합니다 |
| 필드 | `schema`(항상 1), `job`(파일 이름과 같음, `^[a-z][a-z0-9-]{0,63}$`), `started_at`, `finished_at`(`running`이 아니면 필수), `result`(`running`·`ok`·`failed`·`rejected`), `message`(500자 이하), `next_expected_by`, `details`. 정의에 없는 필드는 받지 않습니다 |
| 시각 | RFC 3339 |
| 지연 | 앱은 작업 주기를 모릅니다. `next_expected_by`가 지났는지만 확인합니다. "26시간 넘게 성공하지 않음" 같은 기준은 작업이 이 값으로 알립니다 |
| 포함하지 않는 것 | 개인정보, 파일 내용, 비밀 값 |

앱이 읽는 결과 파일과 그것으로 하는 알림은 다음과 같습니다(코드 기준).

| 파일 | 앱이 하는 일 | 운영 알림 메일 | 관리자 점검 알림 |
| --- | --- | --- | --- |
| `malware-scan.json` | 매일 전체 검사. `details.detections`의 `[{ "path": "uploads/…", "signature": "…" }]` 중 `uploads/` 아래 경로의 파일을 몇 분마다 찾아 **격리**(비공개 고정, 캐시 퍼지, 감사 로그, 운영 알림)합니다 | 탐지된 업로드 파일을 격리할 때 | 탐지, 검사가 늦음(`next_expected_by`가 지남) |
| `signature-update.json` | 백신 엔진 업데이트 | 없음 | 백신 엔진 업데이트가 늦음 |
| `kr-ip-ranges.json` | 국내 IP 목록 갱신 | `rejected`, 60일 넘게 이어진 `failed` | 목록을 사용할 수 없거나 갱신이 늦음 |
| `backup.json` | 백업(안전성 확보조치 기준 제11조) | `failed`·`rejected`, 지연, 읽을 수 없음, 26시간 넘게 없음(변경한 역할은 제외). 처음 한 번, 풀리지 않으면 하루 한 번, 풀리면 한 번 | 서버 작업 문제(지금 있는 문제) |
| `audit-upload.json` | 감사 반출(제8조) | `backup`과 같은 규칙 | `backup`과 같은 규칙 |
| `access-log-export.json` | 서버 접속기록 내보내기(제8조) | `backup`과 같은 규칙 | `backup`과 같은 규칙 |
| `log-preserve.json` | 접속 로그 보전(앞단 프록시가 Caddy일 때). 요청 파일(`kasl.retention.access-log-request-file`)을 설정한 앱만 확인합니다 | `backup`과 같은 규칙(지연 기준 3시간) | `backup`과 같은 규칙 |
| `clamd-recover.json` | `clamd` 읽기 실패 자동 복구. 없는 것이 정상 | 복구됨, 복구 실패(결과마다 한 번) | 26시간 안의 복구 실패 |

읽을 수 없거나 형식에 맞지 않는 파일은 "읽을 수 없음"으로 알립니다. 권장 인프라는 이 밖에 `disk`, `malware-scan-images`를 기록합니다. 앱은 이것들을 읽지 않습니다: 서버 점검 도구(`server-check`)가 보고, 감사 반출이 서버 밖으로 올립니다. 디스크 80%·95%는 앱을 거치지 않고 호스트 점검 작업이 메일로 알립니다.

**역할을 자체 구성으로 변경했을 때**: `BACKUP=external`이나 `AUDIT_UPLOAD=external`이면 `backup.json`·`audit-upload.json`이 없는 것이 정상입니다. 권장 인프라의 `kasl-render`가 앱 유닛에 `KASL_STATUS_EXTERNALROLES`(설정 `kasl.status.external-roles`)로 변경한 역할을 넣고, 앱은 그 역할의 파일이 없어도 알리지 않습니다. 권장 인프라 없이 앱을 실행하면 이 설정을 직접 지정합니다. 자체 도구가 이 파일을 만들면 같은 규칙으로 알립니다. 권장 인프라에서 변경할 때 남은 옛 파일은 삭제합니다(남기면 시각이 지나 "지연"으로 알립니다). 서버 접속기록 내보내기는 역할 스위치가 없어 항상 알립니다. **운영자 정기 작업**(매월 서버 접속기록 점검 `server-access-review.json`, 매년 복원 연습 `restore-drill.json`)은 운영자가 작업한 뒤 같은 형식으로 기록하는 파일입니다(권장 인프라는 `kasl-status record`). 앱은 최고관리자 대시보드에 마지막 실시일을 보이고, 처음 없음을 본 때부터 한 주기(1개월, 1년)가 지나도록 없거나 `next_expected_by`가 지나면 점검 알림을 표시합니다(메일은 없습니다). 복원 연습은 `backup`이 자체 구성이면 없는 것이 정상이고, 서버 접속기록 점검은 역할 스위치가 없어 자체 도구가 기록해야 알림이 사라집니다.

## 역할 목록

역할마다 같은 머리글로 구성했습니다: 역할과 권장 구현 / 지켜야 할 약속 / KASL이 보증하지 않는 것 / 대신 갖출 법적 의무 / 사람이 확인하는 법. "권장 인프라에서 바꾸는 법"과 "되돌리기"는 그 역할에 따로 설명할 것이 있을 때 둡니다. DB는 [외부 PostgreSQL](../site-guide/external-postgresql.md) 한 문서에 모았습니다.

| 역할 | 권장 인프라의 구현 | 문서 | 권장 인프라의 스위치(`deploy/site.conf`) |
| --- | --- | --- | --- |
| 외부 진입 | Cloudflare(TLS, 캐시, WAF 규칙) + Cloudflare Tunnel(cloudflared) | [roles/edge.md](roles/edge.md) | `EDGE=recommended\|external\|direct`(`direct`: 앞단 장비 없이 앞단 프록시가 인터넷에서 바로 받습니다. 앞단 보호 없음) |
| 앞단 프록시 | Caddy | [roles/proxy.md](roles/proxy.md) | `PROXY=recommended\|external`(`EDGE=external`일 때만, 실제 서버 확인 전) |
| 앱 실행 | Ubuntu 26.04 LTS의 루트 없는 Podman + Quadlet(systemd) | [roles/app-runtime.md](roles/app-runtime.md) | 없음 |
| DB | PostgreSQL 18 컨테이너 + pgaudit | [외부 PostgreSQL](../site-guide/external-postgresql.md) | `DB_MODE=container\|external`, `DB_DUMP=kasl\|dba`, `DB_ROLE_PREFIX`(역할 이름의 접두어) |
| 이미지 처리 | imgproxy 컨테이너(인터넷 없는 네트워크) | [roles/imaging.md](roles/imaging.md) | 없음(사이트의 `ImageProcessor` 빈으로 변경합니다) |
| 업로드 검사·서버 백신 | 호스트에 설치한 ClamAV(`clamd`, `freshclam`) | [roles/malware-scan.md](roles/malware-scan.md) | `MALWARE_SCAN=recommended\|external` |
| 백업·복원 | `pg_dump` + restic → Cloudflare R2(버킷 잠금) | [roles/backup.md](roles/backup.md) | `BACKUP=recommended\|external` |
| 감사 반출 | rclone → R2 감사 버킷(3년 잠금 뒤 삭제, 다시 적용 기록은 60일) | [roles/audit-upload.md](roles/audit-upload.md) | `AUDIT_UPLOAD=recommended\|external` |
| 국내 IP 목록 | APNIC 할당 통계를 주 1회 받는 서버 작업 | [roles/kr-ip.md](roles/kr-ip.md) | `KR_IP=recommended\|external` |
| 메일 | AWS SES(SMTP) | [roles/mail.md](roles/mail.md) | 없음. SMTP 주소만 변경하는 것은 설정 값으로 허용(`app.env`·`server.conf`) |
| 서버 접속·접속기록·비밀 값 | WireGuard + SSH(보안 키, 또는 일반 키와 OTP), 접속기록 내보내기, Podman secret | [roles/server-access.md](roles/server-access.md) | 없음 |
| 점검 모드 | 서버의 `maint` 도구와 표시 파일 | [roles/maintenance.md](roles/maintenance.md) | 없음 |
| 모니터링 | 앱의 운영 알림, 호스트 알림(서버 밖 상태 확인은 사이트가 따로 설정) | [roles/monitoring.md](roles/monitoring.md) | 없음 |
| OS 갱신 | Ubuntu 26.04 LTS의 자동 보안 갱신 | [roles/os-updates.md](roles/os-updates.md) | 없음 |

스위치가 없는 역할은 부분 교체를 두지 않습니다: 변경하려면 권장 인프라 전체를 사용하지 않습니다(`kaslInfra=none`). 서버 설정, 서버 작업, 배포 도구에 얽혀 있어 한 부분만 변경하면 빠지는 곳이 생기기 때문입니다. 자체 방식에서 권장 인프라로 되돌릴 때는 `kaslInfra=recommended`로 되돌리고 서버를 권장 인프라로 새로 준비합니다(운영자 설명서 [서버 준비](../manual/operator/02-server-setup.md)). 그때 역할마다 더 확인할 것은 역할 문서에 기재했습니다.

### 스위치를 바꾸는 법

차례(값 변경하기 → `./kasl ops check site-conf` → `server.conf`와 서버 파일 → `./kasl ops install server-tools <별칭>` → `kasl-install-site` → `server-check`)는 운영자 설명서 [역할 변경하기](../manual/operator/10-roles.md)에 있습니다. 역할마다 달라지는 것(만들지 않는 유닛, `server-setup`에 넘어가는 인자, 서버가 지키는 것)은 각 역할 문서의 "권장 인프라에서 바꾸는 법"에 있습니다.

서버마다 다른 주소는 서버의 `server.conf`에 입력합니다. 자체 장비의 주소(`EDGE_*`·`PROXY_*`)는 운영자 PC의 서버 파일(`deploy/servers/<별칭>.conf`의 `EDGE_LISTEN`·`EDGE_TRUSTED`)에도 같은 값을 입력합니다: 서버 방화벽은 서버 파일의 값으로 엽니다.

| 역할 | `server.conf` |
| --- | --- |
| `EDGE=external`(`PROXY=recommended`) | `EDGE_LISTEN=<이 서버의 주소>:<포트>`: 앞단 프록시(Caddy)가 자체 장비의 요청을 받는 곳. `EDGE_TRUSTED=<자체 장비의 주소나 대역>`(필수): 그 밖의 출발지는 서버의 nftables와 앞단 프록시가 차단합니다([roles/edge.md](roles/edge.md)) |
| `PROXY=external` | `PROXY_LISTEN=<이 서버의 주소>:<포트>`: 게이트 컨테이너가 자체 프록시의 요청을 받는 곳. `PROXY_TRUSTED=<자체 프록시의 주소나 대역>`(필수): 그 밖의 출발지는 서버의 nftables와 게이트 컨테이너가 차단합니다([roles/proxy.md](roles/proxy.md)) |
| `MALWARE_SCAN=external` | (자체 `clamd`를 사용할 때) `CLAMD_HOST`, `CLAMD_PORT`(기본 3310). 지정하지 않으면 사이트의 `MalwareScanner` 빈이 검사합니다 |

앱 설정이 함께 변경되는 곳: `EDGE=external`이면 앱 유닛이 방문자 IP 헤더(`kasl.proxy.client-ip-header`)를 `EDGE_CLIENT_IP_HEADER`로 지정하고, 캐시 퍼지 방식(`kasl.cache-purge.provider`)은 **사이트의 `application.yaml`이 정합니다**(지정하지 않으면 운영 환경의 앱이 시작하지 않습니다). `PROXY=external`이어도 신뢰 프록시(`kasl.proxy.trusted-addresses`)는 그대로입니다(자체 프록시의 요청을 받아 넘기는 게이트 컨테이너가 Caddy의 고정 주소를 사용합니다. `PROXY_TRUSTED`는 게이트가 확인합니다). `MALWARE_SCAN=external`이면 `clamd` 소켓 대신 `kasl.files.clamd.host`·`port` 또는 사이트의 빈입니다.

> **`PROXY=external`은 확인 전입니다.** 유닛과 검사는 갖췄지만 실제 서버에서 실행해 보지 않았습니다. 개발 환경에서 본 범위와 게이트 컨테이너를 두는 이유는 [roles/proxy.md](roles/proxy.md)에 있습니다.

## 권장 인프라 없이 배포할 때의 법적 의무

`kaslInfra=none`이거나 역할을 `external`로 변경하면, 권장 인프라가 하던 일의 의무가 운영 주체에게 넘어옵니다. 아래는 KASL 앱이 하는 일과 **운영 주체가 대신 갖출 일**을 조항별로 나눈 것입니다. 앱 안에서 하는 일(관리자 화면의 접속기록 3년 보관과 봉인, 권한별 메뉴, 패스키, 횟수 제한, 업로드 거부와 격리, 처리방침·내부 관리계획 초안)은 배포 방식과 무관하게 그대로입니다.

### 개인정보의 안전성 확보조치 기준 (개인정보보호위원회 고시 제2026-9호)

| 조항 | 의무 | 권장 인프라가 하던 일 | 운영 주체가 대신 갖출 일 | 역할 |
| --- | --- | --- | --- | --- |
| 제4조 ① | 내부 관리계획 수립·시행 | 초안에 권장 인프라의 조치(서버 접근통제, 백업, 백신)가 기재됩니다 | 초안의 서버 쪽 문장을 실제 구성에 맞게 수정합니다 | 전체 |
| 제5조 ③ | 권한 부여·변경·말소 내역 3년 이상 보관 | 앱 계정은 앱이 남깁니다. 서버 계정은 서버 하나·운영자 계정 하나 | 서버·DB·백업 저장소·CDN 계정의 권한 내역을 3년 이상 남깁니다 | server-access, db |
| 제6조 ① 1호 | 침입차단(IP 등으로 접속 권한 제한) | 서버에 들어오는 포트는 WireGuard 하나, 웹은 Cloudflare 터널로만 | 서버 방화벽, 관리 접속의 출발지 제한, 웹 앞단의 차단 기능 | edge, server-access |
| 제6조 ① 2호 | 침입탐지(접속 IP 분석) | 앱의 이상 징후 탐지 + 앞단 WAF 규칙 | 앞단·서버의 탐지와 그 기록의 점검 | edge |
| 제6조 ② | 외부에서 접속하는 권한자에게 안전한 인증수단 | 운영자 서버 접속은 WireGuard 안에서 SSH로, 보안 키 또는 일반 키와 OTP를 요구 | 서버·DB 관리 접속에 인증서·보안토큰·OTP 수준의 인증 | server-access |
| 제7조 ④ | 인터넷 구간 송수신 암호화 | Cloudflare HTTPS, 서버에 공개 포트 없음 | 방문자 구간 TLS. 앞단과 앱 서버가 다른 기기면 그 구간도 암호화를 권합니다. DB 구간은 TLS(앱이 `sslmode=disable`을 받지 않습니다) | edge, proxy, db |
| 제7조 ⑤ | 보조저장매체 등에 저장할 때 암호화 | 백업은 restic으로 암호화한 뒤 전송 | 백업 사본의 암호화 | backup |
| 제7조 ⑥ | 암호 키 관리 절차 (규모 기준) | 비밀 값을 서버 밖 보관소에 두고 Podman secret으로만 등록합니다 | 비밀 값의 생성·보관·교체 절차. 비밀 값을 자체 외부 비밀 저장소에서 줄 수 있습니다(약속은 server-access "비밀 값을 외부 저장소로 줄 때") | server-access |
| 제8조 ① | 접속기록 보관 (1년 이상, 5만 명 이상·고유식별정보·민감정보는 2년 이상) | 관리자 화면 접속은 앱이 3년. 운영자의 SSH·sudo·컨테이너 진입·서버 명령, DB 직접 접속(pgaudit)을 날마다 모아 3년 | 서버·DB에 직접 접속한 사람의 기록을 같은 기간 남깁니다 | server-access, db |
| 제8조 ② | 접속기록 점검 | 앱의 월 1회 점검 알림과 화면 | 서버·DB 접속기록도 점검 주기에 포함합니다 | server-access |
| 제8조 ③ | 접속기록의 위·변조·도난·분실 방지 | 앱 계정은 감사 테이블에 INSERT·SELECT만, 매일 봉인, 봉인 단위를 삭제할 수 없는 저장소(3년 잠금)로 반출 | 봉인 단위 파일과 서버 접속기록을 삭제할 수 없는 저장소에 3년 이상 두고 기간이 지나면 삭제합니다 | audit-upload |
| 제9조 | 보안 프로그램 설치·운영, 일 1회 이상 업데이트 | 서버에 ClamAV(서명 4시간마다), 업로드는 저장 전 검사, 매일 서버 전체 검사 | 서버 백신, 업로드 검사기, 업데이트 기록 | malware-scan, os-updates |
| 제10조 | 물리적 안전조치 | 클라우드 시설(위탁) | 자체 전산실이면 출입통제 | app-runtime |
| 제11조 | 재해·재난 대비 (위기대응 매뉴얼, 백업·복구 계획, 규모 기준) | 매일 백업, 복원 확인, 복원 뒤 다시 적용 | 백업·복구 계획과 복원 훈련 | backup |
| 제13조 | 복원할 수 없게 파기 | 백업은 최대 약 60일 보관 | 백업 보관 기간을 처리방침에 기재한 기간에 맞춥니다 | backup |

### 그 밖의 법령

| 법령·조항 | 의무 | 운영 주체가 대신 갖출 일 | 역할 |
| --- | --- | --- | --- |
| 개인정보 보호법 제26조, 제30조 ① 4호 | 처리위탁 공개 | 서버·전송망·백업·메일을 맡긴 업체를 처리방침의 수탁자 표에 기재합니다(초안의 고객사 입력란) | edge, backup, mail |
| 개인정보 보호법 제28조의8, 시행령 제31조 ① 2호 | 국외 이전 공개와 보호조치 | 국외 업체(CDN, 백업 저장소 등)에 개인정보가 지나가거나 보관되면 처리방침에 기재합니다 | edge, backup |
| 개인정보 보호법 제34조, 시행령 제39조·제40조 | 유출 통지·신고(72시간) | 서버·DB 기록으로 불법 접근의 시작 시각과 범위를 가릴 수 있게 합니다 | server-access, monitoring |
| 정보통신망법 제48조의3, 시행령 제58조의8 | 침해사고 신고(24시간) | 침해를 빨리 알아챌 수단(탐지 알림, 서버 밖 상태 확인) | monitoring |
| 정보통신망법 제48조의3 ④, 시행령 제58조의9 | 침해사고를 이용자에게 지체 없이 통지. 대상은 서비스 장애·중단이 2시간 이상 이어졌거나, 이용자 정보가 유출·훼손 등이 되었거나 그 가능성이 있거나, 이에 준해 이용자 정보보호에 중대한 영향을 줄 우려가 있는 사고 | 장애가 이어진 시간을 알 수 있는 기록과, 사이트가 중단되어도 이용자에게 알릴 수단(메일, 문자 등)과 담당자. 연락처를 알 수 없는 이용자가 있으면 홈페이지에 30일 이상 게시합니다 | monitoring, mail |
| 정보통신망법 제48조의10 ②, 시행령 제60조의16 | 침해사고를 신고한 날부터 14일 안에 이용자 피해구제 조치의 내용, 대상과 범위, 결과를 과학기술정보통신부장관에게 제출(부득이하면 신청해서 14일 안에서 한 차례 연장) | 신고한 날과 제출한 날을 남기는 담당자 | — |
| 통신비밀보호법 제15조의2 ②, 시행령 제41조 ② 2호 | 통신사실확인자료 3개월 보관(전기통신사업자) | 방문자 접속 로그를 3개월 남기고 삭제합니다. 백업에 포함하지 않습니다(KASL은 의무 대상 여부와 관계없이 모든 사이트에 이렇게 합니다) | proxy |

공공기관(국가기관·지방자치단체, 공공기관, 각급 학교 등)은 KASL의 지원 대상이 아닙니다. 공공 발주는 전자정부 표준프레임워크와 범정부 디자인 시스템을 사실상 요구하고, 공공기록물법의 폐기 절차가 KASL의 삭제 정책과 맞지 않습니다. 규모·대상에 따라 달라지는 의무는 [규모별 검토 사항](../scale-thresholds.md)에 있습니다.

## 관련 문서

- [외부 PostgreSQL](../site-guide/external-postgresql.md): DBA가 운영하는 DB에 붙는 방식(`DB_MODE=external`)
- [사이트 안내](../site-guide/README.md), [덮어쓸 수 있는 자리](../recipes/overrides.md)
- 권장 인프라의 설치와 운영: 운영자 설명서(`docs/manual/operator/`)

# deploy

이 사이트를 KASL의 **권장 인프라**로 서버에 배포하는 설정입니다(`gradle.properties`의 `kaslInfra=recommended`). 새 사이트 생성기가 사이트를 만들 때 함께 만들었습니다. 배포 순서는 `.claude/kasl/docs/site-guide/release-deploy.md`, 변경할 수 있는 역할은 KASL 문서 `docs/environment/README.md`에 있습니다.

| 파일 | 내용 |
| --- | --- |
| `site.conf` | 사이트 코드, 도메인, 배포·백업 방식, 활성화한 선택 모듈(`MODULES`), 공개 API의 서버 호출자(`API_CALLERS`), 비밀 값으로 확인하는 외부 서버(`INBOUND_CALLERS`), 사이트 기능의 비밀 값 이름(`SITE_SECRETS`), 앱의 산출물 폴더(`SITE_CACHE_VOLUMES`), 다른 컨테이너로 전달할 도메인(`EXTRA_HOSTS`), DB 방식(`DB_MODE`·`DB_DUMP`, 외부 DB면 `DB_BACKUP_KEEP_DAYS`도)과 DB 역할 이름의 접두어(`DB_ROLE_PREFIX`), 역할별 스위치(`EDGE`, `PROXY`, `MALWARE_SCAN`, `BACKUP`, `AUDIT_UPLOAD`, `KR_IP`), 앞단의 업로드 한도(`UPLOAD_MAX_MIB`), 바깥 연결 허용 목록에 추가할 이름(`OUTBOUND_EXTRA`). 수정한 뒤 `./kasl ops check site-conf`로 확인합니다 |
| `servers/<별칭>.conf` | 서버마다 한 파일: 접속 주소, 운영 서버인지, 서버 규모, 클라우드, WireGuard 주소, 자체 장비의 주소. `./kasl ops add server <별칭>`이 만듭니다. 이 PC에만 두는 파일입니다(`.gitignore`): 다른 사람은 `./kasl ops add server --from-server <자기 계정>@<주소>`로 서버에 기록된 값을 받습니다 |
| `servers/<별칭>.user-data.sh` | 새 서버를 만들 때 클라우드에 입력하는 시작 스크립트. `./kasl ops prepare server <별칭>`이 만들고, `ops add server`가 여기서 답한 서버 번호·계정·포트를 이어 사용합니다. 이 PC에만 두는 파일입니다 |
| `maintenance.html` | (선택) 점검 안내 화면을 사이트 디자인에 맞게 수정할 때만 둡니다. 없으면 서버 도구 번들의 기본 화면을 사용합니다. 바깥 파일을 불러오지 않는 한 장짜리 HTML이어야 합니다(인라인 스타일만 허용됩니다). 기본 화면의 `<!-- kasl:schedule -->` 한 줄을 남깁니다: `maint on --until`이 그 자리에 끝 예정 시각과 내용을 추가합니다 |
| `down.html` | (선택) 앱 장애 때의 안내 화면을 수정할 때만 둡니다. 조건은 `maintenance.html`과 같고 자리 표시는 없습니다 |

배포 템플릿(Quadlet·systemd·Caddy 템플릿, 외부 이미지 목록 `images.env`, 규모별 값 `sizes/`, `server.conf`·`app.env`의 샘플)은 이 폴더에 없습니다. KASL과 같은 버전의 서버 도구 번들에 포함되어 있고 서버 도구와 함께 서버에 설치됩니다. `kaslVersion`을 올리고 `./kasl ops install server-tools <별칭>`으로 서버 도구를 올리면 따라옵니다.

- `MODULES`는 백엔드 의존성(`backend/build.gradle.kts`의 `kasl-board`→`board`, `kasl-moderation`→`moderation`, `kasl-member`→`member`, `kasl-comment`→`comment`, `kasl-ai`→`ai`, `kasl-commerce`→`commerce`)과 같아야 합니다. 회원이나 댓글 모듈을 추가하면 신고 모듈이 함께 활성화되므로 `moderation`도 작성합니다. 사이트를 만들 때는 비어 있고, 모듈을 추가하거나 제외하면 여기도 수정합니다(다르면 `ops check site-conf`가 실패합니다). 회원 모듈(`kasl-member`)을 활성화한 사이트는 `MODULES`에 `member`가 있어야 앱에 페퍼 secret이 연결됩니다. 본인인증 업체를 연동한 사이트는 `MEMBER_IDENTITY=yes`도 작성합니다(본인인증 결과의 키가 연결됩니다). AI 모듈(`kasl-ai`)에서 AI를 활성화한 사이트는 `MODULES`에 `ai`를 추가하고 `AI_PROVIDER`에 공급자(`anthropic`·`openai`)를 작성합니다. 방문자 AI를 활성화한 사이트는 `AI_KEYS=visitor`도 작성합니다. 백엔드에는 같은 공급자의 모듈을 추가합니다.
- 앱의 업로드 요청 한도(`application.yaml`의 `spring.servlet.multipart.max-request-size`, 기본 27MB)를 올리면 `UPLOAD_MAX_MIB`(MiB, 1~100)도 함께 올립니다. 앞단이 작으면 `ops check site-conf`가 실패합니다.
- 방문자 접속 로그를 삭제하는 날수 `ACCESS_LOG_KEEP_DAYS`는 생성기가 앱 설정(`kasl.legal.access-log-keep-days`, `telecom-business`가 `"yes"`면 93)과 같은 답변으로 채웠습니다. 처리방침에 기재되는 날수라 앱 설정과 함께 수정합니다. 다르면 `ops check site-conf`와 서버의 앱 시작이 실패합니다.
- 비밀 값은 이 폴더에 두지 않습니다. Podman secret으로 등록합니다(`./kasl ops push secrets <별칭>`, 서버의 `kasl-secret`). 사이트가 만든 기능의 비밀 값(`RequiredSecretProvider`에 등록한 것)은 `SITE_SECRETS`에 이름만 작성합니다. 작성하지 않으면 앱에 연결되지 않아 앱이 시작하지 않습니다.
- 서버마다 다른 값 가운데 서버 설정에 사용하는 것(서버 규모, WireGuard 주소, 자체 장비의 주소)은 `servers/<별칭>.conf`에, 앱과 서비스가 사용하는 것(DB 주소, R2 버킷, 알림 메일, 역할을 변경했을 때의 주소)은 서버의 `server.conf`에 둡니다. 둘 다 저장소에 저장하지 않습니다.
- 사이트 정보(`kasl.site.base-url`, `kasl.admin.path` 등)는 앱의 설정 파일에 둡니다. 여기서는 서버 구성에 묶인 값만 다룹니다.
- 첫 관리자의 아이디(`kasl.admin.bootstrap-username`)는 앱의 설정 파일에 있습니다. 첫 배포 뒤 서버에서 `kasl-cmd <사이트> issue-reset-link --username=<그 이름> --reason="사이트 개설"`로 링크를 받아 첫 관리자에게 전합니다.
- 서버에 업로드할 때(`kasl-install-site --deploy-dir`)는 이 폴더를 `kasl` 사용자가 읽을 수 있는 곳(예: `/tmp/<사이트>-install/`)에 둡니다. 운영자의 홈 폴더는 `kasl`이 열 수 없습니다.
- 점검 중 확인은 확인 링크로 합니다: 서버에서 `kasl-cmd <사이트> issue-preview-link --reason=…`.
- 값을 변경한 뒤에는 서버에 다시 올리고 `kasl-install-site`나 `kasl-render`를 실행합니다.

# 서버 도구 번들 (권장 인프라)

권장 인프라의 서버 쪽입니다: 사이트 서버(Ubuntu 26.04 LTS x86_64, 루트 없는 Podman + Quadlet + Caddy)를 만들고 운영하는 스크립트와 배포 템플릿. 이 폴더가 통째로 서버 도구 번들(`kasl-infra-server.tar.gz`)이 되고 서버의 `/opt/kasl`에 같은 모양으로 설치됩니다. 프레임워크는 이 폴더에 기대지 않습니다. 서버 주소, 서버 번호, 비밀 값 보관 위치 같은 실제 값은 운영 문서에 둡니다.

## 구성

| 위치 | 어디에서 실행 | 내용 |
| --- | --- | --- |
| `infra/server/server/` | 서버 (root) | `user-data.sh`(서버 생성. 값은 운영자 PC의 `./kasl ops prepare server`가 채웁니다), `server-setup`(본 설정), `server-check`(점검), `server-operators`(운영자 계정의 추가·변경·제외) |
| `infra/server/tools/` | 서버 (`kasl` 사용자. 운영자는 sudo로) | `kasl-render`, `kasl-install-site`, `kasl-deploy`, `kasl-cmd`, `maint`, `kasl-secret`, `kasl-status`, `kasl-host-watch`, `kasl-sbom`, `kasl-log-preserve`, `kasl-svc`, `kasl-shell`, `kasl-db`, `kasl-db-check` |
| `infra/server/host/` | 서버 (root, systemd 타이머) | ClamAV 검사·백신 엔진 업데이트·복구, 서버 접속기록 내보내기, 국내 IP 목록 갱신, 재부팅. 유닛은 `host/systemd/`, 설정 파일은 `host/etc/` |
| `infra/server/container/` | 컨테이너 안 | 백업 덤프, restic 백업, 감사 버킷 올리기, 호스트 알림 메일, DB 비밀번호 맞추기, 외부 DB 확인 |
| 운영자 PC의 명령 | 운영자 PC (사이트 프로젝트 폴더) | `./kasl ops add server <별칭>`(서버 파일 `deploy/servers/<별칭>.conf`), `ops install server-tools <별칭>`(서버 도구 올리기와 본 설정), `ops push secrets <별칭>`(비밀 값 넣기), `ops deploy <별칭> <이미지>`(배포), `ops check site-conf`(사이트 설정 `deploy/site.conf`와 서버 파일 확인). 권장 인프라의 Java 도구 `kasl-infra-tools`입니다(`infra/kasl-infra-tools/README.md`). KASL 저장소의 `./kasl-repo`에는 없습니다(생성한 사이트에서 테스트합니다, `infra/kasl-infra-tools/README.md`) |
| `infra/server/restore` | 격리된 환경 또는 대상 서버 | 백업 복원과 확인 |
| `./kasl-repo build server-tools` | KASL 저장소 | 서버에 업로드할 번들 만들기. 릴리스 때 같은 버전의 Maven 산출물 `dev.isaacwell.kasl:kasl-infra-server`(`tar.gz`)로도 내보냅니다(`infra/kasl-infra-server`) |
| `./kasl-repo check deploy` | KASL 저장소 | 정적 검사 (셸 문법, shellcheck, Quadlet dry-run, Caddy validate 등. 서버 스크립트와 리눅스 도구는 OS와 상관없이 Ubuntu LTS 컨테이너에서 실행합니다) |
| `deploy/` | `/opt/kasl/deploy/` | 배포 템플릿(Quadlet·systemd·Caddy `*.in`), 외부 이미지 목록 `images.env`, 규모 값 `sizes/`, `server.conf`·`app.env`의 샘플. `kasl-render`가 항상 이것을 읽습니다 |
| 사이트 프로젝트의 `deploy/` | — | `site.conf`(새 사이트 생성기가 만듭니다)와 (수정했으면) `maintenance.html`·`down.html` |

비밀 값이 필요한 작업(백업, R2 올리기, 알림 메일)은 `kasl` 사용자의 컨테이너로 돌고 Podman secret을 사용합니다. root로 실행되는 호스트 작업은 비밀 값을 갖지 않고 결과를 파일로만 남깁니다.

## 설치와 운영 절차

서버를 만들어 사이트를 처음 실행하기까지의 순서와 날마다 사용하는 명령은 운영자 설명서(`docs/manual/operator/`)가 원본입니다. 여기에 다시 작성하지 않습니다.

| 일 | 설명서 |
| --- | --- |
| 서버 만들기, 서버 파일(`ops add server`), 본 설정(`ops install server-tools`), 사이트 설치(`kasl-install-site`), 첫 관리자 링크, 서버 규모 변경 | [docs/manual/operator/02-server-setup.md](../../docs/manual/operator/02-server-setup.md) |
| 비밀 값(`ops push secrets`, `kasl-secret`) | [docs/manual/operator/03-secrets.md](../../docs/manual/operator/03-secrets.md) |
| 배포(`ops deploy`, `kasl-deploy`), 점검 모드(`maint`), 배포 기록과 SBOM | [docs/manual/operator/04-deploy.md](../../docs/manual/operator/04-deploy.md) |
| 서버 명령(`kasl-cmd`), 접속 로그 보전(`kasl-log-preserve`) | [docs/manual/operator/05-server-commands.md](../../docs/manual/operator/05-server-commands.md) |
| 백업 저장소 만들기(restic 저장소와 키 세 개), 복원 연습(`restore verify`), 실제 복구(`restore recover`) | [docs/manual/operator/06-backup-restore.md](../../docs/manual/operator/06-backup-restore.md) |
| 명령을 모은 표, 파일 위치 | [docs/manual/operator/11-appendix.md](../../docs/manual/operator/11-appendix.md) |

도구마다 받는 인자와 제한(예: `kasl-svc`가 받는 유닛 이름, `kasl-shell`이 남기는 기록, `kasl-deploy sbom`이 남기는 버전 수)은 그 스크립트의 머리 주석에 있습니다. 운영자 PC의 명령이 `server-setup`의 인자를 만드는 방법은 `infra/kasl-infra-tools/README.md`에 있습니다.

## 정적 검사

`./kasl-repo check deploy`가 서버 없이 할 수 있는 검사를 모두 실행합니다. 서버에서의 동작은 아래 목록으로 확인합니다.

## 검증용 서버에서 확인할 것

운영 명령(`ops …`)은 생성한 사이트에서 실행합니다(KASL 저장소의 `./kasl-repo`에는 `ops`가 없습니다). 서버 bash나 운영 명령을 수정해 테스트하는 순서는 `infra/kasl-infra-tools/README.md` "KASL 저장소에서 고쳐 테스트하기"입니다.

Ubuntu 26.04 LTS x86_64, 4GB 서버에서 순서대로 확인합니다(서버 도구를 실제 운영에 쓰기 전의 끝 기준).

1. `server-setup`이 끝까지 돌고 다시 실행해도 변경되는 것이 없는지(운영자 PC의 `./kasl ops install server-tools <별칭>`으로: 번들 보내기, `ssh -t`로 실행한 sudo의 비밀번호 입력, 리눅스·macOS·Windows 운영자 PC). Ubuntu LTS의 Podman 버전(5 이상), 패키지 이름(`passt`, `clamdscan`), `ssh` 서비스 이름과 소켓 방식에서 `ListenAddress`가 듣는지
2. ClamAV: 패키지의 `clamav-daemon` 유닛에 drop-in(clamav 사용자, capability 없음, `PrivateNetwork`, `PrivateTmp`, `ProtectSystem=strict`)을 추가해도 뜨는지, 소켓 방식(`clamav-daemon.socket`)과 소켓 권한(660, clamav 그룹), `clamd` 메모리 실측(상한 1.2GB. `/tmp`가 tmpfs면 검사 중의 임시 파일도 이 상한에 듭니다). `clamdscan --fdpass`로 전체 검사와 이미지 저장소 검사가 되는지: Ubuntu의 `clamd` AppArmor 프로필(`/etc/apparmor.d/usr.sbin.clamd`)은 `/srv`·`/usr` 등을 읽는 것을 허락하지 않으므로, 제한이 없는 `clamdscan`이 열어 넘긴 파일을 `clamd`가 읽는지와 `journalctl -k`에 `apparmor="DENIED"` 줄이 없는지 확인합니다. `kasl`만 읽을 수 있는 권한(0600)의 EICAR 파일을 `/srv/<사이트>/uploads`, `/tmp`, 이미지 저장소에 하나씩 두고 `kasl-malware-scan@`·`kasl-malware-scan-images@`가 셋을 모두 잡는지, 16단계보다 깊은 폴더에 둔 것도 잡는지. 앱 컨테이너에서 소켓에 `SCAN /root/.bashrc`처럼 `clamav` 사용자가 읽을 수 없는 경로를 보내면 "Permission denied"인지, `SHUTDOWN`을 보내면 30초쯤 뒤 `clamd`가 다시 뜨는지(개발 환경에서는 systemd를 실행한 Ubuntu 26.04 컨테이너와 테스트용 서명 하나로만 봤습니다. 그 커널에는 AppArmor가 없었습니다)
3. `kasl-secret set`·`list`, `kasl-install-site`: 부트스트랩 SQL, 역할 비밀번호, Quadlet 유닛 생성, 네트워크 여섯 개(내부 네트워크에서 이름 풀이가 되는지)
4. 첫 배포(`./kasl ops deploy <별칭>`): 서버의 신원·버전 확인(`kasl-deploy info`가 sudo 규칙으로 비밀번호 없이 도는지), 이미지 전송(운영자 PC의 zstd-jni로 압축한 것을 서버의 `zstd --decompress`가 받는지), `migrate`, 앱 시작과 `Notify=healthy`(이미지에 bash가 있는지), secret의 절대 경로 연결(`/run/kasl/secrets/<설정 이름>`), `GroupAdd=keep-groups`로 앱이 clamd 소켓에 쓰는지(EICAR 파일 업로드가 거부되는지)
5. 메모리 상한: `server-check`의 상한 비교, `systemctl --user show -p MemoryCurrent`로 실측(JVM, PostgreSQL, imgproxy, restic), 일회용 컨테이너(`kasl-cmd`)에 상한이 걸리는지(cgroup 위임)와 로그 드라이버를 비활성화해도 터미널에 출력이 보이는지
6. Caddy와 출발지: cloudflared → Caddy → 앱에서 `CF-Connecting-IP`가 앱에 닿는지, 앱이 Caddy의 `proxy` 고정 주소(10.90.3.10)에서 온 연결로 받는지(아니면 모든 요청이 403입니다: `podman exec <사이트>-caddy` 안에서 확인하고 `KASL_PROXY_TRUSTEDADDRESSES`를 맞춥니다). **cloudflared 컨테이너에서 앱의 `proxy` 주소(`10.90.3.x:8080`)로 직접 보낸 요청이 403인지**(개발 환경의 Podman 6.1에서는 닿았습니다), DB의 `backend` 주소에 닿는지, 컨테이너 안의 상태 확인(`127.0.0.1:8080/health`)이 200인지. 접속 로그의 항목과 날마다 파일이 새로 바뀌는지, `podman exec … caddy reload`
7. 점검 모드와 장애 안내: `maint on` 뒤 503·`Retry-After`·`X-Kasl-State: maintenance`, 앱을 중지했을 때 `X-Kasl-State: down`과 장애 안내의 글. `maint on <사이트> --until "<내일> 04:00" --reason "…"` 뒤 안내 화면에 끝 예정 시각과 내용이 보이고, 브라우저 콘솔에 CSP 위반이 없는지(예정 넘김 스크립트는 해시로 허용). **점검 중 확인 링크**: `maint on` → `kasl-cmd <사이트> issue-preview-link --reason=…`의 링크를 WireGuard 없이 바깥 브라우저(Cloudflare 터널)로 열어 공개 화면과 관리자 로그인까지 되는지, 쿠키 없는 다른 브라우저는 점검 안내인지, 확인 쿠키로 받은 응답이 `Cache-Control: private, no-store`이고 Cloudflare 캐시에 남지 않는지(`cf-cache-status`), 앱을 중지한 동안 쿠키가 있는 요청이 502가 아니라 점검 안내인지, `maint off` 뒤 다시 `maint on`하면 앞 쿠키가 점검 안내로 돌아가는지, 감사 로그의 `maintenance.preview.*`
8. 재부팅 뒤 모든 서비스와 타이머가 스스로 뜨는지(linger), 시작 순서(DB → 앱)
9. 백업: restic 저장소 만들기, `kasl-svc start <사이트> <사이트>-backup.service`, `status/backup.json`, R2 잠금 규칙과 restic의 동작(`locks/` 제외, 접두어별 규칙, 무기한 잠금)
10. 감사 버킷 올리기: `--immutable`로 같은 객체를 다시 올리지 않는지, 다시 적용 기록이 새 객체로만 올라가는지, 잠긴 버킷에서 실패하지 않는지, 접두어별 잠금 규칙과 삭제 규칙(`audit/`·`host/`·`status/` 1096일, `replay/` 60일)이 함께 동작해 기한이 지난 객체가 삭제되는지, 잠금의 날수를 올린 때부터 세는지
11. 호스트 작업: 전체 검사 한 번(파일을 하나씩 열어 넘기는 방식의 시간과 `TimeoutStartSec=6h` 안에 끝나는지, 결과 파일의 `errors`(읽지 못한 파일)가 몇 건뿐이고 `too_deep`이 0인지. 10건과 전체의 1%를 함께 넘으면 실패로 남습니다. 정상 서버에서 이 기준에 걸리면 어떤 파일인지 확인하고 기준을 수정합니다, CPU 여유 소모, 스왑), 백신 엔진 업데이트와 EICAR 자가 테스트, `clamd` 읽기 실패 복구(서명 파일을 일부러 망가뜨려 봅니다. `TestDatabases no`에서 `clamd`가 종료하는지 남는지), 서버 접속기록 내보내기(sshd·sudo·`podman exec`·pgaudit 줄이 실제로 잡히는지. sudo는 sudo-rs입니다: 컨테이너에서 `/dev/log`로 받아 본 줄은 태그가 `sudo`, 시설이 auth, 내용이 `<계정> :  PWD=… ; USER=kasl ; COMMAND=…`였습니다. 실제 journald에서도 `SYSLOG_IDENTIFIER=sudo`로 잡히는지와 거부된 sudo·비밀번호 실패가 남는지), 국내 IP 목록 갱신(`IPAddressAllow`로 APNIC만 나가는지)
12. 호스트 알림 메일: `kasl-svc start <사이트> <사이트>-alert@test.service`로 실제 메일이 가는지, 앱을 실패 상태로 만들었을 때 `OnFailure`가 보내는지, 재시작 반복과 디스크 80% 알림
13. `kasl-cmd`: `list-commands`, `issue-reset-link`(링크가 journald에 남지 않는지), 예약 작업 중 거부
14. 복원: 격리된 환경에서 `restore verify`, 검증용 서버에서 `restore recover` → `replay --dry-run` → `replay` → 앱 시작 → `maint off`
15. `server-check`가 모든 항목을 통과하는지, Lightsail 브라우저 SSH로 접속하면 `rescue`의 비밀번호를 묻고 로그인되는지, pgaudit이 든 DB 이미지 빌드(`infra/kasl-infra-tools`의 리소스 `dbimage/Containerfile`)
16. root 작업의 권한 내리기와 하드닝(개발 환경에서는 root로 실행해 볼 수 없어 확인하지 못했습니다): root 유닛 일곱 개가 `ProtectSystem=strict`·`CapabilityBoundingSet`(읽기와 `CAP_SETUID`·`CAP_SETGID`만) 아래에서 끝까지 도는지, 결과 파일과 `export/host/`의 파일이 `kasl` 소유로 남는지, `kasl-kr-ip-update@`가 그 하드닝 안에서 `systemd-run`으로 일회용 유닛을 실행하는지, `kasl-reboot-if-needed@`가 `systemctl reboot`를 하는지와 백업이 실행되는 동안(실행 중 표시)에는 미루고 `/var/lib/kasl-reboot/<사이트>.deferred`에 날 수를 남기는지(이 유닛의 root는 `status/`를 직접 열지 못하고 `setpriv`로 내려서 읽습니다. `StateDirectory`가 `ProtectSystem=strict` 아래에서 사용되는지, `kasl-host-watch`가 그 파일을 읽어 `reboot-deferred` 알림을 보내는지), `status/malware-scan.json`을 `/etc/shadow`로 가는 심볼릭 링크로 교체해 둔 뒤 검사를 실행해도 그 내용이 `export/host/`에 포함되지 않는지
17. 다시 적용의 왕복: 감사 버킷의 `replay/<사이트>/`를 그대로 `/srv/<사이트>/replay/`에 내려받아 `kasl-cmd <사이트> replay --since=… --dry-run`이 그 기록을 보이는지(내려받은 파일을 앱 컨테이너의 사용자가 읽을 수 있는지 포함), 점검 모드 밖에서 `--dry-run` 없이 실행하면 스크립트와 앱이 모두 거부하는지
18. 재부팅 요청의 실패: `kasl-reboot-if-needed@`의 유닛은 `CAP_SYS_BOOT` 없이 `systemctl reboot`를 호출합니다(재부팅은 systemd가 합니다). 그 하드닝 안에서 요청이 실제로 받아들여지는지, 거부되면 유닛이 실패하고 `/var/lib/kasl-reboot/<사이트>.failed`와 미룬 날 수가 남아 `reboot-deferred` 알림이 가는지. `server-setup`을 다시 실행했을 때 사이트 폴더의 하위 폴더(특히 컨테이너가 주인을 변경해 둔 `db/`)를 건드리지 않고 끝나는지, `backup` 역할의 덤프가 세션·횟수 제한 테이블의 행을 제외하고도 `restore`가 끝까지 도는지
19. 방화벽: WireGuard로 받는 것이 SSH(22)뿐인지(`nft list ruleset`)
20. 앱 컨테이너의 `ReadOnlyTmpfs=false`: 서버의 Podman이 그 키를 받는지(`kasl-render` 뒤 `/usr/libexec/podman/quadlet -dryrun -user`), 앱과 스키마 변경 컨테이너가 그대로 뜨는지, `podman exec <사이트>-app touch /var/tmp/x`와 `/dev/shm/x`가 "Read-only file system"으로 실패하는지. 다른 컨테이너(caddy, imaging, tunnel, 백업·올리기)에도 추가할 수 있는지 하나씩 실행해 봅니다(db는 `/dev/shm`을 사용하므로 그대로 둡니다)

21. 외부 PostgreSQL(`docs/site-guide/external-postgresql.md`): 별도 PostgreSQL 18(TLS)을 둔 서버에서 `DB_MODE=external`로 `kasl-install-site`(`kasl-db-check`가 sudo 규칙으로 도는지), 첫 배포의 migrate·앱이 `outbound`(아웃바운드 프록시)로 외부 DB에 닿는지, `DB_DUMP=kasl`의 덤프와 `dba`의 업로드만 백업, `restore recover --db-restored-at`, `server-check`의 `외부 DB:` 줄
22. 자체 장비의 출발지(`EDGE=external`. 개발 환경에서 본 범위는 `docs/environment/roles/edge.md`): `kasl-install-site`가 `<사이트>-caddy.socket`을 활성화하고 Quadlet의 Caddy 유닛이 그 소켓을 fd 3으로 넘겨받아 뜨는지(Ubuntu의 Podman, `UserNS=keep-id`·`ReadOnly`와 함께), 재부팅 뒤에도 소켓이 먼저 뜨는지(`FreeBind`), `EDGE_TRUSTED`의 기기에서 온 요청은 방문자 IP 헤더가 앱에 닿고 **다른 기기에서 온 요청은 nftables에서 차단되는지**, nftables 규칙을 잠시 넓혀 Caddy까지 닿게 했을 때 403이고 접속 로그의 방문자 IP가 비는지, `server-setup`을 `--edge-listen`·`--edge-trusted` 없이 다시 실행해도 규칙이 남는지와 `--edge-off`, `server-check`의 "방화벽" 줄(nft가 출발지 집합을 찍는 형식이 `server-check`의 비교와 맞는지), `caddy reload` 뒤에도 넘겨받은 소켓으로 듣는지
23. EC2의 SSM 비상 접속(개발 환경에는 SSM 에이전트가 없어 소스와 AWS 문서로만 봤습니다): `server-setup` 뒤 `/etc/sudoers.d/ssm-agent-users`가 `#User rules for ssm-user` 한 줄로 남는지, 세션을 새로 열거나 에이전트가 업데이트된 뒤에도 에이전트가 그 파일을 다시 작성하지 않는지(세션을 연 적 없는 서버에 미리 둔 경우 포함), SSM 세션(`ssm-user`)에서 `sudo`가 차단되고 `su - rescue` 뒤 `sudo`가 비밀번호로 되는지, AWS 문서의 되돌리는 한 줄을 Run Command로 실행하면 `ssm-user`의 sudo가 돌아오고 `server-check`가 그것을 문제로 알리는지, `server-check`의 "비밀번호 없는 sudo"가 실제 `sudo -l -U` 출력(긴 줄의 줄바꿈 여부)에서 운영자의 도구 규칙만 제외하는지
24. 앞단 장비 없이 받는 구성(`EDGE=direct`. 개발 환경에서 본 범위는 `docs/environment/roles/edge.md`): `server-setup --edge-direct` 뒤 서비스 사용자의 `<사이트>-caddy.socket`이 80·443을 여는지(`net.ipv4.ip_unprivileged_port_start=80`), Quadlet의 Caddy가 소켓 둘을 fd 3·4로 넘겨받아 뜨는지, 실제 인증서 발급(ACME: HTTP-01이 넘겨받은 80번에서, TLS-ALPN-01이 443번에서 되는지)과 갱신, `www` 도메인이 DNS에 없을 때의 동작, 재부팅 뒤 인증서가 `caddy-data/`에서 다시 읽히는지, 다른 기기에서 `X-Kasl-Client-Ip`·`X-Forwarded-For`를 지어 보내도 앱과 접속 로그가 실제 주소를 보는지, IPv6로 들어온 요청의 주소 모양, `--edge-off`가 80·443과 문턱 값을 되돌리는지, `server-check`의 `[알림]`과 검사 항목
25. 자체 프록시의 출발지(`PROXY=external`. 개발 환경에서 본 범위는 `docs/environment/roles/proxy.md`): `kasl-install-site`가 `<사이트>-gate.socket`과 게이트 컨테이너(`<사이트>-gate`)를 활성화하고 게이트가 `PROXY_LISTEN`을 fd 3으로 넘겨받아 뜨는지(Ubuntu의 Podman, 인터넷 없는 `proxy` 네트워크 하나와 고정 주소 10.90.3.10, `UserNS=keep-id`·`ReadOnly`와 함께), `PROXY_TRUSTED`의 기기에서 온 요청이 앱에 닿고 앱이 게이트의 고정 주소를 신뢰 프록시로 받는지, 방문자 IP 헤더가 자체 프록시가 넣은 값 그대로 앱에 닿는지, **다른 기기에서 온 요청이 nftables에서 차단되고** 규칙을 잠시 넓히면 게이트에서 403인지, `server-setup --edge-listen <PROXY_LISTEN> --edge-trusted <PROXY_TRUSTED>`와 `server-check`의 "방화벽" 줄, 앱을 중지하면 게이트가 502를 내는지, 27MB 업로드와 2분 가까운 응답이 게이트를 지나는지, 재부팅 뒤 소켓이 먼저 뜨는지
26. 비상 설정의 소켓 유닛(개발 환경에서는 내부 인증 기관과 루프백의 높은 포트로만 봤습니다): `server-setup --edge-direct` 뒤 `kasl-render <사이트> --emergency`가 만든 `<사이트>-caddy-emergency.socket`을 활성화하면 80·443이 열리고 `<사이트>-caddy-emergency`가 fd 3·4로 넘겨받아 뜨는지(평소의 Caddy와 터널이 중지되는지), 실제 인증서 발급, 다른 기기에서 온 요청의 실제 주소가 앱(`CF-Connecting-IP`)과 접속 로그에 보이는지, 되돌리기(비상용 유닛과 소켓을 중지하고 `kasl-render <사이트>`, 평소 유닛 시작, `server-setup --edge-off`)
27. 서버 접속기록의 올린 것 확인(개발 환경에는 rclone 이미지가 없어 가짜 rclone으로만 봤습니다): `audit-upload`가 `rclone check --one-way --min-age 5m --match <파일>`로 R2와 비교해 `backup/state/upload/host-confirmed`에 이름을 적는지, 올리기가 차단된 동안 `kasl-access-record-export`가 60일 지난 파일을 남기고 `unconfirmed_old_files`와 `server-check` 경고로 알리는지, 다시 올라간 뒤 삭제하는지. 방문자 접속 로그는 Caddy가 `roll_keep_for`(사이트가 선택한 날수. 93일이면 `2232h`)·`roll_keep 100000`·`roll_size 100MiB`로 그 날수가 되기 전에 삭제하지 않는지.
28. 바깥 연결 제한(개발 환경에서는 Fedora의 Podman 6.1.3과 가짜 목적지로만 봤습니다, `./kasl-repo check deploy` ②-7·⑥-8): Ubuntu의 Podman에서 인터넷 없는 `outbound`의 컨테이너가 바깥 이름을 풀지 못하는지, 아웃바운드 프록시와 터널의 바깥 연결이 pasta 하나(서비스 사용자 uid)로 나가는지, pasta를 거친 연결이 IMDS(169.254.169.254)에 닿는지와 output 규칙이 차단하는지, `freshclam`이 어느 uid로 받는지, chrony·resolved의 목적지가 차단되지 않는지, 실제 SES·R2(restic·rclone)·레지스트리·AI 공급자(HTTP/2·ALPN)가 아웃바운드 프록시와 방화벽을 지나는지, cloudflared의 7844가 터널 주소로만 나가는지(`ss -tun`)와 다른 주소로 가면 `kasl-egress-reject` 줄이 남는지, 아웃바운드 프록시를 다시 시작하는 동안 앱의 증상(메일 재시도), 호스트의 `/etc/resolv.conf`가 resolved stub(127.0.0.53)인지(아웃바운드 프록시의 이름 풀기가 그 길을 사용합니다), 사람 계정(운영자)의 `curl https://example.com`이 거부되고 `sudo`로는 되는지, `server-check`의 "바깥 연결"이 포트·터널 주소·거부 줄 수를 맞게 보이는지, `--egress-port`·`--tunnel-addr`·`--tunnel-addr-default`를 지정한 뒤 `/etc/kasl/setup.conf`의 `EGRESS_EXTRA_PORTS`·`TUNNEL_ADDR`와 규칙.
29. sudo-rs와 서비스 도구(개발 환경에서는 Ubuntu 26.04 컨테이너의 sudo-rs 0.2.13으로 `visudo-rs --check`·`sudo -l -U`·NOPASSWD 적용·`/usr/local/bin`의 링크로 실행한 도구가 비밀번호 없이 `kasl`로 전환되는 것·`kasl-shell`의 비밀번호와 환경을 보고, systemctl·journalctl·podman은 가짜로만 봤습니다): `server-setup`의 `visudo --check`가 통과하는지, `/usr/local/bin/kasl-cmd`처럼 링크로 실행한 도구가 실제 서버의 sudo-rs에서도 비밀번호 없이 도는지(링크를 푼 경로로 실행합니다), `kasl-svc status <사이트>`·`logs`·`restart`가 실제 `systemctl --user`·`journalctl --user`·`podman ps`에 닿는지(`XDG_RUNTIME_DIR`만으로), `kasl-shell`이 sudo 비밀번호를 묻고 그 안에서 `systemctl --user status`·`podman ps`·`podman exec -it`이 되는지(`DBUS_SESSION_BUS_ADDRESS`), 프롬프트가 `[kasl@…]`인지, `restore recover`가 비밀번호를 물은 뒤 `kasl`로 전환되는지와 `sudo restore …`(root)가 거부되는지, sudo-rs가 journald에 남기는 줄의 형식(`SYSLOG_IDENTIFIER=sudo`, 명령·대상 사용자, 거부와 비밀번호 실패), `kasl-svc`·`kasl-shell` 줄이 서버 접속기록 파일에 들어가는지
30. 복원 확인의 임시 DB(개발 환경에서는 Ubuntu 26.04 검사 컨테이너 안의 Podman으로만 봤습니다): `restore verify`가 임시 DB를 서버의 DB 유닛과 같은 설정(`--userns keep-id:uid=999,gid=999 --user 999:999`, capability 없음, `no-new-privileges`)으로 실행할 때 빈 `pgdata`에 initdb가 되는지, `pg_isready`와 `pg_restore`가 끝까지 도는지, 끝의 `podman unshare rm -rf`가 복원 폴더를 남기지 않는지를 공식 이미지와 pgaudit DB 이미지 둘 다로 확인합니다. pgaudit DB 이미지에는 gosu가 없으므로 root로 실행하면 "gosu: not found"로 중단됩니다(의도한 동작입니다)
31. 운영자 계정(개발 환경에서는 systemd로 실행한 Ubuntu 26.04 컨테이너에서 보안 키를 대신하는 소프트웨어 키와 명령으로 만든 OTP로만 봤습니다, `./kasl-repo check deploy` ⑫): 시작 스크립트의 값 다섯으로 서버를 만든 뒤 기본 계정(Lightsail 브라우저 SSH, SSM)으로 들어와 첫 운영자의 비밀번호를 정하고, 실제 하드웨어 보안 키와 다른 PC의 WireGuard로 자기 계정에 들어가지는지. `ops install server-tools`가 SSH를 좁힌 뒤에도 연결이 이어지고 다시 들어가지는지, EC2 Instance Connect가 깔린 이미지에서 경고가 나오는지. `server-operators add`가 낸 WireGuard 설정과 명령을 그대로 붙여 넣어 새 운영자가 들어가는지, `ops add server --from-server <계정>@<주소>`까지 되는지. `server-operators remove`가 다른 PC에서 열어 둔 연결과 root 셸을 끊는지. **Lightsail 브라우저 SSH와 SSM으로 `rescue`에 들어가 `sudo server-operators`가 되는지**(이것이 되기 전에는 운영 서버로 사용하지 않습니다)
32. 운영자의 DB 접속(개발 환경에서는 `./kasl-repo check deploy` ⑭가 개발 PC의 루트 없는 Podman으로 실행한 DB와 가짜 운영자 계정으로만 봤습니다): Quadlet이 실행한 DB가 `rendered/db`의 접속 허용표로 시작하는지, 운영자가 자기 계정에서 `kasl-db <사이트> --reason …`을 실행하면 sudo 비밀번호만 묻고 `ops_<계정>`으로 접속되는지(`kasl`의 subuid 범위가 컨테이너의 `nobody` 65534를 담아야 합니다: `grep kasl /etc/subuid`), SSH가 끊기면 DB의 세션도 없어지는지, 다음 날 접속기록의 `access-<날짜>.jsonl`에 `kasl-db` 줄이, `pgaudit-<날짜>.jsonl`에 여러 줄로 작성한 문장과 8KB를 넘는 문장이 끝까지 들어가는지, `server-operators remove`가 열린 DB 세션을 끊고 역할을 없애는지
33. 시작 스크립트(개발 환경에서는 Ubuntu 24.04·26.04 컨테이너에서 systemctl·nft·wg의 일부를 가짜로 두고 봤습니다. Lightsail은 `#!/bin/sh`로 시작하는 스크립트를 앞에 추가해 `sh`로 실행하는 것을 확인했습니다): 실제 EC2가 스크립트를 어느 셸로 실행하고 앞에 무엇을 추가하는지(`/var/lib/cloud/instance/user-data.txt`, `/var/log/cloud-init-output.log`), 끝까지 실행되어 서버 공개 키 파일이 생기는지(성공은 이 파일로 판단합니다. `cloud-init status`는 실패한 서버도 재부팅하면 `done`이 됩니다), 실패하게 했을 때 `/root/kasl-user-data-error.txt`가 남는지
34. `server-check`의 첫날과 비상 접속(개발 환경에서는 가짜 systemctl로만 봤습니다): 설치한 날 밤 작업이 `[알림]`과 예정 시각으로 표시되고 이튿날 결과로 바뀌는지, EC2에서 SSM 에이전트의 유닛 이름(`snap.amazon-ssm-agent.amazon-ssm-agent.service`)이 맞는지, 인스턴스 역할을 연결했을 때와 제거했을 때 결과가 달라지는지, 메타데이터 조회(169.254.169.254)가 서버 방화벽을 통과하는지
35. 이전 저장소에서 복구(`restore recover --repo-prefix … --ask-restic-password`, 개발 환경에서는 가짜 podman과 restic 이미지로만 봤습니다): sudo 비밀번호 뒤에 암호 입력이 이어지고, 실제 R2의 이전 접두어에서 꺼내지며, 암호가 접속기록에 남지 않는지
36. Ubuntu 24.04에서 26.04로 업그레이드(개발 환경에서는 systemd로 실행한 24.04 컨테이너(aarch64)에서 시작 스크립트를 실행한 뒤 `do-release-upgrade`와 재시작까지 봤습니다. 커널, 부팅, 클라우드의 접속은 보지 못했습니다. 실제 Lightsail(4GB)에서는 KASL을 설치하지 않은 서버로만 했습니다: 질문을 표시하지 않는 방식으로 약 14분이 걸렸고, `sshd_config`의 기존 파일과 CA 파일이 유지되어 브라우저 SSH로 접속되었고, 재부팅한 뒤 실패한 서비스는 없었습니다): 시작 스크립트와 서버 도구를 실행한 Lightsail 서버에서 [운영자 설명서의 절차](../../docs/manual/operator/02-server-setup.md#ubuntu-2604로-업그레이드하기)대로 끝까지 진행되고 재부팅되는지, 표시되는 질문과 걸리는 시간, 업그레이드 전후 `/`의 사용량, WireGuard·운영자 계정·방화벽·SSH 설정이 유지되는지, 브라우저 SSH와 `/etc/ssh/lightsail_instance_ca.pub`이 유지되는지, 이어서 `ops install server-tools`가 끝까지 실행되는지, 스냅샷으로 만든 서버에 같은 WireGuard 설정으로 접속되는지, `systemctl --failed`에 실패한 서비스가 없는지(컨테이너에서는 재시작 뒤 `systemd-resolved`와 `netplan-configure`가 시작되지 않았습니다)
37. 사이트의 산출물 폴더와 추가 호스트(`SITE_CACHE_VOLUMES`, `EXTRA_HOSTS`. `./kasl-repo check deploy` ⑥-10은 추가 호스트를 개발 PC의 Podman으로만 확인합니다): 앱이 `/data/site-cache/<이름>`에 파일을 저장할 수 있고 그 파일을 실행할 수 없는지, 사이트가 설치한 `<사이트>-ext-<이름>` 컨테이너가 `<사이트>-ext` 네트워크에서 시작되고 재부팅 뒤에도 시작되는지, 추가 컨테이너에서 Caddy(10.90.7.10:8080)로 보낸 요청이 403인지, 추가 컨테이너에서 DB·앱의 포트와 인터넷에 연결할 수 없는지, 터널에 공개 호스트 이름을 추가하면 그 도메인이 추가 컨테이너로 연결되는지, `maint on` 중에도 추가 호스트가 응답하는지
38. OTP 방식(개발 환경에서는 `./kasl-repo check deploy` ⑫의 컨테이너와 리눅스의 ssh로만 봤습니다): 실제 휴대폰의 앱으로 QR을 스캔해 등록하고 접속되는지, 서버와 휴대폰의 시각이 다를 때의 안내, Windows의 OpenSSH에서 QR이 표시되고 화면이 지워지는지, Windows에서 `ops push secrets`처럼 표준 입력을 사용하는 명령의 첫 접속에 OTP를 입력할 수 있는지, `ops deploy`가 5분 안에 OTP를 한 번만 묻는지, `ops install server-tools` 중의 등록 화면(`ssh -t`)
39. Lightsail의 비상 접속: 같은 sshd 설정만 적용한 실제 서버(26.04)에서는 브라우저 SSH로 `rescue`에 로그인해 `sudo`까지 되는 것과, 전역 `PubkeyAcceptedAlgorithms`에 인증서의 종류가 없어도 접속되는 것을 확인했습니다. 남은 것은 `server-setup`을 끝까지 실행한 서버에서도 접속되고 `sudo server-operators list`가 되는지, 따로 만든 서버 두 대의 CA가 같은지, EC2의 Session Manager에서도 한글이 깨지는지

### 무중단 배포

무중단 배포(`DEPLOY_STRATEGY=blue-green`)는 컨테이너 환경에서 검증했고 실제 서버에서는 확인하지 않았습니다. 운영 서버에 적용하기 전에 검증용 서버에서 아래 항목을 확인하세요. 개발 환경의 `./kasl-repo check deploy`는 전환을 Caddy로(⑥-9), 배포의 흐름을 가짜 systemctl·podman으로(⑮) 확인합니다. 항목 1~7은 규모 `large`(8GB) 서버에서 확인합니다.

1. 색 유닛 둘(`<사이트>-app-blue`, `<사이트>-app-green`)의 실제 시작·중지와 `Notify=healthy`. 재부팅 뒤 `<사이트>-app-active.service`가 DB 다음에 요청을 받는 앱 하나만 시작하는지(linger 포함). 검사 컨테이너에서는 유닛의 생성과 인식까지만 확인했습니다
2. Ubuntu의 Podman에서 Caddy가 방금 시작한 앱 컨테이너의 이름을 바로 찾는지(개발 환경의 Podman 6.1.3에서만 확인했습니다)
3. 실제 터널(cloudflared) 뒤에서 요청을 계속 보내는 동안 전환해 실패한 요청이 없는지(개발 환경에서는 Caddy가 터널을 대신했습니다)
4. 앱 둘, ClamAV, DB를 함께 실행할 때의 실제 메모리 사용량과, 새 앱이 시작하는 동안의 응답 지연
5. 서로 다른 버전의 앱 둘을 함께 실행하는 배포와, 되돌리기로 이전 버전의 이미지가 새 스키마에서 시작되는지(로그와 운영 알림 이메일에 선언 없는 테이블이 표시되는지)
6. 큰 파일을 업로드하는 동안 전환해 그 요청이 이전 앱에서 끝나는지, 종료 대기 시간(전환 뒤 30초, 종료 신호 뒤 30초)이 적절한지
7. `EDGE=external`·`EDGE=direct`에서의 전환
8. 배포 방식의 변경: `single` → `blue-green` → `single`을 `--maintenance`로 배포하고, 단계마다 재부팅과 `server-check`를 확인합니다
9. 두 앱이 있는 상태의 다른 명령: `kasl-cmd`가 요청을 받는 앱의 이미지로 실행되는지, `restore recover`가 두 앱을 모두 중지하는지, `kasl-host-watch`의 재시작 반복 알림

## 여기에 없는 것

- 서버 밖 상태 확인(사이트가 따로 설정합니다: [monitoring.md](../../docs/environment/roles/monitoring.md)), 오래된 백업 정리(운영자가 매주 서버 밖에서 합니다: [운영자 설명서 "백업과 복원"](../../docs/manual/operator/06-backup-restore.md) "정리하기 (매주)"), PC의 "운영 현황": 운영 환경의 일입니다. 이 서버 도구 번들에 포함하지 않습니다.
- 시점 복구(PITR): 설정 값의 자리만 있고 아직 지원하지 않습니다. `kasl-render`가 그 값을 거부합니다.
- 릴리스 빌드: 사이트 프로젝트의 `./kasl release build`가 합니다(`docs/site-guide/release-deploy.md`). `ops deploy`는 이미 PC에 올라온 이미지를 받습니다.

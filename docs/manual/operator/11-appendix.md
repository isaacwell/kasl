---
title: 부록
---

# 부록

## 운영 주기표

| 주기 | 할 일 | 문서 |
| --- | --- | --- |
| 매일 | 알림 이메일 확인 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 매일 | `kasl-status show <사이트>`로 `backup`, `audit-upload`, `access-log-export`, `malware-scan`, `signature-update`가 `ok`이고 "다음:" 시각이 지나지 않았는지 확인(백업·감사 반출·서버 접속기록의 실패와 지연은 운영 알림 이메일도 오지만, 앱이 중단되면 오지 않습니다) | [백업과 복원](06-backup-restore.md), [감사 로그 내보내기와 보관](07-audit-export.md), [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 매주 | 일요일 이미지 저장소 검사(`malware-scan-images`)와 수요일 국내 IP 목록 갱신(`kr-ip-ranges`) 결과 확인 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 매주 | 서버 밖에서 오래된 백업 정리("정리하기 (매주)"). 거르면 처리방침에 기재한 백업 보관 기간(최대 60일)을 넘깁니다 | [백업과 복원](06-backup-restore.md) |
| 매주 | (서버 밖 상태 확인을 따로 설정한 경우) 확인이 돌고 있고 알림이 오는지 확인 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 매월 | 서버 접속기록 점검(지난달)과 결과 기록(`kasl-status record <사이트> server-access-review`) | [감사 로그 내보내기와 보관](07-audit-export.md) |
| 매월 | 감사 버킷에 지난달의 감사 로그와 서버 접속기록이 빠짐없이 있는지, 해시가 맞는지, 버킷의 삭제 규칙이 있는지 확인 | [감사 로그 내보내기와 보관](07-audit-export.md) |
| 매월 | 운영자 PC의 사이트 프로젝트 폴더에서 `./kasl sbom scan`으로 운영 중인 버전의 취약점을 검사하고, 발견되면 수정한 버전을 배포. 이 검사가 찾지 못하는 Java 실행 환경(JRE)은 KASL 새 버전의 변경 내역으로 확인 | [알림 받기와 장애 대응의 "취약점이 알려졌을 때"](08-alerts-incidents.md#취약점이-알려졌을-때), [배포](04-deploy.md), [KASL 버전 올리기](09-upgrade.md) |
| 매년 | 재해 훈련: 복원 연습(`restore verify`)과 결과 기록(`kasl-status record <사이트> restore-drill`), `server-check`, 고객용 restic 키 인쇄물이 있는지 확인 | [서버 준비](02-server-setup.md), [백업과 복원](06-backup-restore.md) |
| 매년 | 비상 접속 경로(Lightsail 브라우저 SSH, EC2의 SSM)로 접속해 `rescue`의 비밀번호와 sudo까지 되는지 확인하고, 연 방화벽 규칙을 삭제. 접속 방법은 클라우드 업체가 변경할 수 있으므로 설정 점검(`server-check`)만으로는 알 수 없습니다 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| Ubuntu를 업그레이드한 뒤 | 위와 같은 방법으로 비상 접속을 바로 확인. Lightsail이 Ubuntu 26.04의 브라우저 SSH를 지원한다고 명시한 AWS 문서를 찾지 못했습니다 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 일이 있을 때 | 배포, KASL 버전 올리기, 서버 규모 변경하기 | [배포](04-deploy.md), [KASL 버전 올리기](09-upgrade.md), [서버 준비](02-server-setup.md) |
| 일이 있을 때 | 비밀 값 교체(침해 의심, 운영자 교체). 마스터 키는 정해진 순서로 변경하고, 알림이 오면 예전 키를 삭제합니다 | [비밀 값 넣기와 변경하기](03-secrets.md) |

<!-- 확인 필요: 매주·매월 항목의 주기는 정해진 주기(연 1회 재해 훈련, 월간 접속기록 점검, 매일 검사·백업)를 바탕으로 운영 편의로 나눴다. 운영 환경 문서의 주기와 맞춘다 -->

## 자주 쓰는 명령

### 운영자 PC

사이트 프로젝트 폴더에서 실행합니다. Windows PowerShell은 `./kasl` 대신 `.\kasl.cmd`, 명령 프롬프트는 `kasl`입니다. 운영 서버에서 사용하는 `kasl-cmd`(아래 "서버")와는 다른 명령입니다. 명령을 실행하면 사이트의 KASL 버전(`kaslVersion`)과 같은 버전의 도구가 실행됩니다.

| 하려는 일 | 명령 |
| --- | --- |
| 새 서버의 시작 스크립트 만들기 | `./kasl ops prepare server <별칭> [--set 이름=값 …] [--yes [--wg-key-checked]]` |
| 서버 파일 만들기(묻고 답하기) | `./kasl ops add server <별칭> [--set 이름=값 …] [--yes]` |
| 설치된 서버의 기록으로 서버 파일 만들기 | `./kasl ops add server [<별칭>] --from-server <자기 계정>@<주소> [--ssh-port <포트>]` |
| 사이트 설정·서버 파일 확인 | `./kasl ops check site-conf [--server-conf <server.conf 파일>]` |
| 서버 도구 업데이트와 본 설정 | `./kasl ops install server-tools <별칭> [--bundle <파일>] [--yes]` (운영 서버는 `--yes` 불가) |
| 비밀 값 넣기(없는 것만) | `./kasl ops push secrets <별칭> [--keepass <파일>] [--yubikey <슬롯[:시리얼]>] [--key-file <파일>] [--no-yubikey] [--no-key-file] [--group <그룹>]` (`--no-yubikey`·`--no-key-file`은 이번만 `~/.kasl/operator.conf`의 YubiKey 슬롯·키 파일을 사용하지 않습니다(다른 보관소를 열 때)) |
| 비밀 값 변경하기 | `./kasl ops push secrets <별칭> --only <이름> [--only <이름> …]` |
| 릴리스 파일 받기 | `./kasl release load <사이트>-<버전>.tar` |
| 릴리스 파일 확인만(불러오지 않음) | `./kasl release verify <사이트>-<버전>.tar` |
| 배포 | `./kasl ops deploy <별칭> localhost/<사이트>:<버전> [--db-image localhost/<사이트>-db:<버전>] [--maintenance] [--concurrent-statement-timeout <시간>] [--yes]` (운영 서버는 `--yes` 불가) |
| 명령 목록 | `./kasl --list` |

### 서버 (모든 운영자, 비밀번호 없이)

| 하려는 일 | 명령 |
| --- | --- |
| 점검 모드 | `maint on\|off\|status <사이트>` (`on <사이트> --until "YYYY-MM-DD HH:MM" --reason "…"`: 한국 시간의 끝 예정과 내용을 안내 화면에) |
| 확인 링크 | `kasl-cmd <사이트> issue-preview-link --reason="…" [--valid-for=2h] [--label=…]` |
| 확인 링크 거두기 | `kasl-cmd <사이트> revoke-preview-links --reason="…"` |
| 관리자 재설정 링크 | `kasl-cmd <사이트> issue-reset-link --username=<이름> --reason="…"` |
| IP 규칙 보기 | `kasl-cmd <사이트> list-ip-rules` |
| IP 임시 허용 | `kasl-cmd <사이트> allow-ip --ip=<주소> --until=<날짜> --reason="…"` |
| IP 규칙 모두 비우기 | `kasl-cmd <사이트> clear-ip-rules --reason="…"` |
| 이미지 사본 다시 만들기 | `kasl-cmd <사이트> regenerate-images --slot=<이름> --reason="…"` |
| 다시 적용 | `kasl-cmd <사이트> replay --since=<시각> [--dry-run] --reason="…"` |
| 스키마 변경 뒷정리 | `kasl-cmd <사이트> migrate-repair --reason="…" [--dry-run]` |
| 명령 목록 | `kasl-cmd <사이트> list-commands` |
| 배포 기록, 되돌리기 | `kasl-deploy status\|rollback <사이트>` |
| 패키지 찾기 | `kasl-sbom find <패키지> [버전]` (이 서버의 모든 사이트에서 운영 중 버전의 SBOM(이미지 포함)으로 찾습니다. [알림 받기와 장애 대응의 "취약점이 알려졌을 때"](08-alerts-incidents.md#취약점이-알려졌을-때)) |
| 서버 작업 결과 | `kasl-status show <사이트>` |
| 운영자 정기 작업의 결과 기록 | `kasl-status record <사이트> server-access-review\|restore-drill ok\|failed --message "…"` ([감사 로그 내보내기와 보관](07-audit-export.md), [백업과 복원](06-backup-restore.md)) |
| 접속 로그 보전 보기·꺼내기 | `kasl-log-preserve list <사이트>`, `kasl-log-preserve extract <사이트> <보류 번호> --from … --to … [--ip …] --reason …` ([서버 명령의 "접속 로그 보전"](05-server-commands.md#접속-로그-보전-수사기관에-낼-접속-로그-꺼내기)) |
| 비밀 값 확인 | `kasl-secret list <사이트>` |
| 사용하지 않는 비밀 값 삭제하기 | `kasl-secret rm <사이트> <이름>` (지금 사용하는 값은 삭제하지 않습니다) |
| 서비스와 컨테이너 상태 | `kasl-svc status <사이트> [<사이트>-app.service …]` |
| 서비스 다시 시작·시작·중지 | `kasl-svc restart\|start\|stop <사이트> <사이트>-app.service` |
| 로그 | `kasl-svc logs <사이트> <사이트>-app.service [--since -1h] [--lines <수>] [--follow]` |
| 백업 바로 실행 | `kasl-svc start <사이트> <사이트>-backup.service` |
| 감사 버킷 바로 업로드 | `kasl-svc start <사이트> <사이트>-audit-upload.service` |
| 호스트 알림 테스트 | `kasl-svc start <사이트> <사이트>-alert@test.service` |
| 사이트 설치(다시 실행) | `kasl-install-site <사이트> [--deploy-dir <폴더>] [--server-conf <파일>]` |
| 유닛 다시 채우기 | `kasl-render <사이트>` |
| 외부 DB 확인 | `kasl-db-check <사이트>` (자체 DBA가 운영하는 PostgreSQL을 사용하는 사이트. 외부 DB에 붙어 KASL의 조건을 갖췄는지 확인합니다. 아무것도 변경하지 않습니다) |

### 서버 (root 작업 운영자, `kasl`로 하는 일)

| 하려는 일 | 명령 |
| --- | --- |
| `kasl` 셸 열기 | `kasl-shell --reason "…"` (`exit`로 닫습니다) |
| `kasl`로 명령 하나 실행 | `kasl-shell --reason "…" -- <명령> [인자…]` |
| DB에 직접 접속(읽기만) | `kasl-db <사이트> --reason "…" [-- -c "<SQL>"]` ([서버 명령의 "DB에 직접 접속하기"](05-server-commands.md#db에-직접-접속하기)) |
| 실제 복구 | `restore recover <사이트> --reason "…"` ([백업과 복원](06-backup-restore.md)) |

### 서버 (root 작업 운영자, root로 하는 일)

| 하려는 일 | 명령 |
| --- | --- |
| 본 설정(다시 실행) | 보통은 운영자 PC의 `./kasl ops install server-tools <별칭>`. 서버에서 직접: `sudo /opt/kasl/server/server-setup --site <사이트> --name <별칭> --production <yes\|no> --size <규모> --provider <lightsail\|ec2> --wg-address 10.88.<번호>.1` (값은 `/etc/kasl/setup.conf`와 같게) |
| 설정 점검 | `sudo server-check <사이트>` |
| 운영자 목록 | `sudo server-operators` |
| 운영자 추가·제외 | `sudo server-operators add\|remove <계정>` ([서버 준비의 "운영자를 추가하거나 제외할 때"](02-server-setup.md#운영자를-추가하거나-제외할-때)) |
| 운영자의 권한·이름 변경 | `sudo server-operators change <계정> [--access service\|root] [--person "<이름>"]` |
| 운영자의 키 추가·삭제 | `sudo server-operators key add\|remove <계정> …` |
| 운영자의 임시 비밀번호 | `sudo server-operators password <계정>` |
| 운영자 권한 기록 | `sudo server-operators history [<계정>] [--all]` |
| 호스트 작업 로그 | `sudo journalctl -u kasl-malware-scan@<사이트>.service` |
| 서명 바로 업데이트 | `sudo systemctl start kasl-signature-update@<사이트>.service` |
| 국내 IP 목록 바로 업데이트 | `sudo systemctl start kasl-kr-ip-update@<사이트>.service` |

### 비상 수정

DB의 값을 직접 수정하는 것은 관리자 화면과 서버 명령으로 되지 않는 장애에서만, 개발자와 함께 합니다. 수정할 문장을 미리 정해 한 번에 실행하고, 대화형으로 들어가 수정하지 않습니다. 사유와 문장이 서버 접속기록에 남습니다(`kasl-shell`의 줄에 남습니다. `postgres`로 실행하므로 pgaudit 줄은 없습니다. `kasl-db`는 읽기만 할 수 있어 수정하지 못합니다).

```bash
kasl-shell --reason "<이유>" -- podman exec -i <사이트>-db psql -U postgres -d <사이트> -v ON_ERROR_STOP=1 -c "BEGIN; SET LOCAL ROLE app; <문장>; COMMIT;"
```

<!-- 확인 필요: 실제 서버에서 이 명령을 돌려 보지 않았다 -->

- `SET LOCAL ROLE app`은 앱이 가진 권한 안에서만 수정하게 합니다(감사 로그와 스키마는 수정하지 못합니다). 역할 이름에 접두어가 있으면(`site.conf`의 `DB_ROLE_PREFIX`) `<접두어>app`으로 입력합니다.
- 문장이 그대로 기록에 남으므로 이름·이메일 같은 개인정보를 포함하지 않고, 수정할 행은 번호(`WHERE id = …`)로 지정합니다.
- 수정한 뒤 무엇을 왜 수정했는지 장애 기록에 기록합니다.
- 외부 PostgreSQL을 사용하는 사이트는 DBA에게 같은 문장의 실행을 요청합니다.

## 파일 위치

| 파일 | 위치 |
| --- | --- |
| 배포 설정 사본 | `~kasl/.config/kasl/<사이트>/deploy/` |
| 서버마다 다른 값 | `~kasl/.config/kasl/<사이트>/server.conf` |
| 앱에 주는 비밀 아닌 값 | `~kasl/.config/kasl/<사이트>/app.env` |
| 현재 배포된 이미지 | `~kasl/.config/kasl/<사이트>/state/release.env` |
| 배포 기록 | `~kasl/.config/kasl/<사이트>/state/deployments.jsonl` |
| Quadlet 유닛 | `~kasl/.config/containers/systemd/<사이트>-*` |
| 점검 모드 표시 | `/srv/<사이트>/maint/on` |
| 작업 결과 | `/srv/<사이트>/status/<작업>.json` |
| 서버 안 백업 사본 | `/srv/<사이트>/backup/db/`, `/srv/<사이트>/backup/predeploy/` |
| 방문자 접속 로그 | `/srv/<사이트>/logs/access/` |
| sudo 명령 기록 | journald (`sudo journalctl -t sudo --since today`) |
| 이 서버의 기록(사이트, 별칭, 운영 서버인지, 규모, 방화벽 값) | `/etc/kasl/setup.conf` (root, `server-setup`이 기록합니다. 직접 수정하지 않습니다) |
| 서버 파일(운영자 PC) | 사이트 프로젝트의 `deploy/servers/<별칭>.conf` (이 PC에만, `.gitignore`) |
| 운영자 PC 설정(보관소 파일, YubiKey) | `~/.kasl/operator.conf` (Windows는 `%USERPROFILE%\.kasl\operator.conf`) |
| 운영자 PC의 배포 기록 | `~/.kasl/releases/<사이트>/deployments.log` |

## 작업 결과 파일의 결과 값

| 값 | 뜻 |
| --- | --- |
| `running` | 실행 중. 시작한 지 6시간이 넘은 것은 비정상 종료된 작업으로 봅니다 |
| `ok` | 성공. 이어진 실패를 알리는 작업(백신 엔진 업데이트, 접속기록 내보내기, 국내 IP 목록)은 한 번 실패해도 유예 시간 안이면 `ok`로 두고 설명에 실패를 기록합니다 |
| `failed` | 실패 |
| `rejected` | 거부(예: 국내 IP 목록의 변화 폭 초과) |

## 법령에 관한 참고

이 설명서에 소개한 법령(개인정보의 안전성 확보조치 기준 등)과 보관 기간은 KASL의 설계가 따르는 기준을 소개한 것이며 법률 자문이 아닙니다. 사이트에 적용되는 의무는 고객사가 확인합니다.

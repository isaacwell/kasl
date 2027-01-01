# 사이트의 스키마 변경

기능의 테이블은 여기에 `V<번호>__<기능>.sql`로 둡니다. 번호는 `V1`부터 배포한 순서대로 하나씩 올립니다(기능마다 따로 매기지 않습니다). `./kasl new feature`는 다음 번호로 만듭니다.

- 스키마는 `site`입니다. 테이블은 단수형 snake_case, 기본 키는 `id bigint generated always as identity`, 시각은 `timestamptz`.
- 한 번 배포한 파일은 수정하지 않습니다. 변경할 것이 있으면 새 파일을 추가합니다.
- 앱이 시작할 때가 아니라 배포의 `migrate` 단계에서 실행됩니다.
- 테이블을 오래 잠그거나 이전 버전의 앱과 함께 동작할 수 없는 변경은 squawk 검사가 차단합니다. 꼭 필요하면 파일 첫 줄에 `-- kasl:maintenance-required`를 작성합니다(점검 모드로 배포합니다). squawk의 무시 주석(`squawk-ignore`)은 사용할 수 없습니다.
- 적용한 뒤에도 이전 버전의 앱이 함께 동작하면 첫 줄에 `-- kasl:compatible-with-previous-app: <이유>`를 작성합니다. 아래 "무중단 배포와 표시"를 확인하세요.
- 테이블을 만들면 그 테이블의 보관 성격을 `RetentionTables` 빈으로 선언합니다(콘텐츠 종류의 엔티티 테이블은 자동). 선언 없는 테이블이 있으면 앱이 시작하지 않습니다. KASL 문서 `docs/recipes/modules.md` "테이블의 보관 성격".

## 무중단 배포와 표시

무중단 배포(`deploy/site.conf`의 `DEPLOY_STRATEGY=blue-green`)에서는 스키마를 변경한 뒤 이전 버전의 앱이 새 스키마에서 잠시 함께 동작합니다. 그래서 변경 파일의 첫 줄로 배포 방법을 정합니다.

| 첫 줄 | 배포 |
| --- | --- |
| `-- kasl:compatible-with-previous-app: <이유>` | 무중단으로 배포합니다. 이유가 없으면 표시가 없는 것으로 처리합니다 |
| `-- kasl:maintenance-required` | 점검 모드로 배포합니다 |
| 표시 없음 | 점검 모드로 배포합니다. `./kasl check code`가 해당 파일을 알립니다 |

무중단 배포를 선택하지 않았으면 호환 표시가 없어도 배포 방법이 달라지지 않습니다.

이전 버전의 앱과 함께 동작하는 변경은 **추가만** 하는 변경입니다: 새 테이블, NULL을 허용하거나 기본값이 있는 새 열, 새 색인. 열이나 테이블을 삭제하거나 이름을 변경할 때는 두 번에 나누어 배포합니다.

1. 첫 번째 배포: 새 열을 추가하고, 앱이 이전 열을 사용하지 않게 변경합니다.
2. 두 번째 배포: 이전 열을 삭제합니다. squawk가 삭제를 차단하므로 이 파일에는 `-- kasl:maintenance-required`를 작성합니다.

squawk 검사를 통과해도 다음 변경은 이전 버전의 앱이 함께 동작하는지 직접 확인한 뒤 표시합니다. squawk가 찾지 못합니다.

- `CREATE UNIQUE INDEX CONCURRENTLY`, `NOT VALID`로 추가한 제약과 `VALIDATE CONSTRAINT`: 이전 앱이 저장하는 값이 새 조건에 맞지 않으면 저장이 실패합니다.
- 트리거, `CREATE OR REPLACE FUNCTION`, `CREATE OR REPLACE VIEW`: 이전 앱이 저장하거나 조회하는 결과가 달라질 수 있습니다.
- `REVOKE`, `TRUNCATE`, `UPDATE`, `DELETE`: 이전 앱의 권한이나 데이터가 없어지거나 변경됩니다.
- `DROP INDEX CONCURRENTLY`, `ALTER COLUMN … SET DEFAULT`: 이전 앱의 조회가 느려지거나 저장되는 값이 달라질 수 있습니다.

이미 배포한 파일에는 표시를 추가하지 않습니다(체크섬이 달라져 다음 변경이 실패합니다). 표시 없이 배포한 파일은 다시 실행되지 않으므로 그대로 둡니다.

# 사이트의 스키마 변경

기능의 테이블은 여기에 `V<번호>__<기능>.sql`로 둡니다. 번호는 `V1`부터 배포한 순서대로 하나씩 올립니다(기능마다 따로 매기지 않습니다). `./kasl new feature`는 다음 번호로 만듭니다.

- 스키마는 `site`입니다. 테이블은 단수형 snake_case, 기본 키는 `id bigint generated always as identity`, 시각은 `timestamptz`.
- 한 번 배포한 파일은 수정하지 않습니다. 변경할 것이 있으면 새 파일을 추가합니다.
- 앱이 시작할 때가 아니라 배포의 `migrate` 단계에서 실행됩니다.
- 테이블을 오래 잠그는 변경은 squawk 검사가 차단합니다. 꼭 필요하면 파일 첫 줄에 `-- kasl:maintenance-required`를 작성합니다(점검 모드로 배포합니다).
- 테이블을 만들면 그 테이블의 보관 성격을 `RetentionTables` 빈으로 선언합니다(콘텐츠 종류의 엔티티 테이블은 자동). 선언 없는 테이블이 있으면 앱이 시작하지 않습니다. KASL 문서 `docs/recipes/modules.md` "테이블의 보관 성격".

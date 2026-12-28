# 업그레이드 테스트의 자료

`./kasl-repo test upgrade`가 씁니다.

| 파일 | 내용 |
| --- | --- |
| `seed.sql` | 기준선에 넣는 견본 데이터(가상 값). 지금 스키마에 맞춥니다 |
| `baselines/<버전>.sql` | 그 버전을 릴리스한 시점의 스키마와 견본 데이터(`pg_dump`의 글자 형식). 릴리스할 때 만들어 커밋하고, 그 뒤로 고치지 않습니다 |

첫 릴리스(`0.1.0`) 전에는 `baselines/`가 비어 있습니다. 그동안 `test upgrade`는 지금 스키마로 기준선을 그 자리에서 만들어 절차만 확인합니다(변경 없음).

릴리스할 때(태그를 붙이는 커밋에서):

```
./kasl-repo release freeze <버전>
```

이 명령이 차례로 ① 스키마 변경 SQL을 검사하고(squawk를 받지 못하면 실패) 통과하면 스키마 변경 파일을 "릴리스됨"으로 고정하고(`scripts/migrations-released.txt`) ② `baselines/<버전>.sql`을 만들고(PostgreSQL 컨테이너와 데모 실행 jar) ③ 템플릿 지문을 적고(`scripts/skeleton-released.txt`) ④ 사이트용 API 목록을 고정합니다(`scripts/public-api-released.txt`. 커밋된 목록이 지금 코드와 다르거나 깨지는 변경이 업그레이드 안내에 없으면 실패). 하나라도 실패하면 쓴 것을 되돌리고, 기준선이 이미 있는 버전이면 아무것도 하지 않습니다. 네 결과를 함께 커밋합니다. 다음 버전부터 `test upgrade`가 이 기준선에 새 스키마 변경을 얹어 봅니다.

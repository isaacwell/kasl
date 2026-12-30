import { defineFeature } from '@isaacwell/kasl/site';

/*
 * 동호회 등급의 공개 진입 파일. 방문자에게 보이는 화면은 없고, 관리자 회원 상세에 더하는 구역이 `./admin/index.ts`에 있다.
 * 사이트 선언(`src/site.ts`)의 `features`에 있어야 관리자 쪽도 등록된다.
 */
export default defineFeature({ id: 'club-grade', routes: [] });

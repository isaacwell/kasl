import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import { i18n } from '../../../i18n.ts';
import { ClubGradeSection } from './ClubGradeSection.tsx';

/** 동호회 등급의 관리자 쪽. 따로 둔 화면은 없고 관리자 회원 상세의 "회원 정보" 탭에 구역 하나를 더한다 */
export default defineFeatureAdmin({
  routes: [],
  memberDetailSections: [
    {
      id: 'club-grade',
      title: i18n.text('site.club-grade.title'),
      // 서버에 등록한 메뉴 키 (`ClubGradeFeature.MENU`). 조회 권한이 없는 관리자에게는 구역을 그리지 않는다
      menu: 'club-grade',
      component: ClubGradeSection,
    },
  ],
});

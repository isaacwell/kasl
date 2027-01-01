import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 동호회 등급 기능의 문구. 키는 `site.club-grade.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * 등급의 이름은 `site.club-grade.grade.<백엔드 ClubGrade의 상수>`다.
 */
export const koClubGrade = defineMessages({
  'site.club-grade.title': '동호회 등급',
  'site.club-grade.field': '등급',
  'site.club-grade.help': '관리자가 정하는 값입니다. 회원의 내 정보에는 보이지 않습니다.',
  'site.club-grade.none': '정하지 않음',
  'site.club-grade.grade.ASSOCIATE': '준회원',
  'site.club-grade.grade.REGULAR': '정회원',
  'site.club-grade.grade.STAFF': '운영진',
  'site.club-grade.save': '등급 저장',
});

export const enClubGrade: Dictionary<typeof koClubGrade> = {
  'site.club-grade.title': 'Club grade',
  'site.club-grade.field': 'Grade',
  'site.club-grade.help': 'Set by administrators. Members do not see it in their account.',
  'site.club-grade.none': 'Not set',
  'site.club-grade.grade.ASSOCIATE': 'Associate member',
  'site.club-grade.grade.REGULAR': 'Full member',
  'site.club-grade.grade.STAFF': 'Staff',
  'site.club-grade.save': 'Save grade',
};

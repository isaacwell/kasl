// 위반 견본: 고정 페이지가 기능의 관리자 내부 파일을 가져온다 (경계 둘을 한 번에 어긴다)
// eslint-disable-next-line kasl/feature-boundaries, kasl/no-admin-in-public -- 위반 견본
export { bAdmin } from '../../features/b/admin/api.ts';

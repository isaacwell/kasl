// 위반 견본: 공개 진입이 기능의 관리자 진입 파일을 가져온다
// eslint-disable-next-line kasl/no-admin-in-public -- 위반 견본
export { bAdmin } from '../features/b/admin/index.ts';

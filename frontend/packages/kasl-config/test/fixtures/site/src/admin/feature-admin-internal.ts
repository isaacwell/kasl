// 위반 견본: 관리자 진입이 기능의 관리자 내부 파일을 직접 가져온다
// eslint-disable-next-line kasl/feature-boundaries -- 위반 견본
export { bAdmin } from '../features/b/admin/api.ts';

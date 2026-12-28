// 위반 견본: 공개 화면 코드가 코어의 관리자 진입점을 가져온다
// eslint-disable-next-line kasl/no-admin-in-public -- 위반 견본
export type { AdminRoute } from '@isaacwell/kasl/admin';

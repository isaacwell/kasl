/**
 * `@isaacwell/kasl/commerce`: 주문·결제(선택 모듈 `kasl-commerce`)의 구매자 화면 (`docs/recipes/modules.md` "주문·결제").
 * 사이트 묶음 `commerce()`는 `@isaacwell/kasl/commerce/site`, 관리자 화면은 `@isaacwell/kasl/commerce/admin`에 있다.
 * 이 진입점은 `react-router`와 `@tanstack/react-query`가 있어야 한다.
 */
export { type CommerceRoutesOptions, createCommerceRoutes } from './routes.tsx';
export { type OrderPageName, ORDERS_PATH, orderPath } from './api.ts';

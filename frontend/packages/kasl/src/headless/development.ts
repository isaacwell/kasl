/**
 * Vite의 개발 서버와 테스트에서 참이다. Vite를 거치지 않으면 `env`가 없다. 개발할 때 드러나야 하는 잘못을 콘솔에 알릴 때만
 * 쓴다: 배포한 화면의 동작은 이 값으로 바꾸지 않는다
 */
export const isDevelopment = () => (import.meta as { env?: { DEV?: boolean } }).env?.DEV === true;

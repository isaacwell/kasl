import { kaslRealE2eConfig } from '@isaacwell/kasl-config/playwright';

// 실제 서버 E2E: 서버는 `./kasl test e2e`(또는 `./kasl start`)가 실행하고 `KASL_E2E_STACK` 파일로 주소를 알려 준다. 설정은 KASL 기본값을 쓴다
export default kaslRealE2eConfig();

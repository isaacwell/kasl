import { kaslRealE2eConfig } from '@isaacwell/kasl-config/playwright';

// 실제 서버 E2E: 서버는 저장소의 `./kasl-repo test e2e demo`(또는 `./kasl-repo demo start`)가 실행하고 `KASL_E2E_STACK` 파일로 알려 준다(설정은 KASL 기본값)
export default kaslRealE2eConfig();

import { type useKaslAdminT } from '../messages/index.ts';
import { ProblemCode, isApiError, isRateLimited } from '../../api/errors.ts';
import { WEBAUTHN_MESSAGE, WebAuthnError } from './webauthn.ts';

type T = ReturnType<typeof useKaslAdminT>;

/**
 * 인증 화면의 실패를 사람이 읽을 문구로 바꾼다. 원인만이 아니라 무엇을 하면 되는지를 적은 문구를 고른다.
 *
 * - 패스키 호출 실패: 이유별 문구
 * - 로그인·재인증 실패: 사유를 구분하지 않는 한 문구(계정이 있는지, 잠겼는지 드러내지 않는다). 로그인 실패는 서버가 준 잠금 정책(횟수·시간)을 함께 적는다
 * - 횟수 제한: 기다릴 시간
 * - 그 밖: 서버가 풀어 보낸 글(`detail`), 없으면 일반 문구
 */
export function describeAuthError(error: unknown, t: T): string {
  if (error instanceof WebAuthnError) return t(WEBAUTHN_MESSAGE[error.reason]);
  if (isRateLimited(error)) {
    return error.retryAfter === undefined
      ? t('kasl.error.rateLimited')
      : t('kasl.error.rateLimitedFor', { minutes: Math.max(1, Math.ceil(error.retryAfter / 60)) });
  }
  if (isApiError(error)) {
    if (error.code === ProblemCode.loginFailed) {
      // 서버는 계정 상태와 관계없이 늘 같은 잠금 정책 값을 준다. 잠긴 줄 모르고 복구 코드를 써 남은 패스키를 잃지 않게 알린다
      const limit = error.problem['failureLimit'];
      const minutes = error.problem['lockMinutes'];
      return typeof limit === 'number' && typeof minutes === 'number'
        ? t('kasl.login.failed.locking', { limit, minutes })
        : t('kasl.login.failed');
    }
    if (error.code === ProblemCode.reauthFailed) return t('kasl.login.failed');
    if (error.kind === 'network') return t('kasl.error.network');
    if (error.kind === 'server') {
      return error.traceId === undefined
        ? t('kasl.error.server')
        : t('kasl.error.serverTrace', { traceId: error.traceId });
    }
    if (error.detail !== undefined) return error.detail;
  }
  return t('kasl.error.unknown');
}

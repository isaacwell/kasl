import type { useKaslAdminT } from '../messages/index.ts';
import {
  type ApiError,
  isApiError,
  isConflict,
  isReauthRequired,
  isSessionEnded,
} from '../../api/errors.ts';
import { describeAuthError } from '../auth/errors.ts';
import type { NoticeTone } from '../../ui/Alert.tsx';

type T = ReturnType<typeof useKaslAdminT>;

/**
 * 409를 알리는 글. 왜 실패했는지는 서버의 글(`detail`, 없으면 일반 문구)이 말하고, 화면이 한 일과 사용자가 할 일은
 * 화면의 글을 뒤에 붙인다.
 *
 * @param options 화면이 최신 내용을 이미 다시 불러왔는지(`reloaded`), 고치던 폼을 그대로 두었는지(`kept`). 아니면 새로 고쳐
 * 확인하라고 안내한다
 */
export function describeConflict(
  error: ApiError,
  t: T,
  { reloaded = false, kept = false }: DescribeManageErrorOptions,
): string {
  const reason = error.detail ?? t('kasl.manage.conflict');
  const next = kept
    ? t('kasl.content.conflict.status')
    : reloaded
      ? t('kasl.manage.conflict.reloaded')
      : t('kasl.manage.conflict.refresh');
  return `${reason} ${next}`;
}

export interface DescribeManageErrorOptions {
  /** 409를 받고 화면이 최신 내용을 이미 다시 불러왔는지 (`describeConflict`) */
  reloaded?: boolean;
  /** 409를 받고 고치던 폼을 그대로 두었는지. 화면 위쪽의 `ConflictNotice`로 안내한다 (`useHeldForms`) */
  kept?: boolean;
}

/** 실패를 알릴 문구와 색조. 세션이 끝난 경우는 null이다("로그아웃되었습니다" 창이 안내한다) */
export function describeManageError(
  error: unknown,
  t: T,
  options: DescribeManageErrorOptions = {},
): { message: string; tone: NoticeTone } | null {
  if (isSessionEnded(error)) return null;
  if (isReauthRequired(error))
    return { message: t('kasl.account.reauthCancelled'), tone: 'warning' };
  if (isConflict(error)) {
    // 다른 사람이 먼저 고쳤거나 지금 상태에서는 할 수 없는 작업이다
    return { message: describeConflict(error, t, options), tone: 'danger' };
  }
  if (isApiError(error, 'validation')) {
    const first = error.fieldErrors[0];
    if (first !== undefined) return { message: first.message, tone: 'danger' };
  }
  if (isApiError(error, 'forbidden') && error.detail !== undefined) {
    return { message: error.detail, tone: 'danger' };
  }
  return { message: describeAuthError(error, t), tone: 'danger' };
}

/**
 * 실패를 알리는 공통 함수(`useActionStatus().fail`, `useShowFailure`)가 받는 것을 글로 바꾼다. 화면이 정한 글이면 그대로 쓰고,
 * 서버 호출이 던진 오류면 `describeManageError`로 바꾼다.
 */
export function describeFailure(
  cause: unknown,
  t: T,
  options: DescribeManageErrorOptions = {},
): { message: string; tone: NoticeTone } | null {
  return typeof cause === 'string'
    ? { message: cause, tone: 'danger' }
    : describeManageError(cause, t, options);
}

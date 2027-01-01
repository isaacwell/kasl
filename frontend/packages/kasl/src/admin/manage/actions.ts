import { notifyManager } from '@tanstack/react-query';
import { useCallback, useRef, useState } from 'react';
import { isConflict } from '../../api/errors.ts';
import type { ActionStatusControl } from '../ActionStatus.tsx';
import { type ShowFailure, useFailureActions, useShowFailure } from '../Failure.tsx';
import { useNotify } from '../Notice.tsx';

export { describeConflict, describeManageError } from './describe-error.ts';

/**
 * 다시 불러온 결과가 화면에 닿을 때까지 기다린다. TanStack Query는 받은 결과를 컴포넌트에 바로 주지 않고 알림 차례
 * (`notifyManager`, 기본 `setTimeout(0)`)로 넘긴다: `refetch()`가 끝난 때에는 화면이 아직 옛 내용(옛 버전)이다.
 * 같은 차례에 뒤에 줄을 서면 그 알림과 그에 따른 그리기가 먼저 끝난다.
 */
export function reloadedResultsShown(): Promise<void> {
  return new Promise((resolve) => {
    notifyManager.schedule(resolve);
  });
}

export interface ManageActionOptions {
  /**
   * 409를 받았을 때. 최신 내용을 다시 불러오는 데 쓴다. 다 불러온 뒤에 알리고 작업을 끝낸다. `'kept'`로 끝나면 고치던 폼을 그대로
   * 두었다고 알린다(`useHeldForms().conflict`)
   */
  onConflict?: () => Promise<unknown>;
}

export interface ManageAction {
  /** 처리 중인지. 409를 받고 최신 내용을 다시 불러오는 동안도 참이다 */
  busy: boolean;
  /**
   * 결과를 본문 위 알림(성공)과 대화상자(실패)로 알리는 작업. 다른 화면으로 옮기면서 알리면 `keepOnNavigate`를 준다(`useNotify`와 같다)
   */
  run: (action: () => Promise<string | null>, options?: { keepOnNavigate?: boolean }) => void;
  /** 결과를 버튼 아래의 상태 줄(`useActionStatus()`)에 알리는 작업 */
  runAt: (
    status: Pick<ActionStatusControl, 'reset' | 'finish' | 'fail'>,
    action: () => Promise<string | null>,
  ) => void;
}

/**
 * 관리 화면의 변경 작업을 실행한다: 겹쳐 누르지 못하게 하고 결과를 알린다. 작업 함수가 돌려준 글이 성공 알림이다(null이면
 * 알리지 않는다). 자리는 둘이다.
 *
 * - `runAt(status, action)`: 누른 버튼이 그 자리에 남는 저장·처리. 결과를 버튼 아래의 상태 줄(`<ActionStatus>`)에 보인다. 본문 위
 *   알림은 긴 화면의 아래에서 누른 사람에게 보이지 않는다. 구역이 여럿이면 구역마다 상태 줄을 둔다. 대화상자에서 시작한 작업의
 *   실패는 `run`과 같다(그 대화상자 안이나 오류 대화상자).
 * - `run(action, { keepOnNavigate })`: 다른 화면으로 가거나, 행이 사라지거나, 초점이 제목으로 가는 처리. 성공은 본문 위 알림으로, 실패는
 *   대화상자로 알린다(`useShowFailure`: 대화상자가 열려 있으면 그 안에 보인다).
 *
 * 409의 "최신 내용을 다시 불러왔습니다"는 다시 불러온 내용이 화면에 그려진 뒤에 알리고, 그때까지 `busy`다.
 * 먼저 알리거나 `busy`를 풀면 그 글을 보고 다시 연 대화상자가 늦게 온 최신 내용으로 화면을 새로 그릴 때 닫히거나,
 * 낡은 버전으로 보내 또 409를 받는다. 화면은 `busy`인 동안 작업 버튼을 쓸 수 없게 한다.
 *
 * ```tsx
 * const { busy, run } = useManageAction({ onConflict: () => list.refetch() });
 * run(async () => {
 *   await api.close(row.id, row.version);
 *   await list.refetch();
 *   return t('site.course.closed');
 * });
 * ```
 */
export function useManageAction(options: ManageActionOptions = {}): ManageAction {
  const notify = useNotify();
  const showFailure = useShowFailure();
  const failures = useFailureActions();
  const [busy, setBusy] = useState(false);
  const running = useRef(false);
  const { onConflict } = options;

  const execute = useCallback(
    (
      action: () => Promise<string | null>,
      succeeded: (message: string) => void,
      failed: ShowFailure,
    ) => {
      if (running.current) return;
      running.current = true;
      setBusy(true);
      action()
        .then(
          (message) => {
            if (message !== null) succeeded(message);
          },
          async (error: unknown) => {
            // 다시 불러오기의 실패는 그 화면의 조회 오류 표시가 알린다
            const reloaded = isConflict(error) && onConflict !== undefined;
            let kept = false;
            if (reloaded) {
              kept = (await onConflict().catch(() => undefined)) === 'kept';
              await reloadedResultsShown();
            }
            failed(error, { reloaded, kept });
          },
        )
        .finally(() => {
          running.current = false;
          setBusy(false);
        });
    },
    [onConflict],
  );
  const run = useCallback(
    (action: () => Promise<string | null>, { keepOnNavigate = false } = {}) => {
      execute(
        action,
        (message) => {
          notify(message, { keepOnNavigate });
        },
        showFailure,
      );
    },
    [execute, notify, showFailure],
  );
  const runAt = useCallback(
    (
      status: Pick<ActionStatusControl, 'reset' | 'finish' | 'fail'>,
      action: () => Promise<string | null>,
    ) => {
      if (running.current) return;
      // 앞의 결과를 지운다. 처리 중이라는 글은 화면이 `busy`로 보인다
      status.reset();
      const inDialog = failures?.hasDialog() === true;
      execute(
        action,
        status.finish,
        inDialog
          ? showFailure
          : (error, reloading) => {
              status.fail(error, { as: 'action', ...reloading });
            },
      );
    },
    [execute, failures, showFailure],
  );

  return { busy, run, runAt };
}

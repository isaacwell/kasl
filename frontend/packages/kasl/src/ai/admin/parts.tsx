import { useAiAdminT } from './messages/index.ts';
import { type ReactNode, useCallback, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { InfoIcon } from '../../admin/icons.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { isSessionEnded } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { AI_STATUS_URL } from './api.ts';
import { describeAiError, personalDataNames, personalDataOf } from '../errors.ts';

/** 모든 AI 결과에 붙는 표시: "AI가 만든 내용" (응답의 `aiGenerated`) */
export function AiGeneratedBadge() {
  const t = useAiAdminT();
  return (
    <StatusBadge tone="info" icon={InfoIcon}>
      {t('kasl.ai.generated')}
    </StatusBadge>
  );
}

/** 결과와 함께 온 개인정보 처리 안내: 가려서 보낸 종류, 사람이 확인하고 보낸 종류 */
export function PersonalDataNote({
  masked,
  confirmed,
}: {
  masked: readonly string[];
  confirmed: readonly string[];
}) {
  const t = useAiAdminT();
  if (masked.length === 0 && confirmed.length === 0) return null;
  return (
    <p className="text-text-muted">
      {masked.length > 0 && t('kasl.ai.masked', { kinds: personalDataNames(masked, t) })}
      {masked.length > 0 && confirmed.length > 0 && ' '}
      {confirmed.length > 0 && t('kasl.ai.confirmed', { kinds: personalDataNames(confirmed, t) })}
    </p>
  );
}

export interface AiCall {
  /** 요청을 시작해 아직 끝나지 않았는지(개인정보 확인을 기다리는 동안 포함). 버튼을 막는 데 쓴다 */
  busy: boolean;
  /** AI의 답을 기다리는 중인지. 개인정보 확인을 묻는 동안은 아직 보내지 않았으므로 거짓이다: "작성하고 있습니다"를 보이는 데 쓴다 */
  waiting: boolean;
  /** 실패한 이유(화면에 보일 글). 없으면 null */
  failure: string | null;
  /** 실패 안내를 직접 세운다(보내기 전의 검사에서 걸렸을 때). 화면 낭독기에도 알린다 */
  fail: (message: string) => void;
  clear: () => void;
  /**
   * 요청을 보낸다. 성공하면 결과를, 실패했거나 사람이 보내지 않기로 했으면 null을 돌려준다.
   * `send`는 사람이 개인정보를 확인했는지(`personalDataConfirmed`)를 받는다.
   */
  run: <Result>(send: (confirmed: boolean) => Promise<Result>) => Promise<Result | null>;
  /** 개인정보 확인 대화상자. 화면에 함께 그린다 */
  dialog: ReactNode;
}

/**
 * AI 요청 하나의 진행과 실패, 그리고 **개인정보 확인 흐름**을 맡는다.
 *
 * 서버가 입력에서 개인정보로 보이는 값을 찾으면 보내지 않고 422 `ai-personal-data`를 준다.
 * - `confirmable`이 참(전화번호, 이메일): 무엇이 들어 있는지 알리고 묻는다. [확인하고 보내기]를 눌러야
 *   `personalDataConfirmed: true`로 다시 보낸다. 취소하면 아무것도 보내지 않는다.
 * - 거짓(주민등록번호 등 고유식별정보, 카드번호): 보낼 수 없다고 알린다. 다시 보내는 길이 없다.
 *
 * 그 밖의 실패(503 `ai-unavailable`, 429 `ai-limit-exceeded`, 422 `ai-refused`, 502 `ai-invalid-output`)는
 * 이유별 글로 `failure`에 담고 알림 영역으로 읽힌다. 겹쳐 누른 요청은 보내지 않는다.
 */
export function useAiCall(): AiCall {
  const t = useAiAdminT();
  const queryClient = useQueryClient();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const [asking, setAsking] = useState<{ kinds: string[]; answer: (ok: boolean) => void } | null>(
    null,
  );
  const running = useRef(false);

  const fail = useCallback((message: string) => {
    setFailure(message);
    announce(message, 'assertive');
  }, []);
  const clear = useCallback(() => {
    setFailure(null);
  }, []);

  const run = useCallback(
    async <Result,>(send: (confirmed: boolean) => Promise<Result>): Promise<Result | null> => {
      if (running.current) return null;
      running.current = true;
      setBusy(true);
      setFailure(null);
      // 결과를 받으면 "오늘 사용한 AI 요청" 수가 바뀐다. 거부된 요청 뒤에는 다시 받지 않는다: 그사이 멈췄으면 부품이 사라져 안내를 읽지 못한다
      const counted = (result: Result): Result => {
        void queryClient.invalidateQueries({ queryKey: apiKey(AI_STATUS_URL) });
        return result;
      };
      try {
        try {
          return counted(await send(false));
        } catch (error) {
          const found = personalDataOf(error);
          if (found?.confirmable !== true) throw error;
          const ok = await new Promise<boolean>((answer) => {
            setAsking({ kinds: found.kinds, answer });
          });
          setAsking(null);
          if (!ok) {
            announce(t('kasl.ai.personalData.notSent'));
            return null;
          }
          return counted(await send(true));
        }
      } catch (error) {
        // 세션이 끝났으면 로그인 화면으로 가는 중이다
        if (!isSessionEnded(error)) fail(describeAiError(error, t));
        return null;
      } finally {
        running.current = false;
        setBusy(false);
      }
    },
    [fail, queryClient, t],
  );

  const dialog = (
    <ConfirmDialog
      open={asking !== null}
      title={t('kasl.ai.personalData.title')}
      description={t('kasl.ai.personalData.body', {
        kinds: personalDataNames(asking?.kinds ?? [], t),
      })}
      confirmLabel={t('kasl.ai.personalData.confirm')}
      cancelLabel={t('kasl.ai.personalData.cancel')}
      onConfirm={() => asking?.answer(true)}
      onCancel={() => asking?.answer(false)}
    />
  );
  return { busy, waiting: busy && asking === null, failure, fail, clear, run, dialog };
}

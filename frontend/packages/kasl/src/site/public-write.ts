import { useCallback, useRef, useState } from 'react';
import { type ApiClient, type DownloadedFile, api } from '../api/client.ts';
import { isApiError, isRateLimited } from '../api/errors.ts';
import { unplacedFieldErrorText } from '../headless/form.ts';
import { useKaslT } from '../i18n/react.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';

/** 이보다 오래 기다려야 하면 하루의 한도를 넘은 것이다(짧은 구간의 한도는 길어야 60분) */
const HOUR = 3600;

export interface PublicWrite {
  /** 보내고 JSON 결과를 받는다. 실패는 `ApiError`로 던진다 */
  send: <Result>(body: unknown) => Promise<Result>;
  /** 보내고 파일 결과를 받는다. 저장은 `saveBlob`(`@isaacwell/kasl/api`)으로 한다. 실패는 `ApiError`로 던진다 */
  download: (body: unknown) => Promise<DownloadedFile>;
  /** 응답을 기다리는 중인지. 버튼은 초점을 잃지 않게 `disabled` 대신 `aria-disabled`로 막는다 */
  sending: boolean;
  /**
   * 실패를 방문자에게 보일 글로 바꾼다. 실패하지 않았으면(null) null이다. 던져진 오류와 `useForm`의 `submitError`를 모두 받는다.
   * 화면 낭독기가 읽도록 `<p role="alert">`에 그린다.
   */
  failureText: (error: unknown) => string | null;
}

/**
 * 로그인하지 않은 방문자가 부르는 사이트의 쓰기 API(백엔드의 `@PublicWrite`, `/api/public/site/…`)를 부른다.
 *
 * CSRF 토큰과 화면의 언어를 붙여 JSON으로 보낸다. `fetch`를 직접 부르면 토큰이 없어 403이다.
 * 개인정보를 받아 저장하는 것은 이것이 아니라 공개 폼(`PublicForm`)으로 만든다.
 *
 * @param url API 주소. `/api/public/site/`로 시작한다
 */
export function usePublicWrite(
  url: string,
  { client = api }: { client?: ApiClient } = {},
): PublicWrite {
  const t = useKaslT();
  const apiUrl = useApiUrl();
  const [sending, setSending] = useState(false);
  // 앞의 응답을 기다리는 동안 하나를 더 보내도 마지막 것이 끝날 때까지 보내는 중이다
  const pending = useRef(0);

  const track = useCallback(async <Result>(run: () => Promise<Result>): Promise<Result> => {
    pending.current += 1;
    setSending(true);
    try {
      return await run();
    } finally {
      pending.current -= 1;
      if (pending.current === 0) setSending(false);
    }
  }, []);

  const send = useCallback(
    <Result>(body: unknown) => track(() => client.post<Result>(apiUrl(url), body)),
    [apiUrl, client, track, url],
  );
  const download = useCallback(
    (body: unknown) => track(() => client.download(apiUrl(url), { body })),
    [apiUrl, client, track, url],
  );

  const failureText = useCallback(
    (error: unknown): string | null => {
      if (error === null || error === undefined) return null;
      if (isRateLimited(error)) {
        const { retryAfter } = error;
        if (retryAfter === undefined) return t('kasl.publicWrite.failed.rateLimited');
        return retryAfter > HOUR
          ? t('kasl.publicWrite.failed.rateLimitedForHours', {
              hours: Math.ceil(retryAfter / HOUR),
            })
          : t('kasl.publicWrite.failed.rateLimitedFor', {
              minutes: Math.max(1, Math.ceil(retryAfter / 60)),
            });
      }
      if (isApiError(error)) {
        if (error.status === 413) return t('kasl.publicWrite.failed.tooLarge');
        if (error.kind === 'validation') {
          return error.fieldErrors.map(({ message }) => message).join(' ');
        }
        // 4xx의 까닭은 서버가 방문자의 언어로 적어 보낸다
        if (error.status >= 400 && error.status < 500 && error.detail !== undefined) {
          return error.detail;
        }
      }
      return unplacedFieldErrorText(error) ?? t('kasl.publicWrite.failed.generic');
    },
    [t],
  );

  return { send, download, sending, failureText };
}

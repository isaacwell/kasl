/**
 * WebKit이 스스로 남기는 진단 글인지: 같은 출처의 `fetch`가 페이지 이동(`page.goto`·새로 고침)으로 끊기면 WebKit은
 * 그 요청의 Promise를 앱이 처리했어도 "Fetch API cannot load <주소> due to access control checks."를 자바스크립트 출처의
 * 콘솔 오류로 남기고, Playwright는 WebKit의 그런 오류를 모두 `weberror`로 올린다. 같은 출처 요청에는 CORS 검사가 없으므로
 * 이 글은 요청이 끊겼다는 뜻일 뿐 앱의 오류가 아니다(크로미엄·파이어폭스는 남기지 않는다).
 *
 * Playwright는 WebKit이 호출 위치를 함께 줄 때만 `stack`의 첫 줄에 원래 글을 남긴다. 주지 않으면 `stack`이 비고, 글을 첫
 * `:`에서 이름과 메시지로 갈라 "Fetch API cannot load http: /localhost:…"처럼 깨진 형태가 된다. 두 형태를 모두 읽는다.
 * 앱이 처리하지 않은 거부("Unhandled Promise Rejection: …")와 다른 출처의 주소(진짜 CORS 실패일 수 있다)는 세게 둔다.
 */
export function isWebKitCancelledSameOriginFetch(
  browserName: string,
  error: Error,
  baseURL: string | undefined,
): boolean {
  if (browserName !== 'webkit' || baseURL === undefined) return false;
  const url = cancelledFetchUrl(error);
  if (url === null) return false;
  try {
    return new URL(url).origin === new URL(baseURL).origin;
  } catch {
    return false;
  }
}

const SUFFIX = ' due to access control checks.';

function cancelledFetchUrl(error: Error): string | null {
  const first = (error.stack ?? '').split('\n')[0] ?? '';
  const whole = new RegExp(`^Fetch API cannot load (\\S+)${escape(SUFFIX)}$`).exec(first);
  if (whole?.[1] !== undefined) return whole[1];
  const broken = new RegExp(`^Fetch API cannot load (https?): (/\\S+)${escape(SUFFIX)}$`).exec(
    String(error),
  );
  if (broken?.[1] !== undefined && broken[2] !== undefined) return `${broken[1]}:/${broken[2]}`;
  return null;
}

function escape(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

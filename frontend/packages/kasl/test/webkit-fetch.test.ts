import { describe, expect, it } from 'vitest';
import { isWebKitCancelledSameOriginFetch } from '../src/testing/webkit-fetch.ts';

const BASE = 'http://localhost:18402';
const TEXT =
  'Fetch API cannot load http://localhost:18402/api/admin/editor/video-providers due to access control checks.';

/** Playwright가 WebKit의 콘솔 오류에서 만드는 오류: 글을 첫 `:`에서 이름과 메시지로 가른다 */
function playwrightError(text: string, withStack: boolean): Error {
  const index = text.indexOf(':');
  const error = new Error(text.substring(index + 2));
  error.name = text.slice(0, index);
  error.stack = withStack ? `${text}\n    at f (${BASE}/assets/app.js:2:100)` : '';
  return error;
}

describe('isWebKitCancelledSameOriginFetch', () => {
  it('같은 출처의 끊긴 fetch: 호출 위치가 있는 형태와 없어 깨진 형태를 모두 뺀다', () => {
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(TEXT, true), BASE)).toBe(
      true,
    );
    const broken = playwrightError(TEXT, false);
    expect(String(broken)).toBe(
      'Fetch API cannot load http: /localhost:18402/api/admin/editor/video-providers due to access control checks.',
    );
    expect(isWebKitCancelledSameOriginFetch('webkit', broken, BASE)).toBe(true);
  });

  it('다른 출처의 주소는 진짜 CORS 실패일 수 있어 센다', () => {
    const other = TEXT.replace('http://localhost:18402', 'https://cdn.example.org');
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(other, true), BASE)).toBe(
      false,
    );
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(other, false), BASE)).toBe(
      false,
    );
    const otherPort = TEXT.replace('18402', '18401');
    expect(
      isWebKitCancelledSameOriginFetch('webkit', playwrightError(otherPort, false), BASE),
    ).toBe(false);
  });

  it('앱이 처리하지 않은 거부는 센다', () => {
    const text = `Unhandled Promise Rejection: TypeError: ${TEXT}`;
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(text, true), BASE)).toBe(
      false,
    );
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(text, false), BASE)).toBe(
      false,
    );
  });

  it('WebKit이 아니거나 주소를 모르면 빼지 않는다', () => {
    for (const browser of ['chromium', 'firefox']) {
      expect(isWebKitCancelledSameOriginFetch(browser, playwrightError(TEXT, true), BASE)).toBe(
        false,
      );
    }
    expect(isWebKitCancelledSameOriginFetch('webkit', playwrightError(TEXT, true), undefined)).toBe(
      false,
    );
    expect(isWebKitCancelledSameOriginFetch('webkit', new Error('probe-thrown'), BASE)).toBe(false);
  });
});

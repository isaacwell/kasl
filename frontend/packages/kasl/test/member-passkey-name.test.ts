import { describe, expect, it } from 'vitest';
import { defaultPasskeyName } from '../src/member/extras.tsx';

describe('패스키 이름의 기본값 (입력란에 미리 채운다)', () => {
  it('운영체제와 브라우저 이름을 잇는다', () => {
    expect(
      defaultPasskeyName(
        'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36',
        '내 기기',
      ),
    ).toBe('Windows Chrome');
    expect(
      defaultPasskeyName(
        'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36 Edg/140.0.0.0',
        '내 기기',
      ),
    ).toBe('Windows Edge');
    expect(
      defaultPasskeyName(
        'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1',
        '내 기기',
      ),
    ).toBe('iPhone Safari');
    expect(
      defaultPasskeyName(
        'Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0',
        '내 기기',
      ),
    ).toBe('Linux Firefox');
  });

  it('알 수 없으면 일반 이름을 쓴다', () => {
    expect(defaultPasskeyName('', '내 기기')).toBe('내 기기');
  });
});

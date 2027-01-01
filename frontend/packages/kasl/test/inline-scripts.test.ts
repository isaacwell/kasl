// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { takeEarlyPresses } from '../src/headless/early-press.ts';
import {
  ADMIN_CONTRAST_STORAGE_KEY,
  EARLY_PRESS_ATTRIBUTE,
  MENU_OPEN_ATTRIBUTE,
  MENU_TOGGLE_ATTRIBUTE,
  PUBLIC_CONTRAST_STORAGE_KEY,
  THEME_STORAGE_KEY,
  WAIT_CLASS,
  WAIT_TIMEOUT,
  adminHeadScript,
  publicHeadScript,
} from '../src/theme/inline-scripts.ts';
import {
  applyPublicMoreContrast,
  applyThemeChoice,
  readPublicMoreContrast,
  readThemeChoice,
} from '../src/theme/theme.ts';

const root = document.documentElement;

function stubForcedColors(active: boolean): void {
  vi.stubGlobal(
    'matchMedia',
    vi.fn((query: string) => ({ matches: active && query === '(forced-colors: active)' })),
  );
}

/** 브라우저가 `<head>`의 인라인 스크립트를 실행하는 것처럼 실행한다 */
function run(script: string): void {
  // eslint-disable-next-line @typescript-eslint/no-implied-eval, @typescript-eslint/no-unsafe-call -- 인라인 스크립트의 실제 글자를 실행해 본다
  new Function(script)();
}

beforeEach(() => {
  vi.useFakeTimers();
  stubForcedColors(false);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  localStorage.clear();
  root.removeAttribute('data-theme');
  root.removeAttribute('data-contrast');
  root.className = '';
  document.head.replaceChildren();
  document.body.replaceChildren();
});

describe('준비되기 전에 누른 펼침 버튼', () => {
  const button = () => {
    const element = document.createElement('button');
    element.setAttribute(EARLY_PRESS_ATTRIBUTE, '');
    element.innerHTML = '<span>메뉴</span>';
    document.body.append(element);
    return element;
  };

  it('좁은 화면의 메뉴 버튼은 기다리지 않고 바로 다음의 메뉴를 펼친다', () => {
    run(publicHeadScript({ theme: false }));
    const [target, other] = [button(), button()];
    target.setAttribute(MENU_TOGGLE_ATTRIBUTE, '');
    const [panel, plain] = [document.createElement('div'), document.createElement('div')];
    target.after(panel);
    other.after(plain);
    target.click();
    other.click();
    expect(panel.hasAttribute(MENU_OPEN_ATTRIBUTE)).toBe(true);
    expect(target.getAttribute('aria-expanded')).toBe('true');
    expect(plain.hasAttribute(MENU_OPEN_ATTRIBUTE)).toBe(false);
  });

  it('여러 번 눌러도 준비된 뒤 한 번만 누르고, 그 뒤의 누름은 기억하지 않는다', () => {
    run(publicHeadScript({ theme: false }));
    const target = button();
    target.querySelector('span')?.click();
    target.click();
    const pressed = vi.fn();
    target.addEventListener('click', pressed);

    takeEarlyPresses()();
    expect(pressed).toHaveBeenCalledOnce();

    target.click();
    takeEarlyPresses()();
    expect(pressed).toHaveBeenCalledTimes(2);
  });

  it('표시가 없는 버튼과 화면에서 사라진 버튼은 누르지 않는다', () => {
    run(publicHeadScript({ theme: false }));
    const plain = button();
    plain.removeAttribute(EARLY_PRESS_ATTRIBUTE);
    const gone = button();
    plain.click();
    gone.click();
    gone.remove();
    const pressed = vi.fn();
    plain.addEventListener('click', pressed);
    gone.addEventListener('click', pressed);

    takeEarlyPresses()();
    expect(pressed).not.toHaveBeenCalled();
  });
});

describe('공개 화면 인라인 스크립트', () => {
  it('저장된 테마 선택을 data-theme으로 적용한다', () => {
    localStorage.setItem(THEME_STORAGE_KEY.public, 'dark');

    run(publicHeadScript({ theme: true }));

    expect(root.getAttribute('data-theme')).toBe('dark');
  });

  it('선택이 없으면 data-theme을 붙이지 않는다 (CSS가 기기 설정을 따른다)', () => {
    run(publicHeadScript({ theme: true }));

    expect(root.hasAttribute('data-theme')).toBe(false);
  });

  it('알 수 없는 값은 적용하지 않는다', () => {
    localStorage.setItem(THEME_STORAGE_KEY.public, 'sepia');

    run(publicHeadScript({ theme: true }));

    expect(root.hasAttribute('data-theme')).toBe(false);
  });

  it('Windows 대비 테마가 켜져 있으면 저장된 선택을 적용하지 않는다', () => {
    localStorage.setItem(THEME_STORAGE_KEY.public, 'dark');
    stubForcedColors(true);

    run(publicHeadScript({ theme: true }));

    expect(root.hasAttribute('data-theme')).toBe(false);
  });

  it('다크 모드를 끈 사이트의 스크립트는 테마를 건드리지 않는다', () => {
    localStorage.setItem(THEME_STORAGE_KEY.public, 'dark');

    run(publicHeadScript({ theme: false }));

    expect(root.hasAttribute('data-theme')).toBe(false);
    expect(publicHeadScript({ theme: false })).not.toContain(THEME_STORAGE_KEY.public);
  });

  it('방문자가 고른 "선명하게"를 data-contrast로 적용한다. 다크 모드를 끈 사이트도 같다', () => {
    for (const theme of [true, false]) {
      localStorage.setItem(PUBLIC_CONTRAST_STORAGE_KEY, 'more');
      run(publicHeadScript({ theme }));
      expect(root.getAttribute('data-contrast')).toBe('more');
      root.removeAttribute('data-contrast');
    }
  });

  it('관리자 화면의 "선명하게"는 공개 화면에 옮겨 오지 않는다. Windows 대비 테마에서는 적용하지 않는다', () => {
    localStorage.setItem(ADMIN_CONTRAST_STORAGE_KEY, 'more');
    run(publicHeadScript({ theme: true }));
    expect(root.hasAttribute('data-contrast')).toBe(false);

    localStorage.setItem(PUBLIC_CONTRAST_STORAGE_KEY, 'more');
    stubForcedColors(true);
    run(publicHeadScript({ theme: true }));
    expect(root.hasAttribute('data-contrast')).toBe(false);
  });

  it('서버 본문을 숨기는 표시를 붙이고 3초 뒤에 무조건 푼다', () => {
    run(publicHeadScript({ theme: true }));
    expect(root.classList.contains(WAIT_CLASS)).toBe(true);

    vi.advanceTimersByTime(WAIT_TIMEOUT - 1);
    expect(root.classList.contains(WAIT_CLASS)).toBe(true);

    vi.advanceTimersByTime(1);
    expect(root.classList.contains(WAIT_CLASS)).toBe(false);
  });

  it('스크립트 파일 받기에 실패하면 기다리지 않고 바로 푼다', () => {
    // Given
    run(publicHeadScript({ theme: true }));
    const script = document.createElement('script');
    document.head.append(script);

    // When: 자원 오류는 번지지 않으므로 스크립트가 잡는 단계(capture)에서 듣는지 본다
    script.dispatchEvent(new Event('error'));

    // Then
    expect(root.classList.contains(WAIT_CLASS)).toBe(false);
  });

  it('이미지 받기 실패에는 풀지 않는다', () => {
    run(publicHeadScript({ theme: true }));
    const image = document.createElement('img');
    document.head.append(image);

    image.dispatchEvent(new Event('error'));

    expect(root.classList.contains(WAIT_CLASS)).toBe(true);
  });

  it('저장소를 쓸 수 없어도 본문 숨김은 동작한다', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('denied', 'SecurityError');
    });

    run(publicHeadScript({ theme: true }));

    expect(root.classList.contains(WAIT_CLASS)).toBe(true);
  });

  it('</script 를 담지 않는다 (HTML에 그대로 넣는다)', () => {
    for (const script of [publicHeadScript({ theme: true }), adminHeadScript()]) {
      expect(script).not.toMatch(/<\/script/i);
    }
  });
});

describe('관리자 화면 인라인 스크립트', () => {
  it('관리자용 키의 선택을 적용하고 본문을 숨기지 않는다', () => {
    localStorage.setItem(THEME_STORAGE_KEY.public, 'light');
    localStorage.setItem(THEME_STORAGE_KEY.admin, 'dark');

    run(adminHeadScript());

    expect(root.getAttribute('data-theme')).toBe('dark');
    expect(root.classList.contains(WAIT_CLASS)).toBe(false);
  });

  it('"선명하게"를 골랐으면 data-contrast를 붙인다. Windows 대비 테마에서는 붙이지 않는다', () => {
    run(adminHeadScript());
    expect(root.hasAttribute('data-contrast')).toBe(false);

    localStorage.setItem(ADMIN_CONTRAST_STORAGE_KEY, 'more');
    run(adminHeadScript());
    expect(root.getAttribute('data-contrast')).toBe('more');

    root.removeAttribute('data-contrast');
    stubForcedColors(true);
    run(adminHeadScript());
    expect(root.hasAttribute('data-contrast')).toBe(false);
  });

  it('공개 화면의 스크립트와 내용이 다르다 (해시도 각각이다)', () => {
    expect(adminHeadScript()).not.toBe(publicHeadScript({ theme: true }));
  });
});

describe('applyThemeChoice', () => {
  it('선택을 저장하고 바로 적용한다', () => {
    applyThemeChoice('admin', 'dark');

    expect(localStorage.getItem(THEME_STORAGE_KEY.admin)).toBe('dark');
    expect(root.getAttribute('data-theme')).toBe('dark');
    expect(readThemeChoice('admin')).toBe('dark');
  });

  it('기기 설정을 고르면 저장한 값과 data-theme을 지운다', () => {
    applyThemeChoice('public', 'dark');

    applyThemeChoice('public', 'system');

    expect(localStorage.getItem(THEME_STORAGE_KEY.public)).toBeNull();
    expect(root.hasAttribute('data-theme')).toBe(false);
    expect(readThemeChoice('public')).toBe('system');
  });

  it('Windows 대비 테마에서는 저장만 하고 적용하지 않는다', () => {
    stubForcedColors(true);

    applyThemeChoice('public', 'dark');

    expect(localStorage.getItem(THEME_STORAGE_KEY.public)).toBe('dark');
    expect(root.hasAttribute('data-theme')).toBe(false);
  });
});

describe('applyPublicMoreContrast', () => {
  it('켜면 공개 화면 전용 키에 저장하고 data-contrast를 붙인다. 끄면 둘 다 지운다', () => {
    applyPublicMoreContrast(true);

    expect(localStorage.getItem(PUBLIC_CONTRAST_STORAGE_KEY)).toBe('more');
    expect(localStorage.getItem(ADMIN_CONTRAST_STORAGE_KEY)).toBeNull();
    expect(root.getAttribute('data-contrast')).toBe('more');
    expect(readPublicMoreContrast()).toBe(true);

    applyPublicMoreContrast(false);

    expect(localStorage.getItem(PUBLIC_CONTRAST_STORAGE_KEY)).toBeNull();
    expect(root.hasAttribute('data-contrast')).toBe(false);
    expect(readPublicMoreContrast()).toBe(false);
  });

  it('Windows 대비 테마에서는 저장만 하고 적용하지 않는다', () => {
    stubForcedColors(true);

    applyPublicMoreContrast(true);

    expect(localStorage.getItem(PUBLIC_CONTRAST_STORAGE_KEY)).toBe('more');
    expect(root.hasAttribute('data-contrast')).toBe(false);
  });
});

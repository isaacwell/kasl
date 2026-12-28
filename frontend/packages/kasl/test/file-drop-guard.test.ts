// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { guardFileDrops } from '../src/routing/file-drop-guard.ts';

/** jsdom에는 DataTransfer와 DragEvent가 없다. 방어가 읽는 값만 둔 이벤트를 만든다 */
function drag(type: 'dragover' | 'drop', files: number, types = ['Files']) {
  const event = new Event(type, { bubbles: true, cancelable: true });
  const dataTransfer = {
    types,
    items: Array.from({ length: files }, () => ({ kind: 'file' })),
    dropEffect: 'copy',
  };
  Object.defineProperty(event, 'dataTransfer', { value: dataTransfer });
  return { event, dataTransfer };
}

let release: () => void;

beforeEach(() => {
  document.body.innerHTML =
    '<p>글</p><input type="file" id="one"><input type="file" id="many" multiple>' +
    '<input type="file" id="off" disabled><input type="text" id="text">';
  release = guardFileDrops();
});

afterEach(() => {
  release();
  document.body.replaceChildren();
});

const at = (selector: string) => document.querySelector(selector) as HTMLElement;

describe('guardFileDrops', () => {
  it.each(['dragover', 'drop'] as const)(
    '파일을 받지 않는 자리의 %s는 기본 동작을 막고 놓을 수 없음으로 보인다',
    (type) => {
      for (const selector of ['p', '#text', '#off']) {
        const { event, dataTransfer } = drag(type, 1);
        at(selector).dispatchEvent(event);
        expect([selector, event.defaultPrevented, dataTransfer.dropEffect]).toEqual([
          selector,
          true,
          'none',
        ]);
      }
    },
  );

  it('파일 고르기 칸은 브라우저가 받게 두고, 하나만 받는 칸에 여러 개를 놓으면 막는다', () => {
    const outcome = (selector: string, files: number) => {
      const { event } = drag('drop', files);
      at(selector).dispatchEvent(event);
      return event.defaultPrevented;
    };
    expect([outcome('#one', 1), outcome('#many', 3), outcome('#one', 2)]).toEqual([
      false,
      false,
      true,
    ]);
  });

  it('글자를 끄는 것과 이미 처리한 놓기는 건드리지 않는다', () => {
    const text = drag('drop', 0, ['text/plain']);
    at('#text').dispatchEvent(text.event);
    const handled = drag('dragover', 1);
    at('p').addEventListener('dragover', (event) => {
      event.preventDefault();
    });
    at('p').dispatchEvent(handled.event);

    expect(text.event.defaultPrevented).toBe(false);
    expect(handled.dataTransfer.dropEffect).toBe('copy');
  });

  it('풀면 더 막지 않는다', () => {
    release();
    const { event } = drag('drop', 1);
    at('p').dispatchEvent(event);
    expect(event.defaultPrevented).toBe(false);
  });
});

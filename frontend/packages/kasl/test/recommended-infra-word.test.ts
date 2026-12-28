/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 관리자와 방문자는 "권장 인프라"가 무엇인지 모른다(사이트를 배포하는 개발자의 선택이다). 서버 구성에 따라 달라지는 것은 서버를 관리하는
 * 담당자에게 확인한다고 적는다. 서버가 만드는 초안과 문구는 백엔드의 `RecommendedInfraWordTest`가 본다.
 */
const dictionaries = import.meta.glob<Record<string, unknown>>('../src/**/messages/*.ts', {
  eager: true,
});

const WORD = /권장\s*인프라|recommended infra/iu;

describe('화면의 문구', () => {
  it('"권장 인프라"(영어 문구는 recommended infrastructure)라는 말이 없다', () => {
    const texts = Object.entries(dictionaries).flatMap(([file, exports]) =>
      Object.values(exports)
        .filter((value) => value !== null && typeof value === 'object')
        .flatMap((messages) =>
          Object.entries(messages as Record<string, unknown>).map(([key, text]) => ({
            name: `${file} ${key}`,
            // 자리 표시가 있는 문구는 함수일 수 있다
            text: typeof text === 'function' ? text.toString() : String(text),
          })),
        ),
    );
    expect(texts.length).toBeGreaterThan(2000);
    expect(texts.filter(({ text }) => WORD.test(text)).map(({ name }) => name)).toEqual([]);
  });
});

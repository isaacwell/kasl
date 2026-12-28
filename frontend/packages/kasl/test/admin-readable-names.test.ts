/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 관리자 화면의 문구가 종류 키(`member-post`)나 언어 태그(`en`)를 그대로 받지 않는지 본다. 관리자 문구 사전에서
 * `{type}`·`{locale}` 자리를 쓰는 키를 찾는다. 화면은 종류의 이름(`{typeName}`, `useTypeName`)과 언어의 이름(`{language}`,
 * `useLanguageName`)을 넣는다.
 */
const modules = import.meta.glob<Record<string, unknown>>(
  ['../src/admin/messages/{ko,en}*.ts', '../src/*/admin/messages/{ko,en}*.ts'],
  { eager: true },
);

/** 코드 그대로 받는 것이 맞는 키와 그 까닭. 새로 더할 때는 까닭을 적는다 */
const EXCEPTIONS: Readonly<Record<string, string>> = {};

const RAW_PLACEHOLDER = /\{\s*(type|locale)\s*[,}]/u;

function texts(value: unknown, key: string, found: [string, string][]): void {
  if (typeof value === 'string') {
    found.push([key, value]);
  } else if (value !== null && typeof value === 'object') {
    for (const [name, each] of Object.entries(value)) {
      texts(each, name, found);
    }
  }
}

describe('관리자 화면의 이름', () => {
  it('관리자 문구 사전을 찾는다', () => {
    const files = Object.keys(modules);
    expect(files.some((file) => file.includes('/moderation/admin/'))).toBe(true);
    expect(files.some((file) => file.includes('/src/admin/messages/ko.review.ts'))).toBe(true);
  });

  it('문구가 종류 키·언어 태그를 그대로 받지 않는다(예외는 까닭과 함께)', () => {
    const found: [string, string][] = [];
    for (const [file, exports] of Object.entries(modules)) {
      const keyed: [string, string][] = [];
      texts(exports, '', keyed);
      for (const [key, text] of keyed) {
        if (RAW_PLACEHOLDER.test(text) && EXCEPTIONS[key] === undefined) {
          found.push([`${file} ${key}`, text]);
        }
      }
    }
    expect(found).toEqual([]);
  });

  it('예외 목록에는 지금 있는 키만 둔다', () => {
    const keys = new Set<string>();
    for (const exports of Object.values(modules)) {
      const keyed: [string, string][] = [];
      texts(exports, '', keyed);
      for (const [key] of keyed) keys.add(key);
    }
    expect(Object.keys(EXCEPTIONS).filter((key) => !keys.has(key))).toEqual([]);
  });

  it('자리의 형식을 알아본다', () => {
    expect(RAW_PLACEHOLDER.test('{type} {id}번')).toBe(true);
    expect(RAW_PLACEHOLDER.test('{number}번 번역({locale})')).toBe(true);
    expect(RAW_PLACEHOLDER.test('{typeName} {id}번')).toBe(false);
    expect(RAW_PLACEHOLDER.test('언어: {language}')).toBe(false);
  });
});

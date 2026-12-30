import { useCallback, useSyncExternalStore } from 'react';

/**
 * 이번 로그인에서 본 할 일의 종류. 대시보드가 처리한 할 일의 수를 세는 기준이고, 이번 로그인(세션의 로그인 시각) 동안만 이
 * 브라우저에 기억한다(서버에는 상태가 없다). 할 일 구역이 더하고, 공개 준비 목록이 맡아 간 것은 그 목록이 뺀다.
 */
const PREFIX = 'kasl-dashboard-start:';

/** 저장소를 쓸 수 없을 때 이 화면을 연 동안만 기억하는 값 */
let memory: { key: string; raw: string } | null = null;
const listeners = new Set<() => void>();

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

function readRaw(key: string): string | null {
  try {
    return sessionStorage.getItem(key);
  } catch {
    return memory?.key === key ? memory.raw : null;
  }
}

function parse(raw: string | null): string[] {
  if (raw === null) return [];
  try {
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((kind) => typeof kind === 'string') : [];
  } catch {
    return [];
  }
}

function write(key: string, kinds: readonly string[]): void {
  const raw = JSON.stringify(kinds);
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const old = sessionStorage.key(index);
      if (old?.startsWith(PREFIX) === true && old !== key) sessionStorage.removeItem(old);
    }
    sessionStorage.setItem(key, raw);
  } catch {
    memory = { key, raw };
  }
  for (const listener of listeners) listener();
}

/** 이번 로그인에서 본 할 일의 종류. 본 차례대로다 */
export function useSeenTodos(loginAt: string): string[] {
  const read = useCallback(() => readRaw(PREFIX + loginAt), [loginAt]);
  return parse(useSyncExternalStore(subscribe, read, () => null));
}

/** 지금 보이는 할 일을 더한다. 이미 본 종류면 아무 일도 하지 않는다 */
export function addSeenTodos(loginAt: string, kinds: readonly string[]): void {
  const seen = parse(readRaw(PREFIX + loginAt));
  const next = [...new Set([...seen, ...kinds])];
  if (next.length !== seen.length) write(PREFIX + loginAt, next);
}

/** 처리한 것이 아니라 다른 목록이 맡아 간 할 일을 뺀다. 끝난 것으로 세지 않는다 */
export function forgetSeenTodos(loginAt: string, kinds: readonly string[]): void {
  const seen = parse(readRaw(PREFIX + loginAt));
  const next = seen.filter((kind) => !kinds.includes(kind));
  if (next.length !== seen.length) write(PREFIX + loginAt, next);
}

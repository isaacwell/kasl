import { describe, expect, it, vi } from 'vitest';
import { type QueueEvent, type QueueItem, UploadQueue } from '../src/admin/upload/queue.ts';
import { type UploadContext, UploadError } from '../src/editor/upload/types.ts';

interface Pending {
  file: File;
  context: UploadContext;
  resolve: (value: string) => void;
  reject: (reason: unknown) => void;
}

/** 손으로 끝내는 가짜 올리기: 부른 순서대로 쌓아 두고 테스트가 하나씩 끝낸다 */
function createHarness() {
  const pending: Pending[] = [];
  const events: QueueEvent<string>[] = [];
  let items: readonly QueueItem<string>[] = [];
  const upload = vi.fn(
    (file: File, context: UploadContext) =>
      new Promise<string>((resolve, reject) => {
        pending.push({ file, context, resolve, reject });
      }),
  );
  const queue = new UploadQueue<string>({
    upload,
    onChange: (next) => {
      items = next;
    },
    onEvent: (event) => events.push(event),
  });
  return {
    queue,
    upload,
    pending,
    events,
    states: () => items.map((item) => `${item.file.name}:${item.state}`),
  };
}

const file = (name: string) => new File(['x'], name);
/** 약속의 뒤처리(then, finally)가 돌 시간을 준다 */
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('UploadQueue: 한 번에 한 건씩 차례로 올린다', () => {
  it('여러 개를 넣어도 한 건만 보내고, 끝나면 다음 건을 보낸다', async () => {
    const { queue, upload, pending, states } = createHarness();

    queue.add([file('a.pdf'), file('b.pdf'), file('c.pdf')]);

    expect(upload).toHaveBeenCalledTimes(1);
    expect(states()).toEqual(['a.pdf:uploading', 'b.pdf:waiting', 'c.pdf:waiting']);

    pending[0]!.resolve('A');
    await settle();

    expect(upload).toHaveBeenCalledTimes(2);
    expect(states()).toEqual(['a.pdf:done', 'b.pdf:uploading', 'c.pdf:waiting']);
  });

  it('시작할 때마다 묶음에서 몇 번째인지 알리고, 모두 끝나면 결과를 한 번 알린다', async () => {
    const { queue, pending, events } = createHarness();

    queue.add([file('a.pdf'), file('b.pdf')]);
    pending[0]!.resolve('A');
    await settle();
    pending[1]!.resolve('B');
    await settle();

    expect(events.map((event) => event.type)).toEqual(['start', 'done', 'start', 'done', 'idle']);
    expect(events[0]).toMatchObject({ position: 1, total: 2 });
    expect(events[2]).toMatchObject({ position: 2, total: 2 });
    expect(events[4]).toEqual({ type: 'idle', done: 2, failed: 0 });
  });

  it('실패한 건은 이유를 남기고 다시 보내지 않으며, 다음 건은 이어서 보낸다', async () => {
    const { queue, upload, pending, events, states } = createHarness();

    queue.add([file('virus.pdf'), file('b.pdf')]);
    pending[0]!.reject(new UploadError('blocked'));
    await settle();
    pending[1]!.resolve('B');
    await settle();

    expect(upload).toHaveBeenCalledTimes(2);
    expect(states()).toEqual(['virus.pdf:failed', 'b.pdf:done']);
    expect(queue.items[0]).toMatchObject({ error: 'blocked' });
    expect(events.at(-1)).toEqual({ type: 'idle', done: 1, failed: 1 });
  });

  it('UploadError가 아닌 예외(연결 끊김 등)는 failed로 본다', async () => {
    const { queue, pending } = createHarness();

    queue.add([file('a.pdf')]);
    pending[0]!.reject(new TypeError('network'));
    await settle();

    expect(queue.items[0]).toMatchObject({ state: 'failed', error: 'failed' });
  });

  it('기다리는 건을 취소하면 보내지 않는다', async () => {
    const { queue, upload, pending, states } = createHarness();

    queue.add([file('a.pdf'), file('b.pdf')]);
    queue.cancel(queue.items[1]!.id);
    pending[0]!.resolve('A');
    await settle();

    expect(upload).toHaveBeenCalledTimes(1);
    expect(states()).toEqual(['a.pdf:done', 'b.pdf:canceled']);
  });

  it('보내는 중인 건을 취소하면 신호를 끊고 다음 건으로 넘어간다', async () => {
    const { queue, upload, pending, states, events } = createHarness();

    queue.add([file('a.pdf'), file('b.pdf')]);
    queue.cancel(queue.items[0]!.id);

    expect(pending[0]!.context.signal.aborted).toBe(true);
    pending[0]!.reject(new DOMException('aborted', 'AbortError'));
    await settle();

    expect(upload).toHaveBeenCalledTimes(2);
    expect(states()).toEqual(['a.pdf:canceled', 'b.pdf:uploading']);
    expect(events.some((event) => event.type === 'failed')).toBe(false);
  });

  it('진행률을 0~1로 받아 항목에 적는다', () => {
    const { queue, pending } = createHarness();

    queue.add([file('a.pdf')]);
    pending[0]!.context.onProgress?.(0.4);

    expect(queue.items[0]!.progress).toBe(0.4);
  });

  it('끝난 항목만 목록에서 뺄 수 있다', async () => {
    const { queue, pending } = createHarness();

    queue.add([file('a.pdf'), file('b.pdf')]);
    queue.dismiss(queue.items[0]!.id);
    expect(queue.items).toHaveLength(2);

    pending[0]!.resolve('A');
    await settle();
    queue.dismiss(queue.items[0]!.id);

    expect(queue.items.map((item) => item.file.name)).toEqual(['b.pdf']);
  });

  it('쉬다가 다시 넣으면 새 묶음으로 센다', async () => {
    const { queue, pending, events } = createHarness();

    queue.add([file('a.pdf')]);
    pending[0]!.resolve('A');
    await settle();
    queue.add([file('b.pdf')]);

    expect(events.at(-1)).toMatchObject({ type: 'start', position: 1, total: 1 });
  });
});

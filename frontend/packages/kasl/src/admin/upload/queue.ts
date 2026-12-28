import {
  type UploadContext,
  type UploadErrorCode,
  uploadErrorCode,
} from '../../editor/upload/types.ts';

export type QueueItemState = 'waiting' | 'uploading' | 'done' | 'failed' | 'canceled';

export interface QueueItem<Result> {
  id: number;
  file: File;
  state: QueueItemState;
  /** 0~1 */
  progress: number;
  /** `failed`일 때의 이유 */
  error?: UploadErrorCode;
  /** `done`일 때의 결과 */
  result?: Result;
}

/** 큐에서 일어난 일. 화면이 문구로 바꿔 알린다(큐는 문구를 모른다) */
export type QueueEvent<Result> =
  /** 한 건을 보내기 시작했다. `position`은 이번 묶음에서 몇 번째인지(1부터) */
  | { type: 'start'; item: QueueItem<Result>; position: number; total: number }
  | { type: 'done'; item: QueueItem<Result>; result: Result }
  | { type: 'failed'; item: QueueItem<Result>; error: UploadErrorCode }
  /** 기다리던 것이 모두 끝났다 */
  | { type: 'idle'; done: number; failed: number };

export interface UploadQueueOptions<Result> {
  upload: (file: File, context: UploadContext) => Promise<Result>;
  /** 항목이 바뀔 때마다 새 배열을 받는다 */
  onChange: (items: readonly QueueItem<Result>[]) => void;
  onEvent?: (event: QueueEvent<Result>) => void;
}

/**
 * 차례 올리기 큐. **한 번에 한 건씩** 보낸다.
 * 서버의 imaging이 한 번에 한 건만 처리하고, 큰 원본 두 건이 겹치면 메모리 초과로 죽는다.
 * 실패한 것은 자동으로 다시 보내지 않는다(같은 파일이 imaging을 다시 죽일 수 있다). 다시 올리려면 사용자가 다시 고른다.
 */
export class UploadQueue<Result> {
  readonly #options: UploadQueueOptions<Result>;
  #items: QueueItem<Result>[] = [];
  #nextId = 1;
  #running: { id: number; controller: AbortController } | null = null;
  /** 이번 묶음(쉬는 상태에서 다시 쉴 때까지)의 수 */
  #batch = { total: 0, started: 0, done: 0, failed: 0 };

  constructor(options: UploadQueueOptions<Result>) {
    this.#options = options;
  }

  get items(): readonly QueueItem<Result>[] {
    return this.#items;
  }

  /** 파일을 줄 끝에 세운다. 쉬고 있었으면 바로 첫 건을 보낸다 */
  add(files: readonly File[]): void {
    if (files.length === 0) return;
    for (const file of files) {
      this.#items.push({ id: this.#nextId, file, state: 'waiting', progress: 0 });
      this.#nextId += 1;
    }
    this.#batch.total += files.length;
    this.#emit();
    this.#pump();
  }

  /** 한 건을 취소한다. 보내는 중이면 끊고 다음 건으로 넘어간다 */
  cancel(id: number): void {
    const item = this.#items.find((candidate) => candidate.id === id);
    if (item === undefined || (item.state !== 'waiting' && item.state !== 'uploading')) return;
    const wasUploading = item.state === 'uploading';
    this.#update(id, { state: 'canceled' });
    if (wasUploading && this.#running?.id === id) this.#running.controller.abort();
    else this.#batch.total -= 1;
  }

  /** 모두 취소한다. 부품이 사라질 때 부른다 */
  cancelAll(): void {
    for (const item of [...this.#items]) this.cancel(item.id);
  }

  /** 끝난 항목(완료, 실패, 취소)을 목록에서 뺀다 */
  dismiss(id: number): void {
    const item = this.#items.find((candidate) => candidate.id === id);
    if (item === undefined || item.state === 'waiting' || item.state === 'uploading') return;
    this.#items = this.#items.filter((candidate) => candidate.id !== id);
    this.#emit();
  }

  #emit(): void {
    this.#options.onChange([...this.#items]);
  }

  #update(id: number, patch: Partial<QueueItem<Result>>): QueueItem<Result> | undefined {
    let updated: QueueItem<Result> | undefined;
    this.#items = this.#items.map((item) => {
      if (item.id !== id) return item;
      updated = { ...item, ...patch };
      return updated;
    });
    this.#emit();
    return updated;
  }

  #pump(): void {
    if (this.#running !== null) return;
    const next = this.#items.find((item) => item.state === 'waiting');
    if (next === undefined) {
      const { done, failed, started } = this.#batch;
      this.#batch = { total: 0, started: 0, done: 0, failed: 0 };
      if (started > 0) this.#options.onEvent?.({ type: 'idle', done, failed });
      return;
    }
    const controller = new AbortController();
    this.#running = { id: next.id, controller };
    this.#batch.started += 1;
    const item = this.#update(next.id, { state: 'uploading' }) ?? next;
    this.#options.onEvent?.({
      type: 'start',
      item,
      position: this.#batch.started,
      total: this.#batch.total,
    });
    void this.#run(item, controller);
  }

  async #run(item: QueueItem<Result>, controller: AbortController): Promise<void> {
    const canceled = () => controller.signal.aborted;
    try {
      const result = await this.#options.upload(item.file, {
        signal: controller.signal,
        onProgress: (fraction) => {
          if (!canceled()) this.#update(item.id, { progress: Math.min(1, Math.max(0, fraction)) });
        },
      });
      if (!canceled()) {
        this.#batch.done += 1;
        const done = this.#update(item.id, { state: 'done', progress: 1, result }) ?? item;
        this.#options.onEvent?.({ type: 'done', item: done, result });
      }
    } catch (error) {
      if (!canceled()) {
        const code = uploadErrorCode(error);
        this.#batch.failed += 1;
        const failed = this.#update(item.id, { state: 'failed', error: code }) ?? item;
        this.#options.onEvent?.({ type: 'failed', item: failed, error: code });
      }
    } finally {
      this.#running = null;
      this.#pump();
    }
  }
}

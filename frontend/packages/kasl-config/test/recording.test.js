import { afterEach, describe, expect, it, vi } from 'vitest';
import { kaslRecording } from '../config/playwright.js';

/** 기록 설정. 다시 돌릴 때 통과한 테스트는 스크린샷을 찍지 않는다(WebKit 스크린샷의 `<style>`이 CSP 위반으로 잡힌다) */
describe('kaslRecording', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('값이 없으면 실패한 테스트의 trace만 남긴다', () => {
    vi.stubEnv('KASL_E2E_RECORD', undefined);
    expect(kaslRecording()).toEqual({ trace: 'retain-on-failure', screenshot: 'off' });
  });

  it('off는 아무것도 남기지 않는다', () => {
    vi.stubEnv('KASL_E2E_RECORD', 'off');
    expect(kaslRecording()).toEqual({ trace: 'off', screenshot: 'off' });
  });

  it('on은 모든 trace와 실패한 테스트의 스크린샷만 남긴다', () => {
    vi.stubEnv('KASL_E2E_RECORD', 'on');
    expect(kaslRecording()).toEqual({ trace: 'on', screenshot: 'only-on-failure' });
  });

  it('모르는 값이면 멈춘다', () => {
    vi.stubEnv('KASL_E2E_RECORD', 'yes');
    expect(() => kaslRecording()).toThrow(/KASL_E2E_RECORD/);
  });
});

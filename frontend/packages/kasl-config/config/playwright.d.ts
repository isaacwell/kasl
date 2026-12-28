import type { PlaywrightTestConfig } from '@playwright/test';

/** Firefox의 입력 기록 자동 완성을 끄는 설정 (`playwright.js`) */
export declare const FIREFOX_PREFS: Readonly<Record<string, boolean>>;

/** trace·스크린샷 기록 설정. 환경 변수 `KASL_E2E_RECORD`(없음, `off`, `on`)로 고른다 (`playwright.js`) */
export declare function kaslRecording(): {
  trace: 'off' | 'on' | 'retain-on-failure';
  screenshot: 'off' | 'only-on-failure';
};

/** `KASL_E2E_STACK` 파일을 읽어 환경 변수로 옮긴다 */
export declare function readE2eStack(): Record<string, string>;

/** 실제 서버 E2E의 Playwright 설정 (`playwright.js`) */
export declare function kaslRealE2eConfig(overrides?: PlaywrightTestConfig): PlaywrightTestConfig;

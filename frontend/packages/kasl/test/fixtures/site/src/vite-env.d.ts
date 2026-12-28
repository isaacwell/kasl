interface ImportMetaEnv {
  /** 플러그인 검사용 스위치. 실제 사이트에는 없다 */
  readonly VITE_KASL_BREAK?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}

/** 라이선스 고지·검사 테스트용 가짜 패키지(vite.config.ts의 별칭) */
declare module '@kasl-fixture/extra';

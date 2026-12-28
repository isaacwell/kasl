/** 공개 화면의 다크 모드 (`kasl.theme.dark`). 관리자 화면은 이 값과 관계없이 항상 제공한다. */
export type PublicDarkMode = 'off' | 'system' | 'system-with-toggle';

/** 이미지 슬롯 하나 (`kasl.image-slots.<이름>`). 공개 화면은 기본 `sizes`와 비율을 정하는 데 쓴다. */
export interface ImageSlotConfig {
  /** 화면에 보이는 최대 폭(px) */
  displayWidth: number;
  /** 서버가 만들어 두는 사본의 폭(px) 목록 */
  variants: readonly number[];
  /** 고정 비율(`16:9`). 비율 규칙이 없으면 null */
  aspect: string | null;
}

/** 게시판 하나 (`kasl.board.boards`의 항목). 메뉴는 `{ board: slug }`로 가리킨다 */
export interface BoardConfig {
  /** 주소 이름. 공개 주소는 `/boards/<slug>`다 */
  slug: string;
  /** 켠 언어마다의 이름(언어 → 이름). 메뉴와 게시판 화면이 같은 이름을 쓴다 */
  name: Readonly<Record<string, string>>;
}

/**
 * 프론트 빌드가 쓰는 사이트 설정.
 *
 * 원본은 사이트의 yaml 하나이고, Gradle 플러그인이 빌드할 때 `src/generated/build-settings.ts`로 만들어 준다.
 * 손으로 고치지 않는다. 앱은 시작할 때 실행 설정과 이 값의 지문이 다르면 시작하지 않는다.
 * 관리자 주소 같은 실행 설정은 여기에 넣지 않는다(빌드 파일에 남으면 안 된다).
 */
export interface SiteConfig {
  i18n: {
    /** 기본 언어. 주소에 접두어가 붙지 않는다 (`kasl.i18n.default-locale`) */
    defaultLocale: string;
    /** 켜진 언어, BCP 47 표기 (`kasl.i18n.locales`, 예: `['ko', 'en', 'zh-Hans']`) */
    locales: readonly string[];
  };
  theme: {
    dark: PublicDarkMode;
  };
  /**
   * 물건이나 유료 서비스를 파는 사이트인지 (`kasl.legal.sales.kinds`가 `[none]`이 아니다). 참이면 빌드가 모든 화면
   * 아래쪽의 사업자 정보 표시를 확인한다. 팔지 않으면 적지 않는다
   */
  sells?: boolean;
  imageSlots: Readonly<Record<string, ImageSlotConfig>>;
  /** 게시판(`kasl.board.boards`, 적은 순서대로). 기본 게시판 모듈(`kasl-board`)을 쓰지 않는 사이트에는 없다 */
  boards?: readonly BoardConfig[];
}

/** 코어가 제공하는 기본 슬롯 (`docs/design-guide-site.md` "4. 이미지") */
export const defaultImageSlots = {
  hero: { displayWidth: 1280, variants: [960, 1440, 1920, 2560], aspect: null },
  content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
  gallery: { displayWidth: 1024, variants: [480, 960, 1440, 1920], aspect: null },
  portrait: { displayWidth: 320, variants: [480], aspect: '3:4' },
  logo: { displayWidth: 400, variants: [480], aspect: null },
} as const satisfies Record<string, ImageSlotConfig>;

/** yaml에 아무것도 적지 않은 사이트의 값: 한국어만, 공개 다크 모드 끔, 기본 슬롯 */
export const defaultSiteConfig: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko'] },
  theme: { dark: 'off' },
  imageSlots: defaultImageSlots,
};

/**
 * 사이트 설정이 프론트 빌드가 전제하는 모양인지 확인한다.
 * 생성 파일이 손으로 고쳐졌거나 옛 형식이면 빌드 첫머리에서 멈추게 하려는 것이다.
 *
 * @returns 문제 목록. 없으면 빈 배열
 */
export function validateSiteConfig(config: SiteConfig): string[] {
  const problems: string[] = [];
  const { defaultLocale, locales } = config.i18n;
  if (locales.length === 0) problems.push('i18n.locales가 비어 있습니다');
  if (!locales.includes(defaultLocale)) {
    problems.push(`i18n.defaultLocale "${defaultLocale}"이 i18n.locales에 없습니다`);
  }
  const prefixes = locales.map((locale) => locale.toLowerCase());
  if (new Set(prefixes).size !== prefixes.length) {
    problems.push('i18n.locales에 대소문자만 다른 언어가 겹칩니다');
  }
  for (const locale of locales) {
    try {
      if (new Intl.Locale(locale).toString() !== locale) {
        problems.push(`언어 "${locale}"은 BCP 47 표기가 아닙니다 (예: zh-Hans)`);
      }
    } catch {
      problems.push(`언어 "${locale}"을 해석할 수 없습니다`);
    }
  }
  if (!['off', 'system', 'system-with-toggle'].includes(config.theme.dark)) {
    problems.push(
      `theme.dark "${config.theme.dark}"은 off, system, system-with-toggle 중 하나여야 합니다`,
    );
  }
  return problems;
}

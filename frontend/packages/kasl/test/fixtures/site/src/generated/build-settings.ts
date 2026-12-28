// 실제 사이트에서는 Gradle 플러그인이 사이트 yaml에서 만든다. 손으로 고치지 않는다.
import type { SiteConfig } from '@isaacwell/kasl/site';

export const siteConfig: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  theme: { dark: 'system-with-toggle' },
  imageSlots: {
    content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
    logo: { displayWidth: 400, variants: [480], aspect: null },
  },
};

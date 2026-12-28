// application.yaml의 kasl.i18n, kasl.theme.dark, kasl.image-slots에서 만든 파일이다. 손으로 고치지 않는다.
import type { SiteConfig } from '@isaacwell/kasl/site';

export const siteConfig: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko'] },
  theme: { dark: 'off' },
  imageSlots: {
    hero: { displayWidth: 1280, variants: [960, 1440, 1920, 2560], aspect: null },
    content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
    gallery: { displayWidth: 1024, variants: [480, 960, 1440, 1920], aspect: null },
    portrait: { displayWidth: 320, variants: [480], aspect: '3:4' },
    logo: { displayWidth: 400, variants: [480], aspect: null },
  },
};

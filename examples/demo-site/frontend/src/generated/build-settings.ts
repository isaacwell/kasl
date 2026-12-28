// application.yaml의 kasl.i18n, kasl.theme.dark, kasl.image-slots, kasl.board.boards에서 만든 파일이다. 손으로 고치지 않는다.
import type { SiteConfig } from '@isaacwell/kasl/site';

export const siteConfig: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  theme: { dark: 'system-with-toggle' },
  imageSlots: {
    hero: { displayWidth: 1280, variants: [960, 1440, 1920, 2560], aspect: null },
    content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
    gallery: { displayWidth: 1024, variants: [480, 960, 1440, 1920], aspect: null },
    portrait: { displayWidth: 320, variants: [480], aspect: '3:4' },
    logo: { displayWidth: 400, variants: [480], aspect: null },
  },
  boards: [
    {
      slug: 'notice',
      name: {
        ko: '공지사항',
        en: 'Notices',
      },
    },
    {
      slug: 'press',
      name: {
        ko: '보도자료',
        en: 'Press releases',
      },
    },
    {
      slug: 'library',
      name: {
        ko: '자료실',
        en: 'Resources',
      },
    },
  ],
};

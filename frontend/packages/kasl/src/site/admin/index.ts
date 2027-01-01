/**
 * `@isaacwell/kasl/site/admin`: 사이트 선언의 관리자 쪽.
 *
 * 기능의 관리자 화면은 `src/features/<id>/admin/index.ts`가 `defineFeatureAdmin`으로 `default` 내보낸다.
 * Vite 플러그인이 만든 관리자 진입 파일이 그 파일들과 `src/site.ts`를 모아 `createSiteAdminApp`을 부른다:
 * 공개 번들은 관리자 코드에 닿지 않고(동적 import도 안 된다), 관리자 번들만 기능의 관리자 화면을 안다.
 */
import {
  type AdminApp,
  type AdminExtensions,
  type AdminNavItem,
  type MemberDetailSection,
  type TranslationType,
  createAdminApp,
} from '../../admin/index.ts';
import type { SiteConfig } from '../../config/site-config.ts';
import type { AdminRoute } from '../../routing/routes.ts';
import type { SiteDefinition, SiteModule } from '../define.ts';

/** 사이트 기능의 관리자 쪽 */
export interface FeatureAdmin {
  /** 관리자 메뉴 항목. `menu`를 적으면 이름·구역·순서는 서버의 메뉴 등록(`AdminMenu.site`)을 따른다 */
  nav?: readonly AdminNavItem[];
  routes: readonly AdminRoute[];
  /** "번역 만들기"가 아는 종류(종류 이름은 백엔드의 콘텐츠 종류 이름과 같다) */
  translations?: readonly TranslationType[];
  /** 관리자 회원 상세에 더하는 구역. 회원 모듈(`member()`)이 있어야 한다 */
  memberDetailSections?: readonly MemberDetailSection[];
}

/** 기능의 관리자 쪽을 선언한다 (`src/features/<id>/admin/index.ts`의 `default`) */
export function defineFeatureAdmin(admin: FeatureAdmin): FeatureAdmin {
  return admin;
}

/** 선택 모듈의 관리자 번들(`createBoardAdmin()` 등이 돌려주는 것) */
export interface ModuleAdmin {
  nav?: readonly AdminNavItem[];
  routes: readonly AdminRoute[];
  translations?: readonly TranslationType[];
  extensions?: AdminExtensions;
}

/** 선택 모듈의 관리자 번들을 불러오는 함수. 동적 import로 따로 묶인다 */
export type ModuleAdminLoader = (locales: readonly string[]) => Promise<ModuleAdmin>;

export interface SiteAdminOptions {
  /** 사이트 설정 (`src/generated/build-settings.ts`). 새 글·초대 메일의 언어를 고르는 칸에 쓴다 */
  config: SiteConfig;
  /** 기능 이름(폴더 이름) → 그 기능의 관리자 쪽. `defineSite({ features })`에 없는 기능은 쓰지 않는다 */
  features: Readonly<Record<string, FeatureAdmin>>;
  /**
   * 사이트가 쓰는 선택 모듈의 관리자 번들을 불러오는 함수. Vite 플러그인이 만든 관리자 진입 파일이 `src/site.ts`가 가져오는
   * 모듈(`@isaacwell/kasl/<모듈>/site`)의 것만 넘긴다: 쓰지 않는 모듈의 코드와 문구는 관리자 번들에 들어가지 않는다
   */
  modules?: Readonly<Partial<Record<SiteModule['id'], ModuleAdminLoader>>>;
}

/** 모듈들의 끼우는 부품을 합친다. 목록 자리(`settingsSections`)는 모듈 순서대로 이어 붙인다 */
export function mergeExtensions(parts: readonly AdminExtensions[]): AdminExtensions {
  const merged: AdminExtensions = Object.assign({}, ...parts) as AdminExtensions;
  const sections = parts.flatMap((part) => part.settingsSections ?? []);
  return sections.length === 0 ? merged : { ...merged, settingsSections: sections };
}

const SECTION_ID = /^[a-z0-9][a-z0-9-]*$/;

/** 기능들이 회원 상세에 더하는 구역을 선언 순서로 모은다. 회원 모듈이 없거나 이름이 겹치면 앱이 시작하지 않는다 */
function memberDetailSectionsOf(
  site: SiteDefinition,
  features: readonly FeatureAdmin[],
): readonly MemberDetailSection[] {
  const sections = features.flatMap((feature) => feature.memberDetailSections ?? []);
  if (sections.length > 0 && !(site.modules ?? []).some((module) => module.id === 'member')) {
    throw new Error(
      'memberDetailSections는 회원 모듈의 관리자 화면에 더하는 구역입니다. src/site.ts의 modules에 member()를 넣거나 구역을 삭제하세요',
    );
  }
  const seen = new Set<string>();
  for (const { id } of sections) {
    if (!SECTION_ID.test(id)) {
      throw new Error(
        `회원 상세 구역의 이름 "${id}"을 쓸 수 없습니다. 소문자와 숫자, -만 쓰세요(첫 글자는 소문자나 숫자)`,
      );
    }
    if (seen.has(id))
      throw new Error(`회원 상세 구역의 이름 "${id}"가 두 곳에 있습니다. 한쪽의 id를 바꾸세요`);
    seen.add(id);
  }
  return sections;
}

/**
 * 사이트 선언으로 관리자 앱을 만든다. 메뉴와 라우트는 모듈(선언 순서) → 기능(선언 순서) 차례다.
 * 메뉴의 이름과 순서는 서버의 메뉴 등록을 따르므로 이 순서는 메뉴 등록이 없는 항목에만 보인다.
 */
export async function createSiteAdminApp(
  site: SiteDefinition,
  options: SiteAdminOptions,
): Promise<AdminApp> {
  const locales = options.config.i18n.locales;
  const modules = await Promise.all(
    (site.modules ?? []).map((module) => {
      const load = options.modules?.[module.id];
      if (load === undefined) {
        throw new Error(
          `선택 모듈 ${module.id}의 관리자 번들이 없습니다. src/site.ts에서 이 모듈을 @isaacwell/kasl/${module.id}/site에서 가져오세요`,
        );
      }
      return load(locales);
    }),
  );
  const features = (site.features ?? []).flatMap((feature) => {
    const admin = options.features[feature.id];
    return admin === undefined ? [] : [admin];
  });
  const memberDetailSections = memberDetailSectionsOf(site, features);
  const parts = [...modules, ...features];
  return createAdminApp({
    // 로그인 전 화면과 머리글의 이름. 서버가 HTML에 적은 사이트 설정의 이름이 우선이고, 비었으면 이 이름이다
    siteName: site.name,
    nav: parts.flatMap((part) => part.nav ?? []),
    routes: parts.flatMap((part) => part.routes),
    // 코어의 콘텐츠 화면(팝업존)이 새 공지의 언어를 고를 때 쓴다
    locales,
    // 선택 모듈이 코어 화면에 끼우는 부품. 부품 하나짜리 자리는 뒤의 모듈이 덮고, 사이트 설정의 전용 구역은 이어 붙인다
    extensions: {
      ...mergeExtensions(modules.map((module) => module.extensions ?? {})),
      memberDetailSections,
    },
    translations: parts.flatMap((part) => part.translations ?? []),
  });
}

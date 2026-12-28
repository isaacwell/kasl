import { type ReactNode, useState } from 'react';
import {
  ALT_PROBLEM_MESSAGE,
  type Attachment,
  AttachmentList,
  Button,
  DEFAULT_IMAGE_LIMITS,
  EMPTY_IMAGE_FIELD,
  FileDropzone,
  type ImageFieldValue,
  type ImageSlotInfo,
  ImageUploadField,
  altProblem,
  announce,
} from '../src/admin/index.ts';
import { createFileApi } from '../src/admin/upload/file-api.ts';
import { useKaslAdminT } from '../src/admin/messages/index.ts';

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="border-line mb-10 border-b pb-8" data-section={title}>
      <h2 className="mb-4 text-xl font-bold">{title}</h2>
      <div className="flex flex-col gap-6">{children}</div>
    </section>
  );
}

const HERO: ImageSlotInfo = { name: 'hero', displayWidth: 1280, storeWidth: 2560, aspect: '16:9' };
const CONTENT: ImageSlotInfo = {
  name: 'content',
  displayWidth: 760,
  storeWidth: 1520,
  maxHeight: 4096,
};
/** [줄여서 올리기]를 작은 견본 파일로 볼 수 있게 한도를 크게 줄였다 */
const TINY_LIMITS = { ...DEFAULT_IMAGE_LIMITS, pngPixels: 10_000, jpegPixels: 10_000 };

/**
 * 실제 파일 API 클라이언트. 개발 서버의 가짜 API(`fake-api.ts`)가 답한다.
 * 가짜 서버는 파일 이름으로 거부 사유를 흉내 낸다(`virus` 차단, `later` 검사 불가, `locked` 검사할 수 없는 파일 등).
 */
const fileApi = createFileApi();
const uploadHero = fileApi.uploadImage(HERO.name);
const uploadContent = fileApi.uploadImage(CONTENT.name);

function ImageDemo() {
  const t = useKaslAdminT();
  const [hero, setHero] = useState<ImageFieldValue>(EMPTY_IMAGE_FIELD);
  const [body, setBody] = useState<ImageFieldValue>(EMPTY_IMAGE_FIELD);
  const [heroError, setHeroError] = useState<string | undefined>(undefined);

  return (
    <>
      <ImageUploadField
        label="대표 이미지"
        slot={HERO}
        value={hero}
        upload={uploadHero}
        descriptionError={heroError}
        statuses={hero.image === null ? [] : ['private', 'usedElsewhere']}
        onChange={(next) => {
          setHero(next);
          setHeroError(undefined);
        }}
      />
      <div>
        <Button
          variant="primary"
          onClick={() => {
            const problem = altProblem(hero.description, hero.image?.name);
            setHeroError(problem === null ? undefined : t(ALT_PROBLEM_MESSAGE[problem]));
            announce(problem === null ? '대표 이미지 설명을 확인했습니다.' : '설명을 고쳐 주세요.');
          }}
        >
          대표 이미지 설명 확인
        </Button>
      </div>
      <ImageUploadField
        label="본문 이미지 (한도를 줄인 예시)"
        slot={CONTENT}
        value={body}
        upload={uploadContent}
        limits={TINY_LIMITS}
        statuses={body.image === null ? [] : ['altRequested', 'quarantined']}
        onChange={setBody}
      />
    </>
  );
}

const ATTACHMENTS: Attachment[] = [
  { fileId: 'f_1', name: '2026년 사업 계획서.pdf', sizeBytes: 2_400_000 },
  { fileId: 'f_2', name: '참가 신청서.hwpx', sizeBytes: 48_000, statuses: ['private'] },
  { fileId: 'f_3', name: '예산표.xlsx', sizeBytes: 310_000, statuses: ['usedElsewhere'] },
];

function DocumentDemo() {
  const [items, setItems] = useState<Attachment[]>(ATTACHMENTS);
  return (
    <>
      <FileDropzone
        label="첨부 파일"
        upload={fileApi.uploadDocument}
        onUploaded={(document) => {
          setItems((current) => [...current, document]);
        }}
      />
      <AttachmentList
        label="첨부 파일 순서"
        items={items}
        onReorder={setItems}
        onRemove={(removed) => {
          setItems((current) => current.filter((item) => item.fileId !== removed.fileId));
        }}
      />
    </>
  );
}

/** 업로드 부품 견본: 이미지 올리기(슬롯 안내, 변환, 한도, 설명, 기준점), 문서 첨부와 첨부 목록 */
export function UploadSection() {
  return (
    <>
      <Section title="이미지 올리기">
        <ImageDemo />
      </Section>
      <Section title="문서 첨부">
        <DocumentDemo />
      </Section>
    </>
  );
}

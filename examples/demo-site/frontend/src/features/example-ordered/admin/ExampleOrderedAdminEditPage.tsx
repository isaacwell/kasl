import {
  ADMIN_MAIN_ID,
  AdminForm,
  ConflictNotice,
  EMPTY_IMAGE_FIELD,
  ErrorState,
  ImageContext,
  type ImageFieldValue,
  ImageSlotField,
  LoadingState,
  PageHeader,
  SaveBar,
  TextAreaField,
  TextField,
  focusByCode,
  imageFieldProblem,
  loadImageFieldValue,
  toImageRequest,
  useCan,
  useFileApi,
  useForm,
  useLeaveGuard,
  useReloadLatest,
  useNotify,
  useActionStatus,
  useSaveFailure,
  useKaslAdminT,
} from '@isaacwell/kasl/admin';
import { apiKey, isLoadFailed } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { i18n } from '../../../i18n.ts';
import type { ExampleOrderedItem } from '../types.ts';
import { EXAMPLE_ORDERED_PATH, exampleOrderedUrl, useExampleOrderedApi } from './api.ts';

/**
 * 항목의 이미지를 올릴 이미지 슬롯(`src/generated/build-settings.ts`의 `imageSlots`).
 * 슬롯은 올릴 때 정해지고 서버는 올린 파일의 id만 받는다. 이 기능의 이미지가 놓일 자리에 맞는 것을 고른다.
 */
const IMAGE_SLOT = 'gallery';

/**
 * 편집 화면이 항목을 읽는 방식: 열 때마다 새로 받고(`gcTime: 0`), 편집하는 동안에는 뒤에서 다시 받지 않는다(`staleTime`).
 * 뒤에서 다시 받으면 화면이 읽은 `version`이 사용자 모르게 최신으로 바뀌어, 다른 사람의 수정을 덮어쓰게 된다.
 * 그래서 쿼리 키도 편집 화면만의 것을 쓴다(같은 항목을 읽는 다른 화면의 조회와 섞이지 않게).
 */
const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
const editKey = (id: number) => [...apiKey(exampleOrderedUrl(id)), 'edit'] as const;

/**
 * 견본 정렬 항목 만들기(`/example-ordered-items/new`)와 편집(`/example-ordered-items/:id`).
 * 항목과 그 이미지의 미리보기를 함께 불러온 뒤에 폼을 그린다.
 */
export function ExampleOrderedAdminEditPage() {
  const reloadLatest = useReloadLatest();
  const api = useExampleOrderedApi();
  const files = useFileApi();
  const params = useParams();
  const id = params['id'] === undefined ? null : Number(params['id']);
  const [reloads, setReloads] = useState(0);
  const loaded = useQuery({
    queryKey: editKey(id ?? 0),
    queryFn: async ({ signal }) => {
      const item = await api.get(id ?? 0, { signal });
      // 응답에는 파일 id와 설명만 있다. 이미지 칸에 보일 미리보기 주소를 함께 받는다
      return { item, image: await loadImageFieldValue(files, item.image, 480, signal) };
    },
    enabled: id !== null,
    ...EDIT_QUERY,
  });

  // 다시 불러오면 누른 버튼(안내 상자)이 사라진다. 초점을 본문으로 옮긴다
  useEffect(() => {
    const main = document.getElementById(ADMIN_MAIN_ID);
    if (reloads > 0 && main !== null) focusByCode(main);
  }, [reloads]);

  if (id === null) return <ExampleOrderedForm key="new" item={null} image={EMPTY_IMAGE_FIELD} />;
  if (loaded.isPending) return <LoadingState />;
  if (isLoadFailed(loaded))
    return (
      <ErrorState
        error={loaded.error}
        onRetry={() => void loaded.refetch()}
        backTo={EXAMPLE_ORDERED_PATH}
      />
    );
  return (
    <ExampleOrderedForm
      key={`${id}:${reloads}`}
      item={loaded.data.item}
      image={loaded.data.image}
      onReload={() => {
        reloadLatest(loaded, () => {
          setReloads((count) => count + 1);
        });
      }}
    />
  );
}

/** 폼의 값. 키는 요청의 필드 이름과 같게 둔다: 서버가 돌려준 칸 오류(`errors[].field`)가 그 칸에 붙는다 */
interface Values {
  name: string;
  description: string;
  image: ImageFieldValue;
}

interface ExampleOrderedFormProps {
  /** 편집할 항목. 새 항목이면 null */
  item: ExampleOrderedItem | null;
  image: ImageFieldValue;
  onReload?: () => void;
}

function ExampleOrderedForm({ item, image: loadedImage, onReload }: ExampleOrderedFormProps) {
  const t = useT(i18n);
  const kaslT = useKaslAdminT();
  const api = useExampleOrderedApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const canSave = useCan(item === null ? 'example-ordered:CREATE' : 'example-ordered:UPDATE');
  /** 저장하지 않은 변경이 있는지 */
  const [dirty, setDirty] = useState(false);
  /** 저장 버튼 아래 상태 줄. 저장하면 목록으로 돌아가므로 여기에는 저장하지 못한 이유만 보인다 */
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({ status, fields: ['name', 'description', 'image'] });
  const leave = useLeaveGuard(dirty);

  const form = useForm<Values>({
    initialValues: {
      name: item?.name ?? '',
      description: item?.description ?? '',
      image: loadedImage,
    },
    validate: (values) => {
      // 이미지가 있으면 설명 상태를 정해야 한다. 서버도 같은 규칙으로 다시 본다
      const imageProblem = imageFieldProblem(values.image);
      return {
        ...(values.name.trim() === ''
          ? { name: t('site.example-ordered.field.name.required') }
          : {}),
        ...(imageProblem === undefined ? {} : { image: kaslT(imageProblem) }),
      };
    },
    onSubmit: (values) =>
      failure.run(async () => {
        const content = {
          name: values.name.trim(),
          description: values.description,
          image: toImageRequest(values.image),
        };
        if (item === null) await api.create(content);
        else await api.update(item.id, { ...content, version: item.version });
        // 공개 상태가 없는 기능이라 저장하면 바로 공개된다. 목록으로 돌아가 알린다
        leave.allowNext();
        notify(t('site.example-ordered.saved', { name: content.name }), { keepOnNavigate: true });
        void navigate(EXAMPLE_ORDERED_PATH);
      }),
  });
  /** 칸을 고치면 "저장하지 않은 변경 있음"으로 둔다 */
  const edited =
    <Value,>(onChange: (value: Value) => void) =>
    (value: Value) => {
      onChange(value);
      setDirty(true);
    };
  const name = form.field('name');
  const description = form.field('description');
  const image = form.field('image');

  return (
    <>
      <PageHeader
        title={item === null ? t('site.example-ordered.new') : t('site.example-ordered.edit')}
        description={t('site.example-ordered.edit.description')}
      />
      <div className="flex flex-col gap-6">
        {failure.conflict && <ConflictNotice reason={failure.conflictReason} onReload={onReload} />}
        <AdminForm onSubmit={form.handleSubmit}>
          <TextField
            label={t('site.example-ordered.field.name')}
            autoComplete="off"
            required
            maxLength={100}
            value={name.value}
            onChange={edited(name.onChange)}
            error={name.error}
            inputRef={name.inputRef}
          />
          <TextAreaField
            label={t('site.example-ordered.field.description')}
            maxLength={1000}
            value={description.value}
            onChange={edited(description.onChange)}
            error={description.error}
            inputRef={description.inputRef}
          />
          {/* 대체 텍스트 제안(AI 모듈)은 이 항목을 고칠 권한이 있을 때만 나온다: 새 항목은 CREATE, 있는 항목은 UPDATE */}
          <ImageContext
            value={name.value}
            target={{ menu: 'example-ordered', id: item?.id ?? null }}
          >
            <ImageSlotField
              label={t('site.example-ordered.field.image')}
              slot={IMAGE_SLOT}
              // 공개 상태가 없는 기능은 저장하면 바로 공개라, 설명을 요청해 둔 이미지를 서버가 받지 않는다. 고르지 못하게 한다
              descriptionStates={['DESCRIBED', 'DECORATIVE']}
              value={image.value}
              onChange={edited(image.onChange)}
              error={image.error}
              inputRef={image.inputRef}
            />
          </ImageContext>
          <SaveBar
            saving={form.submitting}
            cancelTo={EXAMPLE_ORDERED_PATH}
            canSave={canSave}
            status={status.state}
          />
        </AdminForm>
      </div>
      {leave.dialog}
    </>
  );
}

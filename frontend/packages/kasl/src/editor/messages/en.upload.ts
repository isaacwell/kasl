import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koEditorUpload } from './ko.upload.ts';

/** 업로드 부품(이미지 올리기, 문서 첨부) 문구(영어). */
export const enEditorUpload: Dictionary<typeof koEditorUpload> = {
  'kasl.altFields.state': 'Image description',
  'kasl.altFields.stateHelp': 'Choose one to save.',
  'kasl.altFields.described': 'Enter alternative text',
  'kasl.altFields.describedHelp': 'Write what the image conveys.',
  'kasl.altFields.decorative': 'Decorative image',
  'kasl.altFields.decorativeHelp': 'Carries no content. Screen readers skip it.',
  'kasl.altFields.requested': 'Request a description',
  'kasl.altFields.requestedHelp':
    'Another administrator will write it. Until then this post cannot be published.',
  'kasl.altFields.alt': 'Alternative text',
  'kasl.altFields.altHelp':
    'Read aloud to people who cannot see the image. File names and words like "photo" are not accepted. Do not end with "… image" or "… photo", and do not repeat the surrounding text. Example: About 30 residents planting trees in the square outside City Hall',
  'kasl.altFields.altHelp.advice':
    'This is read to people who cannot see the image. Enter what the image conveys. Example: About 30 people planting trees in the square in front of City Hall',
  'kasl.altFields.altHelp.withText':
    'Say briefly what the image is. Do not repeat the text or diagram here, because it goes in "Image content as text". Example: Poster for the winter concert',
  'kasl.altFields.altDisabledHelp': 'Only used when "Enter alternative text" is chosen.',
  'kasl.altFields.hasText': 'The image has text or a diagram',
  'kasl.altFields.hasTextHelp':
    'Check this for posters, notices, organisation charts and graphs. Text in an image blurs when zoomed and screen readers cannot read it, so text for visitors to read is entered as well. Leave it unchecked for photos.',
  'kasl.altFields.hasTextDisabledHelp':
    'Not available for decorative images. If the image has text or a diagram, choose "Enter alternative text" under "Image description".',
  'kasl.altFields.text': 'Image content as text',
  'kasl.altFields.textHelp':
    'Include all the text in the image, and describe what a diagram shows. Write text as body text rather than in an image where you can. Example for an organisation chart: "The office reports to the director, and the general affairs, programmes and communications teams report to the office."',
  'kasl.altFields.textHelp.more':
    'Visitors see this text when they press the "as text" button on or below the image.',
  'kasl.altFields.text.unsaved':
    'The image content you entered will not be saved. Check "The image has text or a diagram" again to bring it back.',
  'kasl.altFields.error.missingState':
    'No image description chosen. Choose one under "Image description".',
  'kasl.altFields.error.empty': 'The alternative text is empty. Write what the image conveys.',
  'kasl.altFields.error.generic':
    'Words like "image" or "photo" are not a description. Write what the image conveys.',
  'kasl.altFields.error.fileName':
    'A file name cannot be used as alternative text. Write what the image conveys.',
  'kasl.altFields.error.textMissing':
    'Enter the image content as text. If the image has no text or diagram, uncheck "The image has text or a diagram".',

  'kasl.upload.dropHint': 'You can also drop files here.',
  'kasl.upload.error.blocked': 'The file was blocked by the security scan. It was not uploaded.',
  'kasl.upload.error.scanUnavailable':
    'The security scan is unavailable, so the file was not uploaded. Please try again shortly.',
  'kasl.upload.error.unscannable':
    'The file is password-protected or too complex to scan. Remove the password and upload it again.',
  'kasl.upload.error.tooTall':
    'The image is too tall. Split it into parts of {height}px or less in height.',
  'kasl.upload.error.tooTallGeneric': 'The image is too tall. Split it into parts.',
  'kasl.upload.error.overLimit':
    'The original is too large (file size or pixel count). Reduce it and upload again.',
  'kasl.upload.error.interlaced':
    'Interlaced PNG files are not accepted. Save it again without interlacing.',
  'kasl.upload.error.unsupported': 'This file format is not accepted.',
  'kasl.upload.error.tooLarge': 'The file is too large. Only files up to {limit} can be uploaded.',
  'kasl.upload.error.quotaExceeded':
    'You have reached the total image storage allowed for one member. Upload a smaller image, or remove images you no longer need from your earlier posts and try again.',
  'kasl.upload.error.failed':
    'Upload failed. Check your connection and choose the file again. If it keeps happening, tell the operator.',

  'kasl.imageField.pick': 'Choose image file',
  'kasl.imageField.descriptionLater': 'After you upload an image, you describe it (alt text).',
  'kasl.imageField.replace': 'Replace with another image',
  'kasl.imageField.remove': 'Remove image',
  'kasl.imageField.removed': 'Removed {name}.',
  'kasl.imageField.help.width': 'Recommended size: at least {width}px wide.',
  'kasl.imageField.help.aspect':
    'Recommended ratio {aspect}. Other ratios are accepted and shown cropped around the focal point.',
  'kasl.imageField.help.maxHeight': 'Height up to {height}px.',
  'kasl.imageField.help.formats':
    'JPEG, PNG, WebP and GIF files are accepted. WebP and GIF are converted to JPEG or PNG on upload, and animated GIFs keep only the first frame.',
  'kasl.imageField.info': '{name}, {width}px wide, {height}px tall, {size}',
  'kasl.imageField.statusLabel': 'Status',
  'kasl.imageField.stage.checking': '{name}: checking the file.',
  'kasl.imageField.stage.converting': '{name}: converting to an accepted format.',
  'kasl.imageField.stage.shrinking': '{name}: reducing the image.',
  'kasl.imageField.stage.uploading': '{name}: uploading.',
  'kasl.imageField.progress': '{percent}% uploaded.',
  'kasl.imageField.progressLabel': 'Upload progress',
  'kasl.imageField.done': 'Uploaded {name}. {width}px wide, {height}px tall.',
  'kasl.imageField.cancel': 'Cancel upload',
  'kasl.imageField.canceled': 'Upload canceled.',
  'kasl.imageField.note.converted': 'Converted to an accepted format (JPEG or PNG) and uploaded.',
  'kasl.imageField.note.firstFrameOnly':
    'The image was animated, so only the first frame was kept.',
  'kasl.imageField.note.small':
    'Narrower than the recommended size ({width}px), so it may look blurry.',
  'kasl.imageField.note.shrunk': 'Reduced in the browser and uploaded.',
  'kasl.imageField.shrink': 'Reduce and upload',
  'kasl.imageField.reject.title': '{name}: not uploaded',
  'kasl.imageField.reject.bytes':
    'The original is larger than {limit}. Choose Reduce and upload to have this browser reduce the image and upload it.',
  'kasl.imageField.reject.pixels':
    'The original exceeds the pixel limit ({limit} pixels). Choose Reduce and upload to have this browser reduce the image and upload it.',
  'kasl.imageField.reject.progressivePixels':
    'Progressive JPEG files are accepted up to {limit} pixels. Choose Reduce and upload to have this browser reduce the image and upload it.',
  'kasl.imageField.reject.interlaced':
    'Interlaced PNG files are not accepted. Save it again without interlacing.',
  'kasl.imageField.reject.heic':
    'HEIC files are not accepted. Convert it to JPEG. On an iPhone, photos are converted to JPEG automatically when you choose them.',
  'kasl.imageField.reject.unsupported':
    'Not an image file, or not an accepted format. Upload a JPEG, PNG, WebP or GIF file.',
  'kasl.imageField.reject.tooTall':
    'The image is too tall ({height}px once stored). Split it into parts of {limit}px or less in height.',
  'kasl.imageField.reject.convertFailed':
    'This browser could not convert the format. Convert it to JPEG or PNG and upload again.',
  'kasl.imageField.reject.shrinkFailed':
    'This device could not reduce the image (iPhones may not handle large images). Reduce it with another program and upload again.',
  'kasl.imageField.focal': 'Focal point',
  'kasl.imageField.focalHelp':
    'The part to keep when the image is shown cropped to fit. The file itself is not cropped.',
  'kasl.imageField.focal.center': 'Center',
  'kasl.imageField.focal.top': 'Top',
  'kasl.imageField.focal.bottom': 'Bottom',
  'kasl.imageField.focal.left': 'Left',
  'kasl.imageField.focal.right': 'Right',
  'kasl.imageField.onlyOne':
    'Only one image can be uploaded at a time. Only the first file was taken.',
};

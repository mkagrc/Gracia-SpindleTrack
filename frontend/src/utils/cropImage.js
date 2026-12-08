/**
 * Zero-dependency square cropper helpers (chosen over react-easy-crop to avoid
 * adding a dependency for one modal).
 */

export function loadImage(src) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.crossOrigin = 'anonymous';
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error('The image could not be loaded.'));
    image.src = src;
  });
}

/** Rotated bounding-box side lengths for a 90°-step rotation. */
export function rotatedBounds(width, height, rotation) {
  const quarterTurn = Math.abs(rotation) % 180 === 90;
  return quarterTurn ? { width: height, height: width } : { width, height };
}

/**
 * Converts the modal's screen state into a crop rectangle in source pixels.
 * `offset` is the image translation in viewport px; `viewport` is the square
 * crop area size.
 */
export function computePixelCrop({ imageWidth, imageHeight, rotation, zoom, offset, viewport }) {
  const rad = (rotation * Math.PI) / 180;
  const cos = Math.cos(rad);
  const sin = Math.sin(rad);
  const bounds = rotatedBounds(imageWidth, imageHeight, rotation);
  const scale = (viewport / Math.min(bounds.width, bounds.height)) * zoom;
  const cropSize = viewport / scale;
  // Screen-to-source: undo the translation, rotation, and scale about the center.
  const sourceX = (-offset.x * cos - offset.y * sin) / scale;
  const sourceY = (offset.x * sin - offset.y * cos) / scale;
  const x = Math.min(Math.max(imageWidth / 2 + sourceX - cropSize / 2, 0), Math.max(imageWidth - cropSize, 0));
  const y = Math.min(Math.max(imageHeight / 2 + sourceY - cropSize / 2, 0), Math.max(imageHeight - cropSize, 0));
  return { x, y, width: Math.min(cropSize, imageWidth), height: Math.min(cropSize, imageHeight) };
}

/**
 * Renders the selected square as a 512x512 WebP (JPEG fallback) blob,
 * keeping the result under the 2 MB upload limit.
 */
export async function getCroppedBlob(imageSrc, pixelCrop, rotation = 0, outputSize = 512) {
  const image = await loadImage(imageSrc);
  const canvas = document.createElement('canvas');
  canvas.width = outputSize;
  canvas.height = outputSize;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('The image could not be cropped.');

  const rad = (rotation * Math.PI) / 180;
  const scale = outputSize / pixelCrop.width;
  const centerX = pixelCrop.x + pixelCrop.width / 2 - image.naturalWidth / 2;
  const centerY = pixelCrop.y + pixelCrop.height / 2 - image.naturalHeight / 2;
  const rotatedCenterX = centerX * Math.cos(rad) - centerY * Math.sin(rad);
  const rotatedCenterY = centerX * Math.sin(rad) + centerY * Math.cos(rad);

  ctx.imageSmoothingQuality = 'high';
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, outputSize, outputSize);
  ctx.translate(outputSize / 2, outputSize / 2);
  ctx.scale(scale, scale);
  ctx.rotate(rad);
  ctx.translate(-rotatedCenterX, -rotatedCenterY);
  ctx.drawImage(image, -image.naturalWidth / 2, -image.naturalHeight / 2);

  const encode = (type, quality) => new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), type, quality);
  });

  let blob = await encode('image/webp', 0.9);
  if (!blob) blob = await encode('image/jpeg', 0.9);
  if (!blob) throw new Error('The image could not be cropped.');
  if (blob.size > 2 * 1024 * 1024) {
    blob = (await encode('image/jpeg', 0.8)) || blob;
  }
  if (blob.size > 2 * 1024 * 1024) throw new Error('The cropped image is still too large. Try a smaller photo.');
  return blob;
}

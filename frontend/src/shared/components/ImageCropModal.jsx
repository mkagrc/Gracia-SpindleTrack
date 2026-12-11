import { useEffect, useRef, useState } from 'react';
import { LoaderCircle, RotateCw, X } from 'lucide-react';
import { computePixelCrop, getCroppedBlob, rotatedBounds } from '@shared/utils/cropImage.js';

const VIEW = 260;

function clampOffset(next, zoomValue, rotationValue, meta) {
  if (!meta) return next;
  const bounds = rotatedBounds(meta.width, meta.height, rotationValue);
  const scale = (VIEW / Math.min(bounds.width, bounds.height)) * zoomValue;
  const maxX = Math.max(0, (bounds.width * scale - VIEW) / 2);
  const maxY = Math.max(0, (bounds.height * scale - VIEW) / 2);
  return {
    x: Math.min(Math.max(next.x, -maxX), maxX),
    y: Math.min(Math.max(next.y, -maxY), maxY),
  };
}

/**
 * "Adjust image" modal: 1:1 crop with circular guide, drag to reposition,
 * 1x-3x zoom, and 90° rotation. Applying only produces a blob for preview;
 * nothing is uploaded until the profile form is saved.
 */
export default function ImageCropModal({
  imageSrc,
  fileName = '',
  title = 'Adjust image',
  hint = 'Drag to reposition, then zoom or rotate. The square is used for both the circular avatar and the card cover.',
  onCancel,
  onApply,
}) {
  const [zoom, setZoom] = useState(1);
  const [rotation, setRotation] = useState(0);
  const [offset, setOffset] = useState({ x: 0, y: 0 });
  const [meta, setMeta] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const panelRef = useRef(null);
  const dragRef = useRef(null);
  const cancelRef = useRef(onCancel);
  cancelRef.current = onCancel;

  useEffect(() => {
    const panel = panelRef.current;
    panel?.focus();
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        if (!busy) cancelRef.current();
        return;
      }
      if (event.key !== 'Tab' || !panel) return;
      const focusable = Array.from(panel.querySelectorAll('button:not([disabled]), input:not([disabled])'))
        .filter((node) => node.offsetParent !== null);
      if (!focusable.length) return;
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [busy]);

  const onImageLoad = (event) => {
    setMeta({ width: event.currentTarget.naturalWidth, height: event.currentTarget.naturalHeight });
    setOffset({ x: 0, y: 0 });
  };

  const onPointerDown = (event) => {
    if (busy || event.button !== 0) return;
    dragRef.current = { startX: event.clientX, startY: event.clientY, origin: offset };
    event.currentTarget.setPointerCapture?.(event.pointerId);
  };

  const onPointerMove = (event) => {
    if (!dragRef.current) return;
    const next = {
      x: dragRef.current.origin.x + (event.clientX - dragRef.current.startX),
      y: dragRef.current.origin.y + (event.clientY - dragRef.current.startY),
    };
    setOffset(clampOffset(next, zoom, rotation, meta));
  };

  const endDrag = () => { dragRef.current = null; };

  const changeZoom = (event) => {
    const value = Number(event.target.value) || 1;
    setZoom(value);
    setOffset((prev) => clampOffset(prev, value, rotation, meta));
  };

  const rotate = () => {
    setRotation((prev) => (prev + 90) % 360);
    setOffset({ x: 0, y: 0 });
  };

  const apply = async () => {
    if (!meta || busy) return;
    setBusy(true);
    setError('');
    try {
      const pixelCrop = computePixelCrop({
        imageWidth: meta.width,
        imageHeight: meta.height,
        rotation,
        zoom,
        offset,
        viewport: VIEW,
      });
      const blob = await getCroppedBlob(imageSrc, pixelCrop, rotation);
      onApply(blob);
    } catch (reason) {
      setError(reason?.message || 'The image could not be cropped.');
    } finally {
      setBusy(false);
    }
  };

  const bounds = meta ? rotatedBounds(meta.width, meta.height, rotation) : null;
  const scale = bounds ? (VIEW / Math.min(bounds.width, bounds.height)) * zoom : 1;

  return (
    <div className="fixed inset-0 z-[1300] grid place-items-center bg-slate-950/45 p-4">
      <section
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="image-crop-title"
        tabIndex={-1}
        className="w-full max-w-md rounded-[20px] bg-white p-5 shadow-2xl outline-none"
      >
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 id="image-crop-title" className="text-base font-semibold text-ink">{title}</h2>
            <p className="mt-1 text-xs leading-5 text-slate-500">{hint}</p>
          </div>
          <button type="button" onClick={onCancel} disabled={busy} aria-label="Close without applying" className="grid h-9 w-9 shrink-0 place-items-center rounded-full text-slate-500 hover:bg-slate-100">
            <X size={17} aria-hidden="true" />
          </button>
        </div>

        <div className="mt-4 flex justify-center">
          <div
            className="image-crop-viewport"
            style={{ width: VIEW, height: VIEW }}
            onPointerDown={onPointerDown}
            onPointerMove={onPointerMove}
            onPointerUp={endDrag}
            onPointerCancel={endDrag}
          >
            <span className="image-crop-shade" aria-hidden="true" />
            <span className="image-crop-guide" aria-hidden="true" />
            {imageSrc ? (
              <img
                src={imageSrc}
                alt=""
                draggable="false"
                onLoad={onImageLoad}
                onError={() => setError('This image could not be loaded. Choose a new file instead.')}
                style={{
                  transform: `translate(-50%, -50%) translate(${offset.x}px, ${offset.y}px) rotate(${rotation}deg) scale(${scale})`,
                  visibility: meta ? 'visible' : 'hidden',
                }}
              />
            ) : null}
            {!meta && imageSrc ? (
              <span className="absolute inset-0 grid place-items-center text-slate-400" role="status">
                <LoaderCircle size={20} className="animate-spin" aria-hidden="true" />
              </span>
            ) : null}
          </div>
        </div>

        <div className="mt-4 space-y-3">
          <label className="block text-xs font-medium text-slate-700">
            <span className="sr-only">Zoom</span>
            <span className="flex items-center gap-3">
              <span aria-hidden="true" className="text-[11px] font-semibold text-slate-500">1x</span>
              <input
                type="range"
                min="1"
                max="3"
                step="0.01"
                value={zoom}
                onChange={changeZoom}
                aria-label="Zoom"
                className="h-1.5 w-full cursor-pointer appearance-none rounded-full bg-slate-200 accent-[#2563EB]"
              />
              <span aria-hidden="true" className="text-[11px] font-semibold text-slate-500">3x</span>
            </span>
          </label>
          <button type="button" onClick={rotate} disabled={busy} className="btn-secondary min-h-9 px-3 text-xs">
            <RotateCw size={14} aria-hidden="true" />Rotate 90°
          </button>
        </div>

        {fileName && <p className="mt-3 truncate text-xs text-slate-400">{fileName}</p>}
        {error && <p role="alert" className="mt-3 rounded-xl bg-rose-50 px-3 py-2 text-xs font-medium text-rose-700">{error}</p>}

        <div className="mt-5 flex justify-end gap-2">
          <button type="button" onClick={onCancel} disabled={busy} className="btn-secondary min-h-10 px-4 text-sm">Cancel</button>
          <button type="button" onClick={apply} disabled={busy || !meta} className="btn-primary min-h-10 px-4 text-sm">
            {busy ? <><LoaderCircle size={14} className="animate-spin" aria-hidden="true" />Applying…</> : 'Apply'}
          </button>
        </div>
      </section>
    </div>
  );
}

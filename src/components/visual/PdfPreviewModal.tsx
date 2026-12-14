import { useEffect, useRef, useState } from 'react';
import type { jsPDF } from 'jspdf';
import { ChevronLeft, ChevronRight, Download, FileText, X } from 'lucide-react';
import { useUI } from '../../contexts/UIContext';
import { useVisualText } from './useVisualText';

export interface PdfPreviewModalProps {
  /** Already generated document (preferred when the parent owns the generation). */
  doc?: jsPDF | null;
  /** Alternative to `doc`: called when the modal opens to create the document. */
  onRequestDocument?: () => jsPDF | Promise<jsPDF>;
  /** Keep the modal mounted but hidden while a PDF is being generated. */
  open?: boolean;
  onClose: () => void;
  /** Override the default `doc.save(...)` behavior. */
  onDownload?: (doc: jsPDF) => void;
  title?: string;
}

/**
 * PDF preview with page navigation. It accepts a jsPDF instance directly or a
 * callback that produces one, so Settings can wire it without this module
 * importing (or mutating) any screen it does not own.
 */
export function PdfPreviewModal({
  doc,
  onRequestDocument,
  open = true,
  onClose,
  onDownload,
  title,
}: PdfPreviewModalProps) {
  const { t } = useUI();
  const vt = useVisualText();

  const [generatedDoc, setGeneratedDoc] = useState<jsPDF | null>(null);
  const [objectUrl, setObjectUrl] = useState('');
  const [page, setPage] = useState(1);
  const [failed, setFailed] = useState(false);
  const requestRef = useRef(onRequestDocument);
  const pdf = doc ?? generatedDoc;

  useEffect(() => {
    requestRef.current = onRequestDocument;
  }, [onRequestDocument]);

  // Callback mode: build the document when the modal becomes visible.
  useEffect(() => {
    if (!open || doc || !requestRef.current) return;
    let cancelled = false;
    setFailed(false);
    Promise.resolve(requestRef.current())
      .then((created) => { if (!cancelled) setGeneratedDoc(created); })
      .catch(() => { if (!cancelled) setFailed(true); });
    return () => { cancelled = true; };
  }, [open, doc]);

  // One object URL per document; always revoke it when the preview closes.
  useEffect(() => {
    if (!open || !pdf) {
      setObjectUrl('');
      return;
    }
    let url = '';
    try {
      if (pdf.getNumberOfPages() < 1) throw new Error('empty pdf');
      url = String(pdf.output('bloburl'));
      setObjectUrl(url);
      setPage(1);
      setFailed(false);
    } catch {
      setObjectUrl('');
      setFailed(true);
    }
    return () => {
      if (url && typeof URL.revokeObjectURL === 'function') URL.revokeObjectURL(url);
    };
  }, [open, pdf]);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const pageCount = pdf?.getNumberOfPages() ?? 0;
  const canGoBack = page > 1;
  const canGoForward = page < pageCount;

  function handleDownload() {
    if (!pdf) return;
    if (onDownload) onDownload(pdf);
    else pdf.save(`glucora-report-${new Date().toISOString().split('T')[0]}.pdf`);
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-3 backdrop-blur-sm motion-reduce:transition-none"
      onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title ?? vt('Vista previa de PDF', 'PDF preview')}
        className="flex max-h-[92vh] w-full max-w-4xl flex-col overflow-hidden rounded-2xl border border-gray-700 bg-gray-800 shadow-2xl"
      >
        <header className="flex items-center justify-between gap-3 border-b border-gray-700 px-4 py-3">
          <div className="flex min-w-0 items-center gap-2">
            <FileText className="h-5 w-5 flex-shrink-0 text-blue-400" aria-hidden="true" />
            <h2 className="truncate text-sm font-bold text-white">
              {title ?? vt('Vista previa del reporte', 'Report preview')}
            </h2>
          </div>
          <div className="flex flex-shrink-0 items-center gap-1">
            <button
              type="button"
              onClick={handleDownload}
              disabled={!pdf}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-2 text-xs font-semibold text-white transition-colors hover:bg-blue-500 disabled:opacity-40 motion-reduce:transition-none"
            >
              <Download className="h-4 w-4" aria-hidden="true" />
              <span className="hidden sm:inline">{vt('Descargar', 'Download')}</span>
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label={t('common.close')}
              title={t('common.close')}
              className="rounded-lg p-2 text-gray-400 transition-colors hover:bg-gray-700 hover:text-white motion-reduce:transition-none"
            >
              <X className="h-5 w-5" aria-hidden="true" />
            </button>
          </div>
        </header>

        <div className="flex min-h-0 flex-1 items-center justify-center bg-gray-900/60 p-3">
          {failed ? (
            <p className="text-center text-sm text-gray-400">
              {vt('No se pudo generar la vista previa.', 'Could not generate the preview.')}
            </p>
          ) : !pdf || !objectUrl ? (
            <p className="text-center text-sm text-gray-400">{t('common.loading')}</p>
          ) : (
            <iframe
              key={`${objectUrl}-${page}`}
              src={`${objectUrl}#page=${page}&zoom=110`}
              title={title ?? vt('Vista previa de PDF', 'PDF preview')}
              className="h-[60vh] min-h-[320px] w-full rounded-lg bg-white motion-reduce:transition-none"
            />
          )}
        </div>

        <footer className="flex items-center justify-between gap-3 border-t border-gray-700 px-4 py-3">
          <button
            type="button"
            onClick={() => setPage((current) => Math.max(1, current - 1))}
            disabled={!canGoBack}
            aria-label={vt('Página anterior', 'Previous page')}
            className="inline-flex items-center gap-1 rounded-lg px-3 py-2 text-xs font-semibold text-gray-200 transition-colors hover:bg-gray-700 disabled:opacity-40 motion-reduce:transition-none"
          >
            <ChevronLeft className="h-4 w-4" aria-hidden="true" />
            <span className="hidden sm:inline">{vt('Anterior', 'Previous')}</span>
          </button>

          <span className="text-xs font-semibold text-gray-300" aria-live="polite">
            {vt('Página', 'Page')} {page} {vt('de', 'of')} {Math.max(1, pageCount)}
          </span>

          <button
            type="button"
            onClick={() => setPage((current) => Math.min(pageCount, current + 1))}
            disabled={!canGoForward}
            aria-label={vt('Página siguiente', 'Next page')}
            className="inline-flex items-center gap-1 rounded-lg px-3 py-2 text-xs font-semibold text-gray-200 transition-colors hover:bg-gray-700 disabled:opacity-40 motion-reduce:transition-none"
          >
            <span className="hidden sm:inline">{vt('Siguiente', 'Next')}</span>
            <ChevronRight className="h-4 w-4" aria-hidden="true" />
          </button>
        </footer>
      </div>
    </div>
  );
}

export default PdfPreviewModal;

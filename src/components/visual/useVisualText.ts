import { useCallback } from 'react';
import { useUI } from '../../contexts/UIContext';

/**
 * Tiny local dictionary for strings introduced by the visual refresh.
 *
 * `src/i18n/index.ts` is not owned by this module, so new labels live next to
 * the components that need them. Strings that already exist keep using
 * `useUI().t`; this helper only handles the few new "es / en" pairs.
 */
export function useVisualText(): (es: string, en: string) => string {
  const { language } = useUI();
  return useCallback(
    (es: string, en: string) => (language === 'en' ? en : es),
    [language],
  );
}

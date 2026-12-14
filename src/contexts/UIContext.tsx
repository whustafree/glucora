import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { translate, type Language } from '../i18n';
import {
  loadGlucoseUnit,
  saveGlucoseUnit,
  type GlucoseUnit,
} from '../utils/glucoseUnits';

export type Theme = 'light' | 'dark' | 'contrast';

export const THEME_STORAGE_KEY = 'diabetes-app-theme';
export const LANGUAGE_STORAGE_KEY = 'diabetes-app-language';

interface UIContextValue {
  theme: Theme;
  language: Language;
  unit: GlucoseUnit;
  setTheme: (theme: Theme) => void;
  toggleTheme: () => void;
  setLanguage: (language: Language) => void;
  setUnit: (unit: GlucoseUnit) => void;
  toggleUnit: () => void;
  t: (key: string) => string;
}

const UIContext = createContext<UIContextValue | null>(null);

function readStoredTheme(): Theme | null {
  try {
    const raw = localStorage.getItem(THEME_STORAGE_KEY);
    return raw === 'light' || raw === 'dark' || raw === 'contrast' ? raw : null;
  } catch {
    return null;
  }
}

function readInitialTheme(): Theme {
  const stored = readStoredTheme();
  if (stored) return stored;
  // Sin preferencia guardada: respetar el ajuste del sistema operativo.
  try {
    if (window.matchMedia?.('(prefers-color-scheme: light)').matches) return 'light';
  } catch {
    /* matchMedia no disponible: se mantiene el tema oscuro por defecto */
  }
  return 'dark';
}

function readInitialLanguage(): Language {
  try {
    const raw = localStorage.getItem(LANGUAGE_STORAGE_KEY);
    return raw === 'en' || raw === 'es' ? raw : 'es';
  } catch {
    return 'es';
  }
}

export function UIProvider({ children }: { children: ReactNode }) {
  const [theme, setTheme] = useState<Theme>(readInitialTheme);
  const [language, setLanguage] = useState<Language>(readInitialLanguage);
  const [unit, setUnit] = useState<GlucoseUnit>(loadGlucoseUnit);

  // Aplicar el tema al documento. Se mantiene la clase `dark` (Tailwind usa
  // darkMode: 'class') y además se expone `data-theme` / `.contrast` para que
  // el CSS de alto contraste pueda anular los colores sin tocar los otros temas.
  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('dark', theme === 'dark');
    root.classList.toggle('contrast', theme === 'contrast');
    root.dataset.theme = theme;
    root.style.colorScheme = theme === 'light' ? 'light' : 'dark';
    try {
      localStorage.setItem(THEME_STORAGE_KEY, theme);
    } catch {
      /* almacenamiento no disponible */
    }
  }, [theme]);

  // El atributo lang del documento sigue al idioma elegido.
  useEffect(() => {
    document.documentElement.lang = language;
    try {
      localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
    } catch {
      /* almacenamiento no disponible */
    }
  }, [language]);

  useEffect(() => {
    saveGlucoseUnit(unit);
  }, [unit]);

  const toggleTheme = useCallback(() => {
    setTheme(prev =>
      prev === 'light' ? 'dark' : prev === 'dark' ? 'contrast' : 'light',
    );
  }, []);

  const toggleUnit = useCallback(() => {
    setUnit(prev => (prev === 'mg/dL' ? 'mmol/L' : 'mg/dL'));
  }, []);

  const t = useCallback((key: string) => translate(language, key), [language]);

  const value = useMemo<UIContextValue>(() => ({
    theme,
    language,
    unit,
    setTheme,
    toggleTheme,
    setLanguage,
    setUnit,
    toggleUnit,
    t,
  }), [theme, language, unit, toggleTheme, toggleUnit, t]);

  return <UIContext.Provider value={value}>{children}</UIContext.Provider>;
}

export function useUI(): UIContextValue {
  const ctx = useContext(UIContext);
  if (!ctx) throw new Error('useUI debe usarse dentro de <UIProvider>');
  return ctx;
}

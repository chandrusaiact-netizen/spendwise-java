import { createContext, useContext, useEffect, useState } from 'react';

const ThemeContext = createContext(null);

function resolve(pref) {
  if (pref === 'system') return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  return pref;
}

export function ThemeProvider({ children }) {
  const [preference, setPreference] = useState(() => {
    try {
      return localStorage.getItem('sw-theme') || 'system';
    } catch {
      return 'system';
    }
  });
  const [theme, setTheme] = useState(() => resolve(preference));

  useEffect(() => {
    const apply = () => {
      const t = resolve(preference);
      setTheme(t);
      document.documentElement.dataset.theme = t;
    };
    apply();
    try {
      localStorage.setItem('sw-theme', preference);
    } catch {
      /* storage unavailable */
    }
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)');
    mq?.addEventListener?.('change', apply);
    return () => mq?.removeEventListener?.('change', apply);
  }, [preference]);

  const toggle = () => setPreference(theme === 'dark' ? 'light' : 'dark');
  return <ThemeContext.Provider value={{ theme, preference, setPreference, toggle }}>{children}</ThemeContext.Provider>;
}

export const useTheme = () => useContext(ThemeContext);

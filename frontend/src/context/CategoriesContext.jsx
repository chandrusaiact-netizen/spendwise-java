import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { transactionsApi } from '../services/api.js';

const CategoriesContext = createContext({ categories: null, reload: () => {} });

export function CategoriesProvider({ children }) {
  const [categories, setCategories] = useState(null);
  const reload = useCallback(() => transactionsApi.categories().then((r) => setCategories(r.data)).catch(() => {}), []);
  useEffect(() => {
    reload();
  }, [reload]);
  return <CategoriesContext.Provider value={{ categories, reload }}>{children}</CategoriesContext.Provider>;
}

export const useCategories = () => useContext(CategoriesContext);

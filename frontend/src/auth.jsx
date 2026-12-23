import { createContext, useContext, useState } from 'react';

const Ctx = createContext(null);
export const useAuth = () => useContext(Ctx);
const read = () => ({ token: localStorage.getItem('t') || '', name: localStorage.getItem('u') || '', role: localStorage.getItem('r') || 'fan' });

export function AuthProvider({ children }) {
  const [s, setS] = useState(read);
  const save = (token, user) => {
    localStorage.setItem('t', token); localStorage.setItem('u', user.name); localStorage.setItem('r', user.role);
    setS({ token, name: user.name, role: user.role });
  };
  const logout = () => { ['t', 'u', 'r'].forEach((k) => localStorage.removeItem(k)); setS({ token: '', name: '', role: 'fan' }); };
  return <Ctx.Provider value={{ ...s, save, logout }}>{children}</Ctx.Provider>;
}

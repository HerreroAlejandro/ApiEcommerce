import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api } from '../lib/api';
import { expiresAt, getToken, onSessionExpired, setToken } from '../lib/session';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, updateToken] = useState(getToken);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(Boolean(token));
  const [error, setError] = useState(null);
  const [revision, setRevision] = useState(0);
  const logout = useCallback(() => {
    setToken(null);
    updateToken(null);
    setUser(null);
    setError(null);
    setLoading(false);
  }, []);
  useEffect(() => onSessionExpired(logout), [logout]);
  useEffect(() => {
    if (!token) return;
    const duration = expiresAt(token) - Date.now();
    if (duration <= 0) {
      logout();
      return;
    }
    const controller = new AbortController();
    const timer = setTimeout(logout, duration);
    setLoading(true);
    setError(null);
    api
      .profile(controller.signal)
      .then((profile) => {
        if (!controller.signal.aborted) {
          setUser(profile);
          setLoading(false);
        }
      })
      .catch((problem) => {
        if (!controller.signal.aborted && getToken() === token) {
          setError(problem);
          setLoading(false);
        }
      });
    return () => {
      controller.abort();
      clearTimeout(timer);
    };
  }, [token, revision, logout]);

  async function login(credentials) {
    const value = await api.login(credentials);
    if (typeof value !== 'string' || expiresAt(value) <= Date.now())
      throw new Error('No se pudo iniciar la sesión.');
    setToken(value);
    setUser(null);
    setLoading(true);
    setError(null);
    updateToken(value);
  }
  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        error,
        token,
        login,
        logout,
        setUser,
        retry: () => setRevision((value) => value + 1),
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}

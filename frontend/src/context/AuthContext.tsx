import React, { createContext, useContext, useEffect, useState } from 'react';
import { api, apiRequest, getStoredToken, setStoredToken } from '../lib/api';
import type { AuthResponse, UserProfile } from '../types/api';

interface AuthContextValue {
  user: UserProfile | null;
  token: string | null;
  loading: boolean;
  isAdmin: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (payload: { fullName: string; email: string; password: string; phone?: string; address?: string }) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [token, setToken] = useState<string | null>(getStoredToken());
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const handleUnauth = () => {
      setToken(null);
      setUser(null);
    };
    window.addEventListener('clearledger:unauthorized', handleUnauth);
    return () => window.removeEventListener('clearledger:unauthorized', handleUnauth);
  }, []);

  useEffect(() => {
    const bootstrap = async () => {
      const existing = getStoredToken();
      if (!existing) {
        setLoading(false);
        return;
      }
      try {
        const profile = await api.get<UserProfile>('/auth/me');
        setUser(profile);
        setToken(existing);
      } catch {
        setStoredToken(null);
        setToken(null);
        setUser(null);
      } finally {
        setLoading(false);
      }
    };
    bootstrap();
  }, []);

  const login = async (email: string, password: string) => {
    const res = await apiRequest<AuthResponse>('/auth/login', {
      method: 'POST',
      body: { email, password },
      skipAuth: true,
    });
    setStoredToken(res.token);
    setToken(res.token);
    setUser(res.user);
  };

  const register = async (payload: { fullName: string; email: string; password: string; phone?: string; address?: string }) => {
    const res = await apiRequest<AuthResponse>('/auth/register', {
      method: 'POST',
      body: payload,
      skipAuth: true,
    });
    setStoredToken(res.token);
    setToken(res.token);
    setUser(res.user);
  };

  const logout = () => {
    setStoredToken(null);
    setToken(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        loading,
        isAdmin: user?.role === 'ROLE_ADMIN',
        login,
        register,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}

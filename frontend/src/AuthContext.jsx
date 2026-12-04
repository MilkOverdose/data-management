import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { apiFetch, authRequest, clearToken, getToken, setToken } from './api';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
    const [user, setUser] = useState(null);
    const [loading, setLoading] = useState(!!getToken()); // only wait if a token exists

    const logout = useCallback(() => {
        clearToken();
        setUser(null);
    }, []);

    // On page load, check the saved token is still valid
    useEffect(() => {
        if (!getToken()) return;
        apiFetch('/api/auth/me')
            .then((r) => (r.ok ? r.json() : null))
            .then(setUser)
            .catch(() => setUser(null))
            .finally(() => setLoading(false));
    }, []);

    // apiFetch fires this when the server says 401
    useEffect(() => {
        window.addEventListener('auth:logout', logout);
        return () => window.removeEventListener('auth:logout', logout);
    }, [logout]);

    const accept = (data) => {
        setToken(data.token);
        setUser(data.user);
    };

    const login = async (email, password) =>
        accept(await authRequest('/api/auth/login', { email, password }));

    const register = async (username, email, password) =>
        accept(await authRequest('/api/auth/register', { username, email, password }));

    // used by the account page after the profile is changed
    const updateUser = (next) => setUser(next);

    return (
        <AuthContext.Provider value={{ user, loading, login, register, logout, updateUser }}>
            {children}
        </AuthContext.Provider>
    );
}

export const useAuth = () => useContext(AuthContext);
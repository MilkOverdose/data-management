import { useState } from 'react';
import { useAuth } from './AuthContext';

export default function LoginPage() {
    const { login, register } = useAuth();
    const [mode, setMode] = useState('login'); // 'login' | 'register'
    const [username, setUsername] = useState('');
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);

    const isRegister = mode === 'register';

    async function handleSubmit(e) {
        e.preventDefault();
        setError('');
        setBusy(true);
        try {
            if (isRegister) await register(username, email, password);
            else await login(email, password);
        } catch (err) {
            setError(err.message);
        } finally {
            setBusy(false);
        }
    }

    const input = {
        width: '100%', padding: '10px 12px', marginBottom: 12,
        border: '1px solid #d1d5db', borderRadius: 8, boxSizing: 'border-box',
    };

    return (
        <div style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', background: '#f9fafb' }}>
            <form onSubmit={handleSubmit}
                  style={{ width: 340, padding: 28, background: '#fff', borderRadius: 12,
                      boxShadow: '0 1px 6px rgba(0,0,0,.1)' }}>
                <h2 style={{ marginTop: 0 }}>{isRegister ? 'Create account' : 'Log in'}</h2>

                {isRegister && (
                    <input style={input} placeholder="Username" value={username}
                           onChange={(e) => setUsername(e.target.value)} required />
                )}
                <input style={input} type="email" placeholder="Email" value={email}
                       onChange={(e) => setEmail(e.target.value)} required />
                <input style={input} type="password" placeholder="Password (min 8 characters)"
                       value={password} onChange={(e) => setPassword(e.target.value)}
                       minLength={isRegister ? 8 : undefined} required />

                {error && <p style={{ color: '#b91c1c', margin: '0 0 12px' }}>{error}</p>}

                <button type="submit" disabled={busy}
                        style={{ width: '100%', padding: 11, border: 0, borderRadius: 8,
                            background: '#4f46e5', color: '#fff', fontWeight: 600, cursor: 'pointer' }}>
                    {busy ? 'Please wait...' : isRegister ? 'Register' : 'Log in'}
                </button>

                <p style={{ textAlign: 'center', marginBottom: 0 }}>
                    {isRegister ? 'Already have an account? ' : "Don't have an account? "}
                    <a href="#" onClick={(e) => { e.preventDefault(); setError(''); setMode(isRegister ? 'login' : 'register'); }}>
                        {isRegister ? 'Log in' : 'Register'}
                    </a>
                </p>
            </form>
        </div>
    );
}
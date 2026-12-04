import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import LoginPage from './LoginPage';
import { AuthProvider, useAuth } from './AuthContext';
import './index.css'; // keep whatever CSS import you already have

function Root() {
    const { user, loading } = useAuth();
    if (loading) return <p style={{ padding: 24 }}>Loading...</p>;
    return user ? <App /> : <LoginPage />;
}

ReactDOM.createRoot(document.getElementById('root')).render(
    <React.StrictMode>
        <AuthProvider>
            <Root />
        </AuthProvider>
    </React.StrictMode>
);
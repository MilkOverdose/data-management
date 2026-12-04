const TOKEN_KEY = 'token';

export const getToken = () => localStorage.getItem(TOKEN_KEY);
export const setToken = (t) => localStorage.setItem(TOKEN_KEY, t);
export const clearToken = () => localStorage.removeItem(TOKEN_KEY);

// Use this instead of fetch() for every call to your API.
export async function apiFetch(path, options = {}) {
    const token = getToken();
    const headers = { ...(options.headers || {}) };

    if (token) headers.Authorization = `Bearer ${token}`;
    // JSON bodies get a content type; FormData (file uploads) must NOT, the browser sets it
    if (options.body && !(options.body instanceof FormData) && !headers['Content-Type']) {
        headers['Content-Type'] = 'application/json';
    }

    const res = await fetch(path, { ...options, headers });

    // Token expired or invalid: log the user out everywhere
    if (res.status === 401 && token) {
        clearToken();
        window.dispatchEvent(new Event('auth:logout'));
    }
    return res;
}

export async function errorMessage(res) {
    try {
        const data = await res.json();
        if (data.message) return data.message;
    } catch {
        /* response had no JSON body */
    }
    return `Request failed (${res.status})`;
}

// Login and register don't need a token
export async function authRequest(path, body) {
    const res = await fetch(path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
    });
    if (!res.ok) throw new Error(await errorMessage(res));
    return res.json();
}
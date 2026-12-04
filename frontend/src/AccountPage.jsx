import { useState } from 'react'
import { apiFetch, errorMessage } from './api'
import { useAuth } from './AuthContext'

export default function AccountPage() {
    const { user, updateUser } = useAuth()

    // ----- profile -----
    const [username, setUsername] = useState(user.username)
    const [email, setEmail] = useState(user.email)
    const [profileMsg, setProfileMsg] = useState(null) // { ok: boolean, text: string }
    const [savingProfile, setSavingProfile] = useState(false)

    // ----- password -----
    const [currentPassword, setCurrentPassword] = useState('')
    const [newPassword, setNewPassword] = useState('')
    const [confirm, setConfirm] = useState('')
    const [passwordMsg, setPasswordMsg] = useState(null)
    const [savingPassword, setSavingPassword] = useState(false)

    async function saveProfile(e) {
        e.preventDefault()
        setProfileMsg(null)
        setSavingProfile(true)
        try {
            const res = await apiFetch('/api/auth/account', {
                method: 'PUT',
                body: JSON.stringify({ username, email }),
            })
            if (!res.ok) throw new Error(await errorMessage(res))
            updateUser(await res.json())
            setProfileMsg({ ok: true, text: 'Profile updated.' })
        } catch (err) {
            setProfileMsg({ ok: false, text: err.message })
        } finally {
            setSavingProfile(false)
        }
    }

    async function savePassword(e) {
        e.preventDefault()
        setPasswordMsg(null)
        if (newPassword.length < 8) {
            setPasswordMsg({ ok: false, text: 'New password must be at least 8 characters.' })
            return
        }
        if (newPassword !== confirm) {
            setPasswordMsg({ ok: false, text: 'New passwords do not match.' })
            return
        }
        setSavingPassword(true)
        try {
            const res = await apiFetch('/api/auth/password', {
                method: 'PUT',
                body: JSON.stringify({ currentPassword, newPassword }),
            })
            if (!res.ok) throw new Error(await errorMessage(res))
            setCurrentPassword('')
            setNewPassword('')
            setConfirm('')
            setPasswordMsg({ ok: true, text: 'Password changed.' })
        } catch (err) {
            setPasswordMsg({ ok: false, text: err.message })
        } finally {
            setSavingPassword(false)
        }
    }

    const message = (m) =>
        m && <p style={{ color: m.ok ? '#15803d' : '#b91c1c', margin: '8px 0 0' }}>{m.text}</p>

    const field = { display: 'block', marginBottom: 12 }

    return (
        <div>
            <h1>Account</h1>

            <section className="panel">
                <h3>Profile</h3>
                <form onSubmit={saveProfile}>
                    <label style={field}>
                        Username
                        <input value={username} onChange={(e) => setUsername(e.target.value)} required />
                    </label>
                    <label style={field}>
                        Email
                        <input
                            type="email"
                            value={email}
                            onChange={(e) => setEmail(e.target.value)}
                            required
                        />
                    </label>
                    <button type="submit" disabled={savingProfile}>
                        {savingProfile ? 'Saving...' : 'Save profile'}
                    </button>
                    {message(profileMsg)}
                </form>
            </section>

            <section className="panel">
                <h3>Change password</h3>
                <form onSubmit={savePassword}>
                    <label style={field}>
                        Current password
                        <input
                            type="password"
                            value={currentPassword}
                            onChange={(e) => setCurrentPassword(e.target.value)}
                            required
                        />
                    </label>
                    <label style={field}>
                        New password (min 8 characters)
                        <input
                            type="password"
                            value={newPassword}
                            onChange={(e) => setNewPassword(e.target.value)}
                            required
                        />
                    </label>
                    <label style={field}>
                        Confirm new password
                        <input
                            type="password"
                            value={confirm}
                            onChange={(e) => setConfirm(e.target.value)}
                            required
                        />
                    </label>
                    <button type="submit" disabled={savingPassword}>
                        {savingPassword ? 'Saving...' : 'Change password'}
                    </button>
                    {message(passwordMsg)}
                </form>
            </section>
        </div>
    )
}
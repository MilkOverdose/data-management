import { useState, useEffect, useCallback } from 'react'
import './App.css'
import { ImportView, HistoryView } from './ImportView'
import AccountPage from './AccountPage'
import { apiFetch } from './api'
import { useAuth } from './AuthContext'

const TYPES = ['TEXT', 'NUMBER', 'DATE', 'BOOLEAN']
const PAGE_SIZES = [5, 10, 25, 50, 100]

async function api(path, options = {}) {
    const res = await apiFetch(`/api${path}`, options)
    if (!res.ok) {
        let message = `Request failed (${res.status})`
        try {
            const body = await res.json()
            if (body.message) message = body.message
        } catch {
            // ignore
        }
        throw new Error(message)
    }
    const text = await res.text()
    return text ? JSON.parse(text) : null
}

export default function App() {
    const { user, logout } = useAuth()
    const [datasets, setDatasets] = useState([])
    const [selectedId, setSelectedId] = useState(null)
    const [view, setView] = useState('data')
    const [newName, setNewName] = useState('')
    const [error, setError] = useState('')

    const loadDatasets = useCallback(async (selectId) => {
        try {
            const list = await api('/datasets')
            setDatasets(list)
            setSelectedId((current) => {
                if (selectId !== undefined) return selectId
                if (current && list.some((d) => d.id === current)) return current
                return list.length ? list[0].id : null
            })
        } catch (e) {
            setError(e.message)
        }
    }, [])

    useEffect(() => {
        loadDatasets()
    }, [loadDatasets])

    async function createDataset(e) {
        e.preventDefault()
        if (!newName.trim()) return
        try {
            const created = await api('/datasets', {
                method: 'POST',
                body: JSON.stringify({ name: newName }),
            })
            setNewName('')
            setView('data')
            await loadDatasets(created.id)
        } catch (err) {
            setError(err.message)
        }
    }

    function openDataset(id) {
        setSelectedId(id)
        setView('data')
    }

    function handleImported(datasetId) {
        loadDatasets(datasetId)
        setView('data')
    }

    const dataset = datasets.find((d) => d.id === selectedId)

    return (
        <div className="app">
            <aside className="sidebar">
                <div className="nav">
                    <button
                        className={view === 'import' ? 'navbtn active' : 'navbtn'}
                        onClick={() => setView('import')}
                    >
                        Import file
                    </button>
                    <button
                        className={view === 'history' ? 'navbtn active' : 'navbtn'}
                        onClick={() => setView('history')}
                    >
                        Import history
                    </button>
                </div>

                <h2>Datasets</h2>
                <ul>
                    {datasets.map((d) => (
                        <li key={d.id}>
                            <button
                                className={d.id === selectedId && view === 'data' ? 'dataset active' : 'dataset'}
                                onClick={() => openDataset(d.id)}
                            >
                                <span>{d.name}</span>
                                <small>{d.recordCount}</small>
                            </button>
                        </li>
                    ))}
                </ul>
                <form onSubmit={createDataset} className="row">
                    <input
                        placeholder="New dataset name"
                        value={newName}
                        onChange={(e) => setNewName(e.target.value)}
                    />
                    <button type="submit">Add</button>
                </form>

                <div className="account">
                    <p className="muted">Signed in as {user?.username}</p>
                    <button
                        className={view === 'account' ? 'navbtn active' : 'navbtn'}
                        onClick={() => setView('account')}
                    >
                        Account
                    </button>
                    <button className="secondary" onClick={logout}>Log out</button>
                </div>
            </aside>

            <main className="main">
                {error && (
                    <div className="error" onClick={() => setError('')}>
                        {error} (click to dismiss)
                    </div>
                )}
                {view === 'import' && <ImportView onImported={handleImported} setError={setError} />}
                {view === 'history' && <HistoryView setError={setError} />}
                {view === 'account' && <AccountPage />}
                {view === 'data' &&
                    (dataset ? (
                        <DatasetView
                            key={dataset.id}
                            dataset={dataset}
                            onChanged={() => loadDatasets()}
                            setError={setError}
                        />
                    ) : (
                        <p>Create a dataset or import a file to get started.</p>
                    ))}
            </main>
        </div>
    )
}

function DatasetView({ dataset, onChanged, setError }) {
    const id = dataset.id
    const [columns, setColumns] = useState([])
    const [records, setRecords] = useState([])
    const [total, setTotal] = useState(0)
    const [query, setQuery] = useState('')
    const [searchColumn, setSearchColumn] = useState('')
    const [sort, setSort] = useState({ column: '', dir: 'asc' })
    const [page, setPage] = useState(0)
    const [pageSize, setPageSize] = useState(25)
    const [hidden, setHidden] = useState([])
    const [showCols, setShowCols] = useState(false)
    const [detail, setDetail] = useState(null)
    const [selected, setSelected] = useState([])
    const [editing, setEditing] = useState(null)
    const [draft, setDraft] = useState({})
    const [colName, setColName] = useState('')
    const [colType, setColType] = useState('TEXT')
    const [version, setVersion] = useState(0)

    const term = query.trim()

    const refresh = () => {
        setVersion((v) => v + 1)
        onChanged()
    }

    const run = async (fn) => {
        try {
            await fn()
        } catch (e) {
            setError(e.message)
        }
    }

    useEffect(() => {
        api(`/datasets/${id}/columns`)
            .then(setColumns)
            .catch((e) => setError(e.message))
    }, [id, version, setError])

    useEffect(() => {
        const timer = setTimeout(() => {
            const params = new URLSearchParams()
            if (term) params.set('q', term)
            if (term && searchColumn) params.set('column', searchColumn)
            if (sort.column) {
                params.set('sort', sort.column)
                params.set('dir', sort.dir)
            }
            params.set('page', page)
            params.set('size', pageSize)
            api(`/datasets/${id}/records?${params}`)
                .then((r) => {
                    const last = Math.max(0, Math.ceil(r.total / pageSize) - 1)
                    if (page > last) {
                        setPage(last)
                        return
                    }
                    setRecords(r.records)
                    setTotal(r.total)
                    setSelected([])
                })
                .catch((e) => setError(e.message))
        }, 250)
        return () => clearTimeout(timer)
    }, [id, term, searchColumn, sort, page, pageSize, version, setError])

    // ----- datasets -----
    const renameDataset = () =>
        run(async () => {
            const name = window.prompt('New dataset name', dataset.name)
            if (!name || !name.trim()) return
            await api(`/datasets/${id}`, { method: 'PUT', body: JSON.stringify({ name }) })
            refresh()
        })

    const deleteDataset = () =>
        run(async () => {
            if (!window.confirm(`Delete "${dataset.name}" and all its records? This cannot be undone.`)) return
            await api(`/datasets/${id}`, { method: 'DELETE' })
            onChanged()
        })

    // ----- columns -----
    const forgetColumn = (name) => {
        if (searchColumn === name) setSearchColumn('')
        if (sort.column === name) setSort({ column: '', dir: 'asc' })
        setHidden((h) => h.filter((n) => n !== name))
    }

    const addColumn = (e) => {
        e.preventDefault()
        if (!colName.trim()) return
        run(async () => {
            await api(`/datasets/${id}/columns`, {
                method: 'POST',
                body: JSON.stringify({ name: colName, dataType: colType }),
            })
            setColName('')
            refresh()
        })
    }

    const renameColumn = (c) =>
        run(async () => {
            const name = window.prompt('New column name', c.name)
            if (!name || !name.trim() || name === c.name) return
            await api(`/columns/${c.id}`, {
                method: 'PUT',
                body: JSON.stringify({ name, dataType: c.dataType }),
            })
            forgetColumn(c.name)
            refresh()
        })

    const changeType = (c, dataType) =>
        run(async () => {
            await api(`/columns/${c.id}`, {
                method: 'PUT',
                body: JSON.stringify({ name: c.name, dataType }),
            })
            refresh()
        })

    const deleteColumn = (c) =>
        run(async () => {
            if (!window.confirm(`Delete column "${c.name}"? Its values are removed from every record.`)) return
            await api(`/columns/${c.id}`, { method: 'DELETE' })
            forgetColumn(c.name)
            refresh()
        })

    // ----- sorting, paging, visible columns -----
    const toggleSort = (name) => {
        setPage(0)
        setSort((s) => {
            if (s.column !== name) return { column: name, dir: 'asc' }
            if (s.dir === 'asc') return { column: name, dir: 'desc' }
            return { column: '', dir: 'asc' }
        })
    }

    const visibleColumns = columns.filter((c) => !hidden.includes(c.name))
    const shownColumns = editing !== null ? columns : visibleColumns

    const toggleColumn = (name) =>
        setHidden((h) => {
            if (h.includes(name)) return h.filter((n) => n !== name)
            if (visibleColumns.length <= 1) return h
            return [...h, name]
        })

    const pages = Math.max(1, Math.ceil(total / pageSize))
    const from = total === 0 ? 0 : page * pageSize + 1
    const to = page * pageSize + records.length

    // ----- records -----
    const startAdd = () => {
        setEditing('new')
        setDraft({})
    }

    const startEdit = (r) => {
        const values = {}
        columns.forEach((c) => {
            const v = r.data[c.name]
            values[c.name] = v === null || v === undefined ? '' : String(v)
        })
        setEditing(r.id)
        setDraft(values)
    }

    const cancelEdit = () => {
        setEditing(null)
        setDraft({})
    }

    const saveRecord = () =>
        run(async () => {
            const url = editing === 'new' ? `/datasets/${id}/records` : `/datasets/${id}/records/${editing}`
            await api(url, {
                method: editing === 'new' ? 'POST' : 'PUT',
                body: JSON.stringify({ data: draft }),
            })
            cancelEdit()
            refresh()
        })

    const deleteSelected = () =>
        run(async () => {
            if (!window.confirm(`Delete ${selected.length} record(s)? This cannot be undone.`)) return
            await api(`/datasets/${id}/records?ids=${selected.join(',')}`, { method: 'DELETE' })
            refresh()
        })

    const allSelected = records.length > 0 && selected.length === records.length
    const toggleAll = () => setSelected(allSelected ? [] : records.map((r) => r.id))
    const toggleOne = (rid) =>
        setSelected((s) => (s.includes(rid) ? s.filter((x) => x !== rid) : [...s, rid]))

    const editRow = (key) => (
        <tr key={key} className="editing">
            <td></td>
            {shownColumns.map((c) => (
                <td key={c.id}>
                    <CellInput
                        column={c}
                        value={draft[c.name] ?? ''}
                        onChange={(v) => setDraft((d) => ({ ...d, [c.name]: v }))}
                    />
                </td>
            ))}
            <td className="actions">
                <button onClick={saveRecord}>Save</button>
                <button className="secondary" onClick={cancelEdit}>Cancel</button>
            </td>
        </tr>
    )

    return (
        <div>
            <div className="header">
                <h1>{dataset.name}</h1>
                <div>
                    <button className="secondary" onClick={renameDataset}>Rename</button>
                    <button className="danger" onClick={deleteDataset}>Delete dataset</button>
                </div>
            </div>

            <section className="panel">
                <h3>Columns</h3>
                <div className="chips">
                    {columns.map((c) => (
                        <span className="chip" key={c.id}>
                            {c.name}
                            <select value={c.dataType} onChange={(e) => changeType(c, e.target.value)}>
                                {TYPES.map((t) => (
                                    <option key={t}>{t}</option>
                                ))}
                            </select>
                            <button className="icon" title="Rename" onClick={() => renameColumn(c)}>✎</button>
                            <button className="icon" title="Delete" onClick={() => deleteColumn(c)}>✕</button>
                        </span>
                    ))}
                    {columns.length === 0 && <span className="muted">No columns yet.</span>}
                </div>
                <form onSubmit={addColumn} className="row">
                    <input
                        placeholder="New column name"
                        value={colName}
                        onChange={(e) => setColName(e.target.value)}
                    />
                    <select value={colType} onChange={(e) => setColType(e.target.value)}>
                        {TYPES.map((t) => (
                            <option key={t}>{t}</option>
                        ))}
                    </select>
                    <button type="submit">Add column</button>
                </form>
            </section>

            <section className="panel">
                <div className="row">
                    <input
                        className="search"
                        placeholder="Search records..."
                        value={query}
                        onChange={(e) => {
                            setQuery(e.target.value)
                            setPage(0)
                        }}
                    />
                    <select
                        value={searchColumn}
                        onChange={(e) => {
                            setSearchColumn(e.target.value)
                            setPage(0)
                        }}
                    >
                        <option value="">All columns</option>
                        {columns.map((c) => (
                            <option key={c.id} value={c.name}>{c.name}</option>
                        ))}
                    </select>
                </div>
                <p className="muted">
                    {term
                        ? `${total} matching record${total === 1 ? '' : 's'}`
                        : `${total} record${total === 1 ? '' : 's'}`}
                </p>

                <div className="toolbar">
                    <button onClick={startAdd} disabled={columns.length === 0 || editing !== null}>
                        + Add record
                    </button>
                    <div className="dropdown">
                        <button className="secondary" onClick={() => setShowCols((v) => !v)}>
                            Columns ({visibleColumns.length}/{columns.length})
                        </button>
                        {showCols && (
                            <div className="menu">
                                {columns.map((c) => (
                                    <label key={c.id}>
                                        <input
                                            type="checkbox"
                                            checked={!hidden.includes(c.name)}
                                            onChange={() => toggleColumn(c.name)}
                                        />
                                        {c.name}
                                    </label>
                                ))}
                            </div>
                        )}
                    </div>
                    {selected.length > 0 && (
                        <button className="danger" onClick={deleteSelected}>
                            Delete selected ({selected.length})
                        </button>
                    )}
                </div>
                {editing !== null && hidden.length > 0 && (
                    <p className="muted">All columns are shown while you edit.</p>
                )}

                {columns.length === 0 ? (
                    <p className="muted">Add a column first, then you can add records.</p>
                ) : (
                    <>
                        <div className="table-wrap">
                            <table>
                                <thead>
                                <tr>
                                    <th>
                                        <input type="checkbox" checked={allSelected} onChange={toggleAll} />
                                    </th>
                                    {shownColumns.map((c) => (
                                        <th key={c.id} className="sortable" onClick={() => toggleSort(c.name)}>
                                            {c.name}
                                            <span className="arrow">
                                                {sort.column === c.name ? (sort.dir === 'asc' ? ' ▲' : ' ▼') : ''}
                                            </span>
                                        </th>
                                    ))}
                                    <th></th>
                                </tr>
                                </thead>
                                <tbody>
                                {editing === 'new' && editRow('new')}
                                {records.map((r) =>
                                    editing === r.id ? (
                                        editRow(r.id)
                                    ) : (
                                        <tr key={r.id}>
                                            <td>
                                                <input
                                                    type="checkbox"
                                                    checked={selected.includes(r.id)}
                                                    onChange={() => toggleOne(r.id)}
                                                />
                                            </td>
                                            {shownColumns.map((c) => (
                                                <td key={c.id}>
                                                    <Highlight
                                                        text={r.data[c.name]}
                                                        term={!searchColumn || searchColumn === c.name ? term : ''}
                                                    />
                                                </td>
                                            ))}
                                            <td className="actions">
                                                <button className="secondary" onClick={() => setDetail(r)}>View</button>
                                                <button
                                                    className="secondary"
                                                    onClick={() => startEdit(r)}
                                                    disabled={editing !== null}
                                                >
                                                    Edit
                                                </button>
                                            </td>
                                        </tr>
                                    )
                                )}
                                </tbody>
                            </table>
                            {records.length === 0 && editing === null && (
                                <p className="muted pad">{term ? 'No matching records.' : 'No records yet.'}</p>
                            )}
                        </div>

                        <div className="pager">
                            <span className="muted">
                                Showing {from}-{to} of {total}
                            </span>
                            <div className="row">
                                <select
                                    value={pageSize}
                                    onChange={(e) => {
                                        setPageSize(Number(e.target.value))
                                        setPage(0)
                                    }}
                                >
                                    {PAGE_SIZES.map((n) => (
                                        <option key={n} value={n}>{n} per page</option>
                                    ))}
                                </select>
                                <button className="secondary" onClick={() => setPage((p) => p - 1)} disabled={page === 0}>
                                    Previous
                                </button>
                                <span>Page {page + 1} of {pages}</span>
                                <button
                                    className="secondary"
                                    onClick={() => setPage((p) => p + 1)}
                                    disabled={page + 1 >= pages}
                                >
                                    Next
                                </button>
                            </div>
                        </div>
                    </>
                )}
            </section>

            {detail && (
                <div className="overlay" onClick={() => setDetail(null)}>
                    <div className="modal" onClick={(e) => e.stopPropagation()}>
                        <h3>Record details</h3>
                        <dl>
                            {columns.map((c) => (
                                <div className="field" key={c.id}>
                                    <dt>
                                        {c.name} <small>{c.dataType}</small>
                                    </dt>
                                    <dd>
                                        {detail.data[c.name] === null || detail.data[c.name] === undefined ? (
                                            <span className="muted">-</span>
                                        ) : (
                                            String(detail.data[c.name])
                                        )}
                                    </dd>
                                </div>
                            ))}
                        </dl>
                        <div className="row">
                            <button
                                onClick={() => {
                                    startEdit(detail)
                                    setDetail(null)
                                }}
                                disabled={editing !== null}
                            >
                                Edit
                            </button>
                            <button className="secondary" onClick={() => setDetail(null)}>Close</button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    )
}

function CellInput({ column, value, onChange }) {
    if (column.dataType === 'BOOLEAN') {
        return (
            <select value={value} onChange={(e) => onChange(e.target.value)}>
                <option value="">-</option>
                <option value="true">true</option>
                <option value="false">false</option>
            </select>
        )
    }
    const type = column.dataType === 'NUMBER' ? 'number' : column.dataType === 'DATE' ? 'date' : 'text'
    return <input type={type} step="any" value={value} onChange={(e) => onChange(e.target.value)} />
}

function Highlight({ text, term }) {
    const s = text === null || text === undefined ? '' : String(text)
    if (!term) return s
    const escaped = term.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    const parts = s.split(new RegExp(`(${escaped})`, 'gi'))
    return parts.map((p, i) =>
        p.toLowerCase() === term.toLowerCase() ? <mark key={i}>{p}</mark> : p
    )
}
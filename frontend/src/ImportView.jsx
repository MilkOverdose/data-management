import { useState, useEffect } from 'react'
import { apiFetch } from './api'

const TYPES = ['TEXT', 'NUMBER', 'DATE', 'BOOLEAN']

async function request(path, options) {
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
    return res.json()
}

export function ImportView({ onImported, setError }) {
    const [file, setFile] = useState(null)
    const [preview, setPreview] = useState(null)
    const [sheet, setSheet] = useState('')
    const [datasetName, setDatasetName] = useState('')
    const [columns, setColumns] = useState([])
    const [busy, setBusy] = useState(false)
    const [summary, setSummary] = useState(null)

    const reset = () => {
        setFile(null)
        setPreview(null)
        setSheet('')
        setDatasetName('')
        setColumns([])
        setSummary(null)
    }

    async function loadPreview(f, sheetName) {
        setBusy(true)
        try {
            const form = new FormData()
            form.append('file', f)
            if (sheetName) form.append('sheet', sheetName)
            const p = await request('/imports/preview', { method: 'POST', body: form })
            setPreview(p)
            setSheet(p.sheet)
            setColumns(
                p.columns.map((c) => ({ index: c.index, name: c.header, type: c.detectedType, skip: false }))
            )
        } catch (e) {
            setError(e.message)
            reset()
        } finally {
            setBusy(false)
        }
    }

    function onFile(e) {
        const f = e.target.files[0]
        e.target.value = ''
        if (!f) return
        reset()
        setFile(f)
        setDatasetName(f.name.replace(/\.[^.]+$/, ''))
        loadPreview(f, null)
    }

    const update = (i, patch) =>
        setColumns((cols) => cols.map((c, idx) => (idx === i ? { ...c, ...patch } : c)))

    async function runImport() {
        setBusy(true)
        try {
            const form = new FormData()
            form.append('file', file)
            form.append('sheet', sheet)
            form.append('datasetName', datasetName)
            form.append('mappings', new Blob([JSON.stringify(columns)], { type: 'application/json' }))
            setSummary(await request('/imports', { method: 'POST', body: form }))
        } catch (e) {
            setError(e.message)
        } finally {
            setBusy(false)
        }
    }

    if (summary) {
        return (
            <div>
                <h1>Import finished</h1>
                <section className="panel">
                    <p>
                        Created dataset <b>{summary.datasetName}</b>.
                    </p>
                    <div className="stats">
                        <div className="stat"><b>{summary.imported}</b>Imported</div>
                        <div className="stat"><b>{summary.skipped}</b>Skipped</div>
                        <div className="stat"><b>{summary.failed}</b>Failed</div>
                    </div>
                    {summary.issues.length > 0 && (
                        <>
                            <h3>Details</h3>
                            <ul className="issues">
                                {summary.issues.map((m, i) => (
                                    <li key={i}>{m}</li>
                                ))}
                            </ul>
                            {summary.issues.length >= 50 && <p className="muted">Showing the first 50 messages.</p>}
                        </>
                    )}
                    <p className="muted">
                        Skipped rows are blank or duplicate rows. Failed rows had a value that does not match
                        the column type.
                    </p>
                    <div className="row">
                        <button onClick={() => onImported(summary.datasetId)}>View dataset</button>
                        <button className="secondary" onClick={reset}>Import another file</button>
                    </div>
                </section>
            </div>
        )
    }

    if (!preview) {
        return (
            <div>
                <h1>Import file</h1>
                <section className="panel drop">
                    <p>Choose an Excel (.xlsx, .xls) or CSV file.</p>
                    <input type="file" accept=".xlsx,.xls,.csv" onChange={onFile} disabled={busy} />
                    {busy && <p className="muted">Reading file...</p>}
                </section>
            </div>
        )
    }

    const included = columns.filter((c) => !c.skip).length

    return (
        <div>
            <h1>Import file</h1>

            <section className="panel">
                <h3>1. Dataset</h3>
                <div className="row">
                    <input
                        value={datasetName}
                        onChange={(e) => setDatasetName(e.target.value)}
                        placeholder="Dataset name"
                    />
                    {preview.sheets.length > 1 && (
                        <select value={sheet} onChange={(e) => loadPreview(file, e.target.value)} disabled={busy}>
                            {preview.sheets.map((s) => (
                                <option key={s}>{s}</option>
                            ))}
                        </select>
                    )}
                </div>
                <p className="muted">
                    {preview.fileName}: {preview.totalRows} data rows, {preview.columns.length} columns
                </p>
            </section>

            <section className="panel">
                <h3>2. Columns</h3>
                <div className="table-wrap">
                    <table>
                        <thead>
                        <tr>
                            <th>Import</th>
                            <th>In file</th>
                            <th>Column name</th>
                            <th>Type</th>
                        </tr>
                        </thead>
                        <tbody>
                        {columns.map((c, i) => (
                            <tr key={c.index}>
                                <td>
                                    <input
                                        type="checkbox"
                                        checked={!c.skip}
                                        onChange={(e) => update(i, { skip: !e.target.checked })}
                                    />
                                </td>
                                <td>{preview.columns[i].header}</td>
                                <td>
                                    <input
                                        value={c.name}
                                        disabled={c.skip}
                                        onChange={(e) => update(i, { name: e.target.value })}
                                    />
                                </td>
                                <td>
                                    <select
                                        value={c.type}
                                        disabled={c.skip}
                                        onChange={(e) => update(i, { type: e.target.value })}
                                    >
                                        {TYPES.map((t) => (
                                            <option key={t}>{t}</option>
                                        ))}
                                    </select>
                                </td>
                            </tr>
                        ))}
                        </tbody>
                    </table>
                </div>
            </section>

            <section className="panel">
                <h3>3. Preview (first {preview.sampleRows.length} rows)</h3>
                <div className="table-wrap">
                    <table>
                        <thead>
                        <tr>
                            {preview.columns.map((c) => (
                                <th key={c.index}>{c.header}</th>
                            ))}
                        </tr>
                        </thead>
                        <tbody>
                        {preview.sampleRows.map((r, ri) => (
                            <tr key={ri}>
                                {preview.columns.map((c) => (
                                    <td key={c.index}>{r[c.index]}</td>
                                ))}
                            </tr>
                        ))}
                        </tbody>
                    </table>
                </div>
                <div className="toolbar">
                    <button onClick={runImport} disabled={busy || included === 0 || !datasetName.trim()}>
                        {busy ? 'Working...' : `Import ${preview.totalRows} rows`}
                    </button>
                    <button className="secondary" onClick={reset} disabled={busy}>Cancel</button>
                </div>
            </section>
        </div>
    )
}

export function HistoryView({ setError }) {
    const [jobs, setJobs] = useState(null)

    useEffect(() => {
        request('/imports')
            .then(setJobs)
            .catch((e) => setError(e.message))
    }, [setError])

    return (
        <div>
            <h1>Import history</h1>
            <section className="panel">
                {jobs === null ? (
                    <p className="muted">Loading...</p>
                ) : jobs.length === 0 ? (
                    <p className="muted">No imports yet.</p>
                ) : (
                    <div className="table-wrap">
                        <table>
                            <thead>
                            <tr>
                                <th>Date</th>
                                <th>File</th>
                                <th>Sheet</th>
                                <th>Dataset</th>
                                <th>Imported</th>
                                <th>Skipped</th>
                                <th>Failed</th>
                            </tr>
                            </thead>
                            <tbody>
                            {jobs.map((j) => (
                                <tr key={j.id}>
                                    <td>{new Date(j.createdAt).toLocaleString()}</td>
                                    <td>{j.fileName}</td>
                                    <td>{j.sheetName}</td>
                                    <td>{j.datasetName}</td>
                                    <td>{j.imported}</td>
                                    <td>{j.skipped}</td>
                                    <td>{j.failed}</td>
                                </tr>
                            ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>
        </div>
    )
}
import { useState, useEffect } from 'react'
import { apiFetch, errorMessage } from './api'

const pct = (r) => `${(r * 100).toFixed(r > 0 && r < 0.1 ? 1 : 0)}%`
const num = (n) =>
    Number.isInteger(n)
        ? n.toLocaleString()
        : n.toLocaleString(undefined, { maximumFractionDigits: 2 })

function Stat({ label, value }) {
    return (
        <div className="sum-stat">
            <span className="sum-stat-value">{value}</span>
            <span className="sum-stat-label">{label}</span>
        </div>
    )
}

function Bar({ ratio, label }) {
    return (
        <div className="bar" role="img" aria-label={label}>
            <div className="bar-fill" style={{ width: `${Math.max(0, Math.min(1, ratio)) * 100}%` }} />
        </div>
    )
}

function Histogram({ bins }) {
    const max = Math.max(...bins.map((b) => b.count), 1)
    return (
        <div className="hist">
            <div className="hist-bars">
                {bins.map((b, i) => (
                    <div
                        key={i}
                        className="hist-col"
                        title={`${num(b.from)} – ${num(b.to)}: ${b.count.toLocaleString()}`}
                    >
                        <div className="hist-bar" style={{ height: `${(b.count / max) * 100}%` }} />
                    </div>
                ))}
            </div>
            <div className="hist-axis">
                <span>{num(bins[0].from)}</span>
                <span>{num(bins[bins.length - 1].to)}</span>
            </div>
        </div>
    )
}

function TopValues({ values, filled }) {
    if (!values.length) return null
    return (
        <div className="top">
            <h4>Most common</h4>
            {values.map((v) => (
                <div className="top-row" key={v.value}>
                    <span className="top-name" title={v.value}>{v.value}</span>
                    <Bar ratio={filled ? v.count / filled : 0} label={`${v.value}: ${v.count}`} />
                    <span className="top-count">{v.count.toLocaleString()}</span>
                </div>
            ))}
        </div>
    )
}

function ColumnCard({ col }) {
    const { number, date, bool, text } = col
    return (
        <section className="panel colcard">
            <div className="colcard-head">
                <h3>{col.name}</h3>
                <span className="badge">{col.dataType}</span>
            </div>

            <div className="fill">
                <div className="fill-meta">
                    <span>{pct(col.filledRatio)} filled</span>
                    <span className="muted">
                        {col.filled.toLocaleString()} filled · {col.missing.toLocaleString()} missing
                    </span>
                </div>
                <Bar ratio={col.filledRatio} label={`${pct(col.filledRatio)} filled`} />
            </div>

            {col.invalid > 0 && (
                <p className="warn">
                    {col.invalid.toLocaleString()} value{col.invalid === 1 ? '' : 's'} do not match the{' '}
                    {col.dataType.toLowerCase()} type.
                </p>
            )}

            <div className="sum-stats">
                <Stat
                    label="distinct"
                    value={`${col.distinct.toLocaleString()}${col.distinctCapped ? '+' : ''}`}
                />
                {number && (
                    <>
                        <Stat label="min" value={num(number.min)} />
                        <Stat label="max" value={num(number.max)} />
                        <Stat label="mean" value={num(number.mean)} />
                        <Stat label="median" value={num(number.median)} />
                        <Stat label="std dev" value={num(number.stdDev)} />
                        <Stat label="sum" value={num(number.sum)} />
                    </>
                )}
                {date && (
                    <>
                        <Stat label="earliest" value={date.min} />
                        <Stat label="latest" value={date.max} />
                        <Stat label="span (days)" value={date.spanDays.toLocaleString()} />
                    </>
                )}
                {bool && (
                    <>
                        <Stat label="true" value={bool.trueCount.toLocaleString()} />
                        <Stat label="false" value={bool.falseCount.toLocaleString()} />
                    </>
                )}
                {text && (
                    <>
                        <Stat label="shortest" value={text.minLength} />
                        <Stat label="longest" value={text.maxLength} />
                        <Stat label="avg length" value={num(text.avgLength)} />
                    </>
                )}
            </div>

            {number && number.histogram.length > 1 && <Histogram bins={number.histogram} />}
            {!number && <TopValues values={col.topValues} filled={col.filled} />}
        </section>
    )
}

export default function SummaryView({ dataset, onBack, setError }) {
    const [reloadKey, setReloadKey] = useState(0)
    const [result, setResult] = useState({ key: -1, data: null })
    const loading = result.key !== reloadKey
    const summary = result.data

    useEffect(() => {
        let cancelled = false
        ;(async () => {
            try {
                const res = await apiFetch(`/api/datasets/${dataset.id}/summary`)
                if (!res.ok) throw new Error(await errorMessage(res))
                const data = await res.json()
                if (!cancelled) setResult({ key: reloadKey, data })
            } catch (e) {
                if (cancelled) return
                setError(e.message)
                setResult((r) => ({ key: reloadKey, data: r.data }))
            }
        })()
        return () => {
            cancelled = true
        }
    }, [dataset.id, reloadKey, setError])

    const load = () => setReloadKey((k) => k + 1)

    return (
        <div>
            <div className="header">
                <h1>{dataset.name} · Summary</h1>
                <div>
                    <button className="secondary" onClick={load} disabled={loading}>
                        {loading ? 'Refreshing…' : 'Refresh'}
                    </button>
                    <button className="secondary" onClick={onBack}>Back to data</button>
                </div>
            </div>

            {!summary && loading && <p className="muted">Calculating summary…</p>}

            {summary && (
                <>
                    <section className="panel overview">
                        <Stat label="records" value={summary.recordCount.toLocaleString()} />
                        <Stat label="columns" value={summary.columnCount} />
                        <Stat label="cells filled" value={summary.filledCells.toLocaleString()} />
                        <Stat label="cells missing" value={(summary.totalCells - summary.filledCells).toLocaleString()} />
                        <div className="overview-complete">
                            <div className="fill-meta">
                                <span>{pct(summary.completeness)} complete</span>
                            </div>
                            <Bar ratio={summary.completeness} label={`${pct(summary.completeness)} complete`} />
                        </div>
                    </section>

                    {summary.columnCount === 0 && <p className="muted">This dataset has no columns yet.</p>}
                    {summary.columnCount > 0 && summary.recordCount === 0 && (
                        <p className="muted">No records yet, so there is nothing to summarise.</p>
                    )}

                    <div className="colgrid">
                        {summary.columns.map((c) => (
                            <ColumnCard key={c.name} col={c} />
                        ))}
                    </div>
                </>
            )}
        </div>
    )
}

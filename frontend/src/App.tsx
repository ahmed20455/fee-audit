import { AccuracyPanel, CategoryTable, SellerTable } from './components/DataTables'
import { StatCard } from './components/StatCard'
import { TypeBars } from './components/TypeBars'
import { formatAmount, formatCount, formatTime } from './format'
import { useDashboard, type DashboardState } from './hooks/useDashboard'

function Dashboard({ state }: { state: DashboardState }) {
  if (state.status === 'loading') {
    return <p className="muted">Loading…</p>
  }
  if (state.status === 'error') {
    return (
      <p className="banner banner--error" role="alert">
        {state.message}
      </p>
    )
  }

  const { summary, categories, accuracy } = state.data
  const { totals } = summary
  const breachedCount = categories.filter((category) => category.breached).length

  return (
    <>
      <section className="grid grid--stats" aria-label="Key figures">
        <StatCard label="Total fees charged" value={formatAmount(totals.totalFeesCharged)} />
        <StatCard
          label="Transactions"
          value={formatCount(totals.totalTransactions)}
          hint={`${formatCount(totals.flaggedTransactions)} flagged`}
        />
        <StatCard
          label="Flagged sellers"
          value={formatCount(totals.flaggedSellers)}
          tone={totals.flaggedSellers > 0 ? 'alert' : 'default'}
        />
        <StatCard
          label="Categories over threshold"
          value={`${breachedCount} / ${categories.length}`}
          tone={breachedCount > 0 ? 'alert' : 'default'}
        />
      </section>

      <section className="grid grid--two">
        <article className="card">
          <h2>Anomalies by type</h2>
          <TypeBars items={summary.byType} />
        </article>
        <article className="card">
          <h2>Detection accuracy</h2>
          <AccuracyPanel report={accuracy} />
        </article>
        <article className="card">
          <h2>Discrepancy rate by category</h2>
          <CategoryTable rows={categories} />
        </article>
        <article className="card">
          <h2>Top flagged sellers</h2>
          <SellerTable rows={summary.topSellers} />
        </article>
      </section>

      <p className="muted footnote">Updated {formatTime(state.refreshedAt)} · refreshes every 30 seconds</p>
    </>
  )
}

export function App() {
  const { state, refreshError, running, lastRun, runError, runReconciliation } = useDashboard()

  return (
    <main className="page">
      <header className="page__header">
        <div>
          <h1>Seller Fee Audit</h1>
          <p className="muted">
            Recalculates expected fees from the fee rules and flags overcharges, undercharges, zero-fee
            transactions and duplicate billing.
          </p>
        </div>
        <div className="actions">
          <button
            type="button"
            className="button"
            onClick={() => void runReconciliation()}
            disabled={running}
          >
            {running ? 'Running…' : 'Run reconciliation'}
          </button>
          {lastRun && (
            <span className="muted">
              Last run: {formatCount(lastRun.totalFlagged)} flagged in {formatCount(lastRun.durationMs)} ms
            </span>
          )}
        </div>
      </header>

      {runError && (
        <p className="banner banner--error" role="alert">
          Reconciliation failed: {runError}
        </p>
      )}
      {refreshError && state.status === 'ready' && (
        <p className="banner banner--warn" role="status">
          Could not refresh: {refreshError}. Showing the last loaded data.
        </p>
      )}

      <Dashboard state={state} />
    </main>
  )
}
import { formatCount, formatPercent, humanize } from '../format'
import type { AccuracyReport, CategoryRate, SellerAnomalies } from '../types'

export function CategoryTable({ rows }: { rows: CategoryRate[] }) {
  return (
    <table className="table">
      <thead>
        <tr>
          <th>Category</th>
          <th className="num">Transactions</th>
          <th className="num">Flagged</th>
          <th className="num">Rate</th>
          <th>Status</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((row) => (
          <tr key={row.category}>
            <td>{humanize(row.category)}</td>
            <td className="num">{formatCount(row.txnCount)}</td>
            <td className="num">{formatCount(row.flaggedCount)}</td>
            <td className="num">{formatPercent(row.discrepancyRate)}</td>
            <td>
              <span className={row.breached ? 'badge badge--alert' : 'badge badge--ok'}>
                {row.breached ? 'Over threshold' : 'OK'}
              </span>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

export function SellerTable({ rows }: { rows: SellerAnomalies[] }) {
  if (rows.length === 0) {
    return <p className="muted">No flagged sellers.</p>
  }
  return (
    <table className="table">
      <thead>
        <tr>
          <th>#</th>
          <th>Seller</th>
          <th className="num">Anomalies</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((row, index) => (
          <tr key={row.sellerId}>
            <td>{index + 1}</td>
            <td>{row.sellerId}</td>
            <td className="num">{formatCount(row.anomalyCount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

export function AccuracyPanel({ report }: { report: AccuracyReport }) {
  const { overall, byType } = report
  if (overall.labelled === 0) {
    return <p className="muted">No ground-truth labels are loaded, so accuracy cannot be measured.</p>
  }
  return (
    <>
      <dl className="metrics">
        <div>
          <dt>Recall</dt>
          <dd>{formatPercent(overall.recallScore)}</dd>
        </div>
        <div>
          <dt>Precision</dt>
          <dd>{formatPercent(overall.precisionScore)}</dd>
        </div>
        <div>
          <dt>Detected</dt>
          <dd>
            {formatCount(overall.truePositives)} / {formatCount(overall.labelled)}
          </dd>
        </div>
      </dl>
      <table className="table">
        <thead>
          <tr>
            <th>Anomaly type</th>
            <th className="num">Injected</th>
            <th className="num">Detected</th>
            <th className="num">Recall</th>
          </tr>
        </thead>
        <tbody>
          {byType.map((row) => (
            <tr key={row.anomalyType}>
              <td>{humanize(row.anomalyType)}</td>
              <td className="num">{formatCount(row.labelled)}</td>
              <td className="num">{formatCount(row.detected)}</td>
              <td className="num">{formatPercent(row.recallScore)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="muted">Measured on simulated data with injected anomalies.</p>
    </>
  )
}
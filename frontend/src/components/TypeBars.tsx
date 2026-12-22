import { formatAmount, formatCount, humanize } from '../format'
import type { TypeBreakdown } from '../types'

const ROW_HEIGHT = 40
const LABEL_WIDTH = 110
const BAR_AREA = 280
const VALUE_AREA = 170
const WIDTH = LABEL_WIDTH + BAR_AREA + VALUE_AREA

export function TypeBars({ items }: { items: TypeBreakdown[] }) {
  if (items.length === 0) {
    return <p className="muted">No anomalies flagged yet. Run a reconciliation.</p>
  }

  const max = Math.max(1, ...items.map((item) => item.anomalyCount))

  return (
    <svg
      className="bars"
      viewBox={`0 0 ${WIDTH} ${items.length * ROW_HEIGHT}`}
      role="img"
      aria-label="Anomalies by type, with the fee amount affected"
    >
      {items.map((item, index) => {
        const barWidth = Math.max(3, (item.anomalyCount / max) * BAR_AREA)
        return (
          <g key={item.type} transform={`translate(0 ${index * ROW_HEIGHT})`}>
            <text className="bars__label" x={0} y={25}>
              {humanize(item.type)}
            </text>
            <rect
              className={`bars__bar bars__bar--${item.type.toLowerCase()}`}
              x={LABEL_WIDTH}
              y={9}
              width={barWidth}
              height={22}
              rx={4}
            />
            <text className="bars__value" x={LABEL_WIDTH + barWidth + 10} y={25}>
              {formatCount(item.anomalyCount)} · {formatAmount(item.feeImpact)}
            </text>
          </g>
        )
      })}
    </svg>
  )
}
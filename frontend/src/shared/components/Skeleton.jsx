export default function Skeleton({ width = '100%', height = 12, radius = 8, className = '', style }) {
  return (
    <span
      aria-hidden="true"
      className={`ui-skeleton ${className}`}
      style={{ display: 'block', width, height, borderRadius: radius, ...style }}
    />
  );
}

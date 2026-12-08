import BrandLogo from '@shared/layout/BrandLogo.jsx';

export default function Brand({ compact = false, onDark = false }) {
  return (
    <BrandLogo theme={onDark ? 'dark' : 'light'} size="md" showTagline={!compact} />
  );
}

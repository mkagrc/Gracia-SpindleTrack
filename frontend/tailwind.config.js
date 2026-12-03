/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx,ts,tsx}'],
  theme: {
    extend: {
      colors: {
        brand: 'var(--brand-600)',
        ink: 'var(--color-text)',
        canvas: 'var(--color-bg)',
      },
      fontFamily: {
        sans: ['var(--font-sans)'],
      },
      boxShadow: {
        soft: 'var(--shadow-soft)',
      },
      zIndex: {
        header: '20',
        overlay: '30',
        drawer: '40',
        dropdown: '40',
        modal: '50',
        modalTop: '60',
        toast: '80',
      },
    },
  },
  plugins: [],
};

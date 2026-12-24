/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        canvas: '#F7F6F2',
        surface: '#FFFFFF',
        well: '#F2EFE9',
        border: '#E7E5DF',
        outline: '#D6D3CD',
        ink: '#14181F',
        muted: '#57534E',
        emerald: {
          deep: '#057A55',
          hover: '#046C4E',
          bright: '#059669',
          tint: '#ECFDF5',
          ink: '#065F46',
        },
        marigold: {
          DEFAULT: '#D97706',
          spark: '#F59E0B',
          tint: '#FFFBEB',
          ink: '#92400E',
        },
        udhaar: {
          DEFAULT: '#C81E1E',
          tint: '#FEF2F2',
          ink: '#991B1B',
        },
      },
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
      borderRadius: {
        field: '12px',
        card: '16px',
        modal: '22px',
      },
      boxShadow: {
        card: '0 1px 2px rgba(20, 24, 31, 0.04), 0 4px 16px rgba(20, 24, 31, 0.04)',
        phone: '0 24px 64px -16px rgba(20, 24, 31, 0.18), 0 4px 16px rgba(20, 24, 31, 0.06)',
      },
    },
  },
  plugins: [],
};

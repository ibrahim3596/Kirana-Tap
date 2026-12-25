/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        canvas: '#E5E8CE',
        surface: '#F8F9F2',
        well: '#ECEEE0',
        border: '#CFD5BC',
        outline: '#789575',
        ink: '#1C221B',
        muted: '#495446',
        emerald: {
          deep: '#1F4E3D',
          hover: '#173B2E',
          bright: '#2B6650',
          tint: '#D6E6D9',
          ink: '#163A2D',
        },
        marigold: {
          DEFAULT: '#B45309',
          spark: '#D97706',
          tint: '#F6EFE1',
          ink: '#78350F',
        },
        udhaar: {
          DEFAULT: '#8C2D19',
          tint: '#F4E6DF',
          ink: '#7A2414',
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

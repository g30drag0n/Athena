/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./src/**/*.{html,ts}'],
  theme: {
    extend: {
      colors: {
        ink: '#111111',
        paper: '#E4D9B8',
        person: '#7F77DD',
        decision: '#D85A30',
        topic: '#378ADD',
        meeting: '#1D9E75',
        document: '#EF9F27',
      },
      fontFamily: {
        mono: ['"JetBrains Mono"', '"Courier New"', 'monospace'],
        grotesk: ['"Archivo Black"', '"Arial Black"', 'sans-serif'],
      },
      boxShadow: {
        brutal: '6px 6px 0 0 #111111',
        'brutal-sm': '4px 4px 0 0 #111111',
        'brutal-lg': '8px 8px 0 0 #111111',
      },
      borderRadius: {
        none: '0px',
      },
    },
  },
  plugins: [],
}

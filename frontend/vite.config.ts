import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// Lokale Entwicklung: API und IdP werden über den Web-Container (Port 8080) erreicht.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8480',
      '/auth': 'http://localhost:8480',
    },
  },
  test: {
    environment: 'node',
  },
});

import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/AUTH-SERVICE': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/POLICY-SERVICE': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/CLAIM-SERVICE': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/SETTLEMENT-SERVICE': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});

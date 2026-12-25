import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// In development the browser only talks to Vite (port 5173). The proxy forwards
// API calls to the right microservice, so the backend needs no CORS setup.
const FLEET_SERVICE = 'http://localhost:8081'
const AI_SERVICE = 'http://localhost:8080'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api/auth': { target: FLEET_SERVICE, changeOrigin: true },
      '/api/vehicles': { target: FLEET_SERVICE, changeOrigin: true },
      '/api/maintenance-records': { target: FLEET_SERVICE, changeOrigin: true },
      '/api/ai': { target: AI_SERVICE, changeOrigin: true },
    },
  },
})

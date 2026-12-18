import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
const proxy = { '/api': 'http://localhost:8080' }
export default defineConfig({ plugins: [react()], server: { host: 'localhost', port: 5173, strictPort: true, proxy }, preview: { host: 'localhost', port: 4173, strictPort: true, proxy } })

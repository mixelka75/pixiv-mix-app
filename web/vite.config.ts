import { defineConfig, type ProxyOptions } from 'vite'
import react from '@vitejs/plugin-react'

// Local development only. Production uses the existing nginx / Worker contract.
// Don't relay browser cookies, credentials on redirects, or upstream HTML as
// an executable same-origin document.
function proxy(images: boolean): ProxyOptions {
  return {
    target: images ? 'https://i.pximg.net' : 'https://www.pixiv.net',
    changeOrigin: true,
    followRedirects: false,
    rewrite: path => path.replace(/^\/(pixiv|img)/, ''),
    configure(server) {
      server.on('proxyReq', (out, req) => {
        for (const header of ['cookie', 'authorization', 'x-pixmix-cookie', 'x-pixmix-token', 'origin', 'x-csrf-token']) {
          out.removeHeader(header)
        }
        out.setHeader('referer', 'https://www.pixiv.net/')
        if (images) return
        const cookie = req.headers['x-pixmix-cookie']
        if (cookie) out.setHeader('cookie', cookie)
        const csrf = req.headers['x-csrf-token']
        if (csrf) {
          out.setHeader('origin', 'https://www.pixiv.net')
          out.setHeader('x-csrf-token', csrf)
        }
      })
      server.on('proxyRes', res => {
        const headers = res.headers
        if (!images) {
          if (headers['set-cookie']) headers['x-pixmix-set-cookie'] = JSON.stringify(headers['set-cookie'])
          headers['cache-control'] = 'private, no-store'
          headers['content-type'] = 'text/plain; charset=utf-8'
        }
        headers['content-security-policy'] = "default-src 'none'; sandbox"
        headers['x-content-type-options'] = 'nosniff'
        delete headers['set-cookie']
        delete headers.location
      })
    },
  }
}

export default defineConfig({
  base: './',
  plugins: [react()],
  server: { proxy: { '/pixiv/': proxy(false), '/img/': proxy(true) } },
})

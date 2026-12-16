# ApprovalFlow — React Frontend (`06-Spring-Boot-Frontend`)

React 19 + Vite + React Router + Axios frontend for the Stage 5 Approval Workflow API (`05-Spring-Boot-Approval-Workflow-jwt`).

## Live Deployment

- **Frontend (Vercel):** https://java-fsd-exercise.vercel.app/
- **Backend API (Render):** https://approval-workflow-api-yth5.onrender.com

## Architecture (HttpOnly Cookie + CSRF)
- All API requests use `baseURL: '/api'` with `withCredentials: true` and `XSRF-TOKEN` -> `X-XSRF-TOKEN`.
- **Local development:** `vite.config.js` proxies `/api/*` to `API_TARGET` (set in `.env` or `.env.local`), keeping cookies first-party on `http://localhost:5173`.
- **Production on Vercel:** `vercel.json` rewrites `/api/:path*` to the Render backend and falls back SPA routes to `/index.html`, keeping `accessToken` and `XSRF-TOKEN` as first-party cookies on your Vercel domain.

## Local Development
Requires Node.js 20.19+ or 22.12+.

```bash
npm install
npm run dev
```

Override backend target locally in `.env.local`:
```env
API_TARGET=http://localhost:8080
```

## Hosting 05 (Render) + 06 (Vercel)

### 1. Deploy Backend (`05-Spring-Boot-Approval-Workflow-jwt`) on Render
A `Dockerfile` and root `render.yaml` are included.
- **Root Directory:** `05-Spring-Boot-Approval-Workflow-jwt`
- **Runtime:** Docker
- **Health Check Path:** `/api/health`
- **Environment Variables:**
  - `MONGODB_URI`: Your MongoDB Atlas connection string (database `approval_flow_db`)
  - `JWT_SECRET`: Base64 secret (at least 32 decoded bytes, or any 32+ char string)
  - `COOKIE_SECURE=true`
  - `COOKIE_SAMESITE=Lax`
  - `CORS_ALLOWED_ORIGINS=http://localhost:5173,https://*.vercel.app` (or your exact Vercel URL)
  - `SEED_SAMPLE_DATA=true` (seeds `sample-data/users.json` and `sample-data/requests.json` once if `users` is empty)

### 2. Connect & Deploy Frontend (`06-Spring-Boot-Frontend`) on Vercel
1. Point `vercel.json` and `.env` to your Render service URL (`https://approval-workflow-api-yth5.onrender.com`).
2. Push to GitHub and import the repository in Vercel with:
   - **Root Directory:** `06-Spring-Boot-Frontend`
   - **Framework Preset:** Vite
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`

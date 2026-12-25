# Smart Fleet Garage – frontend

React 19 + Vite + Tailwind CSS 4.

## Run it

1. Start the containers from the repo root: `docker compose up -d` (MySQL, Qdrant, Ollama).
2. Start `fleet-service` (port 8081) and `ai-service` (port 8080).
3. In this folder: `npm install` once, then `npm run dev`, and open http://localhost:5173.

The browser only talks to Vite. `vite.config.js` proxies `/api/auth`, `/api/vehicles` and
`/api/maintenance-records` to fleet-service and `/api/ai` to ai-service, so no CORS setup is needed.

## Pages

- **Vehicles**: your cars, add a car, maintenance history and new service records.
- **AI Assistant**: chat with role, tone and the RAG switch. Opened from a car, it uses that car's
  conversation (`vehicle-{id}`), which is stored in MySQL and reloaded on every visit.
- **Knowledge base**: ingest the fleet documents into Qdrant and try semantic search with scores.

## Local test account

Created while testing, only in your local MySQL: `demo@fleet.test` / `demo-fleet-2026`.

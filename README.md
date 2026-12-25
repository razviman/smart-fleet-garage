# Smart Fleet Garage

Fleet management with an AI assistant (Spring AI + Ollama), built as microservices:

| Service | Port | What it does |
|---|---|---|
| `frontend` | 3000 | React UI, served by nginx, forwards `/api` to the services |
| `fleet-service` | 8081 | users (JWT login), vehicles, maintenance records (MySQL); MCP server with the fleet tools at `POST /mcp` |
| `ai-service` | 8080 | chat with roles, memory and RAG (Ollama + Qdrant); MCP client: the agent calls the fleet tools with the user's JWT |
| `mysql`, `qdrant`, `ollama` | 3306, 6333/6334, 11434 | infrastructure |

## Run everything (also on the presentation laptop)

```
docker compose up -d --build
```

Open http://localhost:3000. The first start downloads the models (about 2.6 GB) and builds the images, so it takes a while;
later starts take under a minute. Check progress with `docker compose logs -f ollama-pull ai-service`.

On a PC with an NVIDIA GPU, add the GPU file:

```
docker compose -f compose.yaml -f compose.gpu.yaml up -d --build
```

The models are set in `.env` (`CHAT_MODEL`, `EMBEDDING_MODEL`). Without a GPU, an answer takes about 20-50 seconds.

### Laptop with 8 GB RAM

Docker Desktop gives its Linux VM only half of the RAM by default, which is not enough. Create the file
`C:\Users\<your user>\.wslconfig` with:

```
[wsl2]
memory=6GB
```

then run `wsl --shutdown` and restart Docker Desktop. Before presenting, close heavy apps and send one chat message
so the model is already loaded in memory.

## Develop from the IDE

Start only the infrastructure, then run `fleet-service` and `ai-service` from the IDE and `npm run dev` in `frontend`
(http://localhost:5173):

```
docker compose stop fleet-service ai-service frontend
docker compose up -d mysql qdrant ollama ollama-pull
```

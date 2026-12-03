# Load tests (k6)

k6 scripts for the hot read/write paths named in `docs/PROJECT_REQUIREMENTS.md`:
browse, search, playback authorization, and progress updates.

| Script | Endpoints exercised |
|---|---|
| `browse.js` | `GET /api/v1/catalog/home`, `/catalog/titles`, `/catalog/titles/{id}`, `/recommendations/trending` |
| `search.js` | `GET /api/v1/search`, `/search/suggestions` |
| `playback.js` | `POST /api/v1/streaming/sessions` (authorization only — no video bytes) |
| `progress.js` | `PUT /api/v1/history/progress` |

## Run

Install [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/), start the stack
(see the root `README.md`), then:

```bash
k6 run tests/load/browse.js
k6 run -e BASE_URL=http://localhost:8080 tests/load/search.js
k6 run -e TOKEN=<supabase-jwt> -e BASE_URL=https://<backend> tests/load/playback.js
k6 run -e TOKEN=<supabase-jwt> tests/load/progress.js
```

On Windows you can also use the suite runner:

```powershell
./scripts/run-load-benchmarks.ps1 -BaseUrl http://localhost:8080 -Token <supabase-jwt>
```

That script currently runs `browse`, `search`, and `playback` (`-Suite all|browse|search|playback`). Run `progress.js` with k6 directly.

### Variables

| Variable | Default | Notes |
|---|---|---|
| `BASE_URL` | `http://localhost:8080` | Platform or gateway origin |
| `TOKEN` | _(empty)_ | Supabase access JWT. Required for `playback.js` and `progress.js`; public browse/search can omit it |
| `TITLE_ID` | seeded *Cosmic Odyssey* id | From `V2__seed_catalog.sql` |

There is no mock-auth bypass for these scripts. Requests without a valid JWT hit the same issuer/audience-validated resource server as the app.

Each script ramps to 10 virtual users and asserts `http_req_failed < 1%` and
`p95 < 800 ms` (see `config.js`). Product requirements call for tighter cached-read / playback
targets in a real benchmark; treat the current thresholds as a smoke gate. To keep results out of git, write them under `tests/load/results/` (gitignored):

```bash
k6 run --summary-export tests/load/results/browse.json tests/load/browse.js
```

## Notes

- Do **not** point these at the Render Free deployment expecting meaningful capacity numbers:
  the instance has 512 MB RAM, sleeps when idle, and the first request pays a cold start.
  Treat results as a smoke/regression signal, not a claim about concurrent streams.
- `playback.js` opens sessions and does not end them. Plan concurrent-stream limits
  (`FREE` 1, `BASIC` 2, `PREMIUM` 4) will return `429` after the first few VUs unless you
  end sessions, raise the plan, or use distinct test users.
- The API gateway rate-limits per client (default 200 requests/minute); a single-machine
  test will hit `429` if pushed past it. Raise `VYROFLIX_GATEWAY_RATE_LIMIT_REQUESTS_PER_MINUTE`
  for local runs. The Render combined `platform` deployment has no gateway rate limiter in front.
- These scripts have not been executed against the deployed stack in this repository yet.

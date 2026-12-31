# EchoNotes Hybrid AI backend

This backend is deliberately split into two model services.

## 1. Qwen3 text AI

Run a compatible GPU host with vLLM and serve Qwen3-4B:

```bash
pip install vllm
vllm serve Qwen/Qwen3-4B --host 0.0.0.0 --port 8000
```

The Android app calls the OpenAI-compatible endpoint:

`POST https://YOUR-QWEN-HOST/v1/chat/completions`

The app sends `model=Qwen/Qwen3-4B`. If your vLLM deployment uses a different served model name, update `model` in `HybridAiClient.kt`.

## 2. Addis Scribe secure proxy

The Android app calls the official Addis API through this backend. Keep the official API key only in the backend environment:

```bash
pip install -r requirements-addis.txt
export ADDIS_API_KEY="your-server-side-key"
export ADDIS_API_BASE_URL="https://api.addisassistant.com"
uvicorn addis_server:app --host 0.0.0.0 --port 8001
```

The proxy endpoint is `POST /api/v1/scribe/transcribe?language=am&backend=turbo&request_id=<unique-id>` with the audio in the multipart `audio` field. Supported language codes are `am`, `om`, `ti`, `sid`, `wal`, `en`, and `fr`; the app selects the `turbo` backend. The proxy forwards Addis Scribe's response (including `data.text`). The older `/v1/audio/transcriptions` path remains as an adapter for existing clients.

`GET /health` confirms that the proxy is running but does not expose or validate the API key. Put the proxy behind HTTPS, authentication, and rate limiting before exposing it publicly.

## 3. Configure Android

Open EchoNotes > Settings > AI Model Engine / Hybrid AI Settings.

- Qwen3 backend URL: `https://YOUR-QWEN-HOST/`
- Addis Scribe backend URL: `https://YOUR-ADDIS-PROXY/`

For Android Emulator local development, the debug manifest permits HTTP. Use `http://10.0.2.2:8000/` and `http://10.0.2.2:8001/` when the services run on the development computer. A physical phone needs the computer's reachable LAN address. Release builds should use HTTPS.

## Security and costs

The model weights are open-weight/free under their respective licenses, but GPU hosting, bandwidth and storage may cost money. Do not expose unauthenticated model servers to the public internet. Put them behind HTTPS and an authenticated reverse proxy before production use. Do not put server credentials in the APK.

The Addis Scribe API is billed by transcription characters; check the official API documentation and account balance. Never store the Addis API key in the APK. The official service and model terms apply to API use.

import os
import re
import uuid

import httpx
from fastapi import FastAPI, File, Form, HTTPException, Query, UploadFile
from fastapi.responses import JSONResponse

API_BASE_URL = os.getenv("ADDIS_API_BASE_URL", "https://api.addisassistant.com").rstrip("/")
API_KEY = os.getenv("ADDIS_API_KEY", "").strip()
MAX_AUDIO_BYTES = 95 * 1024 * 1024
SUPPORTED_LANGUAGES = {"am", "om", "ti", "sid", "wal", "en", "fr"}
REQUEST_ID_PATTERN = re.compile(r"^[A-Za-z0-9._-]{1,128}$")

app = FastAPI(title="EchoNotes Addis Scribe Proxy")


@app.get("/health")
def health():
    return {"status": "ok", "service": "Addis Scribe secure proxy"}


async def _proxy_audio(
    audio: UploadFile,
    language: str,
    backend: str,
    request_id: str | None,
) -> JSONResponse:
    if not API_KEY:
        raise HTTPException(status_code=503, detail="The Addis Scribe API key is not configured on the backend.")
    if language not in SUPPORTED_LANGUAGES:
        raise HTTPException(status_code=422, detail=f"Unsupported Addis Scribe language: {language}.")
    if backend not in {"turbo", "standard"}:
        raise HTTPException(status_code=422, detail="backend must be 'turbo' or 'standard'.")
    if backend == "standard" and language != "am":
        raise HTTPException(status_code=422, detail="The standard backend supports Amharic only.")
    if request_id and not REQUEST_ID_PATTERN.fullmatch(request_id):
        raise HTTPException(status_code=422, detail="request_id contains unsupported characters.")
    request_id = request_id or str(uuid.uuid4())

    audio.file.seek(0, os.SEEK_END)
    audio_size = audio.file.tell()
    audio.file.seek(0)
    if audio_size <= 0:
        raise HTTPException(status_code=400, detail="Uploaded audio is empty.")
    if audio_size > MAX_AUDIO_BYTES:
        raise HTTPException(status_code=413, detail="Audio exceeds Addis Scribe's 95 MB upload limit.")

    params = {
        "backend": backend,
        "language": language,
        "request_id": request_id,
    }
    upload = {
        "audio": (
            audio.filename or "recording.wav",
            audio.file,
            audio.content_type or "application/octet-stream",
        )
    }
    try:
        timeout = httpx.Timeout(connect=30.0, read=600.0, write=600.0, pool=30.0)
        async with httpx.AsyncClient(timeout=timeout) as client:
            response = await client.post(
                f"{API_BASE_URL}/api/v1/scribe/transcribe",
                params=params,
                headers={"x-api-key": API_KEY},
                files=upload,
            )
    except httpx.TimeoutException as exc:
        raise HTTPException(status_code=504, detail="Timed out while contacting Addis Scribe.") from exc
    except httpx.RequestError as exc:
        raise HTTPException(status_code=502, detail="Could not connect to Addis Scribe.") from exc

    try:
        body = response.json()
    except ValueError:
        body = {"detail": response.text[:500] or "Addis Scribe returned an invalid response."}
    return JSONResponse(status_code=response.status_code, content=body)


@app.post("/api/v1/scribe/transcribe")
async def scribe_transcribe(
    audio: UploadFile = File(...),
    language: str = Query("am"),
    backend: str = Query("turbo"),
    request_id: str | None = Query(None),
):
    return await _proxy_audio(audio, language, backend, request_id)


@app.post("/v1/audio/transcriptions")
async def legacy_transcribe(
    file: UploadFile = File(...),
    language: str = Form("am"),
    start_ms: int | None = Form(None),
    end_ms: int | None = Form(None),
):
    # Preserve the older Android contract while routing it through the secure official API.
    response = await _proxy_audio(file, language, "turbo", None)
    payload = response.body.decode("utf-8")
    if response.status_code >= 400:
        return response
    import json

    data = json.loads(payload)
    text = data.get("data", {}).get("text", data.get("text", ""))
    return JSONResponse({"text": text})

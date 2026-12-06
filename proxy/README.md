# STube Self-Hosted HTTP Proxy

Since `s60tube.io.vn` is frequently down/timing out and public Invidious instances
use modern HTTPS + anti-bot challenges that the Nokia E51 cannot open directly,
this lightweight proxy lets you stream YouTube **music (MP3)** and **video (MP4 / 3GP)**
over plain HTTP from your own PC, Raspberry Pi, or VPS.

## Run locally / on a VPS

Requirements: Python 3, `yt-dlp`, and `ffmpeg`.

```sh
python3 server.py
```

Or with Docker:

```sh
docker build -t stube-proxy .
docker run -d -p 8080:8080 --restart unless-stopped stube-proxy
```

Then in **STube → Settings → Server**, enter:

```
http://<your-server-ip>:8080
```

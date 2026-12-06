#!/usr/bin/env python3
"""
Self-hosted plain-HTTP S60Tube-compatible proxy for STube (Nokia E51 / S60).

Uses yt-dlp (and ffmpeg when available) to serve YouTube search, MP3 audio,
and MP4/3GP video over plain HTTP so legacy Symbian handsets do not depend on
s60tube.io.vn or modern TLS.
"""
import html
import json
import os
import subprocess
import tempfile
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(os.environ.get("PORT", "8080"))
CACHE_DIR = os.environ.get("CACHE_DIR", os.path.join(tempfile.gettempdir(), "stube-cache"))
os.makedirs(CACHE_DIR, exist_ok=True)


def run_ytdlp(args, timeout=30):
    return subprocess.run(
        ["yt-dlp", "--no-warnings", "--no-playlist", *args],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=timeout,
        check=True,
    )


def fmt_duration(seconds):
    if not seconds:
        return ""
    s = int(seconds)
    m, s = divmod(s, 60)
    h, m = divmod(m, 60)
    return f"{h}:{m:02d}:{s:02d}" if h else f"{m}:{s:02d}"


def search_youtube(query, page=0):
    limit = 12 * (page + 1)
    res = run_ytdlp(["--flat-playlist", "-J", f"ytsearch{limit}:{query}"], timeout=25)
    data = json.loads(res.stdout.decode("utf-8", "replace"))
    entries = data.get("entries") or []
    return entries[page * 12 : (page + 1) * 12], len(entries) >= limit


def ensure_audio_mp3(vid):
    out_path = os.path.join(CACHE_DIR, f"{vid}.mp3")
    if os.path.exists(out_path) and os.path.getsize(out_path) > 0:
        return out_path
    tmp_tpl = os.path.join(CACHE_DIR, f"{vid}.%(ext)s")
    run_ytdlp(
        ["-x", "--audio-format", "mp3", "--audio-quality", "5", "-o", tmp_tpl, f"https://www.youtube.com/watch?v={vid}"],
        timeout=120,
    )
    return out_path


def ensure_video_file(vid, fmt="mp4"):
    ext = "3gp" if fmt == "3gp" else "mp4"
    out_path = os.path.join(CACHE_DIR, f"{vid}.{ext}")
    if os.path.exists(out_path) and os.path.getsize(out_path) > 0:
        return out_path
    if ext == "3gp":
        raw_path = os.path.join(CACHE_DIR, f"{vid}.raw.mp4")
        if not os.path.exists(raw_path):
            run_ytdlp(["-f", "18/best[ext=mp4]/best", "-o", raw_path, f"https://www.youtube.com/watch?v={vid}"], timeout=120)
        subprocess.run(
            ["ffmpeg", "-y", "-i", raw_path, "-vf", "scale=320:240:force_original_aspect_ratio=decrease",
             "-r", "15", "-c:v", "mpeg4", "-b:v", "180k", "-c:a", "aac", "-b:a", "48k", "-ar", "22050", out_path],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=180, check=True,
        )
    else:
        run_ytdlp(["-f", "18/best[ext=mp4][height<=360]/best[ext=mp4]", "-o", out_path, f"https://www.youtube.com/watch?v={vid}"], timeout=120)
    return out_path


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"

    def log_message(self, fmt, *args):
        print(f"[stube-proxy] {self.address_string()} {fmt % args}", flush=True)

    def send_html(self, body, status=200):
        raw = body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=UTF-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Connection", "close")
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(raw)

    def send_file(self, path, mime):
        size = os.path.getsize(path)
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(size))
        self.send_header("Connection", "close")
        self.end_headers()
        if self.command == "HEAD":
            return
        with open(path, "rb") as f:
            while True:
                chunk = f.read(32768)
                if not chunk:
                    break
                self.wfile.write(chunk)

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        qs = urllib.parse.parse_qs(parsed.query)
        path = parsed.path

        try:
            if path == "/" or path == "":
                self.send_html("<html><body><h1>STube Proxy</h1></body></html>")
                return

            if path == "/search":
                q = (qs.get("q") or [""])[0].strip()
                page = int((qs.get("page") or ["0"])[0])
                if not q:
                    self.send_html("<html><body></body></html>")
                    return
                items, has_next = search_youtube(q, page)
                parts = ["<html><body>"]
                for it in items:
                    vid = it.get("id") or ""
                    if not vid:
                        continue
                    title = html.escape(it.get("title") or vid)
                    channel = html.escape(it.get("channel") or it.get("uploader") or "YouTube")
                    dur = fmt_duration(it.get("duration"))
                    parts.append(
                        f'<div style="padding-top:8px">'
                        f'<a href="/video/{vid}"></a>'
                        f'<a href="/video/{vid}">{title}</a>'
                        f'<a href="/channel/uc">{channel}</a>'
                        f'<span style="color:#212529">{dur}</span>'
                        f'</div>'
                    )
                if has_next:
                    nq = urllib.parse.quote_plus(q)
                    parts.append(f'<a href="/search?q={nq}&amp;action=next&amp;page={page + 1}">Next</a>')
                parts.append("</body></html>")
                self.send_html("".join(parts))
                return

            if path.startswith("/video/"):
                vid = path.split("/video/", 1)[1].split("/")[0]
                host = self.headers.get("Host") or f"127.0.0.1:{PORT}"
                body = (
                    f"<html><body>"
                    f"<b>Quality:</b> <span>360p</span>"
                    f'<a href="http://{host}/videoplayback?v={vid}">MP4</a>'
                    f'<a href="http://{host}/videoplayback?v={vid}&amp;format=3gp">3GP</a>'
                    f'<a href="http://{host}/audioplayback?v={vid}">Audio</a>'
                    f"</body></html>"
                )
                self.send_html(body)
                return

            if path.startswith("/audio/"):
                vid = path.split("/audio/", 1)[1].split("/")[0]
                host = self.headers.get("Host") or f"127.0.0.1:{PORT}"
                body = (
                    f"<html><body>"
                    f"<b>Quality:</b> <span>MP3</span>"
                    f'<a href="http://{host}/audioplayback?v={vid}">MP3</a>'
                    f"</body></html>"
                )
                self.send_html(body)
                return

            if path == "/audioplayback":
                vid = (qs.get("v") or [""])[0]
                if not vid:
                    self.send_error(400)
                    return
                if self.command == "HEAD":
                    self.send_response(200)
                    self.send_header("Content-Type", "audio/mpeg")
                    self.send_header("Connection", "close")
                    self.end_headers()
                    return
                mp3_path = ensure_audio_mp3(vid)
                self.send_file(mp3_path, "audio/mpeg")
                return

            if path == "/videoplayback":
                vid = (qs.get("v") or [""])[0]
                fmt = (qs.get("format") or ["mp4"])[0]
                if not vid:
                    self.send_error(400)
                    return
                if self.command == "HEAD":
                    self.send_response(200)
                    self.send_header("Content-Type", "video/3gpp" if fmt == "3gp" else "video/mp4")
                    self.send_header("Connection", "close")
                    self.end_headers()
                    return
                vpath = ensure_video_file(vid, fmt)
                self.send_file(vpath, "video/3gpp" if fmt == "3gp" else "video/mp4")
                return

            self.send_error(404)
        except Exception as e:
            self.send_html(f"<html><body>Error: {html.escape(str(e))}</body></html>", status=500)


if __name__ == "__main__":
    print(f"STube HTTP proxy listening on 0.0.0.0:{PORT}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
